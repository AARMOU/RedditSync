package com.resync.app.util.links;

import java.util.Locale;

/** Validated public Reddit thread permalinks for native comment rendering. */
public final class PublicCommentsLink {
    private PublicCommentsLink() {}

    public static boolean shouldOpen(boolean loggedIn, int statusCode) {
        return !loggedIn && (statusCode == 403 || statusCode == 404);
    }

    static String stripQueryAndFragment(String url) {
        if (url == null) return null;
        int end = url.length();
        int q = url.indexOf('?'), f = url.indexOf('#');
        if (q >= 0) end = Math.min(end,q);
        if (f >= 0) end = Math.min(end,f);
        return url.substring(0,end);
    }

    public static String postIdFromLink(String url) {
        String path = stripQueryAndFragment(url);
        if (path == null) return null;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?:^|/)comments/([a-z0-9]+)(?:/|$)").matcher(path);
        return matcher.find() ? matcher.group(1) : null;
    }

    public static String build(String postId, String subreddit, String commentId, String sort) {
        if (postId == null || !postId.matches("[a-z0-9]+")) return null;
        StringBuilder url = new StringBuilder("https://www.reddit.com");
        if (subreddit != null && subreddit.matches("[A-Za-z0-9_]+")) {
            url.append("/r/").append(subreddit);
        }
        url.append("/comments/").append(postId).append("/");
        if (commentId != null && commentId.matches("[a-z0-9]+")) {
            url.append("_/").append(commentId).append("/");
        }
        if (sort != null) {
            String s = sort.toLowerCase(Locale.ROOT);
            if (s.matches("best|top|new|controversial|old|qa")) url.append("?sort=").append(s);
        }
        return url.toString();
    }
}
