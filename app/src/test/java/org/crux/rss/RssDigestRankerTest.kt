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
    ): RssArticle =
        RssArticle(
            id = id,
            feedId = feedId,
            feedTitle = feedTitle,
            feedIconUrl = null,
            feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
            title = title,
            link = "https://example.com/$id",
            author = null,
            summaryHtml = null,
            snippet = snippet,
            imageUrl = null,
            publishedAt = now - hoursAgo * 3_600_000L,
            isRead = isRead,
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
}
