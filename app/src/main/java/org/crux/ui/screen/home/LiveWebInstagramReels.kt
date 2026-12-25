package org.crux.ui.screen.home

/** On the list of Reels that is held while a player is on the screen. */
internal val INSTAGRAM_HELD_MARK: String = PageMarkers.attr("held")

private const val STANDS_STILL =
    "overflow-y:hidden!important;overscroll-behavior:none!important;touch-action:pan-x pinch-zoom!important"

/**
 * The first line of the Reels hold: the list a player is in stops scrolling. Instagram's own mark on
 * the Reel somebody sent is used where there is one, from the first paint; [INSTAGRAM_REELS_HOLD_JS]
 * puts ours on every other player. The Reels after it stay in the page, below the screen: taking them
 * out would bring the end of the list into view and make Instagram fetch more and more of them.
 */
internal val INSTAGRAM_REELS_HOLD_CSS: List<String> =
    listOf(
        "[$INSTAGRAM_HELD_MARK=\"1\"]{$STANDS_STILL}",
        "div:has(> div > [data-reel-type=\"reshared\"]){$STANDS_STILL}",
        // Pictures side by side in a player still move sideways (the Reels rules of the profile allow
        // only up and down).
        "html[${EngineMarks.reels}=\"1\"] ul [role=\"button\"],html[${EngineMarks.reels}=\"1\"] ul a,html[${EngineMarks.reels}=\"1\"] ul button" +
            "{touch-action:manipulation!important}",
    )

/**
 * Keeps a Reel that was opened from leading to the next one. Read-only: it looks at the page and may
 * keep a touch from it, and never sends one, scrolls or changes anything Instagram drew but the mark.
 *
 * Instagram's player comes in several shapes: a list that snaps from Reel to Reel, one its own script
 * moves with the finger, and either of them in a layer over a chat, where the address does not change.
 * So a player is recognised by what is on the screen, and a finger that moves up or down in it does
 * nothing at all: neither the browser nor Instagram gets the gesture. It is kept back from its first
 * moment, because a gesture that stops halfway is taken for a long press.
 *
 * Taps, sideways moves, the comments, long captions, the seek bar and text fields work as before. The
 * listener that can hold a scroll back exists only while a player is on the screen, so the feed can
 * never stick after one.
 */
internal val INSTAGRAM_REELS_HOLD_JS: String =
    """
    if(!keep.igHold)keep.igHold=(function(){
      var LAYER='[role="dialog"],[aria-modal="true"]';
      var marked=null,held=null,fresh=false,blocking=false,soon=0,changes=0,unanswered=0;
      var vw=function(){return window.innerWidth||document.documentElement.clientWidth||0};
      var vh=function(){return window.innerHeight||document.documentElement.clientHeight||0};
      // Where a player may be: 'reel' on a Reel's own page, 'layer' where it can only be one that lies
      // over the page, 'any' elsewhere (a chat, a profile, a post), '' where nothing is ever held.
      var place=function(){
        var p=location.pathname||'';
        if(paused[ruleIds.indexOf(${SiteTweak.InstagramReels.ordinal})]||isAuthPage()||/^\/(?:stories|create|accounts)(?:\/|$)/i.test(p))return '';
        if(igIsReel())return /^\/reels\/audio(?:\/|$)/i.test(p)?'layer':'reel';
        return p==='/'||/^\/explore(?:\/|$)/i.test(p)?'layer':'any';
      };
      var isPage=function(n){return n===document.body||n===document.documentElement||n.tagName==='MAIN'||n.getAttribute('role')==='main'};
      var isLayer=function(n,cs){return cs.position==='fixed'||n.matches(LAYER)};
      // How much of a box is on the screen, from top to bottom.
      var seen=function(r){return Math.min(r.bottom,vh())-Math.max(r.top,0)};
      var fills=function(n){var r=n.getBoundingClientRect();return r.width>=vw()*0.6&&seen(r)>=vh()*0.8};
      // A video or picture that takes up much of the screen, never a face or a thumbnail.
      var isBig=function(e){
        var r=e.getBoundingClientRect(),s=seen(r);
        return s>0&&r.right>0&&r.left<vw()&&((r.width>=vw()*0.8&&s>=vh()*0.2)||s>=vh()*0.6);
      };
      var bigVideo=function(n){return [].slice.call(n.getElementsByTagName('video'),0,20).filter(isBig)[0]||null};
      var snaps=function(cs){return cs.overflowY!=='visible'&&/\b(?:y|block|both)\b/.test(cs.scrollSnapType||'')};
      var scrolls=function(n,cs){return (/auto|scroll|overlay/.test(cs.overflowY)||n===marked)&&n.scrollHeight>n.clientHeight+4};
      // A list with one item per screen: a player that does not snap.
      var isPaged=function(n){
        var h=n.clientHeight||0,kids=n.children.length===1?n.children[0].children:n.children;
        return h>0&&[].slice.call(kids,0,8).filter(function(k){return k.offsetHeight>=h*0.85&&k.offsetHeight<=h*1.15}).length>1;
      };
      // The comments, the share list and the like, which may lie inside the player: a surface of their
      // own with a field or a menu on it and no large picture.
      var isSheet=function(n,cs){
        var bg=/^rgba?\(([^)]+)\)/.exec(cs.backgroundColor||''),a=bg?bg[1].split(/[,\/\s]+/).filter(Boolean):[];
        if(a.length<3||(a.length>3&&parseFloat(a[3])<0.9)||n.offsetWidth<vw()*0.9||n.offsetHeight<vh()*0.25)return false;
        if(!n.querySelector('input,textarea,form,[contenteditable],[role="menu"],[role="menuitem"],[role="listbox"]'))return false;
        return ![].slice.call(n.querySelectorAll('video,img'),0,40).some(isBig);
      };
      var isPlayer=function(n,cs,where){
        var layer=isLayer(n,cs)||!!n.closest(LAYER);
        if(where==='layer'&&!layer)return false;
        // Outside a Reel's page only snapping tells a player from a chat or a list.
        if(!snaps(cs)&&!((where==='reel'||layer)&&isPaged(n)))return false;
        return fills(n)&&(where==='reel'||n===marked||!!bigVideo(n));
      };
      // The page itself is the player: a script moves the Reels and nothing on the page scrolls.
      var isWholePage=function(where){
        if(where!=='reel')return false;
        var se=document.scrollingElement||document.documentElement;
        if(se.scrollHeight>vh()+8&&!snaps(getComputedStyle(document.documentElement))&&!(document.body&&snaps(getComputedStyle(document.body))))return false;
        return !!bigVideo(document);
      };
      // The player around t: box is the list that scrolls, or null when a script moves it. inner says
      // that t is in a list of its own there, like a long caption; plain that it may be any video sent
      // in a chat. Null when t is in no player, or in something that lies over it, like the comments.
      var playerOf=function(t,where){
        var inner=false;
        for(var n=t;n&&n.nodeType===1&&!isPage(n);n=n.parentElement){
          var cs=getComputedStyle(n);
          if(snaps(cs)||scrolls(n,cs)){
            if(isPlayer(n,cs,where))return {box:n,inner:inner};
            if(bigVideo(n))return null;
            inner=true;
          }
          if(isSheet(n,cs))return null;
          if(isLayer(n,cs)){
            if(!bigVideo(n))return null;
            if(fills(n)&&!inner)return {box:null,inner:false,plain:where!=='reel'&&n.getElementsByTagName('video').length<2&&!n.querySelector('[data-reel-type],a[href*="/reel"]')};
          }
        }
        return !inner&&isWholePage(where)?{box:null,inner:false}:null;
      };
      // Typing, and dragging a wide slider such as the seek bar.
      var isOwn=function(t){
        if(t.closest('input,textarea,select,[contenteditable=""],[contenteditable="true"],[role="textbox"]'))return true;
        var s=t.closest('[role="slider"],[role="scrollbar"]');
        return !!s&&s.getBoundingClientRect().width>=vw()*0.5;
      };
      var isSideways=function(t){var l=t.closest('ul');return !!l&&l.children.length>1&&!!l.closest('[role="presentation"]')};
      // A touch in a player is kept from the page from its first moment, so the page never sees half a
      // gesture; a tap still reaches it as the browser's own click. Where pictures may be moved
      // sideways the page gets the start, and only a move up or down is held (open).
      var judge=function(t){
        if(!t||t.nodeType!==1)return null;
        var where=place();
        if(!where||isOwn(t)||isEditableFocused())return null;
        if(where!=='reel'&&!document.getElementsByTagName('video').length)return null;
        var p=playerOf(t,where);
        return p?{quiet:p.inner,open:!p.inner&&(isSideways(t)||!!p.plain||unanswered>1),way:'',x:0,y:0,told:false}:null;
      };
      var begin=function(t,x,y){
        held=null;
        try{held=judge(t)}catch(e){}
        if(held){held.x=x;held.y=y;}
      };
      var stop=function(ev){ev.stopImmediatePropagation()};
      var isLetThrough=function(){return held.open&&held.way!=='y'};
      var follow=function(x,y){
        var dx=Math.abs(x-held.x),dy=Math.abs(y-held.y);
        if(!held.way&&Math.max(dx,dy)>=8)held.way=dy>dx?'y':'x';
        if(held.way==='y'&&!held.quiet&&!held.told&&dy>=24){held.told=true;swipeStopped();}
      };
      var onDown=function(ev){
        if(ev.pointerType!=='touch')return;
        if(ev.isPrimary){begin(ev.target,ev.clientX,ev.clientY);fresh=true;}
        if(held&&!isLetThrough())stop(ev);
      };
      var onStart=function(ev){
        later();
        if(ev.touches.length===1&&!fresh)begin(ev.target,ev.touches[0].clientX,ev.touches[0].clientY);
        fresh=false;
        if(held&&!isLetThrough())stop(ev);
      };
      var onPointerMove=function(ev){
        if(!held||ev.pointerType!=='touch')return;
        if(ev.isPrimary)follow(ev.clientX,ev.clientY);
        if(!isLetThrough())stop(ev);
      };
      var onMove=function(ev){
        if(!held)return;
        if(ev.touches.length===1)follow(ev.touches[0].clientX,ev.touches[0].clientY);
        if(!blocking&&!isLetThrough())stop(ev);
      };
      // Listened to only while a player is up, because it can keep the browser from scrolling.
      var onMoveBlocking=function(ev){
        if(!held||isLetThrough())return;
        if(held.way==='y'&&!held.quiet&&ev.touches.length===1&&ev.cancelable)ev.preventDefault();
        stop(ev);
      };
      var onUp=function(ev){if(held&&ev.pointerType==='touch'&&!isLetThrough())stop(ev)};
      var onEnd=function(ev){
        if(!held)return;
        if(!isLetThrough())stop(ev);
        if(!ev.touches.length)held=null;
      };
      var onCancel=function(){held=null};
      // A player that listens to touches instead of clicks would stand still under a finger. After two
      // taps on the video that change nothing, it gets the start of each touch again.
      var onClick=function(ev){
        var v=ev.isTrusted&&blocking?bigVideo(document):null,was=v&&v.paused,n=changes;
        if(!v||ev.target.closest('a,button,[role="slider"]'))return;
        nLater(function(){unanswered=changes===n&&v.isConnected&&v.paused===was?unanswered+1:0},700);
      };
      var block=function(on){
        if(on===blocking)return;
        blocking=on;
        var o={capture:true,passive:false};
        if(on)nListen.call(window,'touchmove',onMoveBlocking,o);else window.removeEventListener('touchmove',onMoveBlocking,o);
      };
      var mark=function(n){
        if(n===marked)return;
        if(marked)marked.removeAttribute('$INSTAGRAM_HELD_MARK');
        marked=n;
        if(n)n.setAttribute('$INSTAGRAM_HELD_MARK','1');
      };
      var find=function(where){
        var e=document.elementFromPoint(vw()/2,vh()/2),p=e&&playerOf(e,where),v=p?null:bigVideo(document);
        if(v)p=playerOf(v,where);
        return p&&!p.inner?p:null;
      };
      // Locks the player that is on the screen, and lets go as soon as there is none.
      var sync=function(){
        soon=0;
        var where=place(),p=null;
        if(where==='layer'&&!document.querySelector(LAYER))where='';
        if(where&&where!=='reel'&&!document.getElementsByTagName('video').length)where='';
        if(where&&marked&&marked.isConnected&&isPlayer(marked,getComputedStyle(marked),where)){block(true);return;}
        if(where)p=find(where);
        mark(p?p.box:null);
        block(!!p);
      };
      var later=function(){if(!soon)soon=nLater(function(){try{sync()}catch(e){}},120)};
      var on=function(type,f){nListen.call(window,type,f,{capture:true,passive:true})};
      on('pointerdown',onDown);on('pointermove',onPointerMove);on('pointerup',onUp);
      on('touchstart',onStart);on('touchmove',onMove);on('touchend',onEnd);on('touchcancel',onCancel);on('click',onClick);
      new NObserver(function(){changes++;later()}).observe(document,{childList:true,subtree:true});
      return sync;
    })();
    keep.igHold();
    """.trimIndent()
