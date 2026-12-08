package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedRssDirectoryTest {
    private val bestReadsUrls: List<String> = BestReadsDirectory.category.feeds.map { it.url }

    @Test
    fun everyUrlIsUniqueAndHttps() {
        val urls = CuratedRssDirectory.allFeeds.map { it.url }
        assertEquals(urls.size, urls.toSet().size)
        assertTrue(urls.all { it.startsWith("https://") })
    }

    @Test
    fun noThirdPartyProxiesOrPaywalledSources() {
        val urls = CuratedRssDirectory.allFeeds.map { it.url.lowercase() }
        assertFalse(urls.any { "hnrss.org" in it })
        assertFalse(urls.any { "rsshub" in it })
        assertFalse(urls.any { "thebrowser" in it })
    }

    @Test
    fun starterFeedsAreUnchangedAndListedInAllFeeds() {
        assertEquals(
            listOf(
                "https://feeds.arstechnica.com/arstechnica/index",
                "https://news.ycombinator.com/rss",
                "https://www.eff.org/rss/updates.xml",
                "https://simonwillison.net/atom/entries/",
            ),
            CuratedRssDirectory.starterFeeds.map { it.url },
        )
        val all = CuratedRssDirectory.allFeeds.map { it.url }.toSet()
        assertTrue(CuratedRssDirectory.starterFeeds.all { it.url in all })
    }

    @Test
    fun bestReadsIsFirstWithAeonAndQuantaLeading() {
        val first = CuratedRssDirectory.categories.first()
        assertEquals("Best reads", first.name)
        assertEquals(
            listOf("https://aeon.co/essays/feed.rss", "https://www.quantamagazine.org/feed/"),
            first.feeds.take(2).map { it.url },
        )
        assertEquals(12, first.feeds.size)
        assertTrue(first.feeds.all { it.category == "Best reads" })
    }

    @Test
    fun hackerNewsBestIsThirdSoItStaysOptIn() {
        assertEquals(BestReadsDirectory.HACKER_NEWS_BEST_URL, BestReadsDirectory.category.feeds[2].url)
    }

    @Test
    fun profileForCoversAllTwelveBestReadsUrlsAndNothingElse() {
        assertEquals(12, bestReadsUrls.size)
        bestReadsUrls.forEach { assertNotNull(it, BestReadsDirectory.profileFor(it)) }
        val others = CuratedRssDirectory.allFeeds.map { it.url }.filterNot { it in bestReadsUrls }
        assertTrue(others.isNotEmpty())
        others.forEach { assertNull(it, BestReadsDirectory.profileFor(it)) }
        assertNull(BestReadsDirectory.profileFor("https://example.org/feed"))
    }

    @Test
    fun profileForIgnoresWhitespaceAndTrailingSlash() {
        assertNotNull(BestReadsDirectory.profileFor("  https://www.quantamagazine.org/feed  "))
        assertNotNull(BestReadsDirectory.profileFor("https://aeon.co/essays/feed.rss/"))
    }

    @Test
    fun profilesMatchTheirRole() {
        val hn = BestReadsDirectory.profileFor(BestReadsDirectory.HACKER_NEWS_BEST_URL)!!
        assertTrue(hn.isCuratedDiscussion)
        assertFalse(hn.isLongForm)
        assertEquals(30L * 60L * 1000L, hn.minRefreshMs)
        val lobsters = BestReadsDirectory.profileFor(BestReadsDirectory.LOBSTERS_TOP_URL)!!
        assertTrue(lobsters.isCuratedDiscussion)
        assertEquals(0L, lobsters.minRefreshMs)
        val aeon = BestReadsDirectory.profileFor("https://aeon.co/essays/feed.rss")!!
        assertTrue(aeon.isLongForm)
        assertTrue(aeon.isSlow)
        assertFalse(FeedDepthProfile().isSlow)
    }
}
