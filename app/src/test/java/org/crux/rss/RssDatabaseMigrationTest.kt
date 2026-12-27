package org.crux.rss

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RssDatabaseMigrationTest {
    private lateinit var context: Context
    private lateinit var dbName: String
    private var rssDb: RssDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        dbName = "migration_${System.nanoTime()}.db"
    }

    @After
    fun tearDown() {
        rssDb?.close()
        context.deleteDatabase(dbName)
    }

    private fun createVersion2Database() {
        val raw = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
        raw.execSQL(
            """
            CREATE TABLE rss_feeds (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                url TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                site_url TEXT,
                icon_url TEXT,
                category TEXT,
                display_mode TEXT NOT NULL DEFAULT 'FULL_CONTENT',
                etag TEXT,
                last_modified TEXT,
                last_synced_at INTEGER NOT NULL DEFAULT 0,
                last_error TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        raw.execSQL(
            """
            CREATE TABLE rss_articles (
                id TEXT PRIMARY KEY,
                feed_id INTEGER NOT NULL REFERENCES rss_feeds(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                link TEXT NOT NULL,
                author TEXT,
                summary_html TEXT,
                snippet TEXT NOT NULL,
                image_url TEXT,
                published_at INTEGER NOT NULL,
                is_read INTEGER NOT NULL DEFAULT 0,
                cached_full_html TEXT,
                cached_byline TEXT,
                cached_site_name TEXT,
                fetched_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        raw.execSQL(
            """
            CREATE TABLE rss_signals (
                article_id TEXT NOT NULL,
                signal_type TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                PRIMARY KEY (article_id, signal_type)
            )
            """.trimIndent(),
        )
        raw.insert(
            "rss_feeds",
            null,
            ContentValues().apply {
                put("id", 1)
                put("url", "https://example.org/feed")
                put("title", "Example")
                put("created_at", 1L)
            },
        )
        raw.insert(
            "rss_articles",
            null,
            ContentValues().apply {
                put("id", "a1")
                put("feed_id", 1)
                put("title", "Old article")
                put("link", "https://example.org/old")
                put("snippet", "old snippet")
                put("published_at", 5_000L)
                put("cached_full_html", "<p>cached</p>")
                put("fetched_at", 5_000L)
            },
        )
        raw.insert(
            "rss_signals",
            null,
            ContentValues().apply {
                put("article_id", "a1")
                put("signal_type", RssSignalType.MORE_LIKE_THIS.name)
                put("created_at", 7L)
            },
        )
        raw.version = 2
        raw.close()
    }

    private fun columnNames(db: SQLiteDatabase): Set<String> =
        db.rawQuery("PRAGMA table_info(rss_articles)", null).use { c ->
            val idx = c.getColumnIndex("name")
            buildSet { while (c.moveToNext()) add(c.getString(idx)) }
        }

    private fun hasCommentsIndex(db: SQLiteDatabase): Boolean =
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'idx_rss_articles_comments'",
            null,
        ).use { it.moveToFirst() }

    @Test
    fun version2DatabaseUpgradesWithoutLosingRows() {
        createVersion2Database()
        val db = RssDatabase(context, dbName).also { rssDb = it }

        val sql = db.writableDatabase
        assertEquals(4, sql.version)
        val columns = columnNames(sql)
        listOf("comments_url", "comment_count", "score", "word_count", "sponsored").forEach { assertTrue(it, it in columns) }
        assertTrue(hasCommentsIndex(sql))

        assertEquals(1, db.getAllFeeds().size)
        val article = db.getRecentArticles().single()
        assertEquals("Old article", article.title)
        assertEquals("<p>cached</p>", article.cachedFullHtml)
        assertNull(article.commentsUrl)
        assertNull(article.commentCount)
        assertNull(article.score)
        assertNull(article.wordCount)
        val signals = db.getAllSignals()
        assertEquals(1, signals.size)
        assertEquals(RssSignalType.MORE_LIKE_THIS, signals.single().type)
    }

    @Test
    fun runningTheUpgradeTwiceIsANoOp() {
        createVersion2Database()
        val db = RssDatabase(context, dbName).also { rssDb = it }
        val sql = db.writableDatabase
        val before = columnNames(sql)

        db.onUpgrade(sql, 2, 4)
        db.onUpgrade(sql, 1, 4)

        assertEquals(before, columnNames(sql))
        assertTrue(hasCommentsIndex(sql))
        assertEquals("Old article", db.getRecentArticles().single().title)
    }

    @Test
    fun version3PostsKeepEverythingAndGetTheirMark() {
        createVersion2Database()
        val raw = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
        listOf("comments_url TEXT", "comment_count INTEGER", "score INTEGER", "word_count INTEGER").forEach {
            raw.execSQL("ALTER TABLE rss_articles ADD COLUMN $it")
        }
        raw.execSQL(
            "INSERT INTO rss_articles (id, feed_id, title, link, snippet, published_at, is_read, cached_full_html, fetched_at, score) VALUES " +
                "('a2', 1, '[Sponsor] Five tools', 'https://example.org/tools', 's', 4000, 0, NULL, 4000, 7), " +
                "('a3', 1, 'Rain tomorrow', 'https://example.org/rain', 's', 3000, 1, '<p>rain</p>', 3000, 9)",
        )
        raw.version = 3
        raw.close()

        val db = RssDatabase(context, dbName).also { rssDb = it }

        val all = db.getRecentArticles()
        assertEquals(listOf("a1", "a2", "a3"), all.map { it.id })
        assertEquals(listOf(false, false, true), all.map { it.isRead })
        assertEquals(listOf("<p>cached</p>", null, "<p>rain</p>"), all.map { it.cachedFullHtml })
        assertEquals(listOf(null, 7, 9), all.map { it.score })
        assertEquals(listOf("a1", "a3"), db.getRecentArticles(hideSponsored = true).map { it.id })
        assertEquals(RssSignalType.MORE_LIKE_THIS, db.getAllSignals().single().type)
        assertEquals("https://example.org/feed", db.getAllFeeds().single().url)
    }

    /** Only the feed itself knows a post's categories, and with the old marks its server would answer "nothing new". */
    @Test
    fun afterTheUpgradeEveryFeedIsReadWholeOnce() {
        createVersion2Database()
        val raw = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
        raw.execSQL("UPDATE rss_feeds SET etag = 'e1', last_modified = 'Fri, 25 Dec 2026 10:00:00 GMT', last_synced_at = 9")
        raw.version = 3
        raw.close()

        val db = RssDatabase(context, dbName).also { rssDb = it }

        val feed = db.getAllFeeds().single()
        assertNull(feed.etag)
        assertNull(feed.lastModified)
        assertEquals("nothing else about the feed changes", 9L, feed.lastSyncedAt)
    }

    @Test
    fun freshInstallCreatesVersion4Schema() {
        val db = RssDatabase(context, dbName).also { rssDb = it }
        val sql = db.writableDatabase
        assertEquals(4, sql.version)
        // PRAGMA can read an empty schema on a fresh WAL database under Robolectric; the table itself cannot.
        val freshColumns = sql.rawQuery("SELECT * FROM rss_articles LIMIT 0", null).use { it.columnNames.toSet() }
        assertTrue(freshColumns.toString(), freshColumns.containsAll(listOf("comments_url", "comment_count", "score", "word_count", "sponsored")))
        assertTrue(hasCommentsIndex(sql))
        assertFalse(db.getAllFeeds().isNotEmpty())
    }
}
