package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameStoryTest {
    private fun article(
        id: String,
        feedId: Long,
        title: String,
        snippet: String = "",
        hoursAgo: Long = 2,
    ) = RssArticle(
        id = id,
        feedId = feedId,
        feedTitle = "Feed $feedId",
        feedIconUrl = null,
        feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        title = title,
        link = "https://example.org/$id",
        snippet = snippet,
        publishedAt = 1_800_000_000_000L - hoursAgo * 3_600_000L,
    )

    private val harbour = article("a", 1, "Court bans night ferries in Westhaven harbour", "A court in Westhaven has banned ferries at night after complaints about noise.")
    private val sameElsewhere = article("b", 2, "Westhaven ferries banned at night by court", "Night ferries must stop, a court ruled, after residents complained about noise.", hoursAgo = 20)
    private val others =
        listOf(
            article("c", 3, "How rivers remember their old paths", "Old maps show where the water used to run."),
            article("d", 3, "A court for small quarrels", "Neighbours settle their arguments over tea."),
            article("e", 4, "Night trains return to the coast", "Sleepers run again from spring."),
        )
    private val matcher = StoryMatcher(others + harbour + sameElsewhere)

    @Test
    fun `two feeds on one event are one story`() {
        assertTrue(matcher.isSameEvent(harbour, sameElsewhere))
        assertTrue(matcher.isSameEvent(sameElsewhere, harbour))
    }

    @Test
    fun `a shared word or two is not one story`() =
        others.forEach { other ->
            assertFalse(other.title, matcher.isSameEvent(harbour, other))
            assertFalse(other.title, matcher.isSameEvent(sameElsewhere, other))
        }

    @Test
    fun `posts more than three days apart, or of one feed, are not one event`() {
        val late = sameElsewhere.copy(id = "late", publishedAt = harbour.publishedAt - 73L * 3_600_000L)
        val sameFeed = sameElsewhere.copy(id = "same", feedId = harbour.feedId)
        val wider = StoryMatcher(others + harbour + late + sameFeed)
        assertFalse(wider.isSameEvent(harbour, late))
        assertFalse(wider.isSameEvent(harbour, sameFeed))
    }

    @Test
    fun `parts of a series are found within one feed only`() {
        val first = article("s1", 1, "Mending an old boat: the hull", hoursAgo = 30)
        val second = article("s2", 1, "Mending an old boat: the mast")
        val elsewhere = article("s3", 2, "Mending an old boat: the mast")
        val series = StoryMatcher(listOf(first, second, elsewhere) + others)
        assertTrue(series.isSameSeries(first, second))
        assertFalse(series.isSameSeries(second, elsewhere))
        assertFalse(series.isSameSeries(first, others.first().copy(feedId = 1)))
    }

    @Test
    fun `forms of a word meet`() {
        assertEquals(1, listOf("ban", "bans", "banned", "banning").map(::stemOf).distinct().size)
        assertEquals(1, listOf("ferry", "ferries").map(::stemOf).distinct().size)
        assertEquals(1, listOf("glass", "glasses").map(::stemOf).distinct().size)
        listOf("red", "ring", "class").forEach { assertEquals(it, stemOf(it)) }
    }
}
