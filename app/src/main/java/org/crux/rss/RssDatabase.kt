package org.crux.rss

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import androidx.core.content.edit
import org.crux.common.SafeLog

/**
 * Lean pure-Android SQLite store for RSS feeds and articles (uses Android's built-in SQLite,
 * avoiding KMP's bundled 1 MB native libsqliteJni.so).
 */
internal class RssDatabase(
    context: Context,
    dbName: String = DB_NAME,
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DB_VERSION) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rss_feeds (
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
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rss_articles (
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
                fetched_at INTEGER NOT NULL,
                comments_url TEXT,
                comment_count INTEGER,
                score INTEGER,
                word_count INTEGER,
                sponsored INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rss_articles_published ON rss_articles(published_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rss_articles_feed_pub ON rss_articles(feed_id, published_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rss_articles_link ON rss_articles(link)")
        db.execSQL(CREATE_COMMENTS_INDEX)
        createSignalsTable(db)
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int,
    ) {
        if (oldVersion < 2) {
            createSignalsTable(db)
        }
        if (oldVersion < 3) {
            addColumnIfMissing(db, "rss_articles", "comments_url", "TEXT")
            addColumnIfMissing(db, "rss_articles", "comment_count", "INTEGER")
            addColumnIfMissing(db, "rss_articles", "score", "INTEGER")
            addColumnIfMissing(db, "rss_articles", "word_count", "INTEGER")
            db.execSQL(CREATE_COMMENTS_INDEX)
        }
        if (oldVersion < 4) {
            addColumnIfMissing(db, "rss_articles", "sponsored", "INTEGER NOT NULL DEFAULT 0")
            markStoredSponsored(db)
            forgetWhatServersSaid(db)
        }
    }

    /** For posts stored before the mark existed: their categories are gone, but title and address still tell. */
    private fun markStoredSponsored(db: SQLiteDatabase) {
        val sponsored =
            db.rawQuery("SELECT id, title, link FROM rss_articles", null).use { c ->
                buildList { while (c.moveToNext()) if (SponsoredItems.isSponsored(c.getString(1), c.getString(2))) add(c.getString(0)) }
            }
        val mark = ContentValues().apply { put("sponsored", 1) }
        sponsored.forEach { db.update("rss_articles", mark, "id = ?", arrayOf(it)) }
    }

    /**
     * The next look at each feed reads it whole instead of being told "nothing new". Only that way do
     * stored posts get the mark that their categories alone give them.
     */
    private fun forgetWhatServersSaid(db: SQLiteDatabase) = db.execSQL("UPDATE rss_feeds SET etag = NULL, last_modified = NULL")

    /** Adds [column] unless it already exists, so a repeated upgrade is a no-op. */
    private fun addColumnIfMissing(
        db: SQLiteDatabase,
        table: String,
        column: String,
        type: String,
    ) {
        val exists =
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIndex = c.getColumnIndex("name")
                var found = false
                while (!found && c.moveToNext()) found = c.getString(nameIndex).equals(column, ignoreCase = true)
                found
            }
        if (!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $column $type")
    }

    private fun createSignalsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rss_signals (
                article_id TEXT NOT NULL,
                signal_type TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                PRIMARY KEY (article_id, signal_type)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rss_signals_created ON rss_signals(created_at DESC)")
    }

    /** Every feed with its unread number; [hideSponsored] leaves posts marked as sponsored out of that number. */
    fun getAllFeeds(hideSponsored: Boolean = false): List<RssFeed> {
        val db = readableDatabase
        val out = mutableListOf<RssFeed>()
        val sql =
            """
            SELECT f.id, f.url, f.title, f.site_url, f.icon_url, f.category,
                   f.display_mode, f.etag, f.last_modified, f.last_synced_at, f.last_error,
                   COALESCE((SELECT COUNT(*) FROM rss_articles a WHERE a.feed_id = f.id AND a.is_read = 0${shownOnly(hideSponsored)}), 0) AS unread_count
            FROM rss_feeds f
            ORDER BY LOWER(f.title) ASC, f.id ASC
            """.trimIndent()
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out +=
                    RssFeed(
                        id = c.getLong(0),
                        url = c.getString(1),
                        title = c.getString(2),
                        siteUrl = c.getString(3),
                        iconUrl = c.getString(4),
                        category = c.getString(5),
                        displayMode = RssFeedDisplayMode.fromStored(c.getString(6)),
                        etag = c.getString(7),
                        lastModified = c.getString(8),
                        lastSyncedAt = c.getLong(9),
                        lastError = c.getString(10),
                        unreadCount = c.getInt(11),
                    )
            }
        }
        return out
    }

    fun getFeedById(id: Long): RssFeed? = getAllFeeds().firstOrNull { it.id == id }

    fun getFeedByUrl(url: String): RssFeed? =
        getAllFeeds().firstOrNull { it.url.equals(url.trim(), ignoreCase = true) }

    fun upsertFeed(
        url: String,
        title: String,
        siteUrl: String? = null,
        iconUrl: String? = null,
        category: String? = null,
        displayMode: RssFeedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
    ): Long {
        val cleanUrl = url.trim()
        val db = writableDatabase
        val existing = getFeedByUrl(cleanUrl)
        if (existing != null) {
            val cv =
                ContentValues().apply {
                    put("title", title.trim().ifEmpty { existing.title })
                    if (!siteUrl.isNullOrBlank()) put("site_url", siteUrl)
                    if (!iconUrl.isNullOrBlank()) put("icon_url", iconUrl)
                    if (!category.isNullOrBlank()) put("category", category)
                    put("display_mode", displayMode.name)
                }
            db.update("rss_feeds", cv, "id = ?", arrayOf(existing.id.toString()))
            return existing.id
        }
        val cv =
            ContentValues().apply {
                put("url", cleanUrl)
                put("title", title.trim().ifEmpty { cleanUrl })
                put("site_url", siteUrl)
                put("icon_url", iconUrl)
                put("category", category)
                put("display_mode", displayMode.name)
                put("created_at", System.currentTimeMillis())
            }
        return db.insertWithOnConflict("rss_feeds", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun updateFeedDetails(
        id: Long,
        url: String,
        title: String,
        category: String?,
        displayMode: RssFeedDisplayMode,
    ) {
        val cv =
            ContentValues().apply {
                put("url", url.trim())
                put("title", title.trim().ifEmpty { url.trim() })
                put("category", category?.trim()?.takeIf { it.isNotEmpty() })
                put("display_mode", displayMode.name)
            }
        writableDatabase.update("rss_feeds", cv, "id = ?", arrayOf(id.toString()))
    }

    fun updateFeedSyncMeta(
        id: Long,
        title: String? = null,
        siteUrl: String? = null,
        iconUrl: String? = null,
        etag: String? = null,
        lastModified: String? = null,
        syncedAt: Long = System.currentTimeMillis(),
        error: String? = null,
    ) {
        val cv =
            ContentValues().apply {
                if (!title.isNullOrBlank()) put("title", title)
                if (!siteUrl.isNullOrBlank()) put("site_url", siteUrl)
                if (!iconUrl.isNullOrBlank()) put("icon_url", iconUrl)
                if (etag != null) put("etag", etag)
                if (lastModified != null) put("last_modified", lastModified)
                put("last_synced_at", syncedAt)
                put("last_error", error)
            }
        writableDatabase.update("rss_feeds", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteFeed(id: Long) {
        writableDatabase.delete("rss_feeds", "id = ?", arrayOf(id.toString()))
    }

    fun upsertArticles(
        feedId: Long,
        articles: List<ParsedArticle>,
        fetchedAt: Long = System.currentTimeMillis(),
    ) {
        if (articles.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val sql =
                """
                INSERT INTO rss_articles (
                    id, feed_id, title, link, author, summary_html, snippet, image_url, published_at, fetched_at,
                    comments_url, comment_count, score, word_count, sponsored
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    title = excluded.title,
                    link = excluded.link,
                    author = COALESCE(excluded.author, rss_articles.author),
                    summary_html = COALESCE(excluded.summary_html, rss_articles.summary_html),
                    snippet = CASE WHEN length(excluded.snippet) > 0 THEN excluded.snippet ELSE rss_articles.snippet END,
                    image_url = COALESCE(excluded.image_url, rss_articles.image_url),
                    published_at = CASE
                        WHEN rss_articles.published_at > 0 AND excluded.published_at >= excluded.fetched_at - $UNDATED_WITHIN_MS
                            THEN rss_articles.published_at
                        WHEN excluded.published_at > 0 THEN excluded.published_at
                        ELSE rss_articles.published_at END,
                    fetched_at = excluded.fetched_at,
                    comments_url = COALESCE(excluded.comments_url, rss_articles.comments_url),
                    comment_count = COALESCE(excluded.comment_count, rss_articles.comment_count),
                    score = COALESCE(excluded.score, rss_articles.score),
                    sponsored = excluded.sponsored,
                    word_count = CASE WHEN rss_articles.cached_full_html IS NOT NULL THEN rss_articles.word_count
                        ELSE COALESCE(excluded.word_count, rss_articles.word_count) END
                """.trimIndent()
            val stmt = db.compileStatement(sql)
            for (article in articles) {
                stmt.clearBindings()
                stmt.bindString(1, article.externalId)
                stmt.bindLong(2, feedId)
                stmt.bindString(3, article.title)
                stmt.bindString(4, article.link)
                if (article.author != null) stmt.bindString(5, article.author) else stmt.bindNull(5)
                if (article.summaryHtml != null) stmt.bindString(6, article.summaryHtml) else stmt.bindNull(6)
                stmt.bindString(7, article.snippet)
                if (article.imageUrl != null) stmt.bindString(8, article.imageUrl) else stmt.bindNull(8)
                stmt.bindLong(9, if (article.publishedAt > 0L) article.publishedAt else fetchedAt)
                stmt.bindLong(10, fetchedAt)
                if (article.commentsUrl != null) stmt.bindString(11, article.commentsUrl) else stmt.bindNull(11)
                if (article.commentCount != null) stmt.bindLong(12, article.commentCount.toLong()) else stmt.bindNull(12)
                if (article.score != null) stmt.bindLong(13, article.score.toLong()) else stmt.bindNull(13)
                if (article.wordCount != null) stmt.bindLong(14, article.wordCount.toLong()) else stmt.bindNull(14)
                stmt.bindLong(15, if (SponsoredItems.isSponsored(article)) 1L else 0L)
                stmt.execute()
            }
            // Keep the newest MAX_ARTICLES_PER_FEED per feed so the database stays fast indefinitely. Posts
            // marked as sponsored are counted by themselves: nobody sees them, so they must not push others out.
            // Stories that taste is learned from stay as well, or a busy feed would forget it in a few days, and
            // so do those opened lately: they tell which feeds the person has been reading.
            for (sponsored in 0..1) {
                db.execSQL(
                    """
                    DELETE FROM rss_articles
                    WHERE feed_id = ?1 AND sponsored = ?2 AND id NOT IN (
                        SELECT id FROM rss_articles WHERE feed_id = ?1 AND sponsored = ?2
                        ORDER BY published_at DESC LIMIT $MAX_ARTICLES_PER_FEED
                    ) AND id NOT IN ($WITH_TASTE)
                    AND id NOT IN (SELECT article_id FROM rss_signals WHERE created_at >= ?3)
                    """.trimIndent(),
                    arrayOf<Any>(feedId, sponsored, fetchedAt - (LATELY_DAYS * MS_PER_DAY).toLong()),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * The server said that nothing changed since its last full answer, so what was in that answer is still in
     * the feed. Without this such a story would be removed for its age and come back as unread.
     */
    fun renewLastAnswer(
        feedId: Long,
        fetchedAt: Long,
    ) = writableDatabase.execSQL(
        "UPDATE rss_articles SET fetched_at = ?1 WHERE feed_id = ?2 AND fetched_at > 0 AND " +
            "fetched_at = (SELECT MAX(fetched_at) FROM rss_articles WHERE feed_id = ?2)",
        arrayOf<Any>(fetchedAt, feedId),
    )

    fun getRecentArticles(
        feedId: Long? = null,
        limit: Int = 400,
        hideSponsored: Boolean = false,
    ): List<RssArticle> {
        val db = readableDatabase
        val out = mutableListOf<RssArticle>()
        val where = "WHERE $IN_LISTS" + (if (feedId != null) " AND a.feed_id = ?" else "") + shownOnly(hideSponsored)
        val args = if (feedId != null) arrayOf(feedId.toString(), limit.toString()) else arrayOf(limit.toString())
        val sql =
            """
            SELECT $ARTICLE_SELECT_COLUMNS
            FROM rss_articles a
            INNER JOIN rss_feeds f ON f.id = a.feed_id
            $where
            ORDER BY a.published_at DESC, a.fetched_at DESC
            LIMIT ?
            """.trimIndent()
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out += c.toRssArticle()
        }
        return out
    }

    fun getCachedArticleByLink(link: String): RssArticle? {
        val db = readableDatabase
        val sql =
            """
            SELECT $ARTICLE_SELECT_COLUMNS
            FROM rss_articles a
            INNER JOIN rss_feeds f ON f.id = a.feed_id
            WHERE a.link = ?
            LIMIT 1
            """.trimIndent()
        db.rawQuery(sql, arrayOf(link)).use { c ->
            return if (c.moveToNext()) c.toRssArticle() else null
        }
    }

    fun markArticleRead(
        articleId: String,
        isRead: Boolean,
    ) {
        val cv = ContentValues().apply { put("is_read", if (isRead) 1 else 0) }
        writableDatabase.update("rss_articles", cv, "id = ?", arrayOf(articleId))
    }

    /** Sets is_read for [ids] in one transaction; returns the ids whose value actually changed. */
    fun markArticlesRead(
        ids: Collection<String>,
        isRead: Boolean,
    ): List<String> {
        val distinct = ids.distinct()
        if (distinct.isEmpty()) return emptyList()
        val target = if (isRead) 1 else 0
        val changed = ArrayList<String>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            distinct.chunked(MAX_SQL_VARIABLES_PER_QUERY).forEach { chunk ->
                val marks = chunk.joinToString(",") { "?" }
                db.rawQuery(
                    "SELECT id FROM rss_articles WHERE is_read != ? AND id IN ($marks)",
                    arrayOf(target.toString()) + chunk.toTypedArray(),
                ).use { c -> while (c.moveToNext()) changed.add(c.getString(0)) }
                val cv = ContentValues().apply { put("is_read", target) }
                db.update("rss_articles", cv, "id IN ($marks)", chunk.toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return changed
    }

    fun markLinkRead(link: String) {
        val cv = ContentValues().apply { put("is_read", 1) }
        writableDatabase.update("rss_articles", cv, "link = ?", arrayOf(link))
    }

    /** Marks every article (of one feed) as read; with [hideSponsored], posts nobody can see keep their mark. */
    fun markAllRead(
        feedId: Long? = null,
        hideSponsored: Boolean = false,
    ) {
        val cv = ContentValues().apply { put("is_read", 1) }
        val where = (if (feedId != null) "feed_id = ?" else "1 = 1") + shownOnly(hideSponsored)
        writableDatabase.update("rss_articles", cv, where, feedId?.let { arrayOf(it.toString()) })
    }

    fun cacheFullArticle(
        link: String,
        fullHtml: String,
        byline: String?,
        siteName: String?,
        wordCount: Int? = null,
    ) {
        val cv =
            ContentValues().apply {
                put("cached_full_html", fullHtml)
                if (wordCount != null) put("word_count", wordCount)
                if (!byline.isNullOrBlank()) put("cached_byline", byline)
                if (!siteName.isNullOrBlank()) put("cached_site_name", siteName)
            }
        writableDatabase.update("rss_articles", cv, "link = ?", arrayOf(link))
    }

    /**
     * Writes discussion counts learned from a Discussion fetch onto every article whose
     * `comments_url` equals [commentsUrl]. A null value keeps the stored one. Returns rows updated.
     */
    fun updateDiscussionMeta(
        commentsUrl: String,
        commentCount: Int?,
        score: Int?,
    ): Int {
        val db = writableDatabase
        val stmt =
            db.compileStatement(
                "UPDATE rss_articles SET comment_count = COALESCE(?, comment_count), score = COALESCE(?, score) WHERE comments_url = ?",
            )
        stmt.bindLongOrNull(1, commentCount?.toLong())
        stmt.bindLongOrNull(2, score?.toLong())
        stmt.bindString(3, commentsUrl)
        return stmt.executeUpdateDelete()
    }

    private fun android.database.sqlite.SQLiteStatement.bindLongOrNull(
        index: Int,
        value: Long?,
    ) {
        if (value != null) bindLong(index, value) else bindNull(index)
    }

    /**
     * Drops only the cached full-text columns. Article rows, read state, and feed sync
     * markers (etag, last_modified, last_synced_at) are kept.
     */
    fun clearArticleCache() {
        val cv =
            ContentValues().apply {
                putNull("cached_full_html")
                putNull("cached_byline")
                putNull("cached_site_name")
                putNull("word_count")
            }
        writableDatabase.update(
            "rss_articles",
            cv,
            "cached_full_html IS NOT NULL OR cached_byline IS NOT NULL OR cached_site_name IS NOT NULL OR word_count IS NOT NULL",
            null,
        )
    }

    /** Unread articles in the whole database (or one feed): the exact scope [markAllRead] changes. */
    fun countUnread(
        feedId: Long? = null,
        hideSponsored: Boolean = false,
    ): Long =
        readableDatabase
            .rawQuery(
                "SELECT COUNT(*) FROM rss_articles WHERE is_read = 0" +
                    (if (feedId != null) " AND feed_id = ?" else "") + shownOnly(hideSponsored),
                feedId?.let { arrayOf(it.toString()) },
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    /** Number of articles that currently hold saved full-text, byline or site name. */
    fun countCachedArticles(): Long =
        readableDatabase
            .rawQuery(
                "SELECT COUNT(*) FROM rss_articles WHERE cached_full_html IS NOT NULL OR cached_byline IS NOT NULL OR cached_site_name IS NOT NULL",
                null,
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    fun recordSignal(
        articleId: String,
        signalType: RssSignalType,
        createdAt: Long = System.currentTimeMillis(),
    ) {
        val db = writableDatabase
        // Explicit positive/negative reactions are mutually exclusive per article.
        if (signalType == RssSignalType.MORE_LIKE_THIS) {
            db.delete("rss_signals", "article_id = ? AND signal_type = ?", arrayOf(articleId, RssSignalType.LESS_LIKE_THIS.name))
        } else if (signalType == RssSignalType.LESS_LIKE_THIS) {
            db.delete("rss_signals", "article_id = ? AND signal_type = ?", arrayOf(articleId, RssSignalType.MORE_LIKE_THIS.name))
        }
        val cv =
            ContentValues().apply {
                put("article_id", articleId)
                put("signal_type", signalType.name)
                put("created_at", createdAt)
            }
        db.insertWithOnConflict("rss_signals", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeSignal(
        articleId: String,
        signalType: RssSignalType,
    ) {
        writableDatabase.delete(
            "rss_signals",
            "article_id = ? AND signal_type = ?",
            arrayOf(articleId, signalType.name),
        )
    }

    /** The newest signals. Openings are counted by themselves: they are many, and would push out the likes. */
    fun getAllSignals(): List<RssArticleSignal> =
        newestSignals("signal_type != ?", MAX_SIGNALS_OF_TASTE) + newestSignals("signal_type = ?", MAX_SIGNALS_OF_OPENING)

    private fun newestSignals(
        comparedWithOpened: String,
        limit: Int,
    ): List<RssArticleSignal> {
        val out = mutableListOf<RssArticleSignal>()
        readableDatabase
            .rawQuery(
                "SELECT article_id, signal_type, created_at FROM rss_signals WHERE $comparedWithOpened ORDER BY created_at DESC LIMIT ?",
                arrayOf(RssSignalType.OPENED.name, limit.toString()),
            ).use { c ->
                while (c.moveToNext()) {
                    val type = RssSignalType.fromStored(c.getString(1)) ?: continue
                    out +=
                        RssArticleSignal(
                            articleId = c.getString(0),
                            type = type,
                            createdAt = c.getLong(2),
                        )
                }
            }
        return out
    }

    /**
     * Drops old read articles; with [hideSponsored] sponsored ones too, which nobody can read while they are hidden.
     * Of the newest ones the reader liked, disliked, saved, shared, posted about or read through, the title and
     * the first lines stay for learning taste, which would be gone two weeks later without them. They are in no
     * list any more, and their text is removed like that of all others.
     */
    fun pruneArticlesOlderThan(
        cutoffEpochMs: Long,
        hideSponsored: Boolean = false,
    ): Int {
        val isOld = "fetched_at < ? AND (is_read = 1" + (if (hideSponsored) " OR sponsored = 1" else "") + ")"
        val cutoff = arrayOf(cutoffEpochMs.toString())
        val db = writableDatabase
        db.beginTransaction()
        try {
            val deleted = db.delete("rss_articles", "$isOld AND id NOT IN ($WITH_TASTE)", cutoff)
            val emptied = db.update("rss_articles", onlyForTaste(), "$isOld AND (fetched_at > 0 OR cached_full_html IS NOT NULL)", cutoff)
            db.setTransactionSuccessful()
            return deleted + emptied
        } finally {
            db.endTransaction()
        }
    }

    private fun onlyForTaste() =
        ContentValues().apply {
            put("fetched_at", 0L)
            // Nobody can read it any more, so it must not count as unread either.
            put("is_read", 1)
            listOf("author", "summary_html", "image_url", "comments_url", "cached_full_html", "cached_byline", "cached_site_name").forEach(::putNull)
        }

    companion object {
        internal const val DB_NAME = "crux_rss.db"
        private const val DB_VERSION = 4
        private const val CREATE_COMMENTS_INDEX =
            "CREATE INDEX IF NOT EXISTS idx_rss_articles_comments ON rss_articles(comments_url)"
        private const val MAX_ARTICLES_PER_FEED = 150
        private const val MAX_ARTICLES_WITH_TASTE = 300
        private const val MAX_SIGNALS_OF_TASTE = 2_000
        private const val MAX_SIGNALS_OF_OPENING = 500

        /**
         * A post without a date gets the time of the fetch from the parser. A date this close to the fetch is
         * taken for one of those, and the time the post was first seen is kept, or it would look new every time.
         */
        private const val UNDATED_WITHIN_MS = 2 * 60 * 1000L

        /** Ids of the stories with the newest signals that say something about taste. Opening one says nothing. */
        internal val WITH_TASTE =
            "SELECT s.article_id FROM rss_signals s INNER JOIN rss_articles t ON t.id = s.article_id WHERE s.signal_type IN (" +
                RssSignalType.entries.filter { it.weight != 0.0 }.joinToString(",") { "'${it.name}'" } +
                ") GROUP BY s.article_id ORDER BY MAX(s.created_at) DESC LIMIT $MAX_ARTICLES_WITH_TASTE"

        /** For a WHERE over articles named a: without those of which only what taste needs is left. */
        internal const val IN_LISTS = "a.fetched_at > 0"

        /** Added to a WHERE: only posts not marked as sponsored, or everything. */
        internal fun shownOnly(hideSponsored: Boolean): String = if (hideSponsored) " AND sponsored = 0" else ""
    }
}

/**
 * One-time migration from Crux v1's legacy Room3 `app.db` (`DbRssSources`) into [RssDatabase],
 * so existing users upgrading from v1.0.16 keep every subscribed RSS feed automatically.
 * Brand-new installs start with an empty library: onboarding adds the user's chosen starter feeds,
 * so a fresh install is never mistaken for a returning user.
 */
internal object LegacyRssMigrator {
    private const val PREFS_NAME = "crux_rss_meta"
    private const val KEY_INITIALIZED = "rss_v2_initialized"
    private const val TAG = "LegacyRssMigrator"

    fun ensureInitialized(
        context: Context,
        db: RssDatabase,
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_INITIALIZED, false)) return

        importLegacyFeeds(context, db)
        prefs.edit { putBoolean(KEY_INITIALIZED, true) }
    }

    internal fun importLegacyFeeds(
        context: Context,
        targetDb: RssDatabase,
        legacyDbFile: java.io.File = context.applicationContext.getDatabasePath("app.db"),
    ): Int {
        if (!legacyDbFile.exists() || !legacyDbFile.canRead()) return 0
        var count = 0
        runCatching {
            SQLiteDatabase.openDatabase(legacyDbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { legacy ->
                legacy.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name='DbRssSources'",
                    null,
                ).use { check ->
                    if (!check.moveToFirst()) return 0
                }
                legacy.rawQuery(
                    "SELECT url, title, icon, displayMode, type FROM DbRssSources",
                    null,
                ).use { c ->
                    while (c.moveToNext()) {
                        val url = c.getString(0)?.trim().orEmpty()
                        val title = c.getString(1)?.trim().orEmpty()
                        val icon = c.getString(2)?.trim()?.takeIf { it.isNotEmpty() }
                        val mode = RssFeedDisplayMode.fromStored(c.getString(3))
                        val type = c.getString(4)?.trim().orEmpty()
                        if (url.isNotEmpty() && (type.isEmpty() || type.equals("RSS", ignoreCase = true))) {
                            targetDb.upsertFeed(
                                url = url,
                                title = title.ifEmpty { url },
                                iconUrl = icon,
                                displayMode = mode,
                            )
                            count++
                        }
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Skipped legacy DbRssSources import: ${SafeLog.describe(err)}")
        }
        return count
    }
}

/** SQLite default variable limit is 999; stay below it. */
private const val MAX_SQL_VARIABLES_PER_QUERY = 900
