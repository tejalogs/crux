package org.crux.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestWidgetSizeTest {
    @Test
    fun `a taller widget shows more stories and never more than three`() {
        assertEquals(WidgetFill(stories = 1), fillFor(heightFor(1, 1f), 1f))
        assertEquals(1, fillFor(heightFor(2, 1f) - 1, 1f).stories)
        assertEquals(2, fillFor(heightFor(2, 1f), 1f).stories)
        assertEquals(3, fillFor(heightFor(3, 1f), 1f).stories)
        assertEquals(3, fillFor(2_000f, 1f).stories)
    }

    @Test
    fun `a low widget keeps the story and drops the title row first`() {
        assertEquals(LOW_FILL, fillFor(heightFor(1, 1f) - 1, 1f))
        assertEquals(LEAST_FILL, fillFor(60f, 1f))
    }

    @Test
    fun `where the height is not known the way to the digest is there`() {
        assertEquals(WidgetFill(stories = 1), fillFor(USUAL_HEIGHT, 1f))
        assertEquals("large text goes first", false, fillFor(USUAL_HEIGHT, 2f).hasTitleRow)
    }

    @Test
    fun `the lowest widget has fewer lines when the text is large`() {
        assertEquals(listOf(4, 4, 3), listOf(1f, 1.5f, 2f).map(::leastNoteLines))
    }

    @Test
    fun `large text needs more room`() {
        val height = heightFor(2, 1f)
        assertEquals(1, fillFor(height, 1.5f).stories)
        assertTrue(heightFor(1, 2f) > heightFor(1, 1f))
    }

    @Test
    fun `every row is high enough for a finger`() {
        val row = heightFor(2, 0.85f) - heightFor(1, 0.85f)
        assertTrue(row >= 48f)
    }
}
