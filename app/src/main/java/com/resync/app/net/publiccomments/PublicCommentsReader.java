package com.resync.app.net.publiccomments;

import android.app.Activity;
import android.content.ContentValues;
import android.content.ContentResolver;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebResourceError;
import android.webkit.WebSettings;
import android.net.Uri;
import com.resync.app.model.Post;
import com.resync.app.provider.RedditProvider;
import com.resync.app.db.RedditDb;
import com.resync.app.helpers.DatabaseIdHelper;
import com.resync.app.singleton.SettingsSingleton;
import com.resync.app.text.parsing.PostParserHelper;
import com.resync.app.text.parsing.ContentValuesListHelper;
import java.util.ArrayList;
import org.json.JSONTokener;

/** Reads the ordinary public thread page as data; never launches a visible browser.
 * No token extraction, injected bridges, private API endpoints, or retry of denied requests.
 */
public final class PublicCommentsReader {
    public interface Callback {
        void onSuccess(int loaded,int total);
        void onError(String reason);
    }
    private final Activity activity;
    private final String url, postId, focus, subreddit;
    private final Post header;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private WebView reader;
    private volatile boolean cancelled;
    private boolean reading;
    private int attempts;
    private final Runnable timeout = () -> fail("public page timed out");
    public PublicCommentsReader(Activity activity,String url,String postId,String focus,String subreddit,Post header,Callback callback) {
        this.activity=activity; this.url=url; this.postId=postId; this.focus=focus; this.subreddit=subreddit; this.header=header; this.callback=callback;
    }
    private boolean threadUrl(String candidate) {
        if (candidate == null) return false;
        Uri uri=Uri.parse(candidate);
        String host=uri.getHost(), path=uri.getPath();
        return "https".equals(uri.getScheme()) && ("www.reddit.com".equals(host) || "reddit.com".equals(host))
                && path != null && (path.contains("/comments/"+postId+"/") || path.endsWith("/comments/"+postId));
    }
    public void start() {
        if (cancelled) return;
        if (!threadUrl(url)) { fail("invalid thread URL"); return; }
        try {
            reader = new WebView(activity);
            WebSettings settings=reader.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            reader.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
                    return request.isForMainFrame() && !threadUrl(request.getUrl().toString());
                }
                @Override public boolean shouldOverrideUrlLoading(WebView view,String next) {
                    return !threadUrl(next);
                }
                @Override public void onReceivedHttpError(WebView view,WebResourceRequest req,WebResourceResponse response) {
                    if(req.isForMainFrame()) fail("public page HTTP " + response.getStatusCode());
                }
                @Override public void onReceivedError(WebView view,WebResourceRequest req,WebResourceError error) {
                    if(req.isForMainFrame()) fail("public page network error");
                }
                @Override public void onPageFinished(WebView view,String loaded) {
                    if (!cancelled && !reading && threadUrl(loaded)) snapshot();
                }
            });
            main.postDelayed(timeout,25000L);
            reader.loadUrl(url);
        } catch (RuntimeException e) { fail("public page could not start"); }
    }
    private void snapshot() {
        if (cancelled || reader == null || reading) return;
        reading=true;
        reader.evaluateJavascript("(function(){var p=document.querySelector('shreddit-post');"
                + "if(!p)return null;var n=document.querySelector('shreddit-comment');"
                + "if(!n&&p.getAttribute('comment-count')!=='0')return null;"
                + "var h=document.documentElement.outerHTML;return h.length<=6000000?h:null;})()", value -> {
            if (cancelled) return;
            reading=false;
            try {
                Object decoded=new JSONTokener(value == null ? "null" : value).nextValue();
                if (decoded instanceof String && !((String)decoded).isEmpty()) {
                    String html=(String)decoded;
                    dispose();
                    new Thread(() -> save(html),"resync-public-comments").start();
                    return;
                }
            } catch (Exception ignored) {}
            if (++attempts < 12) main.postDelayed(this::snapshot,800L);
            else fail("public comment markup unavailable");
        });
    }
    private void save(String html) {
        try {
            PublicCommentParser.ThreadData data=PublicCommentParser.parse(html,postId,subreddit,focus);
            ArrayList<ContentValues> rows=new ArrayList<>();
            if(header != null && postId.equals(header.getId())) {
                ContentValues copy=new ContentValues(header.toContentValues());
                copy.remove("lists_id"); copy.remove("lists_time"); copy.remove("internally_visited");
                copy.put("age",RedditDb.now()); copy.put("collapsed",0);
                rows.add(copy);
            } else {
                PostParserHelper.parsePostDefaults(activity,3,data.post,rows,true,null);
            }
            if(rows.size()!=1) throw new IllegalStateException("post header unavailable");
            int count=0;
            for(PublicCommentParser.Row item:data.comments) {
                String author=item.data.optString("author");
                if(SettingsSingleton.getSettings().commentsHideAutomod &&
                        ("AutoModerator".equalsIgnoreCase(author)||"WholesomeBot".equalsIgnoreCase(author)||"PCMRBot".equalsIgnoreCase(author))) continue;
                int before=rows.size();
                PostParserHelper.parsePost(activity,1,item.data,rows,item.level,false,true,null);
                if(rows.size()>before) {
                    ContentValues row=rows.get(rows.size()-1);
                    row.put("body_processed",item.html);
                    row.put("new_comment",0);
                    count++;
                }
            }
            if(count==0 && data.total!=0) throw new IllegalStateException("no native comments parsed");
            final int loaded=count,total=data.total;
            ContentValues[] values=ContentValuesListHelper.attachListMetadata(rows,DatabaseIdHelper.buildId(postId,focus),0);
            if(cancelled)return;
            ContentResolver resolver=activity.getContentResolver();
            resolver.update(RedditProvider.URI_CLEAR,null,DatabaseIdHelper.buildId(postId,focus),null);
            int inserted=resolver.bulkInsert(RedditProvider.URI_MULTIPLE_POSTS,values);
            if(inserted<=0) throw new IllegalStateException("native storage failed");
            resolver.notifyChange(RedditProvider.URI_MULTIPLE_POSTS,null);
            main.post(() -> { if(!cancelled) {cancelled=true;callback.onSuccess(loaded,total);} });
        } catch(Exception e) { main.post(() -> fail("public data conversion failed ("+e.getClass().getSimpleName()+")")); }
    }
    private void dispose() {
        main.removeCallbacks(timeout);
        if(reader!=null) {
            WebView old=reader; reader=null; old.stopLoading(); old.setWebViewClient(new WebViewClient()); old.destroy();
        }
    }
    private void fail(String reason) {
        if(cancelled)return;
        cancelled=true; dispose(); callback.onError(reason);
    }
    public void cancel() {cancelled=true;dispose();}
}
