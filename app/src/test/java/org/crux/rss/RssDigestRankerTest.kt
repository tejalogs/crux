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
        assertEquals(DigestReasonKind.YOUR_TOPICS, digest[vedantaIdx].reason.kind)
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

        assertTrue("got ${digest.size}", digest.size in 5..8)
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

    private fun digestOf(
        articles: List<RssArticle>,
        signals: List<RssArticleSignal> = emptyList(),
        profiles: Map<Long, FeedDepthProfile> = emptyMap(),
        offered: Map<String, Int> = emptyMap(),
        excluded: Set<String> = emptySet(),
        maxItems: Int = RssDigestRanker.MAX_STORIES,
    ): List<RssDigestEntry> =
        RssDigestRanker.buildDailyDigest(
            articles, signals, nowMs = now, maxItems = maxItems, daySeed = 7L, feedProfiles = profiles, offered = offered, excluded = excluded,
        )

    private fun ids(digest: List<RssDigestEntry>) = digest.map { it.article.id }

    private fun reasonOf(
        article: RssArticle,
        profile: FeedDepthProfile,
    ): DigestReason = digestOf(listOf(article), profiles = mapOf(article.feedId to profile)).single().reason

    /** Good, unrelated stories, one from each feed. */
    private fun goodStories(count: Int) =
        (1..count).map { article("good_$it", 100L + it, "Good $it", SUBJECTS[it - 1], "", hoursAgo = 5, wordCount = 1_200) }

    @Test
    fun `an essay of a monthly feed stays on offer for weeks, a post of a busy feed for three days`() {
        val monthly = (0..3).map { article("essay_$it", 1, "Quarterly", "Essay on ${SUBJECTS[it]}", "", hoursAgo = 24L * (10 + 30 * it), wordCount = 3_000) }
        val busy = (0..80).map { article("busy_$it", 2, "Wire", "Wire item number$it", "", hoursAgo = 96L + it, wordCount = 900) }
        assertEquals(listOf("essay_0"), ids(digestOf(monthly + busy)))
    }

    @Test
    fun `every feed comes once before one comes twice, and none three times`() {
        val articles =
            (1L..3L).flatMap { f -> (1..4).map { i -> article("f${f}_$i", f, "Feed $f", SUBJECTS[(f * 4 + i).toInt()], "", hoursAgo = i.toLong(), wordCount = 900) } }
        val digest = digestOf(articles)
        assertEquals(6, digest.size)
        assertEquals(3, digest.take(3).map { it.article.feedId }.distinct().size)
        assertTrue(digest.groupBy { it.article.feedId }.values.all { it.size == 2 })
    }

    @Test
    fun `a short day stays short`() {
        val weak = (1..6).map { article("weak_$it", 10L + it, "Notes $it", "Podcast: ${SUBJECTS[it]}", "", hoursAgo = 60, wordCount = 90) }
        assertEquals(setOf("good_1", "good_2"), ids(digestOf(goodStories(2) + weak)).toSet())
        assertTrue(digestOf(weak).isEmpty())
    }

    @Test
    fun `someone who follows only a round-up gets it, and on a full day it stays out`() {
        val issues = (1..4).map { article("issue_$it", 1, "Rust Weekly", "This week in rust $it", "", hoursAgo = 24L * (7 * it - 6), wordCount = 3_000) }
        assertEquals("the newest first", "issue_1", ids(digestOf(issues)).first())
        assertEquals(listOf("issue_1"), ids(digestOf(goodStories(2) + issues)).drop(2))
        assertEquals(setOf("good_1", "good_2", "good_3"), ids(digestOf(goodStories(3) + issues)).toSet())
        assertTrue("a shop window fills no place", digestOf(listOf(article("deal", 1, "Shop", "Mattress coupons for December", "", wordCount = 900))).isEmpty())
    }

    @Test
    fun `there are at most seven stories and about three quarters of an hour of reading`() {
        assertEquals(7, digestOf(goodStories(12)).size)
        val essays = goodStories(12).map { it.copy(wordCount = 3_900) }
        assertEquals("three of eighteen minutes", 3, digestOf(essays).size)
    }

    @Test
    fun `a thread, a job post or a list of updates never comes`() {
        val none = listOf("Open Thread 9", "Acme (YC W24) is hiring", "Security updates for Monday").mapIndexed { i, t -> article("n$i", i + 1L, "Feed $i", t, "", wordCount = 1_000) }
        assertEquals(listOf("good_1"), ids(digestOf(none + goodStories(1))))
    }

    @Test
    fun `a transcript of hours does not beat an article`() {
        val transcript = article("talk", 1, "Talks", "A long talk about whales", "", wordCount = 16_000)
        val piece = article("piece", 2, "Pieces", "Letters from a lighthouse", "", wordCount = 2_000)
        assertEquals(listOf("piece", "talk"), ids(digestOf(listOf(transcript, piece))))
    }

    @Test
    fun `sameLinkNeverAppearsTwice`() {
        val articles =
            listOf(
                article("raw", 1, "HN raw", "Story", "Text", link = "http://www.example.com/post/?utm_source=x"),
                article("best", 2, "HN best", "Story", "Text", link = "https://example.com/post", commentCount = 5),
                article("other", 3, "Other", "Different", "Text"),
            )
        assertEquals(setOf("best", "other"), ids(digestOf(articles)).toSet())
    }

    private val ferryHere = article("here", 1, "Harbour News", "Court bans night ferries in Westhaven harbour", "A court has banned ferries at night after complaints about noise", wordCount = 900)
    private val ferryThere = article("there", 2, "Coast Paper", "Westhaven ferries banned at night by court", "Night ferries must stop, a court ruled, after complaints about noise", wordCount = 400)

    @Test
    fun `one event in two feeds is one story that names the other feed`() {
        val digest = digestOf(goodStories(3) + ferryHere + ferryThere)
        val ferry = digest.single { it.article.id in setOf("here", "there") }
        assertEquals("here", ferry.article.id)
        assertEquals(DigestReason(DigestReasonKind.ALSO_IN, listOf("Coast Paper")), ferry.reason)
    }

    @Test
    fun `an event already read or set aside in one feed does not come from another`() {
        assertFalse("there" in ids(digestOf(goodStories(3) + ferryHere.copy(isRead = true) + ferryThere)))
        assertFalse("there" in ids(digestOf(goodStories(3) + ferryHere + ferryThere, excluded = setOf("here"))))
        val disliked = listOf(RssArticleSignal("here", RssSignalType.LESS_LIKE_THIS, now))
        assertFalse("there" in ids(digestOf(goodStories(3) + ferryHere + ferryThere, signals = disliked)))
    }

    @Test
    fun `of a series in one feed one part comes`() {
        val parts = listOf("hull", "mast", "sails").mapIndexed { i, part -> article("part_$part", 1, "Boats", "Mending an old wooden boat: $part", "", hoursAgo = 24L * i + 1, wordCount = 900) }
        assertEquals(1, digestOf(parts).size)
    }

    @Test
    fun `ten stories read on one subject lift the next one above its equals`() {
        val read = (1..10).map { article("read_$it", 50, "Maps", "River maps of valley$it", "Rivers and old maps", hoursAgo = 24L * it, isRead = true, wordCount = 900) }
        val match = article("match", 60, "Field Notes", "River maps found in an attic", "Old maps of rivers", wordCount = 900)
        val plain = goodStories(6).map { it.copy(wordCount = 900, publishedAt = match.publishedAt) }
        val signals = read.map { RssArticleSignal(it.id, RssSignalType.READ_DEEPLY, now - 1_000) }

        val digest = digestOf(read + plain + match, signals)
        assertEquals("match", digest.first().article.id)
        assertTrue("clearly, not by chance", digest[0].score - digest[1].score > 0.03)
        assertEquals(DigestReasonKind.YOUR_TOPICS, digest.first().reason.kind)
        assertEquals("opening alone teaches nothing", emptyList<DigestReasonKind>(),
            digestOf(read + plain + match, read.map { RssArticleSignal(it.id, RssSignalType.OPENED, now) }).map { it.reason.kind }.filter { it == DigestReasonKind.YOUR_TOPICS })
    }

    @Test
    fun `a full digest keeps one place for a feed the reader has not touched`() {
        val known = goodStories(8)
        val old = known.map { it.copy(id = "old_${it.id}", link = "https://example.com/old_${it.id}", title = "Earlier piece from ${it.feedTitle}", isRead = true, publishedAt = it.publishedAt - 86_400_000L) }
        val signals = old.map { RssArticleSignal(it.id, RssSignalType.READ_DEEPLY, now) }
        val stranger = article("stranger", 999, "Stranger", "Glass bells", "", hoursAgo = 30, wordCount = 700)
        val digest = digestOf(known + old + stranger, signals)
        assertEquals(7, digest.size)
        assertEquals("stranger", digest.last().article.id)
        assertTrue(digest.last().isExplore)
        assertEquals(DigestReasonKind.UNREAD_FEED, digest.last().reason.kind)
        assertEquals(1, digest.count { it.isExplore })

        val opened = RssDigestRanker.buildDailyDigest(known + old + stranger, signals, nowMs = now, daySeed = 7L, touchedFeeds = setOf(999L))
        assertFalse("of this feed a story was opened yesterday", opened.any { it.reason.kind == DigestReasonKind.UNREAD_FEED })
    }

    @Test
    fun `older stories taste is learned from say nothing about how often a feed posts`() {
        val wire = (0..29).map { article("wire_$it", 1, "Wire", "Wire item number$it", "", hoursAgo = it.toLong(), wordCount = 900) }
        val old = listOf(35, 42, 50, 58).map { article("old_$it", 1, "Wire", "Older number$it", "", hoursAgo = it * 24L, isRead = true, wordCount = 900) }
        val signals = old.map { RssArticleSignal(it.id, RssSignalType.READ_DEEPLY, it.publishedAt) }
        val digest = RssDigestRanker.buildDailyDigest(wire, signals, nowMs = now, daySeed = 7L, learnedFrom = old)
        assertEquals(2, digest.size)
        assertFalse(digest.any { it.reason.kind == DigestReasonKind.RARE })
    }

    @Test
    fun `a story shown before steps back and leaves after the third day`() {
        val stories = goodStories(4)
        val first = ids(digestOf(stories)).first()
        assertEquals("shown once, it comes after its equals", first, ids(digestOf(stories, offered = mapOf(first to 1))).last())
        assertFalse(first in ids(digestOf(stories, offered = mapOf(first to 3))))
    }

    @Test
    fun `asking for others brings none of those on screen`() {
        val stories = goodStories(16)
        val shown = ids(digestOf(stories)).toSet()
        val others = ids(digestOf(stories, excluded = shown)).toSet()
        assertEquals(7, others.size)
        assertTrue((shown intersect others).isEmpty())
    }

    @Test
    fun `a story saved, liked, shared or posted about is not offered again`() {
        val stories = goodStories(4)
        listOf(RssSignalType.SAVED, RssSignalType.MORE_LIKE_THIS, RssSignalType.SHARED, RssSignalType.POSTED).forEach { type ->
            assertFalse("$type", "good_1" in ids(digestOf(stories, listOf(RssArticleSignal("good_1", type, now)))))
        }
        assertTrue("only opened", "good_1" in ids(digestOf(stories, listOf(RssArticleSignal("good_1", RssSignalType.OPENED, now)))))
    }

    @Test
    fun `reasons say what is true of the story`() {
        val hn = article("hn", 1, "HN best", "Story", "Text", commentsUrl = "https://news.ycombinator.com/item?id=42", commentCount = 344, score = 1057)
        val curated = FeedDepthProfile(isCuratedDiscussion = true)
        val longForm = FeedDepthProfile(isLongForm = true)
        assertEquals(DigestReason(DigestReasonKind.MUCH_DISCUSSED, listOf("Hacker News")), reasonOf(hn, curated))
        assertEquals(DigestReasonKind.LONG, reasonOf(article("essay", 2, "Noema", "Essay", "Text", wordCount = 5000), longForm).kind)
        assertEquals(DigestReasonKind.LONG_FORM_FEED, reasonOf(article("dek", 3, "Aeon", "Essay", "Text"), longForm).kind)
        val lobsters = article("lob", 4, "Lobsters", "Story", "Text", commentsUrl = "https://lobste.rs/s/abc123")
        assertEquals(DigestReason(DigestReasonKind.TOP_OF_SITE, listOf("Lobsters")), reasonOf(lobsters, curated))
    }

    @Test
    fun aWordFromOneReadArticleIsNotNamedAsAnInterest() {
        val articles =
            listOf(
                article("read_1", 1, "Hacker News", "So all software is free now?", "Someone asked about the last decade", hoursAgo = 10, isRead = true),
                article("cand", 2, "Other Feed", "Ask HN: what did you learn last year?", "I asked around", hoursAgo = 2),
            )
        val digest = digestOf(articles, listOf(RssArticleSignal("read_1", RssSignalType.READ_DEEPLY, now - 1000)))
        assertFalse(digest.first { it.article.id == "cand" }.reason.kind == DigestReasonKind.YOUR_TOPICS)
    }

    private companion object {
        /** Titles without a word in common. */
        val SUBJECTS =
            listOf(
                "Lighthouse keepers", "Copper kettles", "Winter barley", "Paper bridges", "Quiet elevators", "Desert foxes", "Harbour cranes", "Violin glue",
                "Salt roads", "Moss gardens", "Broken clocks", "Tidal mills", "Chalk giants", "Beekeeping rules", "Velvet mites", "Canal locks", "Tin soldiers",
            )
    }
}
