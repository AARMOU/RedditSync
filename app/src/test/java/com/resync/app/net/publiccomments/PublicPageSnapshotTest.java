package com.resync.app.net.publiccomments;
import org.junit.Test;
import static org.junit.Assert.*;
public class PublicPageSnapshotTest {
    @Test public void targetsOnlyRequestedPublicThread() {
        String script=PublicPageSnapshot.script("1yhpizx");
        assertTrue(script.contains("var id='1yhpizx'"));
        assertTrue(script.contains("location.hostname"));
        assertTrue(script.contains("waiting for comment bodies"));
        assertTrue(script.contains("post.outerHTML"));
        assertFalse(script.contains("document.documentElement.outerHTML"));
    }
    @Test(expected=IllegalArgumentException.class)
    public void rejectsInvalidPostId() {
        PublicPageSnapshot.script("1yhpizx?is_gallery=true");
    }
}
