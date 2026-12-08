package org.crux.ui.screen.rss

import org.crux.rss.FULL_BODY_MIN_WORDS
import org.crux.rss.RssArticle
import org.crux.rss.discussionSiteOf
import org.crux.ui.screen.home.MAX_SAVED_HTML_CHARS

/** What the depth line and Discussion action on an article card need, derived once from the article. */
internal data class CardDepthMeta(
    val readingMinutes: Int?,
    val commentCount: Int?,
    val discussionUrl: String?,
) {
    val isEmpty: Boolean get() = readingMinutes == null && commentCount == null
}

/**
 * Reading time shows only when the whole piece is known (a dek would read "1 min"). Comment counts and the
 * discussion URL are limited to Hacker News and Lobsters story pages, so a blog's `#respond` link never counts.
 */
internal fun cardDepthMeta(article: RssArticle): CardDepthMeta {
    val minutes =
        article.wordCount
            ?.takeIf { it >= FULL_BODY_MIN_WORDS }
            ?.let { org.crux.rss.readingMinutes(it) }
    val discussionUrl = article.commentsUrl?.takeIf { discussionSiteOf(it) != null }
    return CardDepthMeta(
        readingMinutes = minutes,
        commentCount = if (discussionUrl != null) article.commentCount else null,
        discussionUrl = discussionUrl,
    )
}

/**
 * The article body to keep with a reading-list save: the cached extraction, else the feed body when it is
 * the complete piece. Null when there is nothing worth keeping or it exceeds [MAX_SAVED_HTML_CHARS].
 */
internal fun savedHtmlFor(article: RssArticle): String? {
    val html =
        article.cachedFullHtml?.takeIf { it.isNotBlank() }
            ?: article.summaryHtml?.takeIf { it.isNotBlank() && (article.wordCount ?: 0) >= FULL_BODY_MIN_WORDS }
    return html?.takeIf { it.length <= MAX_SAVED_HTML_CHARS }
}
