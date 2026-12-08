package org.crux.rss

import com.fleeksoft.ksoup.Ksoup

/** Pure decisions the repository makes about when a feed body is enough and when a sync can wait. */
internal object ReaderPolicy {
    private const val NON_CONTENT_SELECTOR = "script, style, noscript, iframe"

    /**
     * The feed body to show as the whole article, or null when neither body is long enough.
     *
     * Picks the body with more words from [fallbackHtml] and [cachedSummaryHtml]; it counts as the
     * full article only with at least [FULL_BODY_MIN_WORDS] words. The result has `script`, `style`,
     * `noscript` and `iframe` removed.
     */
    fun fullFeedBody(
        fallbackHtml: String?,
        cachedSummaryHtml: String?,
    ): String? {
        val best =
            listOf(fallbackHtml, cachedSummaryHtml)
                .filter { !it.isNullOrBlank() }
                .map { it.orEmpty() to (countWordsInHtml(it) ?: 0) }
                .maxByOrNull { it.second }
                ?: return null
        if (best.second < FULL_BODY_MIN_WORDS) return null
        return stripNonContent(best.first).takeIf { it.isNotBlank() }
    }

    /**
     * True when a sync of a feed with [profile] should wait: it was synced less than the profile's
     * `minRefreshMs` ago and its last attempt did not fail. Applies even to a forced sync, and a
     * failed feed is always retried.
     */
    fun shouldSkipSync(
        profile: FeedDepthProfile?,
        lastSyncedAt: Long,
        lastError: String?,
        nowMs: Long,
    ): Boolean {
        val minRefresh = profile?.minRefreshMs ?: return false
        if (minRefresh <= 0L || lastSyncedAt <= 0L || !lastError.isNullOrBlank()) return false
        val elapsed = nowMs - lastSyncedAt
        return elapsed in 0 until minRefresh
    }

    private fun stripNonContent(html: String): String {
        val body = Ksoup.parse(html).body()
        body.select(NON_CONTENT_SELECTOR).remove()
        return body.html().trim()
    }
}
