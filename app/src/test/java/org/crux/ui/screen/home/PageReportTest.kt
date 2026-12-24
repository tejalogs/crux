package org.crux.ui.screen.home

import android.content.Context
import org.crux.ui.screen.home.calm.DayLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** The numbers a page sends about itself, and what the app keeps of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class PageReportTest {
    private val token = "t0k3n"
    private val dayLog =
        DayLog(RuntimeEnvironment.getApplication().getSharedPreferences("report-test", Context.MODE_PRIVATE)) {
            LocalDateTime.of(2026, 12, 24, 20, 0)
        }
    private val tracker = PageReportTracker(LiveWebSite.X, dayLog)

    private fun stats(numbers: String) = bridgeStatsPrefix(token) + ":" + numbers

    @Test
    fun aStatsMessageIsReadAndAnythingElseIsNot() {
        assertEquals(PageStats(3, 7, 21, 1, caughtUp = true), parsePageStatsMessage(stats("3,7,21,1,1"), token))
        listOf("", "1,2,3", "1,2,3,4,2", "-1,0,0,0,0", "a,0,0,0,0", "1,2,3,4,0,9", "999999999,0,0,0,0").forEach {
            assertNull(it, parsePageStatsMessage(stats(it), token))
        }
        assertNull("another page's token", parsePageStatsMessage(stats("3,7,21,1,1"), "other"))
        assertNull(parsePageStatsMessage(null, token))
    }

    @Test
    fun totalsFromThePageAreAddedToTheDayOnlyOnce() {
        assertTrue(tracker.onMessage(stats("2,1,10,0,0"), token))
        assertTrue(tracker.onMessage(stats("3,1,14,1,0"), token))
        assertEquals(PageReport(adsHidden = 3, extrasHidden = 1, postsSeen = 14, swipesStopped = 1), tracker.report.value)
        val day = dayLog.today(LiveWebSite.X)
        assertEquals(3, day.adsRemoved)
        assertEquals(1, day.hidden)
        assertEquals(14, day.posts)
        assertEquals(1, day.swipesStopped)
    }

    @Test
    fun adsTakenOutOfTheDataAddUpAnswerByAnswer() {
        assertTrue(tracker.onMessage(bridgeAdsRemovedPrefix(token) + ":2", token))
        assertTrue(tracker.onMessage(bridgeAdsRemovedPrefix(token) + ":3", token))
        assertTrue(tracker.onMessage(stats("1,0,0,0,0"), token))
        assertEquals(5, tracker.report.value.adsRemoved)
        assertEquals(6, tracker.report.value.ads)
        assertEquals(6, dayLog.today(LiveWebSite.X).adsRemoved)
        assertFalse("nonsense is left for others to read", tracker.onMessage(bridgeAdsRemovedPrefix(token) + ":0", token))
        assertFalse(tracker.onMessage("hello", token))
    }

    @Test
    fun aNewPageStartsAtZeroAndTheDayKeepsItsTotals() {
        tracker.onMessage(stats("2,1,10,0,1"), token)
        tracker.onRequestStopped()
        assertTrue(tracker.report.value.caughtUp)
        tracker.onPageStarted()
        assertEquals(PageReport(), tracker.report.value)
        tracker.onMessage(stats("1,0,4,0,0"), token)
        assertEquals(3, dayLog.today(LiveWebSite.X).adsRemoved)
        assertEquals(14, dayLog.today(LiveWebSite.X).posts)
    }
}
