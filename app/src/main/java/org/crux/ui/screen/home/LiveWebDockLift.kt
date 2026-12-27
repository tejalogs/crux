package org.crux.ui.screen.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The live tab's page reaches down to the system bar, so it keeps one size while the floating dock
 * hides and comes back on scroll. Sites that draw their own bottom bar on a phone (X, Instagram,
 * LinkedIn) put it at the very bottom, where the shown dock covers it. [dockLiftScript]
 * moves those bars up by the part of the page the dock covers, and back down when the dock hides.
 */
internal object DockLiftMarks {
    /** On a site bar Crux lifted above the dock. */
    val lifted: String = PageMarkers.attr("lift")

    /** Id of the one style element that holds the lift. */
    val style: String = PageMarkers.prop("liftstyle")

    /** Symbol.for key for the scan clock kept on that style element. */
    val clock: String = PageMarkers.prop("liftclock")
}

/** No dock reaches higher than this (physical pixels); a bigger value is a bug, not a dock. */
internal const val DOCK_LIFT_MAX_PX = 1200

/**
 * How far the shown dock reaches up over the visible live tab's page: the bottom inset the dock
 * leaves ([scaffoldBottom]) less what the page already leaves below itself
 * ([immersiveBaseBottomPadding]). Zero without bottom tabs, on an immersive page (the page has its
 * own padding there), and while typing (the keyboard pushes the page up and the dock is hidden).
 */
internal fun liveDockOverlap(
    scaffoldBottom: Dp,
    navigationBarBottom: Dp,
    useBottomTabs: Boolean,
    immersive: Boolean,
    imeShown: Boolean,
): Dp =
    if (!useBottomTabs || immersive || imeShown) {
        0.dp
    } else {
        (scaffoldBottom - immersiveBaseBottomPadding(scaffoldBottom, navigationBarBottom)).coerceAtLeast(0.dp)
    }

/**
 * What stays free below a page that Crux leaves alone. No script may lift the bar of such a page, so
 * the page itself ends above the dock and its buttons are never under it.
 */
internal fun roomBelowPage(
    isLeftAlone: Boolean,
    dockOverlap: Dp,
): Dp = if (isLeftAlone) dockOverlap.coerceAtLeast(0.dp) else 0.dp

/**
 * Lifts the page's own bottom-pinned bars [liftPx] physical pixels, or lets them back down at 0.
 *
 * - One style element holds the offset, so every lifted bar moves at once and slides with the dock.
 *   It uses the `translate` property, which leaves a site's own `transform` alone.
 * - A bar is found by what sits at a few points along the bottom of the screen: the nearest fixed or
 *   sticky ancestor that is short, in the lower half and reaches the bottom band, or a zero-height
 *   fixed anchor on the bottom edge (X hangs its bar above one). A full-screen layer, a dialog or a
 *   header never qualifies.
 * - Looking is rate limited, and repeated twice a little later for bars a page draws after it loads.
 * - At 0 the bars slide back down, and then the rule is removed altogether: a `translate`, even a
 *   zero one, would keep each bar a containing block for its own fixed menus and override the
 *   site's own transition on it.
 * - A bar inside one already lifted, or around one, is never lifted again, so nothing moves twice.
 */
internal fun dockLiftScript(liftPx: Int): String {
    val px = liftPx.coerceIn(0, DOCK_LIFT_MAX_PX)
    return """
(function(px){
  try{
    if(window.top!==window)return;
    var d=document,root=d.documentElement;if(!root||!d.getElementById)return;
    var A='${DockLiftMarks.lifted}',K=Symbol.for('${DockLiftMarks.clock}');
    var vv=window.visualViewport,ratio=(window.devicePixelRatio||1)*((vv&&vv.scale)||1);
    var lift=Math.round(px/ratio);
    var st=d.getElementById('${DockLiftMarks.style}');
    if(!st){
      if(!lift)return;
      st=d.createElement('style');st.id='${DockLiftMarks.style}';
      (d.head||root).appendChild(st);
    }
    var c=st[K]||(st[K]={at:0,timer:0,clear:0,lift:0});
    if(c.timer){clearTimeout(c.timer);c.timer=0;}
    if(c.clear){clearTimeout(c.clear);c.clear=0;}
    var rule='['+A+']{translate:0 '+(-lift)+'px !important;transition:translate .2s ease-out !important}';
    if(!lift){
      if(c.lift)st.textContent=rule;
      c.lift=0;
      c.clear=setTimeout(function(){c.clear=0;if(!c.lift)st.textContent='';},260);
      return;
    }
    c.lift=lift;
    st.textContent=rule;
    var scan=function(){
      try{
        c.at=Date.now();
        var vh=window.innerHeight||root.clientHeight,vw=window.innerWidth||root.clientWidth;
        if(!vh||!vw||!d.elementsFromPoint)return;
        var band=Math.min(160,vh*0.3),seen=new Set();
        var marked=function(e){for(var p=e;p&&p!==root;p=p.parentElement){if(p.hasAttribute&&p.hasAttribute(A))return true;}return false;};
        var pick=function(el){
          for(var e=el;e&&e!==d.body&&e!==root;e=e.parentElement){
            if(seen.has(e))return;
            seen.add(e);
            var pos=getComputedStyle(e).position;
            if(pos!=='fixed'&&pos!=='sticky')continue;
            if(marked(e)||(e.querySelector&&e.querySelector('['+A+']')))return;
            var r=e.getBoundingClientRect();
            // X pins a zero-height fixed anchor to the bottom edge and hangs its bar above it.
            var anchor=r.height===0&&r.top>=vh-band;
            if((anchor||(r.height>0&&r.height<=vh*0.35&&r.top>=vh*0.5))&&r.width>=48&&r.bottom>=vh-band)e.setAttribute(A,'');
            return;
          }
        };
        var ys=[4,24,48,80,120],xs=[0.08,0.3,0.5,0.7,0.92];
        for(var i=0;i<ys.length;i++){
          if(ys[i]>band)continue;
          for(var j=0;j<xs.length;j++){
            var hits=d.elementsFromPoint(vw*xs[j],vh-ys[i])||[];
            for(var k=0;k<hits.length&&k<4;k++)pick(hits[k]);
          }
        }
      }catch(e){}
    };
    if(Date.now()-c.at>2000||!d.querySelector('['+A+']'))scan();
    c.timer=setTimeout(function(){
      scan();
      c.timer=setTimeout(function(){c.timer=0;scan();},1800);
    },700);
  }catch(e){}
})($px);
""".trim()
}
