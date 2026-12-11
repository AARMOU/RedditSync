package com.resync.app.net.publiccomments;

/** Extract only the already-rendered public post/comment markup, not an entire Reddit page. */
final class PublicPageSnapshot {
    private PublicPageSnapshot() {}
    static String script(String postId) {
        if (postId == null || !postId.matches("[a-z0-9]+")) throw new IllegalArgumentException("Invalid post ID");
        return "(function(){"
                + "var id='" + postId + "';"
                + "if(location.protocol!=='https:'||!['reddit.com','www.reddit.com'].includes(location.hostname)"
                + "||location.pathname.split('/').indexOf(id)<0)return {stage:'wrong thread location'};"
                + "var post=Array.from(document.querySelectorAll('shreddit-post')).find(function(p){"
                + "return ['post-id','thingid','thing-id','id'].some(function(a){var v=p.getAttribute(a);return v===id||v==='t3_'+id;});});"
                + "if(!post)return {stage:'waiting for post markup'};"
                + "var nodes=Array.from(document.querySelectorAll('shreddit-comment'));"
                + "var ready=nodes.some(function(n){var cid=n.getAttribute('thingid')||n.getAttribute('thing-id')||n.getAttribute('comment-id');"
                + "return (cid&&document.getElementById(cid+'-post-rtjson-content'))||n.querySelector('[slot=comment],[data-testid=comment]');});"
                + "if(!ready&&post.getAttribute('comment-count')!=='0')return {stage:'waiting for comment bodies'};"
                + "var html=post.outerHTML;"
                + "nodes.forEach(function(n){if(!post.contains(n)&&!(n.parentElement&&n.parentElement.closest('shreddit-comment')))html+=n.outerHTML;});"
                + "if(html.length>6000000)return {stage:'comment markup exceeds size limit'};"
                + "return {stage:'comment markup ready',html:html};})()";
    }
}
