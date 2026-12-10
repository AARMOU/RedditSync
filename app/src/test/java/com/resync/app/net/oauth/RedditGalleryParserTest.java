package com.resync.app.net.oauth;

import com.resync.app.model.Gallery;
import org.junit.Test;
import static org.junit.Assert.*;

public class RedditGalleryParserTest {
    private static final String LISTING = "{\"data\":{\"children\":[{\"data\":{"
            + "\"gallery_data\":{\"items\":[{\"media_id\":\"a\",\"caption\":\"first\"},{\"media_id\":\"bad\"},{\"media_id\":\"b\"}]},"
            + "\"media_metadata\":{\"a\":{\"s\":{\"u\":\"https://preview.redd.it/a.png?x=1&amp;y=2\"}},"
            + "\"b\":{\"s\":{\"gif\":\"https://preview.redd.it/b.gif\"}}}}}]}}";

    @Test public void commentsArrayReturnsGalleryInsteadOfThrowing() throws Exception {
        Gallery g = RedditGalleryParser.parse("[" + LISTING + ",{\"data\":{\"children\":[]}}]");
        assertEquals(0, g.position);
        assertArrayEquals(new String[]{"https://preview.redd.it/a.png?x=1&y=2", "https://preview.redd.it/b.gif"}, g.urls);
        assertEquals(g.urls[0], g.thumbnails[0]);
        assertEquals("first", g.captions[0]);
    }

    @Test public void legacyListingStillWorks() throws Exception {
        Gallery g = RedditGalleryParser.parse(LISTING);
        assertEquals(2, g.urls.length);
        assertEquals(0, g.position);
    }

    @Test(expected = org.json.JSONException.class)
    public void emptyGalleryFailsExplicitly() throws Exception {
        RedditGalleryParser.parse("{\"data\":{\"children\":[{\"data\":{\"media_metadata\":{},\"gallery_data\":{\"items\":[]}}}]}}");
    }
}
