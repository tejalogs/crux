package org.crux.ui.screen.home

/** On what is left standing after the last post at the end of the feed; see [INSTAGRAM_FEED_END_JS]. */
internal val INSTAGRAM_AWAY_MARK: String = PageMarkers.attr("away")

/** This many hidden ads and suggestions in a row are taken for the end of what the person follows. */
internal const val INSTAGRAM_END_AFTER: Int = 8

/**
 * After this many more posts past the end that nobody was told of yet, Instagram will not stop fetching
 * and the posts show again.
 */
internal const val INSTAGRAM_PAST_END_MAX: Int = 36

/** How tall the feed is at its end; read by the stylesheet. */
private val INSTAGRAM_CUT_AT: String = "--" + PageMarkers.prop("cut")

/**
 * "1" moves Instagram's spinner far below the screen, where it asks for nothing; "2" folds a heading.
 * "3" is on what the list stands in: the page stops there. What is below keeps its place and its size, so
 * to Instagram the end of its list stays far away. Without hidden posts in it, "3" says nothing.
 */
internal val INSTAGRAM_FEED_END_CSS: List<String> =
    listOf(
        "[$INSTAGRAM_AWAY_MARK=\"1\"]{position:fixed!important;top:1000vh!important;height:0!important;" +
            "min-height:0!important;overflow:hidden!important;visibility:hidden!important;pointer-events:none!important}",
        "[$INSTAGRAM_AWAY_MARK=\"3\"]:has([${EngineMarks.row}]){max-height:var($INSTAGRAM_CUT_AT)!important;" +
            "min-height:0!important;overflow-y:clip!important}",
    ) + foldedRowCss("[$INSTAGRAM_AWAY_MARK=\"2\"]")

/**
 * Finds the end of the feed: the place after which there is nothing but posts Crux hides.
 *
 * A feed whose posts are all hidden keeps Instagram's spinner on the screen, and the spinner is what
 * makes Instagram fetch the next page, and the next. So at the end the spinner goes out of sight, and a
 * post that comes all the same keeps its size (see igGo in [INSTAGRAM_ROW_JS]). No request is touched.
 * Once the end was said, the page itself ends a screen below the last post that shows, so nobody scrolls
 * through empty posts, and a list that fetches by how far down the person is has no reason to. If one
 * more page comes all the same, the page gets its length back for good.
 * Should Instagram go on fetching even then, the suggestions show again; but not once the end was said:
 * from then on only the person brings them back.
 *
 * Coming back to Home, Instagram may build the feed anew, with the posts the person knows first and new
 * ones on the next page. The end is then looked for again.
 *
 * The app is told when the end comes into view (setCaughtUp) and draws a card there with a way on, so
 * a person who follows few accounts sees that card and not an empty page. The way on is
 * [showInstagramSuggestions].
 */
internal val INSTAGRAM_FEED_END_JS: String =
    """
    if(!igEnd)igEnd=(function(){
      var SPIN='[role="progressbar"],[data-visualcompletion="loading-state"]';
      var away=[],timer=0,nameless=new WeakSet(),sized=null;
      // The list may grow without a post that comes or goes: by room for posts it has not built yet, by a
      // picture, by a turned phone.
      var sizes=window.ResizeObserver?new ResizeObserver(function(){igLookSoon()}):null;
      var vh=function(){return window.innerHeight||document.documentElement.clientHeight||0};
      // No end is known any more: the count starts again, with the hidden posts in rest.
      var startOver=function(f,rest){
        f.ended=f.said=false;f.extra=f.tall=0;f.news=Date.now();
        f.tail=new Set(rest.map(function(r){return igRead(r).code}));
      };
      // The place of the last post that shows, -1 for none. A new one starts the count again.
      var lastUp=function(f,rows){
        var last=-1,fresh=false;
        rows.forEach(function(r,i){
          if(r.hasAttribute(rowMark))return;
          var c=igRead(r).code;
          if(!(c?f.up.has(c):nameless.has(r))){
            if(r.offsetHeight<=2)return;
            if(c)f.up.add(c);else nameless.add(r);
            fresh=true;
          }
          last=i;
        });
        if(fresh)startOver(f,rows.slice(last+1));
        return last;
      };
      // Whether Instagram built the feed anew since its end was found: fewer hidden posts follow the last
      // one that shows, and the list has no room for more. Posts that are only out of the page, because
      // they are far away, leave their room below, or above when the last post that shows is gone too.
      var isAnew=function(f,rows,last){
        var gone=f.tail.size-(rows.length-1-last);
        if(gone<=0)return false;
        var bottom=function(e){return e.getBoundingClientRect().bottom},notes=igNotes(),low=bottom(rows[rows.length-1]);
        if(notes.caught)low=Math.max(low,bottom(notes.caught));
        if(notes.heading)low=Math.max(low,bottom(notes.heading));
        var list=igListOf(rows),above=last<0?rows[0].getBoundingClientRect().top-list.getBoundingClientRect().top:0;
        return bottom(list)-low+above<gone-0.5;
      };
      // The suggestions show from the end on. Those between the posts before it stay folded, so nothing
      // moves under the eyes. For somebody who is past the end already, the browser holds the post that
      // opens on the screen where it is, and the first suggestions stand above it.
      var open=function(f){
        f.open=true;f.ended=false;f.extra=0;
        f.tail.forEach(function(c){f.gone.delete(c);f.big.delete(c)});
        markRows();igLookSoon();
      };
      var spinners=function(rows){
        return igAll(document,SPIN).filter(function(s){
          return !s.closest('article,[role="dialog"]')&&igIsBefore(rows[rows.length-1],s);
        });
      };
      var again=function(ms){if(!timer)timer=nLater(function(){timer=0;igLookSoon();},ms)};
      // Everything after the last post that shows is hidden: enough of it in a row, or some of it after
      // Instagram's own "all caught up", or some of it and Instagram stopped adding posts by itself.
      var isEnd=function(f,rows,last){
        var rest=rows.slice(last+1),ours=rest.filter(function(r){return !igVideos.has(igRead(r).code)}).length;
        if(!ours)return false;
        if(ours>=$INSTAGRAM_END_AFTER||rest.length>=20)return true;
        var note=igNotes().caught;
        if(note&&(last<0||igIsBefore(rows[last],note)))return true;
        if(last>=0&&rows[last].getBoundingClientRect().bottom>vh())return false;
        var wait=(last<0?0:3000)+(spinners(rows).length?6000:3000),still=Date.now()-Math.max(f.news,last<0?0:lastScroll);
        if(still<wait)again(wait-still+50);
        return still>=wait;
      };
      var isBare=function(e,inList){
        if(e.matches('article,a,button,nav,footer')||e.querySelector('article,a,button,input,img,video,[role="button"]'))return false;
        return e.matches(SPIN)||!!e.querySelector(SPIN)||(!inList&&!igWords(e)&&e.offsetHeight<=4);
      };
      // What is left standing at the end: Instagram's spinner and the strip it watches to fetch more,
      // and the heading over the suggestions.
      var leftovers=function(rows,last){
        var main=document.querySelector('main,[role="main"]'),end=rows[rows.length-1],out=new Map(),h=igNotes().heading;
        // Never next to the whole app, where Instagram keeps the boxes its dialogs open in.
        for(var n=end;n&&n!==main&&n.parentElement&&n.parentElement!==document.body;n=n.parentElement){
          for(var s=n.nextElementSibling;s;s=s.nextElementSibling)if(isBare(s,n===end))out.set(s,'1');
        }
        if(h&&(last<0||igIsBefore(rows[last],h)))out.set(h,'2');
        return out;
      };
      // The end of what the person may read: the last post, or Instagram's note after it.
      var endOf=function(rows,last){
        var note=igNotes().caught,low=last<0?null:rows[last];
        return note&&(!low||igIsBefore(low,note))?note:low;
      };
      // Makes the page stop a screen below the end, never above the bottom of the screen. What the list
      // stands in is made shorter, not the list: that goes on telling Instagram where everything is.
      var cut=function(f,rows,last,what){
        var list=igListOf(rows),box=list&&list.parentElement,main=document.querySelector('main,[role="main"]');
        if(!box||box===document.body||!(main?main.contains(box):box.parentElement!==document.body))return;
        // One more page after that: Instagram may go by how much there is left to scroll, and would ask
        // for the next one again and again. So it gets all of it back. Told by the height, as most posts
        // of a new page are not built yet.
        var tall=list.getBoundingClientRect().height;
        if(f.tall&&tall>f.tall+vh()/2)f.loose=true;
        f.tall=tall;
        if(f.loose)return;
        var end=endOf(rows,last),low=end?end.getBoundingClientRect().bottom:list.getBoundingClientRect().top;
        box.style.setProperty('$INSTAGRAM_CUT_AT',Math.ceil(Math.max(low,0)+vh()-box.getBoundingClientRect().top)+'px');
        what.set(box,'3');
        if(sizes&&sized!==list){sizes.disconnect();sizes.observe(list,{box:'border-box'});sized=list;}
      };
      var putAway=function(what){
        away.forEach(function(e){
          if(what.has(e))return;
          if(e.getAttribute('$INSTAGRAM_AWAY_MARK')==='3'){e.style.removeProperty('$INSTAGRAM_CUT_AT');if(sizes)sizes.disconnect();sized=null;}
          e.removeAttribute('$INSTAGRAM_AWAY_MARK');
        });
        what.forEach(function(how,e){if(e.getAttribute('$INSTAGRAM_AWAY_MARK')!==how)e.setAttribute('$INSTAGRAM_AWAY_MARK',how)});
        away=Array.from(what.keys());
      };
      // Said when the end comes into view, and until something new shows.
      var say=function(f,rows,last){
        if(!f.ended){setCaughtUp(false);return;}
        var end=endOf(rows,last);
        if(!counts.e&&(!end||end.getBoundingClientRect().bottom<=vh()+8)){f.said=true;setCaughtUp(true);}
      };
      nListen('scroll',function(){if(igFeed&&(!counts.e||sized)&&igFeed.gone.size)again(200);},{capture:true,passive:true});
      nListen('$INSTAGRAM_SHOW_SUGGESTED_EVENT',function(e){
        var f=igFeedHere();
        if(!f)return;
        e.preventDefault();
        if(!f.open)open(f);
      },true);
      return function(){
        var f=igFeedHere(),rows=f?igRows():[];
        if(!f||f.open||paused[ruleIds.indexOf(${SiteTweak.InstagramSuggested.ordinal})]){
          setCaughtUp(false);
          // A page that only lies over the feed leaves the feed as it is, but may be as long as it likes.
          var isUnder=!f&&igRows().some(function(r){return r.hasAttribute(rowMark)}),left=new Map();
          if(isUnder)away.forEach(function(e){var how=e.getAttribute('$INSTAGRAM_AWAY_MARK');if(how!=='3')left.set(e,how)});
          putAway(left);
          return;
        }
        // The feed is being built: its spinner has to be where Instagram put it.
        if(!rows.length){putAway(new Map());return;}
        var last=lastUp(f,rows);
        if(f.ended&&isAnew(f,rows,last)){startOver(f,rows.slice(last+1));f.big.clear();markRows();}
        f.ended=f.ended||isEnd(f,rows,last);
        // Instagram goes on fetching although the end is out of its sight: then the posts show.
        if(!f.said&&f.extra>$INSTAGRAM_PAST_END_MAX){f.open=true;schedule();igLookSoon();return;}
        var what=f.ended?leftovers(rows,last):new Map();
        say(f,rows,last);
        if(f.said)cut(f,rows,last,what);
        putAway(what);
      };
    })();
    igLookSoon();
    """.trimIndent()
