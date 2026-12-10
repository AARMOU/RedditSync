package com.resync.app.net.oauth;

import com.resync.app.model.Gallery;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Process-local, bounded cache of gallery data already present in authorized feed responses. */
public final class RedditGalleryCache {
    private static final Pattern ID = Pattern.compile("[a-z0-9]+");
    private static final Pattern PATH = Pattern.compile("(?:^|/)(?:comments|gallery)/([a-z0-9]+)(?:/|$)");
    private static final int MAX_ENTRIES = 200;
    private static final long MAX_AGE_MS = 15 * 60 * 1000L;
    private static final Map<String, Entry> CACHE = new LinkedHashMap<String, Entry>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, RedditGalleryCache.Entry> e) {
            return size() > MAX_ENTRIES;
        }
    };
    private static final class Entry {
        final Gallery gallery;
        final long time = System.currentTimeMillis();
        Entry(Gallery gallery) { this.gallery = gallery; }
    }

    private RedditGalleryCache() {}

    public static String postId(String url) {
        if (url == null) return null;
        try {
            URI uri = new URI(url);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null ||
                    !(host.equalsIgnoreCase("reddit.com") || host.toLowerCase(java.util.Locale.ROOT).endsWith(".reddit.com"))) return null;
            String path = uri.getPath();
            if (path == null) return null;
            Matcher matcher = PATH.matcher(path);
            return matcher.find() ? matcher.group(1) : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isGalleryLink(String url) {
        if (postId(url) == null) return false;
        try {
            URI uri = new URI(url);
            if (uri.getPath().startsWith("/gallery/")) return true;
            String query = uri.getRawQuery();
            if (query != null) for (String part : query.split("&")) {
                if ("is_gallery=true".equalsIgnoreCase(part)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static synchronized void rememberPost(JSONObject post) {
        if (post == null) return;
        try {
            JSONObject source = post;
            if (source.optJSONObject("gallery_data") == null) {
                JSONArray parents = post.optJSONArray("crosspost_parent_list");
                if (parents != null && parents.optJSONObject(0) != null) source = parents.optJSONObject(0);
            }
            if (source.optJSONObject("gallery_data") == null || source.optJSONObject("media_metadata") == null) return;
            Gallery gallery = RedditGalleryParser.parsePost(source);
            String id = source.optString("id");
            if (ID.matcher(id).matches()) CACHE.put(id, new Entry(gallery));
        } catch (JSONException ignored) {
            // Do not reject a feed post just because its gallery metadata is incomplete.
        }
    }

    public static synchronized Gallery get(String url) {
        String id = postId(url);
        Entry entry = id == null ? null : CACHE.get(id);
        if (entry == null) return null;
        if (System.currentTimeMillis() - entry.time > MAX_AGE_MS) {
            CACHE.remove(id);
            return null;
        }
        Gallery copy = new Gallery(entry.gallery.urls.length);
        copy.urls = entry.gallery.urls.clone();
        copy.thumbnails = entry.gallery.thumbnails.clone();
        copy.captions = entry.gallery.captions.clone();
        return copy;
    }

    public static synchronized void clear() { CACHE.clear(); }
}
