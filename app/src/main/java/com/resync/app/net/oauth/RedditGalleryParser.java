package com.resync.app.net.oauth;

import com.resync.app.model.Gallery;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Parses both /comments array responses and legacy cached /api/info listings. */
final class RedditGalleryParser {
    private RedditGalleryParser() {}

    static Gallery parse(String body) throws JSONException {
        JSONObject listing = body.trim().startsWith("[")
                ? new JSONArray(body).getJSONObject(0) : new JSONObject(body);
        JSONObject post = listing.getJSONObject("data").getJSONArray("children")
                .getJSONObject(0).getJSONObject("data");
        Gallery gallery = parsePost(post);
        gallery.position = Math.max(0, Math.min(listing.optInt("position", 0), gallery.urls.length - 1));
        return gallery;
    }

    static Gallery parsePost(JSONObject post) throws JSONException {
        // Gallery crossposts may expose the original post's media only.
        if (post.optJSONObject("gallery_data") == null) {
            JSONArray parents = post.optJSONArray("crosspost_parent_list");
            if (parents != null && parents.optJSONObject(0) != null) post = parents.optJSONObject(0);
        }
        JSONObject metadata = post.getJSONObject("media_metadata");
        JSONArray items = post.getJSONObject("gallery_data").getJSONArray("items");
        ArrayList<String> urls = new ArrayList<>();
        ArrayList<String> thumbs = new ArrayList<>();
        ArrayList<String> captions = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            JSONObject media = metadata.optJSONObject(item.optString("media_id"));
            if (media == null) continue;
            JSONObject source = media.optJSONObject("s");
            if (source == null) continue;
            String url = firstUrl(source.optString("mp4"), source.optString("u"), source.optString("gif"));
            if (url.isEmpty()) continue;
            JSONArray previews = media.optJSONArray("p");
            JSONObject preview = previews == null ? null : previews.optJSONObject(0);
            String thumbnail = firstUrl(preview == null ? "" : preview.optString("u"), url);
            String caption = item.optString("caption", "");
            String outbound = item.optString("outbound_url", "");
            if (!outbound.isEmpty()) caption += (caption.isEmpty() ? "" : "\n\n") + outbound;
            urls.add(url);
            thumbs.add(thumbnail);
            captions.add(caption);
        }
        if (urls.isEmpty()) throw new JSONException("No usable gallery media");
        Gallery gallery = new Gallery(urls.size());
        gallery.urls = urls.toArray(new String[0]);
        gallery.thumbnails = thumbs.toArray(new String[0]);
        gallery.captions = captions.toArray(new String[0]);
        gallery.position = 0;
        return gallery;
    }

    private static String firstUrl(String... candidates) {
        for (String candidate : candidates) {
            if (candidate == null) continue;
            String url = candidate.replace("&amp;", "&").replace("&lt;", "<")
                    .replace("&gt;", ">").replace("\u202e", "").replace("\u200f", "");
            if (url.startsWith("https://") || url.startsWith("http://")) return url;
        }
        return "";
    }
}
