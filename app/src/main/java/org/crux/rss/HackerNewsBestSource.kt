package org.crux.rss

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Builds the "Hacker News: Best" feed from the official Firebase API: one request for the ranked id
 * list, then one per story (at most [maxConcurrency] at a time), filtered on the device.
 */
internal class HackerNewsBestSource(
    private val fetchText: suspend (String) -> String,
    private val maxConcurrency: Int = DEFAULT_CONCURRENCY,
) {
    suspend fun fetch(nowMs: Long): ParsedFeed {
        val ids = HackerNewsApiParser.parseIdList(fetchText(FEED_URL), MAX_ITEMS)
        if (ids.isEmpty()) throw IOException("Hacker News best list was empty or malformed")
        val bodies = fetchItemBodies(ids)
        if (bodies.isEmpty()) throw IOException("Hacker News items could not be loaded")
        val articles =
            ids.indices
                .mapNotNull { bodies[it] }
                .mapNotNull(HackerNewsApiParser::parseItem)
                .mapNotNull { HackerNewsApiParser.toParsedArticle(it) }
                .map { if (it.publishedAt <= 0L) it.copy(publishedAt = nowMs) else it }
        return ParsedFeed(
            title = FEED_TITLE,
            siteUrl = SITE_URL,
            iconUrl = ICON_URL,
            articles = articles,
        )
    }

    /** Item bodies keyed by their position in [ids]; failed requests are left out. */
    private suspend fun fetchItemBodies(ids: List<Long>): Map<Int, String> {
        val bodies = ConcurrentHashMap<Int, String>()
        val permits = Semaphore(maxConcurrency.coerceAtLeast(1))
        withTimeoutOrNull(OVERALL_TIMEOUT_MS) {
            coroutineScope {
                ids.forEachIndexed { index, id ->
                    launch {
                        permits.withPermit {
                            try {
                                bodies[index] = fetchText(itemUrl(id))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // One bad item must not sink the feed; the caller throws if all fail.
                            }
                        }
                    }
                }
            }
        }
        return bodies.toMap()
    }

    companion object {
        const val FEED_URL = BestReadsDirectory.HACKER_NEWS_BEST_URL
        const val FEED_TITLE = "Hacker News: Best (150+ points)"
        const val SITE_URL = "https://news.ycombinator.com/best"
        const val ICON_URL = "https://news.ycombinator.com/favicon.ico"
        const val MAX_ITEMS = 30
        const val DEFAULT_CONCURRENCY = 4
        const val OVERALL_TIMEOUT_MS = 25_000L

        fun itemUrl(id: Long): String = "https://hacker-news.firebaseio.com/v0/item/$id.json"

        /** True when [url] is the Firebase best-stories list (trailing slash and case ignored). */
        fun handles(url: String): Boolean = url.trim().trimEnd('/').equals(FEED_URL, ignoreCase = true)
    }
}
