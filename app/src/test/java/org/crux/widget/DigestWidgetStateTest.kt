package org.crux.widget

import org.crux.rss.RssArticle
import org.crux.rss.RssFeedDisplayMode
import org.crux.ui.screen.rss.DigestDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestWidgetStateTest {
    private fun article(
        id: String,
        isRead: Boolean = false,
        title: String = "Title $id",
    ) = RssArticle(
        id = id, feedId = 1, feedTitle = "Field Notes", feedIconUrl = null, feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        title = title, link = "https://example.org/$id", isRead = isRead,
    )

    private fun state(
        day: DigestDay?,
        articles: List<RssArticle>,
        isLocked: Boolean = false,
        hasFeeds: Boolean = true,
    ) = digestWidgetState(isLocked, hasFeeds, day, DAY, articles)

    private fun DigestWidgetState.ids() = (this as DigestWidgetState.Stories).stories.map { it.id }

    @Test
    fun `it shows the first picks in the order of the list`() {
        val state = state(dayOf("c", "a", "d", "b", day = DAY), listOf("a", "b", "c", "d").map { article(it) })
        assertEquals(listOf("c", "a", "d"), state.ids())
        assertEquals(WidgetStory("c", "Title c", "Field Notes"), (state as DigestWidgetState.Stories).stories.first())
    }

    @Test
    fun `a story that was read leaves and the next pick moves up`() {
        val articles = listOf(article("a", isRead = true), article("b"), article("c"), article("d"))
        assertEquals(listOf("b", "c", "d"), state(dayOf("a", "b", "c", "d", day = DAY), articles).ids())
    }

    @Test
    fun `when all are read the day is over`() {
        assertEquals(DigestWidgetState.AllRead, state(dayOf("a", day = DAY), listOf(article("a", isRead = true))))
    }

    @Test
    fun `yesterdays picks are not todays`() {
        assertEquals(DigestWidgetState.NotPickedYet, state(dayOf("a", day = DAY - 1), listOf(article("a"))))
        assertEquals(DigestWidgetState.NotPickedYet, state(null, listOf(article("a"))))
    }

    @Test
    fun `a day without picks or whose stories are gone says that nothing was picked`() {
        assertEquals(DigestWidgetState.NothingPicked, state(dayOf(day = DAY), listOf(article("a"))))
        assertEquals(DigestWidgetState.NothingPicked, state(dayOf("gone", day = DAY), emptyList()))
    }

    @Test
    fun `after the quiet update of the morning nothing is waited for any more`() {
        val yesterdays = dayOf("a", day = DAY - 1)
        assertEquals(DigestWidgetState.NothingPicked, digestWidgetState(false, true, yesterdays, DAY, emptyList(), wasLookedAt = true))
        assertEquals(DigestWidgetState.NoFeeds, digestWidgetState(false, false, null, DAY, emptyList(), wasLookedAt = true))
    }

    @Test
    fun `without feeds it says so`() {
        assertEquals(DigestWidgetState.NoFeeds, state(null, emptyList(), hasFeeds = false))
    }

    @Test
    fun `the lock comes before everything else`() {
        assertEquals(DigestWidgetState.Locked, state(dayOf("a", day = DAY), listOf(article("a")), isLocked = true))
        assertEquals(DigestWidgetState.Locked, state(null, emptyList(), isLocked = true, hasFeeds = false))
    }

    @Test
    fun `a title is never empty and never endless`() {
        val articles = listOf(article("a", title = " "), article("b", title = "x".repeat(5_000)))
        val stories = (state(dayOf("a", "b", day = DAY), articles) as DigestWidgetState.Stories).stories
        assertEquals("Field Notes", stories[0].title)
        assertTrue(stories[1].title.length <= 200)
    }

    private companion object {
        const val DAY = 20_261_227L
    }
}
