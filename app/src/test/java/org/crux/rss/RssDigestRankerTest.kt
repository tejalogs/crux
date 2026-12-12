package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RssDigestRankerTest {
    private val now = 1_800_000_000_000L

    private fun article(
        id: String,
        feedId: Long,
        feedTitle: String,
        title: String,
        snippet: String,
        hoursAgo: Long = 2L,
        isRead: Boolean = false,
        link: String = "https://example.com/$id",
        commentsUrl: String? = null,
        commentCount: Int? = null,
        score: Int? = null,
        wordCount: Int? = null,
    ): RssArticle =
        RssArticle(
            id = id,
            feedId = feedId,
            feedTitle = feedTitle,
            feedIconUrl = null,
            feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
            title = title,
            link = link,
            author = null,
            summaryHtml = null,
            snippet = snippet,
            imageUrl = null,
            publishedAt = now - hoursAgo * 3_600_000L,
            isRead = isRead,
            commentsUrl = commentsUrl,
            commentCount = commentCount,
            score = score,
            wordCount = wordCount,
        )

    @Test
    fun combinedLabelPrioritizesLessLikeThisAndCapsPositiveBoost() {
        assertEquals(
            -1.0,
            RssDigestRanker.combinedLabel(listOf(RssSignalType.OPENED, RssSignalType.LESS_LIKE_THIS)),
            0.001,
        )
        val combined =
            RssDigestRanker.combinedLabel(
                listOf(RssSignalType.OPENED, RssSignalType.SAVED, RssSignalType.MORE_LIKE_THIS),
            )
        assertTrue("combined positive label should exceed strongest single signal", combined > 0.95)
        assertTrue("combined label stays bounded at 1.0", combined <= 1.0)
    }

    @Test
    fun logisticRegressionRanksLikedTopicsHigherAndExplainsWhy() {
        val articles =
            listOf(
                article("train_pos_1", 1, "Arsha Bodha", "Bhagavad Gita meditation practice", "Daily vedanta contemplation and sanskrit chants", hoursAgo = 10, isRead = true),
                article("train_pos_2", 2, "Hinduism Today", "Vedanta wisdom and home shrine habits", "Upanishads and daily sadhana discipline", hoursAgo = 12, isRead = true),
                article("train_neg_1", 3, "Noise Wire", "Speculative meme token price rally", "Leveraged crypto trading casino hype", hoursAgo = 11, isRead = true),
                article("train_neg_2", 3, "Noise Wire", "Crypto memecoin leverage liquidations", "Speculative casino token volatility", hoursAgo = 13, isRead = true),
                article("cand_vedanta", 1, "Arsha Bodha", "Vedanta commentary on Bhagavad Gita chapter two", "Meditation and upanishads reflection", hoursAgo = 2),
                article("cand_crypto", 3, "Noise Wire", "Another speculative meme token trading rally", "Leverage crypto casino hype", hoursAgo = 1),
            )
        val signals =
            listOf(
                RssArticleSignal("train_pos_1", RssSignalType.MORE_LIKE_THIS, now - 1000),
                RssArticleSignal("train_pos_2", RssSignalType.READ_DEEPLY, now - 2000),
                RssArticleSignal("train_neg_1", RssSignalType.LESS_LIKE_THIS, now - 3000),
                RssArticleSignal("train_neg_2", RssSignalType.LESS_LIKE_THIS, now - 4000),
            )

        val digest =
            RssDigestRanker.buildDailyDigest(
                articles = articles,
                signals = signals,
                nowMs = now,
                maxItems = 5,
                daySeed = 20261129L,
            )

        val vedantaIdx = digest.indexOfFirst { it.article.id == "cand_vedanta" }
        val cryptoIdx = digest.indexOfFirst { it.article.id == "cand_crypto" }
        assertTrue("vedanta candidate should be present", vedantaIdx >= 0)
        assertTrue("vedanta candidate should outrank disliked crypto topic", cryptoIdx < 0 || vedantaIdx < cryptoIdx)
        val reason = digest[vedantaIdx].reason
        assertTrue("reason should explain matching interest: $reason", reason.startsWith("Matches your interest in "))
        assertFalse("dismissed training articles are excluded", digest.any { it.article.id == "train_neg_1" })
    }

    @Test
    fun dailyDigestBalancesFeedsSoOneNoisyFeedNeverDominates() {
        val articles =
            buildList {
                for (i in 1..10) {
                    add(article("noisy_$i", 1, "Noisy Feed", "Breaking update $i", "Short update $i", hoursAgo = 1))
                }
                for (f in 2L..5L) {
                    add(article("calm_${f}_a", f, "Calm Feed $f", "Deep essay A from $f", "Thoughtful longform", hoursAgo = 3))
                    add(article("calm_${f}_b", f, "Calm Feed $f", "Deep essay B from $f", "Thoughtful reflection", hoursAgo = 4))
                }
            }

        val digest =
            RssDigestRanker.buildDailyDigest(
                articles = articles,
                signals = emptyList(),
                nowMs = now,
                maxItems = 8,
                maxPerFeed = 2,
                daySeed = 20261129L,
            )

        assertEquals(8, digest.size)
        val noisyCount = digest.count { it.article.feedId == 1L }
        assertTrue("noisy feed capped at maxPerFeed=2 (got $noisyCount)", noisyCount <= 2)
        val distinctFeeds = digest.map { it.article.feedId }.distinct().size
        assertTrue("digest spans multiple feeds (got $distinctFeeds)", distinctFeeds >= 4)
    }

    @Test
    fun dailyDigestIsDeterministicForSameDaySeed() {
        val articles =
            (1..12).map { i ->
                article("art_$i", (i % 4 + 1).toLong(), "Feed ${i % 4 + 1}", "Story title $i", "Summary text $i", hoursAgo = i.toLong())
            }
        val first = RssDigestRanker.buildDailyDigest(articles, emptyList(), nowMs = now, maxItems = 8, daySeed = 20261129L)
        val second = RssDigestRanker.buildDailyDigest(articles, emptyList(), nowMs = now, maxItems = 8, daySeed = 20261129L)
        assertEquals(first.map { it.article.id }, second.map { it.article.id })
    }

    private fun soleReason(
        article: RssArticle,
        profile: FeedDepthProfile,
    ): String =
        RssDigestRanker
            .buildDailyDigest(
                articles = listOf(article),
                signals = emptyList(),
                nowMs = now,
                daySeed = 1L,
                feedProfiles = mapOf(article.feedId to profile),
            ).single()
            .reason

    @Test
    fun slowFeedEssaysAged74To120HoursEnterThePool() {
        val fast = (1L..6L).map { article("fast_$it", it, "Fast $it", "Headline $it", "Quick", hoursAgo = 3) }
        val essay = article("essay", 10, "Essays", "A long meditation", "Slow", hoursAgo = 90, wordCount = 3000)
        val articles = fast + essay

        val withProfile =
            RssDigestRanker.buildDailyDigest(
                articles, emptyList(), nowMs = now, maxItems = 8, daySeed = 7L,
                feedProfiles = mapOf(10L to FeedDepthProfile(isLongForm = true)),
            )
        val without = RssDigestRanker.buildDailyDigest(articles, emptyList(), nowMs = now, maxItems = 8, daySeed = 7L)

        assertTrue(withProfile.any { it.article.id == "essay" })
        assertFalse(without.any { it.article.id == "essay" })
    }

    @Test
    fun fillPassRespectsFeedCapWhenDigestIsAlreadyFullEnough() {
        val articles =
            (1L..3L).flatMap { f ->
                (1..4).map { i -> article("f${f}_$i", f, "Feed $f", "Story $f $i", "Text", hoursAgo = i.toLong()) }
            }
        val digest = RssDigestRanker.buildDailyDigest(articles, emptyList(), nowMs = now, maxItems = 8, maxPerFeed = 2, daySeed = 3L)

        assertEquals(6, digest.size)
        assertTrue(digest.groupBy { it.article.feedId }.values.all { it.size <= 2 })
    }

    @Test
    fun overflowPassIgnoresCapOnlyToReachTheSixItemFloor() {
        val articles =
            (1..6).map { article("a_$it", 1, "One Feed", "Story $it", "Text", hoursAgo = it.toLong()) } +
                article("b_1", 2, "Other", "Other story", "Text", hoursAgo = 2)
        val digest = RssDigestRanker.buildDailyDigest(articles, emptyList(), nowMs = now, maxItems = 10, maxPerFeed = 2, daySeed = 3L)

        assertEquals(6, digest.size)
    }

    @Test
    fun sameLinkNeverAppearsTwice() {
        val articles =
            listOf(
                article("raw", 1, "HN raw", "Story", "Text", link = "http://www.example.com/post/?utm_source=x"),
                article("best", 2, "HN best", "Story", "Text", link = "https://example.com/post", commentCount = 5),
                article("other", 3, "Other", "Different", "Text"),
            )
        val digest = RssDigestRanker.buildDailyDigest(articles, emptyList(), nowMs = now, daySeed = 3L)

        assertEquals(2, digest.size)
        assertEquals(1, digest.count { it.article.id == "best" || it.article.id == "raw" })
    }

    @Test
    fun depthReasonsExplainWhyAPickWasMade() {
        val hn =
            article(
                "hn", 1, "HN best", "Story", "Text", hoursAgo = 30,
                commentsUrl = "https://news.ycombinator.com/item?id=42", commentCount = 344, score = 1057,
            )
        assertEquals(
            "Well discussed \u00b7 344 comments on Hacker News",
            soleReason(hn, FeedDepthProfile(isCuratedDiscussion = true)),
        )

        val essay = article("essay", 2, "Noema", "Essay", "Text", wordCount = 5000)
        assertEquals("Long read \u00b7 23 min \u00b7 Noema", soleReason(essay, FeedDepthProfile(isLongForm = true)))

        val dek = article("dek", 3, "Aeon", "Essay", "Text")
        assertEquals("Long-form \u00b7 Aeon", soleReason(dek, FeedDepthProfile(isLongForm = true)))

        val lobsters = article("lob", 4, "Lobsters", "Story", "Text", commentsUrl = "https://lobste.rs/s/abc123")
        assertEquals("Top this week on Lobsters", soleReason(lobsters, FeedDepthProfile(isCuratedDiscussion = true)))

        val hnUnknown = article("hn2", 5, "HN best", "Story", "Text", commentsUrl = "https://news.ycombinator.com/item?id=43")
        assertEquals("Best of Hacker News", soleReason(hnUnknown, FeedDepthProfile(isCuratedDiscussion = true)))
    }

    @Test
    fun pronounsAndFillerWordsAreNeverInterests() {
        val tokens =
            RssDigestRanker.tokenizeArticle(
                article("p", 1L, "Feed", "Lutnick Meddled So Much That His Deputies Went to FBI", "She said her team got these"),
            ).keys
        listOf("his", "her", "she", "said", "got", "these", "much").forEach { assertFalse(it, it in tokens) }
        assertTrue("lutnick" in tokens)
        assertTrue("deputies" in tokens)
    }

    @Test
    fun monthsAndWeekdaysAreNeverInterests() {
        val tokens =
            RssDigestRanker.tokenizeArticle(
                article("d", 1L, "Feed", "Wired coupons for December 2026", "Sales this Friday and every week of the year"),
            ).keys
        listOf("december", "friday", "week", "year").forEach { assertFalse(it, it in tokens) }
        assertTrue("coupons" in tokens)
    }

    @Test
    fun aWordFromOneReadArticleIsNotNamedAsAnInterest() {
        val articles =
            listOf(
                article("read_1", 1, "Hacker News", "So all software is free now?", "Someone asked about the last decade", hoursAgo = 10, isRead = true),
                article("cand", 2, "Other Feed", "Ask HN: what did you learn last year?", "I asked around", hoursAgo = 2),
            )
        val signals = listOf(RssArticleSignal("read_1", RssSignalType.READ_DEEPLY, now - 1000))
        val digest = RssDigestRanker.buildDailyDigest(articles = articles, signals = signals, nowMs = now, maxItems = 5, daySeed = 1L)
        val reason = digest.first { it.article.id == "cand" }.reason
        assertFalse("one shared word is not an interest: $reason", reason.startsWith("Matches your interest"))
    }
}
