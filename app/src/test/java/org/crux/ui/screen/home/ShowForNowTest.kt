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
    fun oneSiteAtATime() {
        ShowForNow.start(LiveWebSite.Instagram, nowMs = 0, tweaks = setOf(SiteTweak.InstagramReels))
        assertNull(ShowForNow.on(LiveWebSite.X))
        assertEquals(setOf(SiteTweak.InstagramReels), ShowForNow.on(LiveWebSite.Instagram)?.tweaks)
        ShowForNow.end(LiveWebSite.Instagram)
        assertTrue(ShowForNow.state.value.isEmpty())
    }
}
