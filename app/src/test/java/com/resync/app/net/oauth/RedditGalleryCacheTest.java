package com.resync.app.net.oauth;

import com.resync.app.model.Gallery;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;

public class RedditGalleryCacheTest {
    private static final String LINK = "https://www.reddit.com/r/pics/comments/abc123?is_gallery=true";
    private static JSONObject post() throws Exception {
        return new JSONObject("{\"id\":\"abc123\",\"is_gallery\":true,\"gallery_data\":{\"items\":[{\"media_id\":\"a\"},{\"media_id\":\"b\"}]},\"media_metadata\":{\"a\":{\"s\":{\"u\":\"https://preview.redd.it/a.png?x=1&amp;y=2\"},\"p\":[{\"u\":\"https://preview.redd.it/a-small.png\"}]},\"b\":{\"s\":{\"u\":\"https://i.redd.it/b.jpg\"}}}}");
    }
    @After public void reset() { RedditGalleryCache.clear(); }

    @Test public void feedPostSuppliesAllViewerImagesWithoutNetwork() throws Exception {
        assertNull(RedditGalleryCache.get(LINK));
        RedditGalleryCache.rememberPost(post());
        Gallery g = RedditGalleryCache.get(LINK);
        assertNotNull(g);
        assertArrayEquals(new String[]{"https://preview.redd.it/a.png?x=1&y=2","https://i.redd.it/b.jpg"},g.urls);
        assertEquals("https://preview.redd.it/a-small.png",g.thumbnails[0]);
        assertEquals(g.urls[1],g.thumbnails[1]);
        assertEquals(0,g.position);
    }

    @Test public void canonicalGalleryLinkUsesSameFeedData() throws Exception {
        RedditGalleryCache.rememberPost(post());
        assertNotNull(RedditGalleryCache.get("https://www.reddit.com/gallery/abc123"));
        assertTrue(RedditGalleryCache.isGalleryLink("https://www.reddit.com/r/pics/comments/abc123?foo=1&is_gallery=true"));
        assertTrue(RedditGalleryCache.isGalleryLink("https://www.reddit.com/gallery/abc123/"));
        assertFalse(RedditGalleryCache.isGalleryLink("https://www.reddit.com/r/pics/comments/abc123"));
        assertFalse(RedditGalleryCache.isGalleryLink("https://reddit.com.evil.test/gallery/abc123"));
    }

    @Test public void crosspostUsesOriginalGalleryId() throws Exception {
        JSONObject cross = new JSONObject().put("id","cross1").put("crosspost_parent_list",new org.json.JSONArray().put(post()));
        RedditGalleryCache.rememberPost(cross);
        assertNotNull(RedditGalleryCache.get(LINK));
    }

    @Test public void clearAndMalformedMetadataDoNotReturnStaleData() throws Exception {
        RedditGalleryCache.rememberPost(post());
        RedditGalleryCache.clear();
        RedditGalleryCache.rememberPost(new JSONObject().put("id","abc123").put("is_gallery",true));
        assertNull(RedditGalleryCache.get(LINK));
    }
}
