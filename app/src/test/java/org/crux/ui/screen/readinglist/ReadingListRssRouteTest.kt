package org.crux.ui.screen.readinglist

import org.crux.ui.route.Route
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingListRssRouteTest {
    @Test
    fun rssItemOpensReaderWithUrlAndTitle() {
        val route = rssReaderRouteFor("rss", "https://example.com/essay", "An essay")
        assertEquals(Route.Rss.Detail(url = "https://example.com/essay", title = "An essay"), route)
    }

    @Test
    fun platformMatchIsCaseAndWhitespaceTolerant() {
        assertEquals("https://example.com/a", rssReaderRouteFor(" RSS ", "https://example.com/a", null)?.url)
    }

    @Test
    fun routeCarriesNoHtml() {
        val route = rssReaderRouteFor("rss", "https://example.com/a", "T")!!
        assertNull(route.descriptionHtml)
        assertNull(route.fallbackHtml)
    }

    @Test
    fun blankTitleBecomesNull() {
        assertNull(rssReaderRouteFor("rss", "https://example.com/a", "  ")?.title)
    }

    @Test
    fun nonRssPlatformsReturnNull() {
        assertNull(rssReaderRouteFor("x", "https://x.com/a/status/1", "T"))
        assertNull(rssReaderRouteFor("reddit", "https://reddit.com/r/a", "T"))
        assertNull(rssReaderRouteFor("", "https://example.com", "T"))
    }

    @Test
    fun blankUrlReturnsNull() {
        assertNull(rssReaderRouteFor("rss", "   ", "T"))
    }
}
