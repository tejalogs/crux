package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPolicyTest {
    private fun paragraph(words: Int): String = "<p>" + List(words) { "word$it" }.joinToString(" ") + "</p>"

    @Test
    fun body599WordsIsNotTheFullArticle() {
        assertNull(ReaderPolicy.fullFeedBody(paragraph(599), null))
    }

    @Test
    fun body600WordsIsTheFullArticle() {
        val body = ReaderPolicy.fullFeedBody(paragraph(600), null)
        assertNotNull(body)
        assertEquals(600, countWordsInHtml(body))
    }

    @Test
    fun nullAndBlankBodiesGiveNull() {
        assertNull(ReaderPolicy.fullFeedBody(null, null))
        assertNull(ReaderPolicy.fullFeedBody("  ", ""))
    }

    @Test
    fun scriptStyleNoscriptAndIframeAreRemoved() {
        val html =
            paragraph(650) +
                "<script>alert('x')</script><style>p{color:red}</style>" +
                "<noscript>turn on js</noscript><iframe src=\"https://example.com/embed\"></iframe>"
        val body = ReaderPolicy.fullFeedBody(html, null).orEmpty()
        assertFalse(body.contains("script", ignoreCase = true))
        assertFalse(body.contains("<style", ignoreCase = true))
        assertFalse(body.contains("noscript", ignoreCase = true))
        assertFalse(body.contains("iframe", ignoreCase = true))
        assertTrue(body.contains("word649"))
    }

    @Test
    fun takesTheLongerOfTheTwoBodies() {
        val short = paragraph(700)
        val long = paragraph(900)
        assertEquals(900, countWordsInHtml(ReaderPolicy.fullFeedBody(short, long)))
        assertEquals(900, countWordsInHtml(ReaderPolicy.fullFeedBody(long, short)))
    }

    @Test
    fun aShortFallbackDoesNotHideALongCachedSummary() {
        assertEquals(800, countWordsInHtml(ReaderPolicy.fullFeedBody(paragraph(50), paragraph(800))))
    }

    private val hackerNews = FeedDepthProfile(isCuratedDiscussion = true, minRefreshMs = 30L * 60_000L)

    @Test
    fun recentSyncOfRateLimitedFeedIsSkipped() {
        val now = 10_000_000L
        assertTrue(ReaderPolicy.shouldSkipSync(hackerNews, now - 29 * 60_000L, null, now))
    }

    @Test
    fun syncAfterTheWindowIsAllowed() {
        val now = 10_000_000L
        assertFalse(ReaderPolicy.shouldSkipSync(hackerNews, now - 30 * 60_000L, null, now))
        assertFalse(ReaderPolicy.shouldSkipSync(hackerNews, now - 31 * 60_000L, null, now))
    }

    @Test
    fun errorStateAllowsARetry() {
        val now = 10_000_000L
        assertFalse(ReaderPolicy.shouldSkipSync(hackerNews, now - 60_000L, "timeout", now))
    }

    @Test
    fun neverSyncedFeedIsNotSkipped() {
        assertFalse(ReaderPolicy.shouldSkipSync(hackerNews, 0L, null, 10_000_000L))
    }

    @Test
    fun feedsWithoutAMinimumRefreshAreNeverSkipped() {
        val now = 10_000_000L
        assertFalse(ReaderPolicy.shouldSkipSync(null, now - 1_000L, null, now))
        assertFalse(ReaderPolicy.shouldSkipSync(FeedDepthProfile(isLongForm = true), now - 1_000L, null, now))
    }

    @Test
    fun clockMovedBackwardsDoesNotBlockSyncing() {
        val now = 10_000_000L
        assertFalse(ReaderPolicy.shouldSkipSync(hackerNews, now + 60_000L, null, now))
    }
}
