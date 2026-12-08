package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestDepthScoringTest {
    private val tolerance = 0.002
    private val base = 0.70 * 0.5

    private val hnUrl = "https://news.ycombinator.com/item?id=1"
    private val lobstersUrl = "https://lobste.rs/s/abc123"

    private fun total(
        ageHours: Double,
        slow: Boolean,
        length: Double,
        discussion: Double,
    ): Double =
        base + DigestDepthScoring.recencyBoost(ageHours, slow) + DigestDepthScoring.depthPrior(length, discussion)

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

    @Test
    fun workedExampleA_arsNewsFastFeed() {
        val l = DigestDepthScoring.lengthScore(450, isLongFormFeed = false)
        assertEquals(0.151, DigestDepthScoring.recencyBoost(2.0, false), tolerance)
        assertEquals(0.05, l, tolerance)
        assertEquals(0.010, DigestDepthScoring.depthPrior(l, 0.0), tolerance)
        assertEquals(0.512, total(2.0, false, l, 0.0), tolerance)
    }

    @Test
    fun workedExampleB_hnBest() {
        val c = DigestDepthScoring.discussionScore(hnUrl, 344, 1057, isCuratedDiscussionFeed = true)
        assertEquals(1.0, c, tolerance)
        assertEquals(0.125, DigestDepthScoring.recencyBoost(30.0, true), tolerance)
        assertEquals(0.200, DigestDepthScoring.depthPrior(0.0, c), tolerance)
        assertEquals(0.675, total(30.0, true, 0.0, c), tolerance)
    }

    @Test
    fun workedExampleC_noemaEssay() {
        val l = DigestDepthScoring.lengthScore(5000, isLongFormFeed = true)
        assertEquals(1.0, l, tolerance)
        assertEquals(0.086, DigestDepthScoring.recencyBoost(74.0, true), tolerance)
        assertEquals(0.200, DigestDepthScoring.depthPrior(l, 0.0), tolerance)
        assertEquals(0.636, total(74.0, true, l, 0.0), tolerance)
    }

    @Test
    fun workedExampleF_hnMidList() {
        val c = DigestDepthScoring.discussionScore(hnUrl, 73, 246, isCuratedDiscussionFeed = true)
        assertEquals(0.767, c, tolerance)
        assertEquals(0.127, DigestDepthScoring.recencyBoost(28.0, true), tolerance)
        assertEquals(0.153, DigestDepthScoring.depthPrior(0.0, c), tolerance)
        assertEquals(0.630, total(28.0, true, 0.0, c), tolerance)
    }

    @Test
    fun workedExampleE_aeonDekOnlyLongFormFeed() {
        val l = DigestDepthScoring.lengthScore(null, isLongFormFeed = true)
        assertEquals(0.6, l, tolerance)
        assertEquals(0.147, DigestDepthScoring.recencyBoost(10.0, true), tolerance)
        assertEquals(0.120, DigestDepthScoring.depthPrior(l, 0.0), tolerance)
        assertEquals(0.617, total(10.0, true, l, 0.0), tolerance)
    }

    @Test
    fun workedExampleD_lobstersCountsUnknown() {
        val c = DigestDepthScoring.discussionScore(lobstersUrl, null, null, isCuratedDiscussionFeed = true)
        assertEquals(0.5, c, tolerance)
        assertEquals(0.119, DigestDepthScoring.recencyBoost(36.0, true), tolerance)
        assertEquals(0.100, DigestDepthScoring.depthPrior(0.0, c), tolerance)
        assertEquals(0.569, total(36.0, true, 0.0, c), tolerance)
    }

    @Test
    fun newOrderIsBCFEDA() {
        val scores =
            mapOf(
                "A" to total(2.0, false, DigestDepthScoring.lengthScore(450, false), 0.0),
                "B" to total(30.0, true, 0.0, DigestDepthScoring.discussionScore(hnUrl, 344, 1057, true)),
                "C" to total(74.0, true, 1.0, 0.0),
                "F" to total(28.0, true, 0.0, DigestDepthScoring.discussionScore(hnUrl, 73, 246, true)),
                "E" to total(10.0, true, 0.6, 0.0),
                "D" to total(36.0, true, 0.0, DigestDepthScoring.discussionScore(lobstersUrl, null, null, true)),
            )
        assertEquals(listOf("B", "C", "F", "E", "D", "A"), scores.entries.sortedByDescending { it.value }.map { it.key })
    }

    @Test
    fun lengthScoreAnchors() {
        assertEquals(0.0, DigestDepthScoring.lengthScore(399, false), 1e-9)
        assertEquals(0.0, DigestDepthScoring.lengthScore(400, false), 1e-9)
        // ln(words / 400) / ln 10: the spec rounds these to 0.40 and 0.70.
        assertEquals(0.398, DigestDepthScoring.lengthScore(1000, false), tolerance)
        assertEquals(0.699, DigestDepthScoring.lengthScore(2000, false), tolerance)
        assertEquals(1.0, DigestDepthScoring.lengthScore(9000, false), 1e-9)
        assertEquals(0.0, DigestDepthScoring.lengthScore(null, false), 1e-9)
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
