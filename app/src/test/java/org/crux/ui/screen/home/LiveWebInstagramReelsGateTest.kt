package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turning back from the bare Reels page: where to, how often, and never on any other page. */
class LiveWebInstagramReelsGateTest {
    private var now = 1_000L
    private val gate = InstagramReelsGate(nowMs = { now })
    private val reelsOff = setOf(SiteTweak.InstagramReels, SiteTweak.InstagramAds)
    private val reels = "https://www.instagram.com/reels/"
    private val home = "https://www.instagram.com/"

    @Test
    fun aLoadOfTheReelsPageIsRefusedAndThePersonStaysWhereTheyWere() {
        assertEquals(ReelsStep.Stay, gate.onLoad(reels, reelsOff, hasPage = true))
    }

    @Test
    fun withNothingToStayOnTheFeedOpens() {
        assertEquals(ReelsStep.OpenFeed, gate.onLoad(reels, reelsOff, hasPage = false))
        now += 60_000
        assertEquals(ReelsStep.OpenFeed, gate.onVisited(reels, reelsOff, canGoBack = false))
    }

    @Test
    fun aTapThatChangesOnlyTheAddressGoesOneStepBack() {
        assertEquals(ReelsStep.GoBack, gate.onVisited(reels, reelsOff, canGoBack = true))
    }

    @Test
    fun oneReelAndEveryOtherPageGoOn() {
        listOf(home, "$home?variant=following", "${reels}DAbc-123_x/", "${home}some.potter_1/reels/", "${home}direct/t/11/", null).forEach {
            assertEquals("$it", ReelsStep.Continue, gate.onLoad(it, reelsOff, hasPage = true))
            assertEquals("$it", ReelsStep.Continue, gate.onVisited(it, reelsOff, canGoBack = true))
        }
    }

    @Test
    fun whileReelsAreOnNothingIsTurnedBack() {
        val reelsOn = setOf(SiteTweak.InstagramAds)
        repeat(5) { assertEquals(ReelsStep.Continue, gate.onVisited(reels, reelsOn, canGoBack = true)) }
        assertEquals(ReelsStep.Continue, gate.onLoad(reels, reelsOn, hasPage = true))
        // And none of that counts later, when they are off again.
        assertEquals(ReelsStep.GoBack, gate.onVisited(reels, reelsOff, canGoBack = true))
    }

    @Test
    fun showForNowSwitchesTheGateOffThroughTheConfig() {
        val settings = WebPrivacySettings.Default
        val shown = ShownForNow(untilMs = 1, tweaks = setOf(SiteTweak.InstagramReels))
        val config =
            settings.configFor(LiveWebSite.Instagram, SiteRulesOverlay.Empty, CommunityRules.Empty, shown)
        assertEquals(ReelsStep.Continue, gate.onVisited(reels, config.tweaks, canGoBack = true))
        val usual = settings.configFor(LiveWebSite.Instagram, SiteRulesOverlay.Empty, CommunityRules.Empty, null)
        assertEquals(ReelsStep.GoBack, gate.onVisited(reels, usual.tweaks, canGoBack = true))
    }

    @Test
    fun afterTwoTurnsInTenSecondsItIsLeftAlone() {
        assertEquals(ReelsStep.GoBack, visitFromHome())
        now += 2_000
        assertEquals(ReelsStep.GoBack, visitFromHome())
        now += 2_000
        assertEquals("the third one goes through", ReelsStep.Continue, visitFromHome())
        now += 10_000
        assertEquals("later it turns back again", ReelsStep.GoBack, visitFromHome())
    }

    @Test
    fun loadsAndVisitsShareOneLimit() {
        assertEquals(ReelsStep.Stay, gate.onLoad(reels, reelsOff, hasPage = true))
        now += 2_000
        assertEquals(ReelsStep.GoBack, visitFromHome())
        now += 2_000
        assertEquals(ReelsStep.Continue, gate.onLoad(reels, reelsOff, hasPage = true))
        assertEquals("the page that was let through stays", ReelsStep.Continue, gate.onVisited(reels, reelsOff, canGoBack = true))
    }

    @Test
    fun onePageThatReportsItselfTwiceIsOneStepBackNotTwo() {
        assertEquals(ReelsStep.GoBack, gate.onVisited(reels, reelsOff, canGoBack = true))
        now += 40
        assertEquals("the step back is under way", ReelsStep.Continue, gate.onVisited(reels, reelsOff, canGoBack = true))
        now += 40
        gate.onVisited(home, reelsOff, canGoBack = true)
        now += 500
        assertEquals("a new tap counts again", ReelsStep.GoBack, gate.onVisited(reels, reelsOff, canGoBack = true))
    }

    @Test
    fun aStepBackThatLedNowhereIsTriedOnceMore() {
        assertEquals(ReelsStep.GoBack, gate.onVisited(reels, reelsOff, canGoBack = true))
        now += 3_000
        assertEquals(ReelsStep.GoBack, gate.onVisited(reels, reelsOff, canGoBack = true))
        now += 3_000
        assertEquals(ReelsStep.Continue, gate.onVisited(reels, reelsOff, canGoBack = true))
    }

    @Test
    fun onlyTurningBackShowsTheNote() {
        assertFalse(ReelsStep.Continue.showsNote)
        assertTrue(ReelsStep.Stay.showsNote)
        assertTrue(ReelsStep.GoBack.showsNote)
        assertTrue(ReelsStep.OpenFeed.showsNote)
    }

    /** Home, then the Reels page, as a tap on a Reels link does it. */
    private fun visitFromHome(): ReelsStep {
        gate.onVisited(home, reelsOff, canGoBack = true)
        return gate.onVisited(reels, reelsOff, canGoBack = true)
    }
}
