package org.crux.rss

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What the phone remembers for the Digest over weeks, and what it says about it. */
@RunWith(RobolectricTestRunner::class)
class DigestMemoryTest {
    private lateinit var context: Context
    private lateinit var db: RssDatabase
    private val now = System.currentTimeMillis()
    private val day = 86_400_000L

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = RssDatabase(context, dbName = "memory_${System.nanoTime()}.db")
    }

    @After
    fun tearDown() = db.close()

    private fun feed(name: String): Long =
        db.upsertFeed(url = "https://$name.example/feed", title = name).also { db.updateFeedSyncMeta(id = it, syncedAt = now, error = null) }

    private fun post(
        id: String,
        daysAgo: Double,
        title: String = "Wire item $id",
        words: Int? = 900,
    ) = ParsedArticle(
        externalId = id, title = title, link = "https://example.org/$id", author = "Ada Sample", summaryHtml = "<p>Text of $id</p>", snippet = "",
        imageUrl = null, publishedAt = now - (daysAgo * day).toLong(), wordCount = words,
    )

    private fun pick() = DigestDesk(db, OfferedStories(context)).pick(db.getAllFeeds(), db.getAllSignals(), hideSponsored = true)

    private fun repository(answer: FeedFetchResult = FeedFetchResult.NotModified) =
        RssRepository(appContext = context, db = db, fetchFeed = { _, _, _ -> answer })

    private fun inTime(block: suspend () -> Unit) = runBlocking { withTimeout(20_000) { block() } }

    @Test
    fun aBusyFeedWithAFewOldLikedStoriesIsNotTakenForAMagazine() {
        val wire = feed("wire")
        db.upsertArticles(wire, (0..29).map { post("new$it", it * 0.04) }, fetchedAt = now)
        val old = listOf(35.0, 42.0, 50.0, 58.0).map { post("old${it.toInt()}", it) }
        db.upsertArticles(wire, old, fetchedAt = now)
        old.forEach { db.recordSignal(it.externalId, RssSignalType.READ_DEEPLY, createdAt = it.publishedAt) }
        db.markArticlesRead(old.map { it.externalId }, true)
        val kinds = pick().map { it.reason.kind }
        assertEquals(2, kinds.size)
        assertFalse("$kinds", DigestReasonKind.RARE in kinds || DigestReasonKind.LONG_AND_RARE in kinds)
    }

    @Test
    fun afterTheTimeThePersonSetOnlyWhatTasteNeedsIsLeftOfAStory() {
        val blog = feed("blog")
        db.upsertArticles(blog, listOf(post("liked", 20.0), post("plain", 20.0)), fetchedAt = now - 20 * day)
        db.cacheFullArticle("https://example.org/liked", "<p>Everything</p>", byline = "Ada", siteName = "Blog", wordCount = 900)
        db.recordSignal("liked", RssSignalType.READ_DEEPLY)
        db.markAllRead()
        assertEquals("both are gone for the person", 2, db.pruneArticlesOlderThan(now - 14 * day))
        assertTrue(db.getRecentArticles().isEmpty())
        val left = db.articlesByIds(listOf("liked", "plain")).single()
        assertEquals("Wire item liked", left.title)
        assertEquals(listOf(null, null, null, null), listOf(left.summaryHtml, left.cachedFullHtml, left.cachedByline, left.author))
        assertEquals("nothing is removed twice", 0, db.pruneArticlesOlderThan(now - 14 * day))
        assertEquals(listOf("liked"), db.rowsWithTaste().map { it.id })

        db.upsertArticles(blog, listOf(post("liked", 20.0)), fetchedAt = now)
        val again = db.getRecentArticles().single()
        assertTrue("a story still in its feed comes back as read", again.isRead)
        assertNotNull(again.summaryHtml)
    }

    @Test
    fun aStoryStaysWhileItsFeedAnswersNothingNew() =
        inTime {
            val quarterly = feed("quarterly")
            val before = now - 15 * day
            db.upsertArticles(quarterly, listOf(post("dropped", 90.0)), fetchedAt = before - day)
            db.upsertArticles(quarterly, listOf(post("essay", 16.0)), fetchedAt = before)
            db.markAllRead()
            val repository = repository()
            repository.syncAll(force = true)
            repository.pruneArticlesOlderThan(now - 14 * day)
            assertEquals("only the one its feed no longer carries goes", listOf("essay"), db.getRecentArticles().map { it.id })
        }

    @Test
    fun manyOpenedStoriesDoNotPushOutALike() {
        db.recordSignal("liked", RssSignalType.MORE_LIKE_THIS, createdAt = 1L)
        db.writableDatabase.beginTransaction()
        try {
            repeat(1_100) { db.recordSignal("opened$it", RssSignalType.OPENED, createdAt = 10L + it) }
            db.writableDatabase.setTransactionSuccessful()
        } finally {
            db.writableDatabase.endTransaction()
        }
        assertTrue(db.getAllSignals().any { it.articleId == "liked" && it.type == RssSignalType.MORE_LIKE_THIS })
    }

    @Test
    fun signalsOfStoriesThatAreGoneTakeNoPlaceFromOthers() {
        db.upsertArticles(feed("blog"), listOf(post("here", 3.0)), fetchedAt = now)
        db.recordSignal("here", RssSignalType.SAVED, createdAt = 1L)
        repeat(300) { db.recordSignal("gone$it", RssSignalType.SAVED, createdAt = 10L + it) }
        assertEquals(listOf("here"), db.rowsWithTaste().map { it.id })
    }

    @Test
    fun aDayHeldByAnEarlierVersionKeepsItsStories() =
        inTime {
            val blog = feed("blog")
            db.upsertArticles(blog, (1..12).map { post("p$it", it * 0.1) }, fetchedAt = now)
            val read = listOf("p9", "p10", "p11", "p12")
            db.markArticlesRead(read, true)
            val picks = (1..12).joinToString(",") { """{"articleId":"p$it","reason":"Long read"}""" }
            val saved = """{"day":${RssDigestRanker.currentDaySeed()},"picks":[$picks]}"""
            context.getSharedPreferences(DIGEST_PREFERENCES, Context.MODE_PRIVATE).edit().putString("day", saved).commit()
            val repository = repository()
            repository.dailyDigest.first { it.isNotEmpty() }
            val rows = repository.digestArticles.value.map { it.id }
            assertEquals((1..12).map { "p$it" }.toSet(), rows.toSet())
        }

    @Test
    fun otherStoriesCountAsShownBeforeAnyReloadCanMissThem() =
        inTime {
            listOf("Lighthouse keepers", "Copper kettles", "Winter barley", "Paper bridges", "Quiet elevators", "Desert foxes", "Harbour cranes", "Violin glue", "Salt roads")
                .forEachIndexed { index, title -> db.upsertArticles(feed("blog$index"), listOf(post("s$index", 0.1, title)), fetchedAt = now) }
            val repository = repository()
            val first = repository.dailyDigest.first { it.isNotEmpty() }.map { it.article.id }.toSet()
            val others = repository.pickOtherStories(first).map { it.article.id }.toSet()
            assertEquals(2, others.size)
            assertEquals("the ones put aside do not come back either", first + others, OfferedStories(context).load().shownOn(RssDigestRanker.currentDaySeed()))
            repository.recordSignal(first.first(), RssSignalType.OPENED)
            assertTrue(repository.digestArticles.value.map { it.id }.containsAll(others))
        }

    @Test
    fun storiesOfAFeedWithoutDatesAreNeitherTheNewestNorFresh() {
        val undated = now / 1_000 * 1_000 + 7
        val old = listOf("Tidal mills", "Chalk giants", "Velvet mites", "Canal locks").mapIndexed { i, title -> post("u$i", 0.0, title).copy(publishedAt = undated) }
        db.upsertArticles(feed("undated"), old, fetchedAt = undated + 5)
        db.upsertArticles(feed("dated"), listOf(post("fresh", 0.2, "Moss gardens")), fetchedAt = now)
        val picks = pick()
        assertEquals("fresh", picks.first().article.id)
        assertEquals("the feed's own first two", listOf("u0", "u1"), picks.drop(1).map { it.article.id })
        assertFalse(picks.drop(1).any { it.reason.kind == DigestReasonKind.NEWEST })
    }

    @Test
    fun aFeedWithOneShortTextIsNotCalledAShortRead() {
        db.upsertArticles(feed("one"), listOf(post("single", 0.1, words = 16)), fetchedAt = now)
        assertEquals(DigestReasonKind.NEWEST, pick().single().reason.kind)
        assertNull(pick().single().article.summaryHtml)
    }
}
