package org.crux.rss

import com.fleeksoft.ksoup.Ksoup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads one Hacker News or Lobsters discussion from the site itself and renders it as reader HTML.
 * [fetchText] does the (SSRF-guarded) network call.
 */
internal class DiscussionFetcher(
    private val fetchText: suspend (String) -> String,
) {
    suspend fun fetch(
        url: String,
        labels: DiscussionLabels,
        nowMs: Long,
    ): DiscussionDocument {
        val hnId = hackerNewsItemId(url)
        val lobstersId = lobstersShortId(url)
        val parsed =
            when {
                hnId != null -> {
                    val pageUrl = hackerNewsItemUrl(hnId)
                    val html = fetchText(pageUrl)
                    withContext(Dispatchers.Default) { DiscussionParser.parseHackerNewsItemPage(html, pageUrl) }
                }
                lobstersId != null -> {
                    val body = fetchText(lobstersStoryJsonUrl(lobstersId))
                    withContext(Dispatchers.Default) { DiscussionParser.parseLobstersStoryJson(body) }
                }
                else -> throw RssArticleExtractionException()
            }
        return withContext(Dispatchers.Default) { toDocument(parsed, labels, nowMs) }
    }

    private fun toDocument(
        parsed: ParsedDiscussion,
        labels: DiscussionLabels,
        nowMs: Long,
    ): DiscussionDocument {
        val html = DiscussionHtmlRenderer.render(parsed, labels, nowMs)
        val document =
            RssDocument(
                title = parsed.title,
                contentHtml = html,
                textContent = Ksoup.parse(html).text(),
                siteName = labels.siteLine(parsed.site.displayName),
                source = RssDocumentSource.Discussion,
            )
        return DiscussionDocument(document, parsed.commentCount, parsed.score)
    }
}
