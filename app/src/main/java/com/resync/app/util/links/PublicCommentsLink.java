package com.resync.app.util.links;

import java.util.Locale;

/** Ordinary public Reddit web permalinks, used only for a visible browser fallback. */
public final class PublicCommentsLink {
    private PublicCommentsLink() {}

    public static boolean shouldOpen(boolean loggedIn, int statusCode) {
        return !loggedIn && statusCode == 403;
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
