package org.crux.ui.screen.home

/**
 * "Discover more" on a post's page in X's new client: strangers' posts X adds after the replies.
 *
 * X keeps them in one row (a heading and its posts) or in a heading row and rows of one post each.
 * The heading's row is known by the name X itself gives the entry, or by its heading. A later row
 * counts only while it holds a single post and comes right after a row already known, so replies that
 * X loads in above the heading are never taken for it, however the rows are numbered then.
 *
 * X fetches the next page when the end of its list comes near the screen. Folding every row would
 * keep the end there and make X fetch page after page. So the first row folds, and after it only as
 * many as [X_DISCOVER_MORE_MAX_COLLAPSED] posts in all; each later row is blanked and keeps its
 * height, which moves the end away again.
 */
internal val X_NEXT_DISCOVER_JS: String =
    """
    var xIsDiscoverHead=function(r){
      if(/^tweetdetailrelatedtweets/.test(r.getAttribute('data-key')||''))return true;
      return /^(discover more|sourced from across x)/i.test(xHead(r));
    };
    var xRowBefore=function(r){
      var i=+r.getAttribute('data-index');
      return i>0&&r.parentElement?r.parentElement.querySelector('li[data-index="'+(i-1)+'"]'):null;
    };
    var xDiscover=function(r){
      var path=xPath(r),known=keep.xDiscoverRows;
      if(!/^\/(?:i\/web|[^\/]+)\/status\/[0-9]+\/?$/.test(path))return null;
      if(!known||known.path!==path)known=keep.xDiscoverRows={path:path,rows:new Map(),posts:0};
      var n=xPosts(r).length,k=rowKeyOf(r),was=known.rows.get(k);
      if(!k||xBoxes(r).length>n||xIsForm(r))return null;
      if(!was){
        if(!xIsDiscoverHead(r)){
          // X names the row of a reply for its thread, so such a row is never one of them.
          var reply=/^conversationthread/.test(r.getAttribute('data-key')||'');
          var before=n===1&&!reply&&!xHead(r)?xRowBefore(r):null;
          if(!before||!known.rows.has(rowKeyOf(before)))return null;
        }
        was={posts:n,fold:!known.rows.size||known.posts+n<=$X_DISCOVER_MORE_MAX_COLLAPSED};
        known.posts+=n;
        known.rows.set(k,was);
      }
      // A page added to the same row counts as a later row does.
      return was.fold&&n<=was.posts+$X_DISCOVER_MORE_MAX_COLLAPSED?true:$ROW_BLANK;
    };
    """.trimIndent()
