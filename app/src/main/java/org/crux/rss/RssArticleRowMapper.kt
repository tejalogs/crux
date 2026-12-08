package org.crux.rss

import android.database.Cursor

/** Column list read by [toRssArticle]; the order is the cursor index contract (20 columns). */
internal const val ARTICLE_SELECT_COLUMNS: String =
    "a.id, a.feed_id, f.title, f.icon_url, f.display_mode, " +
        "a.title, a.link, a.author, a.summary_html, a.snippet, " +
        "a.image_url, a.published_at, a.is_read, " +
        "a.cached_full_html, a.cached_byline, a.cached_site_name, " +
        "a.comments_url, a.comment_count, a.score, a.word_count"

private fun Cursor.stringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)

private fun Cursor.intOrNull(index: Int): Int? = if (isNull(index)) null else getInt(index)

/** Maps the current row of a query built with [ARTICLE_SELECT_COLUMNS]. */
internal fun Cursor.toRssArticle(): RssArticle =
    RssArticle(
        id = getString(0),
        feedId = getLong(1),
        feedTitle = getString(2),
        feedIconUrl = getString(3),
        feedDisplayMode = RssFeedDisplayMode.fromStored(getString(4)),
        title = getString(5),
        link = getString(6),
        author = getString(7),
        summaryHtml = getString(8),
        snippet = getString(9),
        imageUrl = getString(10),
        publishedAt = getLong(11),
        isRead = getInt(12) != 0,
        cachedFullHtml = getString(13),
        cachedByline = getString(14),
        cachedSiteName = getString(15),
        commentsUrl = stringOrNull(16),
        commentCount = intOrNull(17),
        score = intOrNull(18),
        wordCount = intOrNull(19),
    )
