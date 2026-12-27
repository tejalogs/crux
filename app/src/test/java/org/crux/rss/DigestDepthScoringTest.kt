package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestDepthScoringTest {
    private val tolerance = 0.002

    private val hnUrl = "https://news.ycombinator.com/item?id=1"
    private val lobstersUrl = "https://lobste.rs/s/abc123"

    private fun article(
        id: String,
        link: String,
        feedId: Long = 1L,
        publishedAt: Long = 0L,
        commentsUrl: String? = null,
        commentCount: Int? = null,
        score: Int? = null,
        wordCount: Int? = null,
    ) = RssArticle(
        id = id,
        feedId = feedId,
        feedTitle = "Feed $feedId",
        feedIconUrl = null,
        feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        title = id,
        link = link,
        publishedAt = publishedAt,
        commentsUrl = commentsUrl,
        commentCount = commentCount,
        score = score,
        wordCount = wordCount,
    )

    private fun score(
        words: Int?,
        gapDays: Double?,
        ageDays: Double,
        isLongForm: Boolean = false,
        discussion: Double = 0.0,
        type: ArticleType = ArticleType.ARTICLE,
    ): Double {
        val depth = DigestDepthScoring.depth(DigestDepthScoring.lengthScore(words, isLongForm), discussion)
        return DigestDepthScoring.storyScore(type, depth, FeedRhythm(gapDays), ageDays)
    }

    @Test
    fun `worked examples stand in the order a reader would choose`() {
        val hnBest = DigestDepthScoring.discussionScore(hnUrl, 344, 1057, isCuratedDiscussionFeed = true)
        val order =
            mapOf(
                "monthly essay, ten days old" to score(3_000, gapDays = 30.0, ageDays = 10.0),
                "much discussed, a day old" to score(null, gapDays = 0.05, ageDays = 1.0, discussion = hnBest),
                "bare link, an hour old" to score(null, gapDays = 0.05, ageDays = 0.04),
                "podcast page of a weekly feed" to score(800, gapDays = 7.0, ageDays = 1.0, type = ArticleType.ROUND_UP_OR_AUDIO),
                "best kettles" to score(2_000, gapDays = 0.05, ageDays = 0.1, type = ArticleType.SHOPPING),
            )
        assertEquals(order.keys.toList(), order.entries.sortedByDescending { it.value }.map { it.key })
        assertTrue("the first three are worth offering", order.values.take(3).all { it >= RssDigestRanker.SCORE_FLOOR })
        assertTrue("the last two are not", order.values.drop(3).none { it >= RssDigestRanker.SCORE_FLOOR })
    }

    @Test
    fun `longer is better only up to a point`() {
        fun length(words: Int?) = DigestDepthScoring.lengthScore(words, isLongFormFeed = false)
        assertEquals(0.1, length(20), 1e-9)
        assertEquals(0.1, length(150), 1e-9)
        assertEquals(0.4, length(375), 1e-9)
        assertEquals(0.7, length(600), 1e-9)
        assertEquals(1.0, length(1_000), 1e-9)
        assertEquals(1.0, length(4_000), 1e-9)
        assertEquals(0.75, length(8_000), 1e-9)
        assertEquals(0.5, length(16_000), 1e-9)
        assertTrue(length(16_000) < length(2_000))
        assertEquals(0.5, length(null), 1e-9)
        assertEquals(0.6, DigestDepthScoring.lengthScore(null, isLongFormFeed = true), 1e-9)
    }

    @Test
    fun `a teaser of twenty-five words counts as unknown length`() {
        val teasers = listOf(25, 27, 26, 29).mapIndexed { i, w -> article("t$i", "https://a.com/$i", feedId = 1, wordCount = w) }
        val notes = listOf(40, 110, 220, 877, 58).mapIndexed { i, w -> article("n$i", "https://b.com/$i", feedId = 2, wordCount = w) }
        assertEquals(setOf(1L), DigestDepthScoring.teaserFeeds(teasers + notes))
        assertNull(DigestDepthScoring.wordsOfWholePiece(teasers.first(), isTeaserFeed = true))
        assertEquals("a short note is short", 40, DigestDepthScoring.wordsOfWholePiece(notes.first(), isTeaserFeed = false))
        val readInFull = teasers.first().copy(wordCount = 580, cachedFullHtml = "")
        assertEquals("the page was read in full", 580, DigestDepthScoring.wordsOfWholePiece(readInFull, isTeaserFeed = true))
        assertTrue("two short texts do not show that a feed carries whole ones", DigestDepthScoring.isTeaserFeed(listOf(20, 20)))
        assertFalse(DigestDepthScoring.isTeaserFeed(listOf(20, 700)))
        assertFalse(DigestDepthScoring.isTeaserFeed(emptyList()))
        assertEquals(setOf(2L), DigestDepthScoring.feedsWithWholeTexts(teasers + notes + readInFull.copy(wordCount = 900)))
    }

    @Test
    fun discussionScoreIsZeroWithoutKnownSiteOrCountsOnPlainFeeds() {
        assertEquals(0.0, DigestDepthScoring.discussionScore(null, 500, 500, true), 1e-9)
        assertEquals(0.0, DigestDepthScoring.discussionScore("https://example.com/c", 500, 500, true), 1e-9)
        assertEquals(0.0, DigestDepthScoring.discussionScore(hnUrl, null, null, false), 1e-9)
    }

    @Test
    fun lobstersUsesItsOwnSaturation() {
        assertEquals(1.0, DigestDepthScoring.discussionScore(lobstersUrl, 60, 100, false), 1e-9)
    }

    @Test
    fun normalizeLinkTreatsVariantsAsTheSameStory() {
        val variants =
            listOf(
                "https://example.com/post",
                "http://www.Example.com/post/",
                "https://example.com/post#comments",
                "https://example.com/post?utm_source=a&utm_medium=b&ref=hn&source=rss",
            )
        assertEquals(1, variants.map(DigestDepthScoring::normalizeLink).distinct().size)
        assertFalse(
            DigestDepthScoring.normalizeLink("https://example.com/post?id=1") ==
                DigestDepthScoring.normalizeLink("https://example.com/post?id=2"),
        )
    }

    @Test
    fun dedupeMergesRawAndBestHnCopiesAndKeepsTheCommentedOne() {
        val raw = article("raw", "https://www.example.com/post/?utm_source=hn", feedId = 1, publishedAt = 200, score = 50)
        val best =
            article(
                "best", "https://example.com/post", feedId = 2, publishedAt = 100,
                commentsUrl = hnUrl, commentCount = 344,
            )
        val other = article("other", "https://example.com/else", feedId = 3)

        val result = DigestDepthScoring.dedupeByLink(listOf(raw, best, other))

        assertEquals(listOf("best", "other"), result.map { it.id })
        val merged = result.first()
        assertEquals(hnUrl, merged.commentsUrl)
        assertEquals(344, merged.commentCount)
        assertEquals(50, merged.score)
        assertNull(result.last().commentCount)
    }

    @Test
    fun dedupeTieBreaksOnCommentsUrlThenWordsThenNewest() {
        val withUrl = article("withUrl", "https://a.com/x", commentsUrl = lobstersUrl)
        val plain = article("plain", "https://a.com/x", wordCount = 9000, publishedAt = 9)
        assertEquals("withUrl", DigestDepthScoring.dedupeByLink(listOf(plain, withUrl)).single().id)

        val longer = article("longer", "https://b.com/x", wordCount = 2000)
        val shorter = article("shorter", "https://b.com/x", wordCount = 100, publishedAt = 9)
        assertEquals("longer", DigestDepthScoring.dedupeByLink(listOf(shorter, longer)).single().id)

        val newer = article("newer", "https://c.com/x", publishedAt = 9)
        val older = article("older", "https://c.com/x", publishedAt = 1)
        assertEquals("newer", DigestDepthScoring.dedupeByLink(listOf(older, newer)).single().id)
    }

    @Test
    fun dismissingEitherCopyDropsTheWholeGroup() {
        val a = article("a", "https://example.com/post")
        val b = article("b", "https://www.example.com/post/", commentCount = 9)
        val c = article("c", "https://example.com/keep")

        assertEquals(listOf("c"), DigestDepthScoring.dedupeByLink(listOf(a, b, c), setOf("a")).map { it.id })
        assertEquals(listOf("c"), DigestDepthScoring.dedupeByLink(listOf(a, b, c), setOf("b")).map { it.id })
    }

    @Test
    fun inferredLongFormNeedsAtLeastThreeKnownArticles() {
        fun feed(vararg counts: Int?) =
            counts.mapIndexed { i, w -> article("a$i", "https://x.com/$i", feedId = 1, wordCount = w) }

        assertTrue(1L in DigestDepthScoring.inferLongFormFeeds(feed(1600, 2000, 1500)))
        assertFalse(1L in DigestDepthScoring.inferLongFormFeeds(feed(5000, 6000)))
        assertFalse(1L in DigestDepthScoring.inferLongFormFeeds(feed(5000, 6000, null, null)))
        assertFalse(1L in DigestDepthScoring.inferLongFormFeeds(feed(300, 400, 5000)))
        assertTrue(1L in DigestDepthScoring.inferLongFormFeeds(feed(1000, 1500, 1500, 2000)))
    }
}
