package org.crux.ui.screen.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadDeeplyTest {
    private fun stay(
        seconds: Int,
        from: Float = 0f,
        to: Float = from,
    ) = (1..seconds).fold(ReadingStay()) { stay, second -> stay.oneSecondLater(from + (to - from) * second / seconds) }

    @Test
    fun `a short piece needs twenty seconds, a long one a third of its reading time`() {
        assertFalse(stay(19).isReadDeeply(words = 100))
        assertTrue(stay(20).isReadDeeply(words = 100))
        // 2,200 words take ten minutes.
        assertFalse(stay(209).isReadDeeply(words = 2_200))
        assertTrue(stay(210).isReadDeeply(words = 2_200))
    }

    @Test
    fun `scrolling most of the way counts sooner, but a flick to the end does not`() {
        assertTrue(stay(30, to = 0.75f).isReadDeeply(words = 2_200))
        assertFalse(stay(30, to = 0.6f).isReadDeeply(words = 2_200))
        assertFalse(stay(5, to = 1f).isReadDeeply(words = 2_200))
    }

    @Test
    fun `opening an article where it was left is not reading it`() {
        assertFalse(stay(30, from = 0.8f).isReadDeeply(words = 2_200))
        assertTrue(stay(30, from = 0.8f, to = 0.95f).isReadDeeply(words = 2_200))
    }

    @Test
    fun `scrolling back up takes nothing away`() {
        assertEquals(0.8f, stay(12, to = 0.8f).oneSecondLater(0.1f).furthest, 0.001f)
    }
}
