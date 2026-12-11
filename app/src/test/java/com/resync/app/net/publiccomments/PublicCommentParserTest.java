package com.resync.app.net.publiccomments;
import org.junit.Test;
import static org.junit.Assert.*;
public class PublicCommentParserTest {
    private static final String POST="<shreddit-post post-id='t3_1yhpizx' subreddit-name='GTA6' post-title='Example' comment-count='3'></shreddit-post>";
    @Test public void visibleCommentsKeepNativeTreeAndOrder() throws Exception {
        String html=POST+"<shreddit-comment thingid='t1_a' author='one' depth='0' score='12' parentid='t3_1yhpizx'><div id='t1_a-post-rtjson-content'><p>First <strong>comment</strong></p></div>"
                +"<shreddit-comment thingid='t1_b' author='two' depth='1' parentid='t1_a'><div id='t1_b-post-rtjson-content'><p>Reply</p></div></shreddit-comment></shreddit-comment>";
        PublicCommentParser.ThreadData t=PublicCommentParser.parse(html,"1yhpizx","GTA6",null);
        assertEquals(3,t.total); assertEquals(2,t.comments.size());
        assertEquals("First comment",t.comments.get(0).data.getString("body"));
        assertEquals("t1_a",t.comments.get(1).data.getString("parent_id"));
        assertEquals(1,t.comments.get(1).level);
        assertTrue(t.comments.get(1).data.getBoolean("score_hidden"));
    }
    @Test public void stripsExecutableMarkupAndWrongThread() throws Exception {
        String html=POST+"<shreddit-comment thingid='t1_a' depth='0'><div slot='comment'><p>Hello<script>alert(1)</script><a href='javascript:evil()'>link</a></p></div></shreddit-comment>"
                +"<shreddit-comment thingid='t1_b' postid='t3_other' depth='0'><div slot='comment'>Other</div></shreddit-comment>";
        PublicCommentParser.ThreadData t=PublicCommentParser.parse(html,"1yhpizx","GTA6",null);
        assertEquals(1,t.comments.size()); assertFalse(t.comments.get(0).html.contains("script"));
    }
    @Test(expected=org.json.JSONException.class) public void blockedOrMissingMarkupIsNotEmptySuccess() throws Exception {
        PublicCommentParser.parse("<h1>Access denied</h1>","1yhpizx","GTA6",null);
    }
    @Test public void zeroCommentsOnlyWhenPublicPageSaysZero() throws Exception {
        assertEquals(0,PublicCommentParser.parse(POST.replace("comment-count='3'","comment-count='0'"),"1yhpizx","GTA6",null).comments.size());
    }
}
