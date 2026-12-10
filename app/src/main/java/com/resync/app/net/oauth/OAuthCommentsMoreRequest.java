package com.resync.app.net.oauth;

import android.content.ContentValues;
import android.content.Context;
import com.android.volley.NetworkResponse;
import com.android.volley.ParseError;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.HttpHeaderParser;
import com.resync.app.provider.RedditProvider;
import com.resync.app.singleton.SettingsSingleton;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import org.apache.commons.lang3.StringUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import com.resync.app.text.parsing.ContentValuesListHelper;
import com.resync.app.text.parsing.PostParserHelper;
import com.resync.app.net.OAuthRequestManager;
import com.resync.app.util.Logger;
import com.resync.app.net.RedditRequest;

/* JADX INFO: renamed from: y8.f */
/* JADX INFO: compiled from: OAuthCommentsMoreRequest.java */
/* JADX INFO: loaded from: classes.dex */
public class OAuthCommentsMoreRequest extends RedditRequest<Void> {
    private final String parentFullname;
    private final String wantedIds;
    private final String listKey;

    private final String fullname;
    private final int position;
    private final int page;
    ArrayList<String> authorFullnames;

    class AuthorInfoResponseListener implements Response.Listener<Void> {

        final /* synthetic */ Void pendingResult;

        AuthorInfoResponseListener(Void result) {
            this.pendingResult = result;
        }

        @Override // com.android.volley.Response.Listener
        public void onResponse(Void result) {
            if (OAuthCommentsMoreRequest.this.responseListener != null) {
                OAuthCommentsMoreRequest.this.responseListener.onResponse(this.pendingResult);
            }
        }
    }

    class AuthorInfoErrorListener implements Response.ErrorListener {

        final /* synthetic */ Void pendingResult;

        AuthorInfoErrorListener(Void result) {
            this.pendingResult = result;
        }

        @Override // com.android.volley.Response.ErrorListener
        public void onErrorResponse(VolleyError volleyError) {
            if (OAuthCommentsMoreRequest.this.responseListener != null) {
                OAuthCommentsMoreRequest.this.responseListener.onResponse(this.pendingResult);
            }
        }
    }

    public OAuthCommentsMoreRequest(Context context, String str, String str2, String str3, String str4, int position, int page, String str5, String parent, Response.Listener<Void> listener, Response.ErrorListener errorListener) {
        super(context, 0, subtreeUrl(context, str2, parent, str5), listener, errorListener);
        this.parentFullname = parent != null && parent.matches("t[13]_[a-z0-9]+") ? parent : "t3_" + str2;
        this.wantedIds = str4 == null ? "" : str4;
        this.authorFullnames = new ArrayList<>();
        this.listKey = str;
        this.fullname = str3;
        this.position = position;
        this.page = page;

    }

    private static String subtreeUrl(Context context, String link, String parent, String sort) {
        if (link == null || !link.matches("[a-z0-9]+")) {
            throw new IllegalArgumentException("Invalid Reddit post ID");
        }
        StringBuilder url = new StringBuilder(SettingsSingleton.getOauthUrl(context))
                .append("comments/").append(link);
        boolean nested = parent != null && parent.matches("t1_[a-z0-9]+");
        if (nested) url.append("/_/").append(parent.substring(3));
        url.append(".json?always_show_media=1&profile_img=true&limit=500&depth=")
                .append(nested ? 10 : 3);
        if (sort != null) {
            String name = sort.toLowerCase(Locale.ENGLISH).replace("&", "");
            if (name.matches("confidence|best|top|new|controversial|old|random|qa|live")) {
                url.append("&sort=").append(name);
            }
        }
        return url.toString();
    }

    private JSONArray requestedThings(String body) throws org.json.JSONException {
        JSONArray top = new JSONArray(body).getJSONObject(1).getJSONObject("data").getJSONArray("children");
        JSONArray output = new JSONArray();
        java.util.Set<String> wanted = new java.util.HashSet<>(java.util.Arrays.asList(wantedIds.split(",")));
        java.util.Set<String> included = new java.util.HashSet<>();
        included.add(parentFullname);
        collect(top, wanted, included, output, 0);
        return output;
    }

    private void collect(JSONArray children, java.util.Set<String> wanted,
            java.util.Set<String> included, JSONArray output, int depth) throws org.json.JSONException {
        if (depth > 50) return;
        for (int i = 0; i < children.length(); i++) {
            JSONObject item = children.optJSONObject(i);
            if (item == null) continue;
            JSONObject data = item.optJSONObject("data");
            if (data == null) continue;
            String parent = data.optString("parent_id");
            String kind = item.optString("kind");
            boolean descendant = included.contains(parent) && !parentFullname.equals(parent);
            if ("t1".equals(kind)) {
                JSONObject replies = data.optJSONObject("replies");
                String id = data.optString("id");
                if (id.matches("[a-z0-9]+") && (descendant || (included.contains(parent) && wanted.contains(id)))
                        && included.add("t1_" + id)) {
                    data.put("replies", "");
                    output.put(item);
                }
                if (replies != null && replies.optJSONObject("data") != null) {
                    JSONArray sub = replies.optJSONObject("data").optJSONArray("children");
                    if (sub != null) collect(sub, wanted, included, output, depth + 1);
                }
            } else if ("more".equals(kind) && descendant) {
                output.put(item);
            }
        }
    }

    @Override // com.resync.app.net.RedditRequest, com.android.volley.Request
    public void deliverResponse(Void result) {
        if (this.authorFullnames.size() > 0) {
            OAuthRequestManager.sendWithAppContext(new OAuthAuthorInfoRequest(this.context, this.authorFullnames, new AuthorInfoResponseListener(result), new AuthorInfoErrorListener(result)));
        } else {
            super.deliverResponse(result);
        }
    }

    public String getFullname() {
        return this.fullname;
    }

    @Override // com.android.volley.Request
    public Response<Void> parseNetworkResponse(NetworkResponse networkResponse) {
        int thingIndexCopy;
        try {
            String str = new String(networkResponse.data);
            Logger.verbose(str);
            JSONArray jSONArray = requestedThings(str);
            if (jSONArray.length() == 0) {
                Logger.verbose("ReSyncRepair", "No requested comments in the returned subtree (bounded Reddit listing)");
            }
            int length = jSONArray.length();
            ArrayList<ContentValues> arrayList = new ArrayList();
            int thingIndex = 0;
            while (thingIndex < length) {
                if (jSONArray.getJSONObject(thingIndex).getString("kind").equals("t1")) {
                    thingIndexCopy = thingIndex;
                    PostParserHelper.parsePost(this.context, 1, jSONArray.getJSONObject(thingIndex).getJSONObject("data"), arrayList, this.page, true, true, null);
                } else {
                    thingIndexCopy = thingIndex;
                    if (jSONArray.getJSONObject(thingIndexCopy).getString("kind").equals("more")) {
                        PostParserHelper.parsePost(this.context, 9, jSONArray.getJSONObject(thingIndexCopy).getJSONObject("data"), arrayList, this.page, true, true, null);
                    }
                }
                thingIndex = thingIndexCopy + 1;
            }
            if (SettingsSingleton.getSettings().highlightNewAccounts) {
                for (ContentValues contentValues : arrayList) {
                    if (contentValues.containsKey("post_author_fullname")) {
                        String asString = contentValues.getAsString("post_author_fullname");
                        if (StringUtils.isNotEmpty(asString) && !this.authorFullnames.contains(asString)) {
                            Logger.verbose("Author: " + asString);
                            this.authorFullnames.add(asString);
                        }
                    }
                }
            }
            if (!isCanceled()) {
                ContentValues[] contentValuesArrA = ContentValuesListHelper.attachListMetadata(arrayList, this.listKey, this.position);
                this.context.getContentResolver().delete(RedditProvider.URI_DELETE_LIST_ITEM, this.fullname, null);
                this.context.getContentResolver().update(RedditProvider.URI_UPDATE_COMMENTS_LIST_TIME, null, null, new String[]{this.listKey, Integer.toString(this.position), Integer.toString(length - 1)});
                Logger.verbose("Inserted: " + this.context.getContentResolver().bulkInsert(RedditProvider.URI_INSERT_COMMENTS, contentValuesArrA));
                this.context.getContentResolver().notifyChange(RedditProvider.URI_MULTIPLE_POSTS, null);
            }
            return Response.success(null, HttpHeaderParser.parseCacheHeaders(networkResponse));
        } catch (Exception e) {
            return Response.error(new ParseError(e));
        }
    }
}
