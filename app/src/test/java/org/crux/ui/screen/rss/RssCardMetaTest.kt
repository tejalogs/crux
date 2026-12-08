package org.crux.ui.screen.rss

import org.crux.rss.RssArticle
import org.crux.rss.RssFeedDisplayMode
import org.crux.ui.screen.home.MAX_SAVED_HTML_CHARS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RssCardMetaTest {
    private fun article(
        wordCount: Int? = null,
        commentsUrl: String? = null,
        commentCount: Int? = null,
        cachedFullHtml: String? = null,
        summaryHtml: String? = null,
    ) = RssArticle(
        id = "1",
        feedId = 1L,
        feedTitle = "Feed",
        feedIconUrl = null,
        feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        title = "T",
        link = "https://example.com/a",
        summaryHtml = summaryHtml,
        cachedFullHtml = cachedFullHtml,
        commentsUrl = commentsUrl,
        commentCount = commentCount,
        wordCount = wordCount,
    )

    @Test
    fun noMinutesUnderSixHundredWords() {
        assertNull(cardDepthMeta(article(wordCount = 599)).readingMinutes)
        assertNull(cardDepthMeta(article(wordCount = null)).readingMinutes)
    }

    @Test
    fun minutesFromSixHundredWords() {
        assertEquals(3, cardDepthMeta(article(wordCount = 600)).readingMinutes)
        assertEquals(10, cardDepthMeta(article(wordCount = 2200)).readingMinutes)
    }

    @Test
    fun hackerNewsCommentCountAndUrlKept() {
        val url = "https://news.ycombinator.com/item?id=42"
        val meta = cardDepthMeta(article(commentsUrl = url, commentCount = 120))
        assertEquals(120, meta.commentCount)
        assertEquals(url, meta.discussionUrl)
    }

    @Test
    fun lobstersUrlWithoutCountHasNoCount() {
        val url = "https://lobste.rs/s/abc123/some_story"
        val meta = cardDepthMeta(article(commentsUrl = url, commentCount = null))
        assertNull(meta.commentCount)
        assertEquals(url, meta.discussionUrl)
    }

    @Test
    fun quantaRespondLinkNeverCountsEvenAtZero() {
        val meta = cardDepthMeta(article(commentsUrl = "https://www.quantamagazine.org/some-story/#respond", commentCount = 0))
        assertNull(meta.commentCount)
        assertNull(meta.discussionUrl)
    }

    @Test
    fun otherSiteDiscussionUrlRejected() {
        assertNull(cardDepthMeta(article(commentsUrl = "https://example.com/item?id=1", commentCount = 5)).discussionUrl)
        assertNull(cardDepthMeta(article(commentsUrl = null)).discussionUrl)
    }

    @Test
    fun emptyWhenNothingKnown() {
        assertTrue(cardDepthMeta(article()).isEmpty)
    }

    @Test
    fun savedHtmlPrefersCachedFullHtml() {
        val a = article(cachedFullHtml = "<p>full</p>", summaryHtml = "<p>sum</p>", wordCount = 900)
        assertEquals("<p>full</p>", savedHtmlFor(a))
    }

    @Test
    fun savedHtmlUsesSummaryOnlyWhenItIsTheWholePiece() {
        assertEquals("<p>body</p>", savedHtmlFor(article(summaryHtml = "<p>body</p>", wordCount = 600)))
        assertNull(savedHtmlFor(article(summaryHtml = "<p>dek</p>", wordCount = 599)))
        assertNull(savedHtmlFor(article(summaryHtml = "<p>dek</p>", wordCount = null)))
    }

    @Test
    fun savedHtmlNullWhenBlank() {
        assertNull(savedHtmlFor(article(cachedFullHtml = "  ")))
    }

    @Test
    fun savedHtmlCapped() {
        val atCap = "a".repeat(MAX_SAVED_HTML_CHARS)
        val overCap = "a".repeat(MAX_SAVED_HTML_CHARS + 1)
        assertEquals(atCap, savedHtmlFor(article(cachedFullHtml = atCap)))
        assertNull(savedHtmlFor(article(cachedFullHtml = overCap)))
    }
}
