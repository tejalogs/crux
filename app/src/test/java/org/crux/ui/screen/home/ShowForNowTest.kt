package org.crux.ui.screen.home

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowForNowTest {
    @After
    fun tearDown() = ShowForNow.reset()

    @Test
    fun theMinutesRunOutButNothingChangesUntilTheTabAsks() {
        ShowForNow.start(LiveWebSite.X, nowMs = 1_000)
        val end = 1_000 + SHOW_FOR_NOW_MINUTES * 60_000L
        assertFalse(ShowForNow.endIfDue(LiveWebSite.X, end - 1))
        assertEquals(ShownForNow(end), ShowForNow.on(LiveWebSite.X))
        assertTrue(ShowForNow.endIfDue(LiveWebSite.X, end))
        assertNull(ShowForNow.on(LiveWebSite.X))
        assertFalse("nothing left to end", ShowForNow.endIfDue(LiveWebSite.X, end + 1))
    }

    @Test
    fun theMinutesStartWhenThePageShowsIt() {
        val site = LiveWebSite.X
        ShowForNow.start(site, nowMs = 0, waits = true)
        assertTrue(checkNotNull(ShowForNow.on(site)).waits)
        ShowForNow.begin(site, nowMs = 7 * 60_000L)
        assertEquals(ShownForNow((7 + SHOW_FOR_NOW_MINUTES) * 60_000L), ShowForNow.on(site))
        ShowForNow.begin(site, nowMs = 9 * 60_000L)
        assertEquals("once", ShownForNow((7 + SHOW_FOR_NOW_MINUTES) * 60_000L), ShowForNow.on(site))
        ShowForNow.begin(LiveWebSite.Reddit, nowMs = 0)
        assertNull("nobody asked", ShowForNow.on(LiveWebSite.Reddit))
    }

    @Test
    fun aWishThatNeverCameTrueIsForgotten() {
        ShowForNow.start(LiveWebSite.X, nowMs = 0, waits = true)
        assertTrue(ShowForNow.endIfDue(LiveWebSite.X, SHOW_FOR_NOW_MINUTES * 60_000L))
        assertNull(ShowForNow.on(LiveWebSite.X))
    }

    @Test
    fun askingForMoreKeepsWhatIsAlreadyShown() {
        val reels = setOf(SiteTweak.InstagramReels)
        val suggestions = setOf(SiteTweak.InstagramSuggested)
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 0, tweaks = reels)
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 1_000, tweaks = suggestions)
        assertEquals(reels + suggestions, ShowForNow.on(LiveWebSite.Instagram)?.tweaks)
        // Once the minutes are over, what was shown before does not come back with the next wish.
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 60 * 60_000L, tweaks = suggestions)
        assertEquals(suggestions, ShowForNow.on(LiveWebSite.Instagram)?.tweaks)
        // Everything is everything, whatever is asked for on top of it.
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 60 * 60_000L)
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 60 * 60_000L + 1, tweaks = reels)
        assertNull(ShowForNow.on(LiveWebSite.Instagram)?.tweaks)
        assertTrue(LiveWebSite.Instagram in ShowForNow.state.value)
    }

    @Test
    fun oneSiteAtATime() {
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 0, tweaks = setOf(SiteTweak.InstagramReels))
        assertNull(ShowForNow.on(LiveWebSite.X))
        assertEquals(setOf(SiteTweak.InstagramReels), ShowForNow.on(LiveWebSite.Instagram)?.tweaks)
        ShowForNow.end(LiveWebSite.Instagram)
        assertTrue(ShowForNow.state.value.isEmpty())
    }
}
