package com.resync.app.net.publiccomments;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.text.SimpleDateFormat;
import java.util.TimeZone;
import org.json.JSONObject;
import org.json.JSONException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

/** Converts only comments actually exposed on a public thread page. No invented replies. */
public final class PublicCommentParser {
    private PublicCommentParser() {}
    public static final class Row {
        public final JSONObject data;
        public final int level;
        public final String html;
        Row(JSONObject data, int level, String html) { this.data = data; this.level = level; this.html = html; }
    }
    public static final class ThreadData {
        public JSONObject post;
        public int total = -1;
        public final ArrayList<Row> comments = new ArrayList<>();
    }
    static String attr(Element e, String... names) {
        for (String name : names) { String v = e.attr(name); if (!v.isEmpty()) return v; }
        return "";
    }
    static int integer(String s, int fallback) {
        try { return Integer.parseInt(s); } catch (Exception e) { return fallback; }
    }
    static long timestamp(String value) {
        try {
            if (value.matches("[0-9]+")) {
                long n = Long.parseLong(value);
                return n > 100000000000L ? n / 1000L : n;
            }
            if (value.length() >= 19 && value.endsWith("Z")) {
                SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT);
                format.setTimeZone(TimeZone.getTimeZone("UTC"));
                format.setLenient(false);
                return format.parse(value.substring(0,19)).getTime()/1000L;
            }
        } catch (Exception ignored) {}
        return 0;
    }
    public static ThreadData parse(String html, String postId, String subreddit, String focus) throws JSONException {
        if (!postId.matches("[a-z0-9]+")) throw new JSONException("Invalid post ID");
        Document doc = Jsoup.parse(html, "https://www.reddit.com");
        ThreadData result = new ThreadData();
        String fullname = "t3_" + postId;
        for (Element post : doc.select("shreddit-post")) {
            String id = attr(post,"post-id","thingid","thing-id","id");
            if (!fullname.equals(id) && !postId.equals(id)) continue;
            result.total = integer(attr(post,"comment-count"), -1);
            String sub = attr(post,"subreddit-name");
            if (!sub.isEmpty()) subreddit = sub;
            String title = attr(post,"post-title","title");
            if (title.isEmpty()) {
                Element heading = post.selectFirst("h1, [slot=title]");
                if (heading != null) title = heading.text();
            }
            Element body = post.selectFirst("[slot=text-body]");
            result.post = new JSONObject().put("id",postId).put("title",title)
                    .put("subreddit",subreddit == null ? "" : subreddit)
                    .put("author",attr(post,"author")).put("score",integer(attr(post,"score"),0))
                    .put("num_comments",Math.max(0,result.total))
                    .put("created_utc",timestamp(attr(post,"created","created-timestamp")))
                    .put("selftext",body == null ? "" : body.text()).put("is_self",true)
                    .put("url","https://www.reddit.com/comments/" + postId + "/")
                    .put("permalink","/comments/" + postId + "/").put("domain","reddit.com");
            break;
        }
        if (result.post == null) throw new JSONException("Public page did not contain requested post");
        Set<String> seen = new HashSet<>();
        String[] ancestors = new String[51];
        int firstDepth = -1;
        for (Element node : doc.select("shreddit-comment")) {
            String id = attr(node,"thingid","thing-id","comment-id");
            if (!id.matches("t1_[a-z0-9]+")) continue;
            String owner = attr(node,"postid","post-id","link-id");
            if (!owner.isEmpty() && !owner.equals(fullname) && !owner.equals(postId)) continue;
            String permalink = attr(node,"permalink");
            if (!permalink.isEmpty() && !permalink.contains("/comments/" + postId + "/")) continue;
            int depth = integer(attr(node,"depth"),0);
            if (firstDepth < 0) firstDepth = focus == null || focus.isEmpty() ? 0 : Math.max(0,depth);
            int level = Math.max(0,depth-firstDepth);
            if (level > 50 || seen.contains(id)) continue;
            Element body = doc.getElementById(id + "-post-rtjson-content");
            if (body == null) {
                for (Element candidate : node.select("[slot=comment], [data-testid=comment]")) {
                    Element parent = candidate.parent();
                    while (parent != null && !parent.tagName().equals("shreddit-comment")) parent = parent.parent();
                    if (parent == node) { body = candidate; break; }
                }
            }
            if (body == null) continue;
            String safe = Jsoup.clean(body.html(), "https://www.reddit.com", Safelist.basic());
            String plain = Jsoup.parseBodyFragment(safe).body().text();
            if (plain.isEmpty()) continue;
            String parent = attr(node,"parentid","parent-id");
            if (!parent.matches("t[13]_[a-z0-9]+")) parent = level > 0 ? ancestors[level-1] : fullname;
            if (parent == null) continue;
            if (level > 0 && !seen.contains(parent)) continue;
            String author = attr(node,"author");
            if (author.isEmpty()) author = "[deleted]";
            String score = attr(node,"score");
            JSONObject data = new JSONObject().put("id",id.substring(3)).put("link_id",fullname)
                    .put("parent_id",parent).put("subreddit",subreddit == null ? "" : subreddit)
                    .put("author",author).put("score",integer(score,0))
                    .put("score_hidden",!score.matches("-?[0-9]+"))
                    .put("created_utc",timestamp(attr(node,"created","created-timestamp")))
                    .put("body",plain).put("permalink",permalink);
            result.comments.add(new Row(data,level,safe));
            seen.add(id);
            ancestors[level] = id;
            for (int i = level+1; i < ancestors.length; i++) ancestors[i] = null;
            if (result.comments.size() >= 500) break;
        }
        if (result.comments.isEmpty() && result.total != 0) throw new JSONException("No public comment bodies found");
        return result;
    }
}
