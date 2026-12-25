package org.crux.ui.screen.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoryCardTextTest {
    @Test
    fun `a reason that only repeats the source or the time is left out`() {
        assertNull(reasonWorthSaying("Fresh today \u00b7 Field Notes", "Field Notes"))
        assertNull(reasonWorthSaying("Balanced pick \u00b7 Field Notes", "Field Notes"))
        assertNull(reasonWorthSaying("", "Field Notes"))
        assertNull(reasonWorthSaying(null, "Field Notes"))
    }

    @Test
    fun `the source and the minutes are not said twice`() {
        assertEquals("Long read", reasonWorthSaying("Long read \u00b7 6 min \u00b7 Field Notes", "Field Notes"))
        assertEquals("Long-form", reasonWorthSaying("Long-form \u00b7 Field Notes", "Field Notes"))
        assertEquals("Explore", reasonWorthSaying("Explore \u00b7 Field Notes", "Field Notes"))
    }

    @Test
    fun `a real reason stays whole`() {
        assertEquals("Matches your interest in maps, rivers", reasonWorthSaying("Matches your interest in maps, rivers", "Field Notes"))
        assertEquals("Because you read Field Notes", reasonWorthSaying("Because you read Field Notes", "Field Notes"))
        assertEquals(
            "Well discussed \u00b7 212 comments on Hacker News",
            reasonWorthSaying("Well discussed \u00b7 212 comments on Hacker News", "Hacker News"),
        )
    }

    @Test
    fun `a source with a dot in its name is still recognised`() {
        assertEquals("Long read", reasonWorthSaying("Long read \u00b7 8 min \u00b7 Maps \u00b7 Weekly", "Maps \u00b7 Weekly"))
    }

    @Test
    fun `the line under a story keeps its facts together and leaves out what is unknown`() {
        assertEquals("Field Notes \u00b7 1\u00a0hr.\u00a0ago \u00b7 6\u00a0min\u00a0read", sourceLine("Field Notes", "1 hr. ago", "6 min read"))
        assertEquals("Field Notes", sourceLine("Field Notes", "", null))
        assertEquals("1\u00a0hr.\u00a0ago", sourceLine(" ", "1 hr. ago"))
    }

    @Test
    fun `a very long source leaves room for the rest`() {
        val line = sourceLine("The Quarterly Review of Unusually Long Publication Names", "1 hr. ago")
        assertEquals("The Quarterly Review of Unusual\u2026 \u00b7 1\u00a0hr.\u00a0ago", line)
    }

    @Test
    fun `the end of a list says how it stands`() {
        assertEquals(FeedEnd.AllRead(3), feedEnd(shown = 3, read = 3))
        assertEquals(FeedEnd.SomeRead(read = 1, shown = 3), feedEnd(shown = 3, read = 1))
        assertEquals(FeedEnd.NoneRead, feedEnd(shown = 3, read = 0))
        assertNull(feedEnd(shown = 0, read = 0))
    }
}
