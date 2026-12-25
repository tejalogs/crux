package org.crux.ui.screen.rss

import org.crux.rss.RssArticle
import org.crux.rss.RssFeedDisplayMode
import org.crux.ui.route.Route
import org.crux.ui.screen.home.ExtractedSocialPost

/** The reader page for [article], or null when its feed is set to open in the browser. */
internal fun readerRouteFor(article: RssArticle): Route.Rss.Detail? =
    when (article.feedDisplayMode) {
        RssFeedDisplayMode.OPEN_IN_BROWSER -> null
        RssFeedDisplayMode.DESCRIPTION_ONLY ->
            Route.Rss.Detail(
                url = article.link,
                descriptionHtml = article.summaryHtml,
                title = article.title,
                fallbackHtml = article.summaryHtml,
            )
        RssFeedDisplayMode.FULL_CONTENT ->
            Route.Rss.Detail(
                url = article.link,
                title = article.title,
                fallbackHtml = article.summaryHtml,
            )
    }

/** What the bookmark sheet needs to keep [article]. */
internal fun bookmarkOf(article: RssArticle): ExtractedSocialPost =
    ExtractedSocialPost(
        id = article.link,
        title = article.title,
        authorName = article.author?.takeIf { it.isNotBlank() } ?: article.feedTitle,
        authorHandle = "rss",
        authorAvatarUrl = article.feedIconUrl,
        contentText = article.snippet.ifBlank { article.title },
        sourceUrl = article.link,
        platformId = "rss",
        mediaUrls = listOfNotNull(article.imageUrl),
        contentHtml = savedHtmlFor(article),
    )

/** True when [query] is in the title, the text, the feed's name or the author. An empty one matches all. */
internal fun RssArticle.matches(query: String): Boolean {
    val wanted = query.trim()
    return wanted.isEmpty() || listOfNotNull(title, snippet, feedTitle, author).any { it.contains(wanted, ignoreCase = true) }
}

/** The articles on screen: digest picks when the digest is shown and non-empty, else the list. */
internal fun articlesShownInView(
    showDigest: Boolean,
    digestArticles: List<RssArticle>,
    displayed: List<RssArticle>,
): List<RssArticle> = if (showDigest && digestArticles.isNotEmpty()) digestArticles else displayed

/** Ids of the unread articles in [visible]: the set a "mark all read" tap should touch. */
internal fun unreadIdsForMarkRead(visible: List<RssArticle>): List<String> = visible.filter { !it.isRead }.map { it.id }
