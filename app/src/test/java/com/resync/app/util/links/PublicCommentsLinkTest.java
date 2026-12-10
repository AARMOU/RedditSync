package com.resync.app.util.links;

import org.junit.Test;
import static org.junit.Assert.*;

public class PublicCommentsLinkTest {
    @Test public void exactReportedPostOpensNormalPublicPage() {
        assertEquals("https://www.reddit.com/r/GTA6/comments/1yhpizx/",
                PublicCommentsLink.build("1yhpizx","GTA6",null,"suggested"));
    }
    @Test public void fallbackOnlyForAnonymousForbidden() {
        assertTrue(PublicCommentsLink.shouldOpen(false,403));
        assertFalse(PublicCommentsLink.shouldOpen(true,403));
        assertFalse(PublicCommentsLink.shouldOpen(false,401));
        assertFalse(PublicCommentsLink.shouldOpen(false,429));
        assertFalse(PublicCommentsLink.shouldOpen(false,200));
    }
    @Test public void supportsDeepThreadAndSort() {
        assertEquals("https://www.reddit.com/r/pics/comments/abc123/_/def456/?sort=new",
                PublicCommentsLink.build("abc123","pics","def456","NEW"));
    }
    @Test public void validatesUntrustedPathComponents() {
        assertNull(PublicCommentsLink.build("../evil", "pics",null,null));
        assertEquals("https://www.reddit.com/comments/abc123/",
                PublicCommentsLink.build("abc123","../evil","../bad","new&bad=1"));
    }
}
