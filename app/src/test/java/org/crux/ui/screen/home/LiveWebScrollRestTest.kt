package org.crux.ui.screen.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Nothing the engine or the tap-to-play block does may change layout or churn the player at the
 * moment a scroll comes to rest on X and Instagram.
 */
class LiveWebScrollRestTest {
    private fun script(site: LiveWebSite): String =
        requireNotNull(buildSiteScript(site, SiteTweak.forSite(site).toSet())) { "no script for $site" }

    private fun hideNow(js: String): String {
        val from = js.indexOf("var hideNow=function(e){")
        val to = js.indexOf("var flushPending=", from)
        assertTrue(from >= 0 && to > from)
        return js.substring(from, to)
    }

    @Test
    fun anElementAboveTheScreenIsBlankedNotRemoved() {
        LiveWebSite.entries.forEach { site ->
            val now = hideNow(script(site))
            assertTrue("$site", now.contains("}else if(r.bottom<=0&&blankedAbove.size<"))
            assertTrue("$site: above the screen keeps its height", now.contains("blankBox(e);"))
            assertTrue("$site: below the screen and before the first touch still removes", now.contains("e.style.setProperty('display','none','important');"))
            assertTrue("$site: a fixed layer moves nothing, so it is removed", now.contains("!inLayer(e)"))
        }
    }

    @Test
    fun xNeverRemovesANonCellElementOnOrAboveTheScreen() {
        val now = hideNow(script(LiveWebSite.X))
        assertTrue("on X anything above the screen bottom keeps its height", now.contains("if(r.top<vh){blankBox(e);return;}"))
    }

    @Test
    fun aBlankedElementIsRemovedOnceItIsBelowTheScreen() {
        val js = script(LiveWebSite.Instagram)
        assertTrue(hideNow(js).contains("blankedAbove.add(e);"))
        val flush = js.substring(js.indexOf("var flushPending=function(){"))
        assertTrue(flush.contains("if(e.getBoundingClientRect().top>=vhB)below.push(e);"))
        assertTrue("the removal runs even with nothing queued", flush.indexOf("blankedAbove.size") < flush.indexOf("if(!pendingHides.size)return;"))
        assertTrue("scrolling with only blanked elements waiting still asks for a scan", js.contains("if(pendingHides.size||blankedAbove.size)schedule();"))
    }

    @Test
    fun xRescansAfterAScanAreRateLimitedUnlessTheFingerReturns() {
        val js = script(LiveWebSite.X)
        assertTrue(js.contains("if(isVirtualized&&records&&records.length&&lastInput<=lastScan){"))
        assertTrue(js.contains("if(sinceLast<1500){timer=nLater(run,1500-sinceLast);return;}"))
    }

    @Test
    fun theShowParentScrollSkipsAPageThePersonHasTouched() {
        assertTrue(X_SHOW_PARENT_JS.contains("if(touchedPath!==(location.pathname||'')&&xpPr&&"))
    }

    @Test
    fun theFlingGuardOutlastsALongCoast() {
        assertTrue(ENGINE_FLING_MAX_MS >= 5000)
    }

    @Test
    fun tapToPlayRefusesEachVideoOnlyOnce() {
        val js = tapToPlayScript()
        assertTrue(js.contains("var refused=new WeakMap();"))
        assertTrue(js.contains("if(rp)return rp;"))
        assertTrue("refused feed videos stop preloading", js.contains("v.preload='none'"))
        assertTrue("a tap still allows playback", js.contains("allowed.add(v);"))
        assertTrue("the play listener leaves an already paused video alone", js.contains("mayPlay(v)||v.paused||insists(v))return;"))
        assertFalse("the old per-call pause is gone", js.contains("try{this.autoplay=false;this.pause();}catch(e){}"))
    }
}
