package org.crux.ui.screen.home

/**
 * What is held while a player is on the screen: "1" on the list of Reels, or on the layer that a player
 * without one fills; "2" on what a script moves with the finger. One thing can be both.
 */
internal val INSTAGRAM_HELD_MARK: String = PageMarkers.attr("held")

/**
 * The list keeps Instagram's own touch-action. The browser then takes a swipe for a scroll, as it does
 * without Crux, and tells the page so (pointercancel); only, nothing moves.
 */
private const val STANDS_STILL = "overflow-y:hidden!important;overscroll-behavior:none!important"

/**
 * The first line of the Reels hold: the list a player is in stops scrolling. Instagram's own mark on
 * the Reel somebody sent is used where there is one, from the first paint; [INSTAGRAM_REELS_HOLD_JS]
 * puts ours on every other player. The Reels after it stay in the page, below the screen: taking them
 * out would bring the end of the list into view and make Instagram fetch more and more of them.
 */
internal val INSTAGRAM_REELS_HOLD_CSS: List<String> =
    listOf(
        "[$INSTAGRAM_HELD_MARK~=\"1\"]{$STANDS_STILL}",
        "div:has(> div > [data-reel-type=\"reshared\"]){$STANDS_STILL}",
        // A script that moves the Reels asks the browser to leave the finger to it. A swipe up or down
        // goes back to the browser, which ends it for the page; there is nothing for it to scroll.
        "[$INSTAGRAM_HELD_MARK~=\"2\"]{touch-action:pan-y pinch-zoom!important}",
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
 * So a player is recognised by what is on the screen, and a finger that moves up or down in it leads
 * nowhere.
 *
 * In a list that the browser scrolls, the stylesheet holds the list and Instagram gets every event of
 * the finger just as the browser sends it. A player that a script moves gets the pointer events, which
 * the browser itself ends (pointercancel) when the finger moves up or down. For touch events a browser
 * has no such end, and a touch without its moves is taken for a tap or a long press, so that player
 * gets none of them. Where it needs them, on the seek bar and on pictures it moves sideways itself, it
 * gets the first move of a finger that turns out to go up or down, and nothing after that: it then knows
 * that this is no long press, and never hears of an end far away, which would be a swipe. No event is
 * ever made up.
 *
 * Taps, sideways moves, the comments, long captions, the seek bar and text fields work as before. A
 * keyboard's arrows and page keys stop at the Reel as a finger does. The listener that can hold a
 * scroll back exists only while a page that scrolls from Reel to Reel itself is on the screen, so the
 * feed can never stick after one.
 */
internal val INSTAGRAM_REELS_HOLD_JS: String =
    """
    if(!keep.igHold)keep.igHold=(function(){
      var LAYER='[role="dialog"],[aria-modal="true"]';
      var marked=null,isMarkedList=false,given=new Map(),up=null,held=null,fresh=false,blocking=false,soon=0,syncedAt='',changes=0,unanswered=0;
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
      var isOpen=function(cs){return /auto|scroll|overlay/.test(cs.overflowY)};
      var scrolls=function(n,cs){return (isOpen(cs)||n===marked)&&n.scrollHeight>n.clientHeight+4};
      // Whether the browser moves n from Reel to Reel, so that holding n is enough. What it was before
      // it was held is remembered; the Reel somebody sent is in such a list, held from the first paint.
      var isList=function(n,cs){
        if(n===marked)return isMarkedList;
        if(!snaps(cs)||isOpen(cs))return snaps(cs);
        var sent=n.querySelector('[data-reel-type="reshared"]');
        return !!sent&&!!sent.parentElement&&sent.parentElement.parentElement===n;
      };
      // The same for the page itself, which is never marked.
      var isPageList=function(n){
        for(;n&&n.nodeType===1;n=n.parentElement){var cs=getComputedStyle(n);if(snaps(cs)&&isOpen(cs))return true;}
        return false;
      };
      // Whether the browser takes a finger that moves up or down on n. Only then does it end the
      // gesture for the page.
      var pans=function(n){return /auto|manipulation|pan-y/.test(getComputedStyle(n).touchAction||'auto')};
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
      var isInLayer=function(n){
        for(;n&&n.nodeType===1&&!isPage(n);n=n.parentElement)if(isLayer(n,getComputedStyle(n)))return true;
        return false;
      };
      var isPlayer=function(n,cs,where){
        var layer=isLayer(n,cs)||!!n.closest(LAYER);
        if(where==='layer'&&!layer&&!(layer=isInLayer(n)))return false;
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
      // The player around t: box is the list that holds the Reels, or null when there is none; list says
      // that the browser scrolls from Reel to Reel, and not a script; inner that t is in a list of its
      // own there, like a long caption; plain that it may be any video sent in a chat. Null when t is in
      // no player, or in something that lies over it, like the comments.
      var playerOf=function(t,where){
        var inner=false;
        for(var n=t;n&&n.nodeType===1&&!isPage(n);n=n.parentElement){
          var cs=getComputedStyle(n);
          if(snaps(cs)||scrolls(n,cs)){
            if(isPlayer(n,cs,where))return {box:n,list:isList(n,cs),inner:inner};
            if(bigVideo(n))return null;
            inner=true;
          }
          if(isSheet(n,cs))return null;
          if(isLayer(n,cs)){
            if(!bigVideo(n))return null;
            if(fills(n)&&!inner)return {box:null,layer:n,list:false,inner:false,plain:where!=='reel'&&n.getElementsByTagName('video').length<2&&!n.querySelector('[data-reel-type],a[href*="/reel"]')};
          }
        }
        return !inner&&isWholePage(where)?{box:null,list:isPageList(n),inner:false}:null;
      };
      // What a person types in.
      var isOwn=function(t){return !!t.closest('input,textarea,select,[contenteditable=""],[contenteditable="true"],[role="textbox"]')};
      // A wide slider, such as the seek bar.
      var isSeekBar=function(t){
        var s=t.closest('[role="slider"],[role="scrollbar"]');
        return !!s&&s.getBoundingClientRect().width>=vw()*0.5;
      };
      // Pictures side by side that a script moves. Those the browser scrolls need no touches for it.
      var isSideways=function(t){
        var l=t.closest('ul');
        if(!l||l.children.length<2||!l.closest('[role="presentation"]'))return false;
        for(var n=t;n&&n.nodeType===1&&!isPage(n);n=n.parentElement){
          if(n.scrollWidth>n.clientWidth+4&&/auto|scroll/.test(getComputedStyle(n).overflowX))return false;
        }
        return true;
      };
      // What becomes of a touch in a player. free: the browser moves the list, so the page gets it all.
      // Otherwise the page gets the pointer events (unless mute: the browser would not end them) and no
      // touch events. open: it gets the touch events too, as something there moves sideways or it waits
      // for them; see gives below.
      var judge=function(t){
        if(!t||t.nodeType!==1)return null;
        var where=place();
        if(!where||isOwn(t))return null;
        if(where!=='reel'&&!document.getElementsByTagName('video').length)return null;
        var p=playerOf(t,where);
        if(!p)return null;
        var mute=false,seeks=isSeekBar(t);
        for(var n=t;!p.list&&!mute&&n&&n.nodeType===1;n=n===p.box?null:n.parentElement)mute=!pans(n);
        return {free:p.list,mute:mute,stops:p.list&&!p.box,quiet:p.inner,open:!p.inner&&(seeks||isSideways(t)||!!p.plain||unanswered>1),slack:seeks?vh()*0.15:24,way:'',far:0,x:0,y:0,told:false,seen:{}};
      };
      var begin=function(t,x,y){
        held=null;
        // A player that has only just come may not be held yet, and this finger may be the one that moves it.
        if(soon||syncedAt!==location.pathname)try{sync()}catch(e){}
        try{held=judge(t)}catch(e){}
        if(held){held.x=x;held.y=y;}
      };
      var stop=function(ev){ev.stopImmediatePropagation()};
      // Whether the page gets this event of a finger at x,y; what is 'touch' or 'pointer', which it hears
      // separately. In an open player it gets all of a finger that rests or goes sideways. Of one that
      // goes up or down it gets the first move, and the end only close to where it last saw the finger.
      var gives=function(what,step,x,y){
        if(held.free||!held.open)return held.free;
        var last=held.seen[what];
        if(held.way==='y'&&(step==='end'?!!last&&Math.abs(y-last.y)>24:step==='start'||(!!last&&last.moved)))return false;
        held.seen[what]={y:y,moved:step==='move'&&!!held.way};
        return true;
      };
      var follow=function(x,y){
        var dx=Math.abs(x-held.x),dy=Math.abs(y-held.y);
        held.far=Math.max(held.far,dx);
        if(!held.way&&Math.max(dx,dy)>=8)held.way=dy>dx?'y':'x';
        // It went a little sideways first and then up or down.
        if(held.way==='x'&&held.open&&!held.free&&dy>held.far+held.slack)held.way='y';
        if(held.way==='y'&&!held.quiet&&!held.told&&dy>=24){held.told=true;swipeStopped();}
      };
      var onDown=function(ev){
        if(ev.pointerType!=='touch')return;
        if(ev.isPrimary){begin(ev.target,ev.clientX,ev.clientY);fresh=true;}
        if(held&&held.mute&&!gives('pointer','start',ev.clientX,ev.clientY))stop(ev);
      };
      var onStart=function(ev){
        var t=ev.touches[0];
        if(ev.touches.length===1&&!fresh)begin(ev.target,t.clientX,t.clientY);
        later();
        fresh=false;
        if(held&&!gives('touch','start',t.clientX,t.clientY))stop(ev);
      };
      var onPointerMove=function(ev){
        if(!held||ev.pointerType!=='touch')return;
        if(ev.isPrimary)follow(ev.clientX,ev.clientY);
        if(held.mute&&!gives('pointer','move',ev.clientX,ev.clientY))stop(ev);
      };
      var onMove=function(ev){
        if(!held)return;
        var t=ev.touches[0];
        if(ev.touches.length===1)follow(t.clientX,t.clientY);
        if(!gives('touch','move',t.clientX,t.clientY))stop(ev);
      };
      // Listened to only while the page itself is a list of Reels: nothing on it can be held by a style,
      // so its scroll is refused.
      var onMoveBlocking=function(ev){
        if(held&&held.stops&&held.way==='y'&&!held.quiet&&ev.touches.length===1&&ev.cancelable)ev.preventDefault();
      };
      var onUp=function(ev){if(held&&ev.pointerType==='touch'&&held.mute&&!gives('pointer','end',ev.clientX,ev.clientY))stop(ev)};
      var onEnd=function(ev){
        if(!held)return;
        var t=ev.changedTouches[0];
        if(!gives('touch','end',t.clientX,t.clientY))stop(ev);
        if(!ev.touches.length)held=null;
      };
      var onCancel=function(){held=null};
      // Keys that scroll by a screen or to the end move a list that a finger cannot. In a field, on a
      // slider and in the comments they do what they always do. The space key scrolls only when nothing
      // is chosen; Instagram still hears of it, as it may play and pause with it.
      var onKey=function(ev){
        if(!/^(?:Arrow(?:Up|Down)|Page(?:Up|Down)|Home|End| )$/.test(ev.key||'')||ev.altKey||ev.ctrlKey||ev.metaKey)return;
        var t=ev.target,where=place(),isSpace=ev.key===' ';
        if(!up||!where||isEditableFocused()||(isSpace&&t.nodeType===1&&!isPage(t)))return;
        if(!t||t.nodeType!==1||isPage(t))t=document.elementFromPoint(vw()/2,vh()/2);
        if(!t||isOwn(t)||t.closest('[role="slider"],[role="scrollbar"],[role="menu"],[role="listbox"]'))return;
        var p=playerOf(t,where);
        if(p&&!p.inner){ev.preventDefault();if(!isSpace)stop(ev);}
      };
      // A player that listens to touches instead of clicks would stand still under a finger. After two
      // taps on the video that change nothing, it gets the start of each touch again.
      var onClick=function(ev){
        var v=ev.isTrusted&&up&&!up.list?bigVideo(document):null,was=v&&v.paused,n=changes;
        if(!v||ev.target.closest('a,button,[role="slider"]'))return;
        nLater(function(){unanswered=changes===n&&v.isConnected&&v.paused===was?unanswered+1:0},700);
      };
      var block=function(on){
        if(on===blocking)return;
        blocking=on;
        var o={capture:true,passive:false};
        if(on)nListen('touchmove',onMoveBlocking,o);else window.removeEventListener('touchmove',onMoveBlocking,o);
      };
      // Marks the list n and what else is held, and takes the marks off all that no longer is.
      var mark=function(n,more){
        if(n!==marked){
          if(marked)marked.removeAttribute('$INSTAGRAM_HELD_MARK');
          isMarkedList=!!n&&isList(n,getComputedStyle(n));
          marked=n;
          if(n)n.setAttribute('$INSTAGRAM_HELD_MARK','1');
        }
        given.forEach(function(how,e){if(e!==marked&&!more.has(e))e.removeAttribute('$INSTAGRAM_HELD_MARK')});
        more.forEach(function(how,e){if(given.get(e)!==how)e.setAttribute('$INSTAGRAM_HELD_MARK',how)});
        given=more;
      };
      // For a player that a script moves: its layer, so that the page behind it does not scroll, and,
      // from the video outwards, what takes the finger from the browser.
      var around=function(p){
        var all=new Map();
        if(!p||p.list)return all;
        if(p.layer)all.set(p.layer,'1');
        for(var n=bigVideo(p.layer||p.box||document);n&&!isPage(n);n=n.parentElement){
          if(n!==p.box&&(/2/.test(given.get(n)||'')||!pans(n)))all.set(n,all.has(n)?'1 2':'2');
        }
        return all;
      };
      var find=function(where){
        var e=document.elementFromPoint(vw()/2,vh()/2),p=e&&playerOf(e,where),v=p?null:bigVideo(document);
        if(v)p=playerOf(v,where);
        return p&&!p.inner?p:null;
      };
      // Locks the player that is on the screen, and lets go as soon as there is none.
      var sync=function(){
        soon=0;syncedAt=location.pathname;
        var where=place(),p=null;
        if(where&&where!=='reel'&&!document.getElementsByTagName('video').length)where='';
        if(where==='layer'&&!document.querySelector(LAYER)&&!isInLayer(document.elementFromPoint(vw()/2,vh()/2)))where='';
        if(where&&marked&&marked.isConnected&&isPlayer(marked,getComputedStyle(marked),where))return;
        if(where)p=find(where);
        up=p;
        mark(p?p.box:null,around(p));
        block(!!p&&p.list&&!p.box);
      };
      var later=function(){if(!soon)soon=nLater(function(){try{sync()}catch(e){}},120)};
      var on=function(type,f){nListen(type,f,{capture:true,passive:true})};
      on('pointerdown',onDown);on('pointermove',onPointerMove);on('pointerup',onUp);
      on('touchstart',onStart);on('touchmove',onMove);on('touchend',onEnd);on('touchcancel',onCancel);on('click',onClick);
      nListen('keydown',onKey,{capture:true});
      new NObserver(function(){changes++;later()}).observe(document,{childList:true,subtree:true});
      return sync;
    })();
    keep.igHold();
    """.trimIndent()
