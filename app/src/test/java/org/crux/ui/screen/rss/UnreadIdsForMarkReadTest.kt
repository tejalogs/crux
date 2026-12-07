package org.crux.ui.screen.rss

import org.crux.rss.RssArticle
import org.crux.rss.RssFeedDisplayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnreadIdsForMarkReadTest {
    private fun article(
        id: String,
        isRead: Boolean,
    ) = RssArticle(
        id = id,
        feedId = 1L,
        feedTitle = "Feed",
        feedIconUrl = null,
        feedDisplayMode = RssFeedDisplayMode.OPEN_IN_BROWSER,
        title = "T $id",
        link = "https://example.com/$id",
        isRead = isRead,
    )

    @Test
    fun returnsOnlyUnreadIdsInOrder() {
        val ids = unreadIdsForMarkRead(listOf(article("a", false), article("b", true), article("c", false)))
        assertEquals(listOf("a", "c"), ids)
    }

    @Test
    fun emptyWhenAllRead() {
        assertTrue(unreadIdsForMarkRead(listOf(article("a", true))).isEmpty())
    }
}

class ArticlesShownInViewTest {
    private fun article(id: String) =
        RssArticle(
            id = id,
            feedId = 1L,
            feedTitle = "Feed",
            feedIconUrl = null,
            feedDisplayMode = RssFeedDisplayMode.OPEN_IN_BROWSER,
            title = "T $id",
            link = "https://example.com/$id",
            isRead = false,
        )

    @Test
    fun digestPicksWinWhenDigestShownAndNonEmpty() {
        val shown = articlesShownInView(true, listOf(article("d")), listOf(article("a"), article("b")))
        assertEquals(listOf("d"), shown.map { it.id })
    }

    @Test
    fun emptyDigestFallsBackToDisplayedList() {
        val shown = articlesShownInView(true, emptyList(), listOf(article("a"), article("b")))
        assertEquals(listOf("a", "b"), shown.map { it.id })
    }

    @Test
    fun digestIgnoredWhenNotShown() {
        val shown = articlesShownInView(false, listOf(article("d")), listOf(article("a")))
        assertEquals(listOf("a"), shown.map { it.id })
    }
}
