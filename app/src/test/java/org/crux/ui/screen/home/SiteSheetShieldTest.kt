package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** The shield tells at a glance whether something is hidden on the site. */
class SiteSheetShieldTest {
    private val x = SiteWebSettings.defaultsFor(LiveWebSite.X)
    private val forNow = ShownForNow(untilMs = 1L)

    @Test
    fun itIsWholeWhileSomethingIsHidden() {
        assertEquals(ShieldState.Hides, shieldState(x, shown = null))
        assertEquals(ShieldState.Hides, shieldState(x.copy(tweaks = setOf(SiteTweak.XPremiumGrok)), shown = null))
    }

    @Test
    fun itIsCrossedOutWhenTheSiteShowsAsItIs() {
        assertEquals(ShieldState.Off, shieldState(x.withHiding(false), shown = null))
        assertEquals("every switch is off", ShieldState.Off, shieldState(x.copy(tweaks = emptySet()), shown = null))
        val opensOnly = x.copy(tweaks = setOf(SiteTweak.XOpenOnFollowing))
        assertEquals("where the site opens hides nothing", ShieldState.Off, shieldState(opensOnly, shown = null))
        assertEquals("but the public lists do then", ShieldState.Hides, shieldState(opensOnly, shown = null, listsHide = true))
        assertEquals("off stays off", ShieldState.Off, shieldState(x.withHiding(false), forNow))
    }

    @Test
    fun itSaysWhenCruxHasSteppedBack() {
        val rest = SiteHiding.SteppedBack(untilMs = 1L)
        val instagram = SiteWebSettings.defaultsFor(LiveWebSite.Instagram)
        assertEquals(ShieldState.SteppedBack, shieldState(instagram, shown = null, steppedBack = rest))
        assertEquals(ShieldState.Off, shieldState(instagram.withHiding(false), shown = null, steppedBack = rest))
    }

    @Test
    fun itHidesUntilThePageReallyShowsEverything() {
        assertEquals(ShieldState.Hides, shieldState(x, forNow.copy(waits = true)))
    }

    @Test
    fun itSaysWhenEverythingIsShownForNow() {
        assertEquals(ShieldState.ShownForNow, shieldState(x, forNow))
        assertEquals("only one thing is shown, the rest stays hidden", ShieldState.Hides, shieldState(x, ShownForNow(1L, setOf(SiteTweak.XTrends))))
    }
}
