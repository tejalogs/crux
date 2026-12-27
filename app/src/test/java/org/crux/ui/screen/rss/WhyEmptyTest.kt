package org.crux.ui.screen.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.crux.rss.RssArticle
import org.crux.rss.RssFeedDisplayMode

class WhyEmptyTest {
    private fun why(
        hasFeeds: Boolean = true,
        isSearching: Boolean = false,
        unreadOnly: Boolean = false,
        isSyncing: Boolean = false,
        feedFailed: Boolean = false,
    ) = whyEmpty(hasFeeds, isSearching, unreadOnly, isSyncing, feedFailed)

    @Test
    fun `without feeds nothing else matters`() {
        assertEquals(EmptyFeed.NoFeeds, why(hasFeeds = false, isSearching = true, isSyncing = true))
    }

    @Test
    fun `a search without a result says so, also while feeds are fetched`() {
        assertEquals(EmptyFeed.NothingFound, why(isSearching = true, unreadOnly = true, isSyncing = true))
    }

    @Test
    fun `everything read is good news, not an error`() {
        assertEquals(EmptyFeed.AllRead, why(unreadOnly = true, isSyncing = true, feedFailed = true))
    }

    @Test
    fun `an error waits until the feed was tried again`() {
        assertEquals(EmptyFeed.Loading, why(isSyncing = true, feedFailed = true))
        assertEquals(EmptyFeed.FeedFailed, why(feedFailed = true))
        assertEquals(EmptyFeed.NoStories, why())
    }

    @Test
    fun `a search looks at title, text, source and author and forgives capitals`() {
        val story = story(RssFeedDisplayMode.FULL_CONTENT)
        listOf("", "  ", "SEEDS", " lends ", "field", "ada").forEach { assertTrue(it, story.matches(it)) }
        assertFalse(story.matches("volcano"))
    }

    @Test
    fun `a story opens the way its feed is set`() {
        assertNull(readerRouteFor(story(RssFeedDisplayMode.OPEN_IN_BROWSER)))
        assertEquals("<p>Body</p>", readerRouteFor(story(RssFeedDisplayMode.DESCRIPTION_ONLY))?.descriptionHtml)
        val full = readerRouteFor(story(RssFeedDisplayMode.FULL_CONTENT))
        assertNull(full?.descriptionHtml)
        assertEquals("<p>Body</p>", full?.fallbackHtml)
    }

    @Test
    fun `a bookmark carries the author, or the feed when nobody signed`() {
        val signed = story(RssFeedDisplayMode.FULL_CONTENT)
        assertEquals("Ada Sample", bookmarkOf(signed).authorName)
        assertEquals("Field Notes", bookmarkOf(signed.copy(author = " ")).authorName)
        assertEquals(signed.link, bookmarkOf(signed).id)
    }

    private fun story(mode: RssFeedDisplayMode) =
        RssArticle(
            id = "a",
            feedId = 1,
            feedTitle = "Field Notes",
            feedIconUrl = null,
            feedDisplayMode = mode,
            title = "A library of seeds",
            link = "https://example.org/a",
            author = "Ada Sample",
            summaryHtml = "<p>Body</p>",
            snippet = "It lends them out.",
        )
}
