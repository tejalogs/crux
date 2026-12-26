package org.crux.ui.screen.home

/**
 * The list X's full-screen viewer moves through, one video to a page: the newer client's, by the two
 * words its code uses for "stops at every page", and the older client's.
 */
private val X_VIEWER_LISTS =
    listOf(
        "[data-immersive-viewer] [class*=\"snap-y\"][class*=\"snap-mandatory\"]",
        "[data-testid=\"vss-scroll-view\"]",
    )

/** Fingers may still move sideways (seeking) and apart (zooming). */
private const val X_VIEWER_HELD = "overflow-y:hidden!important;touch-action:pan-x pinch-zoom!important"

/** A finger that travels less than this far, in CSS pixels, did not mean to go to another video. */
private const val X_VIEWER_SWIPE_MIN = 48

/**
 * Keeps the viewer on the video that was opened. The list itself is made to stand still, so X's page
 * still gets every touch: taps, the player's bar and pulling the viewer down to close it work as
 * before, and nothing about the page or its addresses is changed.
 *
 * The script does the rest: X's own "go on with the next video" goes off through the choice X saves
 * for it, keys that would turn the page do nothing, a swipe that was held is counted, and a list whose
 * class names changed is found by how it scrolls.
 */
private val X_VIEWER_JS =
    """
    if(!keep.xViewer){
      keep.xViewer={list:null,from:null};
      try{
        var auto='immersive.auto_advance.'+($X_ACCOUNT_ID_JS||'logged_out');
        if(localStorage.getItem(auto)!=='false')localStorage.setItem(auto,'false');
      }catch(e){}
      (function(){
        var state=keep.xViewer;
        var listAt=function(t){
          if(!t||!t.closest)return null;
          return t.closest('${X_VIEWER_LISTS.joinToString(",")}')||(state.list&&state.list.contains(t)?state.list:null);
        };
        // Whether something between the finger and the list scrolls by itself, a long caption say.
        var ownScroll=function(t,list){
          for(var n=t;n&&n!==list;n=n.parentElement){
            if(n.scrollHeight>n.clientHeight+1&&/auto|scroll/.test(getComputedStyle(n).overflowY))return true;
          }
          return false;
        };
        nListen('touchstart',function(ev){
          var t=ev.touches,list=t&&t.length===1?listAt(ev.target):null;
          state.from=list&&!ev.target.closest('[role="slider"]')&&!ownScroll(ev.target,list)?{list:list,x:t[0].clientX,y:t[0].clientY,top:list.scrollTop}:null;
        },{capture:true,passive:true});
        nListen('touchend',function(ev){
          var from=state.from,t=ev.changedTouches&&ev.changedTouches[0];
          state.from=null;
          if(!from||!t||(ev.touches&&ev.touches.length))return;
          var up=from.y-t.clientY,aside=Math.abs(t.clientX-from.x);
          // Down from the first video closes the viewer, and after the last one nothing comes.
          var left=up<0?from.top:from.list.scrollHeight-from.list.clientHeight-from.top;
          if(Math.abs(up)<$X_VIEWER_SWIPE_MIN||aside>Math.abs(up)||left<=1)return;
          if(Math.abs(from.list.scrollTop-from.top)<=1)swipeStopped();
        },{capture:true,passive:true});
        nListen('keydown',function(ev){
          if(ev.altKey||ev.ctrlKey||ev.metaKey||!/^(ArrowDown|ArrowUp|PageDown|PageUp|j|k)$/i.test(ev.key||''))return;
          var t=ev.target;
          if(!listAt(t)||isEditableFocused()||t.closest('[role="slider"]'))return;
          ev.preventDefault();
        },true);
      })();
    }
    (function(){
      var state=keep.xViewer,open=document.querySelector('[data-immersive-viewer]');
      if(!open||open.querySelector('${X_VIEWER_LISTS.first().substringAfter(' ')}')||(state.list&&open.contains(state.list)))return;
      var all=open.querySelectorAll('div');
      for(var i=0;i<all.length&&i<200;i++){
        var s=getComputedStyle(all[i]);
        if(!/\b(y|both|block) mandatory/.test(s.scrollSnapType||'')||!/auto|scroll/.test(s.overflowY))continue;
        state.list=all[i];
        '$X_VIEWER_HELD'.split(';').forEach(function(d){
          var p=d.replace('!important','').split(':');
          all[i].style.setProperty(p[0],p[1],'important');
        });
        return;
      }
    })();
    """.trimIndent()

/** Keeps X's full-screen video viewer on the video that was opened. */
internal val X_VIDEO_VIEWER_RULE: TweakRule =
    TweakRule(rawCss = X_VIEWER_LISTS.map { "$it{$X_VIEWER_HELD}" }, js = X_VIEWER_JS)
