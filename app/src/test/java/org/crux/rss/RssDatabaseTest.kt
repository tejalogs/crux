package org.crux.rss

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.crux.ui.screen.rss.NativeRssTabTarget
import org.crux.ui.screen.rss.nativeRssTabTargetForId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class RssDatabaseTest {
    private lateinit var context: Context
    private lateinit var db: RssDatabase

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = RssDatabase(context, dbName = "test_rss_${System.nanoTime()}.db")
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun feedCrudAndArticleUpsertUnreadCountsAndOfflineCache() {
        val feedId =
            db.upsertFeed(
                url = "https://example.org/rss.xml",
                title = "Example Blog",
                siteUrl = "https://example.org",
                category = "Tech",
            )
        assertTrue(feedId > 0L)

        val parsed =
            listOf(
                ParsedArticle(
                    externalId = "a1",
                    title = "First Story",
                    link = "https://example.org/1",
                    author = "Alice",
                    summaryHtml = "<p>Summary 1</p>",
                    snippet = "Summary 1",
                    imageUrl = null,
                    publishedAt = 1_000L,
                ),
                ParsedArticle(
                    externalId = "a2",
                    title = "Second Story",
                    link = "https://example.org/2",
                    author = "Bob",
                    summaryHtml = "<p>Summary 2</p>",
                    snippet = "Summary 2",
                    imageUrl = "https://example.org/img.jpg",
                    publishedAt = 2_000L,
                ),
            )
        db.upsertArticles(feedId, parsed, fetchedAt = 3_000L)

        val feeds = db.getAllFeeds()
        assertEquals(1, feeds.size)
        assertEquals(2, feeds.first().unreadCount)

        val articles = db.getRecentArticles(limit = 10)
        assertEquals(2, articles.size)
        assertEquals("Second Story", articles.first().title)

        // Mark one read and confirm unread count updates and survives re-upsert.
        db.markArticleRead(articles.first().id, true)
        assertEquals(1, db.getAllFeeds().first().unreadCount)
        db.upsertArticles(feedId, parsed, fetchedAt = 4_000L)
        assertEquals(1, db.getAllFeeds().first().unreadCount)

        // Offline article cache round-trip.
        db.cacheFullArticle(
            link = "https://example.org/1",
            fullHtml = "<article><p>Full Offline Body</p></article>",
            byline = "Alice Smith",
            siteName = "Example Blog",
        )
        val cached = db.getCachedArticleByLink("https://example.org/1")
        assertNotNull(cached)
        assertEquals("<article><p>Full Offline Body</p></article>", cached?.cachedFullHtml)
        assertEquals("Alice Smith", cached?.cachedByline)

        // Cascade delete feed removes articles.
        db.deleteFeed(feedId)
        assertTrue(db.getAllFeeds().isEmpty())
        assertTrue(db.getRecentArticles().isEmpty())
    }

    @Test
    fun prunesOldArticlesBeyondPerFeedLimit() {
        val feedId = db.upsertFeed(url = "https://many.example.org/feed", title = "High Volume")
        val items =
            (1..175).map { idx ->
                ParsedArticle(
                    externalId = "item-$idx",
                    title = "Post #$idx",
                    link = "https://many.example.org/post/$idx",
                    author = null,
                    summaryHtml = null,
                    snippet = "Snippet $idx",
                    imageUrl = null,
                    publishedAt = idx.toLong() * 1000L,
                )
            }
        db.upsertArticles(feedId, items, fetchedAt = 999_999L)
        val stored = db.getRecentArticles(limit = 500, feedId = feedId)
        assertEquals(150, stored.size)
        assertEquals("Post #175", stored.first().title)
        assertEquals("Post #26", stored.last().title)
    }

    @Test
    fun legacyMigratorImportsRssRowsFromLegacyAppDb() {
        val tempFile = File(context.cacheDir, "legacy_app_${System.nanoTime()}.db")
        try {
            SQLiteDatabase.openOrCreateDatabase(tempFile, null).use { legacy ->
                legacy.execSQL(
                    """
                    CREATE TABLE DbRssSources (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        url TEXT NOT NULL,
                        title TEXT NOT NULL,
                        icon TEXT,
                        displayMode TEXT,
                        type TEXT
                    )
                    """.trimIndent(),
                )
                legacy.execSQL(
                    "INSERT INTO DbRssSources (url, title, icon, displayMode, type) VALUES " +
                        "('https://lwn.net/headlines/rss', 'LWN', NULL, 'DESCRIPTION_ONLY', 'RSS')," +
                        "('https://podcast.example.org/feed', 'Podcast', NULL, 'FULL_CONTENT', 'PODCAST')",
                )
            }
            val imported = LegacyRssMigrator.importLegacyFeeds(context, db, legacyDbFile = tempFile)
            assertEquals(1, imported)
            val feeds = db.getAllFeeds()
            assertEquals(1, feeds.size)
            assertEquals("https://lwn.net/headlines/rss", feeds.first().url)
            assertEquals(RssFeedDisplayMode.DESCRIPTION_ONLY, feeds.first().displayMode)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun matchesNativeRssTabIdsCorrectly() {
        assertEquals(NativeRssTabTarget.AllFeeds, nativeRssTabTargetForId("rss.all:all"))
        assertEquals(
            NativeRssTabTarget.SingleFeed("https://lwn.net/headlines/rss"),
            nativeRssTabTargetForId("rss.feed:https://lwn.net/headlines/rss"),
        )
        assertEquals(
            NativeRssTabTarget.SingleFeed("https://example.org/rss"),
            nativeRssTabTargetForId("rss.subscription:RSS:https://example.org/rss"),
        )
        assertNull(nativeRssTabTargetForId("web.x:home"))
    }

    @Test
    fun markArticlesReadBatchesAndReportsOnlyChangedIds() {
        val feedId = db.upsertFeed(url = "https://batch.example.org/feed", title = "Batch")
        val items =
            (1..5).map {
                ParsedArticle(
                    externalId = "b$it",
                    title = "T$it",
                    link = "https://batch.example.org/$it",
                    author = null,
                    summaryHtml = "",
                    snippet = "",
                    imageUrl = null,
                    publishedAt = it.toLong(),
                )
            }
        db.upsertArticles(feedId, items, fetchedAt = 1L)
        val ids = db.getRecentArticles().map { it.id }
        assertEquals(5, ids.size)

        db.markArticleRead(ids.first(), true)
        val changed = db.markArticlesRead(ids + ids.first() + "missing", true)
        assertEquals(ids.drop(1).toSet(), changed.toSet())
        assertEquals(0, db.getAllFeeds().first().unreadCount)

        assertTrue(db.markArticlesRead(ids, true).isEmpty())
        assertTrue(db.markArticlesRead(emptyList(), true).isEmpty())
        assertEquals(ids.toSet(), db.markArticlesRead(ids, false).toSet())
        assertEquals(5, db.getAllFeeds().first().unreadCount)
    }

    @Test
    fun markArticlesReadHandlesMoreIdsThanSqlVariableLimit() {
        val feedId = db.upsertFeed(url = "https://big.example.org/feed", title = "Big")
        val items =
            (1..120).map {
                ParsedArticle("g$it", "T$it", "https://big.example.org/$it", null, "", "", null, it.toLong())
            }
        db.upsertArticles(feedId, items, fetchedAt = 1L)
        val ids = db.getRecentArticles(limit = 500).map { it.id }
        val many = ids + (1..1500).map { "ghost-$it" }
        assertEquals(ids.size, db.markArticlesRead(many, true).size)
    }

    private fun post(
        id: String,
        publishedAt: Long,
        words: Int? = null,
    ) = ParsedArticle(
        externalId = id, title = "Post $id", link = "https://example.org/$id", author = null, summaryHtml = "<p>Long text of $id</p>",
        snippet = "", imageUrl = null, publishedAt = publishedAt, wordCount = words,
    )

    @Test
    fun aPostWithoutADateKeepsTheTimeItWasFirstSeen() {
        val feedId = db.upsertFeed(url = "https://example.org/feed", title = "Undated")
        val firstLook = 1_800_000_000_000L
        val nextDay = firstLook + 86_400_000L
        // The parser stands in the time of the fetch, a moment before the fetch is stored.
        db.upsertArticles(feedId, listOf(post("undated", firstLook - 500), post("none", 0L), post("moved", firstLook - 9_000_000)), fetchedAt = firstLook)
        db.upsertArticles(feedId, listOf(post("undated", nextDay - 500), post("none", 0L), post("moved", firstLook + 5_000_000)), fetchedAt = nextDay)
        val dates = db.getRecentArticles().associate { it.id to it.publishedAt }
        assertEquals(firstLook - 500, dates["undated"])
        assertEquals(firstLook, dates["none"])
        assertEquals("a date the publisher corrected is taken over", firstLook + 5_000_000, dates["moved"])
    }

    @Test
    fun storiesThatTasteIsLearnedFromStayWhenOthersArePruned() {
        val feedId = db.upsertFeed(url = "https://example.org/feed", title = "Feed")
        val posts = RssSignalType.entries.map { post(it.name, 1_000L) } + post("untouched", 1_000L)
        db.upsertArticles(feedId, posts, fetchedAt = 2_000L)
        db.markAllRead()
        RssSignalType.entries.forEach { db.recordSignal(it.name, it) }
        assertEquals(posts.size, db.pruneArticlesOlderThan(3_000L))
        assertTrue("no list shows what is only kept for taste", db.getRecentArticles().isEmpty())
        val kept = db.rowsWithTaste().map { it.id }.toSet()
        assertEquals(RssSignalType.entries.map { it.name }.toSet() - RssSignalType.OPENED.name, kept)

        // Nor does a busy feed push them out.
        db.upsertArticles(feedId, (1..160).map { post("busy$it", 10_000L + it) }, fetchedAt = 20_000L)
        assertEquals(kept, db.rowsWithTaste().map { it.id }.toSet())
    }

    @Test
    fun atMostThreeHundredStoriesAreKeptForTaste() {
        val feedId = db.upsertFeed(url = "https://example.org/feed", title = "Feed")
        (1..310).chunked(100).forEach { part -> db.upsertArticles(feedId, part.map { post("p$it", 1_000L + it) }, fetchedAt = 2_000L).also { part.forEach { n -> db.recordSignal("p$n", RssSignalType.SAVED, createdAt = n.toLong()) } } }
        db.markAllRead()
        db.pruneArticlesOlderThan(3_000L)
        val kept = db.rowsWithTaste().map { it.id }
        assertEquals(300, kept.size)
        assertTrue("the oldest went", "p1" !in kept && "p310" in kept)
    }

    @Test
    fun busyFeedsLeaveRoomForAMagazineWithOneStory() {
        val busy = (1..4).map { f -> db.upsertFeed(url = "https://busy$f.example/feed", title = "Busy $f").also { id -> db.upsertArticles(id, (1..150).map { post("b$f-$it", 1_000_000L + it) }, fetchedAt = 2L) } }
        val magazine = db.upsertFeed(url = "https://slow.example/feed", title = "Slow")
        db.upsertArticles(magazine, listOf(post("essay", 1_000L)), fetchedAt = 2L)
        assertTrue("the newest of all lack it", db.getRecentArticles(limit = 500).none { it.id == "essay" })
        val rows = db.newestRowsPerFeed(busy + magazine, hideSponsored = false)
        assertTrue(rows.any { it.id == "essay" })
        assertEquals(4 * 30 + 1, rows.size)
    }

    @Test
    fun aSearchFindsStoriesTheListOfTheNewestLacks() {
        val busy = (1..4).map { f -> db.upsertFeed(url = "https://busy$f.example/feed", title = "Busy $f").also { id -> db.upsertArticles(id, (1..150).map { post("b$f-$it", 1_000_000L + it) }, fetchedAt = 2L) } }
        val slow = db.upsertFeed(url = "https://slow.example/feed", title = "\u00c9tudes")
        db.upsertArticles(slow, listOf(post("essay", 1_000L)), fetchedAt = 2L)
        assertEquals(listOf("essay"), db.searchArticles(" POST ESSAY ", feedId = null, hideSponsored = true).map { it.id })
        assertEquals("the feed's name counts, whatever its capitals", listOf("essay"), db.searchArticles("\u00e9tudes", null, true).map { it.id })
        assertTrue(db.searchArticles("essay", feedId = busy.first(), hideSponsored = true).isEmpty())
        assertEquals("<p>Long text of essay</p>", db.searchArticles("essay", slow, true).single().summaryHtml)
        assertEquals("the newest of very many", 200, db.searchArticles("post", null, true).size)
        assertEquals(listOf("essay"), db.getRecentArticles(feedId = slow, limit = 500).map { it.id })
    }

    @Test
    fun aFeedOpenedLatelyIsKnownAlsoWhenItPostsAllDay() {
        val busy = db.upsertFeed(url = "https://busy.example/feed", title = "Busy")
        val other = db.upsertFeed(url = "https://other.example/feed", title = "Other")
        val now = 1_800_000_000_000L
        db.upsertArticles(busy, listOf(post("opened", now - 1_000)), fetchedAt = now)
        db.upsertArticles(other, listOf(post("long ago", now - 1_000)), fetchedAt = now)
        db.recordSignal("opened", RssSignalType.OPENED, createdAt = now)
        db.recordSignal("long ago", RssSignalType.OPENED, createdAt = now - 40 * 86_400_000L)
        val later = now + 5 * 86_400_000L
        db.upsertArticles(busy, (1..160).map { post("busy$it", now + it) }, fetchedAt = later)
        assertEquals(setOf(busy), db.feedsWithSignalSince(later - 30 * 86_400_000L))
    }

    @Test
    fun rowsForRankingCarryNoTextButTellWhetherThePageWasRead() {
        val feedId = db.upsertFeed(url = "https://example.org/feed", title = "Feed")
        db.upsertArticles(feedId, listOf(post("a", 1_000L), post("b", 900L)), fetchedAt = 2_000L)
        db.cacheFullArticle("https://example.org/a", "<p>Everything</p>", byline = null, siteName = null, wordCount = 700)
        val (a, b) = db.newestRowsPerFeed(listOf(feedId), hideSponsored = false)
        assertEquals(listOf(null, "", 700), listOf(a.summaryHtml, a.cachedFullHtml, a.wordCount))
        assertNull(b.cachedFullHtml)
        assertEquals("<p>Everything</p>", db.articlesByIds(listOf("a", "gone")).single().cachedFullHtml)
    }
}
