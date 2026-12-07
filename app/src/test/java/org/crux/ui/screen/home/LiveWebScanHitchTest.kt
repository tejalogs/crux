package org.crux.ui.screen.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page engine never moves the feed under the person's finger or eyes. Measured on LinkedIn: a
 * scan landed a second after one touch ended, while the next finger was already down, and hid a post
 * that was on screen, so everything below it jumped up mid-gesture. Scans now wait for the finger to
 * lift and the fling to stop, and check again when the idle callback really runs. Off X's cells, an
 * element on screen waits until it has left the screen before it is hidden.
 */
class LiveWebScanHitchTest {
    private fun all(site: LiveWebSite): String =
        requireNotNull(buildSiteScript(site, SiteTweak.forSite(site).toSet())) { "no script for $site" }

    private val scripts: Map<LiveWebSite, String> = LiveWebSite.entries.associateWith { all(it) }

    /** The text from [start] up to (not including) the next [end] after it. */
    private fun between(
        js: String,
        start: String,
        end: String,
    ): String {
        val from = js.indexOf(start)
        assertTrue("missing: $start", from >= 0)
        val to = js.indexOf(end, from + start.length)
        assertTrue("missing after $start: $end", to > from)
        return js.substring(from, to)
    }

    // The finger and the fling

    @Test
    fun theFingerIsTrackedFromTouchStartToTouchEnd() {
        scripts.forEach { (site, js) ->
            assertTrue("$site", js.contains("var touching=false,lastTouch=0,lastInput=0,touchedPath=null;"))
            assertTrue(
                "$site: start and move put a finger down; end and cancel lift it unless another finger stays",
                js.contains("touching=type==='touchstart'||type==='touchmove'||!!(ev.touches&&ev.touches.length);"),
            )
            assertTrue(
                "$site: all four touch events are heard first, in the capture phase, without blocking scrolling",
                js.contains(
                    "['touchstart','touchmove','touchend','touchcancel'].forEach(function(t){nListen.call(window,t,markTouch,{capture:true,passive:true});});",
                ),
            )
            assertTrue("$site: a wheel is the person's input too", js.contains("nListen.call(window,'wheel',markWheel,{capture:true,passive:true});"))
            assertTrue("$site: the page a touch began on is remembered", js.contains("if(type==='touchstart')touchedPath=location.pathname||'';"))
        }
    }

    @Test
    fun aScanWaitsForTheFingerToLiftAndTheFlingToStop() {
        scripts.forEach { (site, js) ->
            assertTrue("$site", js.contains("var TOUCH_LOST_MS=$ENGINE_TOUCH_LOST_MS;"))
            assertTrue("$site", js.contains("var FLING_MAX_MS=$ENGINE_FLING_MAX_MS;"))
            assertTrue(
                "$site: no scan while a finger is down, unless no touch event came for TOUCH_LOST_MS (a lost touchend)",
                js.contains("if(touching&&now-lastTouch<TOUCH_LOST_MS)return SCROLL_IDLE_MS;"),
            )
            assertTrue(
                "$site: the person's scroll must pause, but scroll events long after their last input never starve scans",
                js.contains("if(sinceScroll<SCROLL_IDLE_MS&&now-lastInput<FLING_MAX_MS)return SCROLL_IDLE_MS-sinceScroll;"),
            )
            val run = between(js, "var run=function(){", "var schedule=function(records){")
            assertTrue("$site: the wait is checked first", run.contains("var wait=holdFor(now);"))
            assertTrue(run.contains("if(wait>0){timer=nLater(run,wait);return}"))
            assertTrue("$site: typing still stops scans until focus leaves", run.contains("if(isEditableFocused()){timer=0;return}"))
            assertTrue(run.contains("if(sinceScan<MIN_SCAN_GAP_MS){timer=nLater(run,MIN_SCAN_GAP_MS-sinceScan);return}"))
            assertFalse("$site: the old wait that knew nothing of the finger is gone", js.contains("timer=nLater(function run(){"))
        }
        assertTrue("a lost touchend frees scans within seconds", ENGINE_TOUCH_LOST_MS in 1500..5000)
        assertTrue("a fling coasts for a second or two", ENGINE_FLING_MAX_MS in 1500..5000)
    }

    @Test
    fun theIdleCallbackChecksAgainBeforeItScans() {
        scripts.forEach { (site, js) ->
            val run = between(js, "var run=function(){", "var schedule=function(records){")
            assertTrue("$site: the idle callback runs fire, never scan straight away", run.contains("nIdle(fire,{timeout:500});"))
            assertTrue(run.contains("nFrame(fire);"))
            assertFalse("$site", js.contains("nIdle(scan,"))
            assertFalse("$site", js.contains("nFrame(scan)"))
            assertTrue("$site: the timer stays set while the callback is pending, so no second wait is armed", run.contains("timer=-1;"))
            val fire = between(js, "var fire=function(){", "var run=function(){")
            assertTrue("$site: a new touch since the callback was asked for sends it back to wait", fire.contains("var wait=holdFor(Date.now());"))
            assertTrue(fire.contains("if(wait>0){timer=nLater(run,wait);return}"))
            assertTrue("$site: the scan comes only after the check", fire.indexOf("if(wait>0)") < fire.indexOf("scan();"))
            assertTrue(fire.indexOf("timer=0;") < fire.indexOf("scan();"))
            val schedule = between(js, "var schedule=function(records){", "var startScan=")
            assertTrue(schedule.contains("if(timer)return;"))
            assertTrue(schedule.contains("timer=nLater(run,320);"))
        }
    }

    @Test
    fun theFirstScansDeferWhileAGestureIsUnderWay() {
        scripts.forEach { (site, js) ->
            assertTrue("$site", js.contains("var startScan=function(){if(holdFor(Date.now())>0)schedule();else scan();};"))
            assertTrue("$site: the same three first scans as before", js.contains("startScan();"))
            assertTrue(js.contains("nLater(startScan,400);"))
            assertTrue(js.contains("nLater(startScan,1500);"))
            assertFalse("$site", js.contains("nLater(scan,400)"))
            assertFalse("$site", js.contains("nLater(scan,1500)"))
            assertTrue("$site: they run once the scheduler exists", js.indexOf("var schedule=function(records){") < js.indexOf("startScan();"))
        }
    }

    // Elements on screen

    @Test
    fun anElementOnScreenWaitsUntilItHasLeftTheScreen() {
        scripts.forEach { (site, js) ->
            val hide = between(js, "var hide=function(e,allowPost){", "var clean=function(t)")
            assertTrue(
                "$site: after the first touch it is queued and counts as hidden; a full queue hides at once",
                hide.contains(
                    "if(touchedPath===(location.pathname||'')&&(pendingHides.has(e)||pendingHides.size<$ENGINE_PENDING_HIDES_MAX)){",
                ),
            )
            assertTrue("$site: the queue keeps whether it may be a post", hide.contains("pendingAllow.set(e,!!allowPost);"))
            assertFalse("$site: hide reads no layout itself; the flush measures", hide.contains("movesView(e)"))
            assertTrue("$site: anywhere else it hides now", hide.contains("hideNow(e);"))
            assertFalse("$site: hide never sets display:none past the check", hide.contains("e.style.setProperty('display','none','important');"))
            val now = between(js, "var hideNow=function(e){", "var flushPending=")
            assertTrue(now.contains("pendingHides.delete(e);"))
            assertTrue(now.contains("e.style.setProperty('display','none','important');"))
            val moves = between(js, "var movesView=function(e){", "var hideNow=")
            assertTrue("$site: before the person touches this page, nothing waits", moves.contains("if(touchedPath!==(location.pathname||''))return false;"))
            assertTrue("$site: an element with no size hides normally", moves.contains("if(r.width<=0||r.height<=0)return false;"))
            assertTrue("$site: the page viewport, even when an inner element scrolls", moves.contains("var vh=window.innerHeight||document.documentElement.clientHeight||0;"))
            assertTrue("$site: fully above or fully below hides now", moves.contains("if(r.bottom<=0||r.top>=vh)return false;"))
            assertTrue(moves.contains("return !inLayer(e);"))
        }
    }

    @Test
    fun aBarSheetOrDialogHidesAtOnce() {
        scripts.forEach { (site, js) ->
            val layer = between(js, "var inLayer=function(e){", "var movesView=")
            assertTrue("$site", layer.contains("if(e.closest&&e.closest('[role=dialog],[role=alertdialog],[aria-modal=\"true\"],dialog'))return true;"))
            assertTrue("$site: the element itself in a fixed or sticky layer", layer.contains("var own=getComputedStyle(e).position;"))
            assertTrue(layer.contains("if(own==='fixed'||own==='sticky')return true;"))
            assertTrue("$site: a fixed or sticky ancestor", layer.contains("if(cs.position==='fixed'||cs.position==='sticky')return true;"))
            assertTrue(
                "$site: the walk crosses shadow roots",
                js.contains("var upOf=function(n){return n.parentElement||(n.getRootNode&&n.getRootNode().host)||null;};"),
            )
            assertTrue(layer.contains("for(var n=upOf(e);n&&n.nodeType===1&&n!==document.body&&n!==document.documentElement;n=upOf(n)){"))
        }
    }

    // Replaces the old assertion that any fixed or sticky ancestor up to body made a layer: a post
    // inside a fixed scroller (an app shell around LinkedIn's main#workspace, say) moves
    // with that scroller, so it must wait while on screen like any other post.
    @Test
    fun theLayerWalkStopsAtTheElementsOwnScroller() {
        scripts.forEach { (site, js) ->
            assertTrue(
                "$site: a scroller is an element the person can scroll up and down right now",
                js.contains(
                    "var scrollsY=function(cs,n){return (cs.overflowY==='auto'||cs.overflowY==='scroll'||cs.overflowY==='overlay')&&n.scrollHeight>n.clientHeight;};",
                ),
            )
            val layer = between(js, "var inLayer=function(e){", "var movesView=")
            assertTrue("$site: reaching the scroller ends the walk: not a layer", layer.contains("if(scrollsY(cs,n))return false;"))
            assertTrue(
                "$site: a scroller that is itself fixed still counts as the scroller, so it is checked first",
                layer.indexOf("if(scrollsY(cs,n))return false;") < layer.indexOf("if(cs.position==='fixed'||cs.position==='sticky')return true;"),
            )
            assertTrue(
                "$site: the element's own position is checked before the walk, and never as a scroller",
                layer.indexOf("if(own==='fixed'||own==='sticky')return true;") < layer.indexOf("for(var n=upOf(e);"),
            )
            assertTrue("$site: the dialog check still comes first", layer.indexOf("e.closest('[role=dialog]") < layer.indexOf("var own="))
            assertFalse("$site: the old walk that ran on past scrollers is gone", layer.contains("if(pos==='fixed'||pos==='sticky')return true;"))
        }
    }

    @Test
    fun waitingHidesAreFlushedOnALaterScanAndDroppedWhenGone() {
        scripts.forEach { (site, js) ->
            val flush = between(js, "var flushPending=function(){", "var hide=function(e,allowPost){")
            assertTrue("$site: a disconnected element is dropped", flush.contains("if(!e.isConnected){pendingHides.delete(e);return;}"))
            assertTrue("$site: one still on screen keeps waiting", flush.contains("try{if(movesView(e))return;}catch(x){}"))
            assertTrue("$site: every position is read before anything is hidden", flush.contains("gone.push(e);"))
            assertTrue(flush.indexOf("gone.push(e);") < flush.indexOf("gone.forEach(function(e){"))
            assertTrue(
                "$site: the safety checks run again before a queued element hides",
                flush.contains("if(!canHide(e,pendingAllow.get(e))){pendingHides.delete(e);hiddenEls.delete(e);return;}"),
            )
            assertTrue(flush.indexOf("canHide(e,pendingAllow.get(e))") < flush.indexOf("hideNow(e);"))
            val scan = between(js, "var scan=function(){", "var timer=0;")
            assertTrue("$site: every scan flushes first", scan.indexOf("lastScan=Date.now();") < scan.indexOf("try{flushPending();}catch(e){}"))
            assertTrue(scan.indexOf("try{flushPending();}catch(e){}") < scan.indexOf("var auth=isAuthPage();"))
            assertTrue(
                "$site: and flushes again at the end, after the site's own script",
                scan.lastIndexOf("try{flushPending();}catch(e){}") > scan.indexOf("if(buttons&&!auth)scanButtons();"),
            )
            assertTrue(
                "$site: while hides wait, scrolling schedules the scan that flushes them once it pauses",
                js.contains("nListen.call(window,'scroll',function(){if(pendingHides.size||blankedAbove.size)schedule();},{capture:true,passive:true});"),
            )
            assertTrue("$site", js.contains("var pendingHides=new Set();"))
            val kept = between(js, "if(keepTab){", "hiddenEls.delete(w);")
            assertTrue("$site: a tab shown again is never hidden later by the queue", kept.contains("pendingHides.delete(w);"))
            assertTrue(kept.indexOf("pendingHides.delete(w);") < kept.indexOf("w.style.removeProperty('display');"))
        }
        assertTrue("the queue stays small", ENGINE_PENDING_HIDES_MAX in 8..100)
    }

    // X and scroll anchoring

    @Test
    fun xCellsKeepTheirOwnBranchAndNeverQueue() {
        val js = scripts.getValue(LiveWebSite.X)
        val hide = between(js, "var hide=function(e,allowPost){", "var clean=function(t)")
        assertTrue(hide.contains("if(isVirtualized&&cellSel&&e.matches&&e.matches(cellSel)){"))
        assertTrue("X cells in view or above are still blanked", hide.contains("if(cr.height>4&&(cr.top<-4||((window.scrollY||0)>40&&cr.top<vh))){"))
        assertTrue(hide.contains("blankBox(e);"))
        assertTrue("and cells below still collapse", hide.contains("collapseCell(e);"))
        assertTrue("the cell branch returns before the queue", hide.indexOf("collapsedKeys.add(ck);") < hide.indexOf("pendingHides.add(e)"))
        assertTrue(hide.indexOf("blankBox(e);") < hide.indexOf("pendingHides.add(e)"))
    }

    @Test
    fun scrollAnchoringStaysOnOffXSoAHideAboveTheScreenMovesNothing() {
        LiveWebSite.entries.filter { it != LiveWebSite.X }.forEach { site ->
            listOf(true, false).forEach { counts ->
                val js = buildSiteScript(site, SiteTweak.forSite(site).toSet(), hideEngagementCounts = counts) ?: return@forEach
                assertFalse("$site counts=$counts never turns overflow-anchor off", js.contains("overflow-anchor:none"))
            }
        }
    }
}
