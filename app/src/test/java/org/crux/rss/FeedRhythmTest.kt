package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRhythmTest {
    private val now = 1_800_000_000_000L

    private fun daysAgo(vararg days: Double) = days.map { now - (it * MS_PER_DAY).toLong() }

    @Test
    fun `an essay of a monthly feed is offered after ten days, a post of a busy one not after four`() {
        val monthly = feedRhythmOf(daysAgo(10.0, 40.0, 70.0, 101.0))
        val busy = feedRhythmOf((0..60).map { now - (it * 0.05 * MS_PER_DAY).toLong() })
        assertEquals(21.0, monthly.windowDays, 0.01)
        assertEquals(3.0, busy.windowDays, 0.01)
        assertTrue(monthly.windowDays > 10 && busy.windowDays < 4)
    }

    @Test
    fun `one very old item does not make a busy feed look slow`() {
        val rhythm = feedRhythmOf(daysAgo(0.1, 0.2, 0.3, 0.4, 0.5, 900.0))
        assertEquals(0.1, rhythm.gapDays!!, 0.01)
    }

    @Test
    fun `a magazine that posts a whole issue at once is as slow as its issues`() {
        val issues = daysAgo(1.0, 1.01, 1.02, 1.03, 31.0, 31.01, 31.02, 61.0, 61.01, 61.02, 91.0, 91.01)
        assertEquals(30.0, feedRhythmOf(issues).gapDays!!, 0.1)
    }

    @Test
    fun `too few dates say nothing`() {
        assertNull(feedRhythmOf(daysAgo(1.0, 5.0)).gapDays)
        assertNull(feedRhythmOf(listOf(0L, 0L, 0L, now)).gapDays)
        assertEquals(FeedRhythm.UNKNOWN_WINDOW_DAYS, FeedRhythm().windowDays, 0.0)
        assertEquals(0.0, FeedRhythm().rareness, 0.0)
    }

    @Test
    fun `freshness halves after a time that fits the feed`() {
        assertEquals(0.5, FeedRhythm(0.05).freshness(1.0), 0.001)
        assertEquals(0.5, FeedRhythm(2.0).freshness(3.0), 0.001)
        assertEquals(0.5, FeedRhythm(30.0).freshness(7.0), 0.001)
        assertEquals("a date in the future is as fresh as now", 1.0, FeedRhythm(1.0).freshness(-3.0), 0.001)
    }

    @Test
    fun `rareness grows to one at a post a week`() {
        assertEquals(0.0, FeedRhythm(0.0).rareness, 0.001)
        assertEquals(1.0 / 3.0, FeedRhythm(1.0).rareness, 0.001)
        assertEquals(1.0, FeedRhythm(7.0).rareness, 0.001)
        assertEquals(1.0, FeedRhythm(90.0).rareness, 0.001)
    }
}
