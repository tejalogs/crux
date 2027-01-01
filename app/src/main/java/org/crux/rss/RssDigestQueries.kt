package org.crux.rss

/** Rows read for the Digest in all, shared out between the feeds. */
private const val MAX_DIGEST_ROWS = 900
private const val MAX_DIGEST_ROWS_PER_FEED = 30
private const val MIN_DIGEST_ROWS_PER_FEED = 6

/**
 * Like [ARTICLE_SELECT_COLUMNS], but without the texts: ranking needs none, and they are nearly all of a
 * row's size. An empty saved text says that the page was read in full, so its word count can be trusted.
 */
private val DIGEST_SELECT_COLUMNS =
    ARTICLE_SELECT_COLUMNS
        .replace("a.summary_html", "NULL")
        .replace("a.cached_full_html", "CASE WHEN a.cached_full_html IS NULL THEN NULL ELSE '' END")

private const val FROM_ARTICLES = "FROM rss_articles a INNER JOIN rss_feeds f ON f.id = a.feed_id"

/**
 * The newest stories of each feed by itself, read ones included. Taking the newest of all feeds together
 * would leave a monthly magazine without a single story as soon as a few busy sites are followed.
 */
internal fun RssDatabase.newestRowsPerFeed(
    feedIds: List<Long>,
    hideSponsored: Boolean,
): List<RssArticle> {
    if (feedIds.isEmpty()) return emptyList()
    val perFeed = (MAX_DIGEST_ROWS / feedIds.size).coerceIn(MIN_DIGEST_ROWS_PER_FEED, MAX_DIGEST_ROWS_PER_FEED)
    val sql =
        "SELECT $DIGEST_SELECT_COLUMNS $FROM_ARTICLES WHERE a.feed_id = ? AND ${RssDatabase.IN_LISTS}${RssDatabase.shownOnly(hideSponsored)} " +
            // Stories without a date share one time; the order in which they came is that of their feed.
            "ORDER BY a.published_at DESC, a.fetched_at DESC, a.rowid ASC LIMIT ?"
    return feedIds.flatMap { articlesFrom(sql, arrayOf(it.toString(), perFeed.toString())) }
}

/** The stories taste is learned from, however old: those kept from pruning for that reason. */
internal fun RssDatabase.rowsWithTaste(): List<RssArticle> =
    articlesFrom("SELECT $DIGEST_SELECT_COLUMNS $FROM_ARTICLES WHERE a.id IN (${RssDatabase.WITH_TASTE})", emptyArray())

/** Feeds of which the person did anything with a story since [sinceMs], if only opening it. */
internal fun RssDatabase.feedsWithSignalSince(sinceMs: Long): Set<Long> =
    readableDatabase
        .rawQuery(
            "SELECT DISTINCT a.feed_id FROM rss_signals s INNER JOIN rss_articles a ON a.id = s.article_id WHERE s.created_at >= ?",
            arrayOf(sinceMs.toString()),
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }

/** True when [query] is in one of [texts], whatever the capitals. An empty one is in all. */
internal fun isFoundIn(
    query: String,
    vararg texts: String?,
): Boolean = query.trim().let { wanted -> wanted.isEmpty() || texts.any { it != null && it.contains(wanted, ignoreCase = true) } }

private const val MAX_FOUND = 200

/**
 * The newest stories with [query] in the title, the text, the feed's name or the author, out of all that are
 * stored. Compared here and not in SQL, which knows capitals of English letters only.
 */
internal fun RssDatabase.searchArticles(
    query: String,
    feedId: Long?,
    hideSponsored: Boolean,
): List<RssArticle> {
    val sql =
        "SELECT a.id, a.title, a.snippet, f.title, a.author $FROM_ARTICLES WHERE ${RssDatabase.IN_LISTS}" +
            (if (feedId != null) " AND a.feed_id = ?" else "") + RssDatabase.shownOnly(hideSponsored) +
            " ORDER BY a.published_at DESC"
    val ids =
        readableDatabase.rawQuery(sql, feedId?.let { arrayOf(it.toString()) }).use { c ->
            buildList {
                while (size < MAX_FOUND && c.moveToNext()) {
                    if (isFoundIn(query, c.getString(1), c.getString(2), c.getString(3), c.getString(4))) add(c.getString(0))
                }
            }
        }
    return articlesByIds(ids).sortedByDescending { it.publishedAt }
}

/** Whole rows for a short list of ids; ids of stories that are gone are left out. */
internal fun RssDatabase.articlesByIds(ids: Collection<String>): List<RssArticle> {
    if (ids.isEmpty()) return emptyList()
    val marks = ids.joinToString(",") { "?" }
    return articlesFrom("SELECT $ARTICLE_SELECT_COLUMNS $FROM_ARTICLES WHERE a.id IN ($marks)", ids.toTypedArray())
}

private fun RssDatabase.articlesFrom(
    sql: String,
    args: Array<String>,
): List<RssArticle> = readableDatabase.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(c.toRssArticle()) } }
