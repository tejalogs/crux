package org.crux.rss

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class FilterPublicFeedsTest {
    private fun feed(url: String) = DiscoveredFeed(url = url, title = url, siteUrl = "https://example.com", iconUrl = null)

    @Test
    fun rejectedHostIsDroppedAndOrderKept() {
        val candidates =
            listOf(
                feed("https://a.example.com/feed"),
                feed("https://internal.example.com/feed"),
                feed("https://b.example.com/feed"),
            )
        val result =
            runBlocking {
                filterPublicFeeds(candidates) { !it.contains("internal") }
            }
        assertEquals(listOf("https://a.example.com/feed", "https://b.example.com/feed"), result.map { it.url })
    }
}
