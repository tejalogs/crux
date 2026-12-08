package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscussionUrlsTest {
    @Test
    fun acceptsHackerNewsItemAndLobstersStoryUrls() {
        assertEquals(50783703L, hackerNewsItemId("https://news.ycombinator.com/item?id=50783703"))
        assertEquals("ysw16u", lobstersShortId("https://lobste.rs/s/ysw16u/some_slug"))
        assertEquals("ysw16u", lobstersShortId("https://lobste.rs/s/ysw16u"))
        assertEquals(DiscussionSite.HACKER_NEWS, discussionSiteOf("https://news.ycombinator.com/item?id=1"))
        assertEquals(DiscussionSite.LOBSTERS, discussionSiteOf("https://lobste.rs/s/ysw16u/slug"))
    }

    @Test
    fun acceptsExtraQueryParametersAroundTheId() {
        assertEquals(42L, hackerNewsItemId("https://news.ycombinator.com/item?p=2&id=42"))
    }

    @Test
    fun rejectsQuantaCommentsFormAndLookalikeHosts() {
        assertNull(discussionSiteOf("https://www.quantamagazine.org/some-story/#respond"))
        assertNull(discussionSiteOf("https://news.ycombinator.com.evil.com/item?id=1"))
        assertNull(discussionSiteOf("https://evil.com/news.ycombinator.com/item?id=1"))
        assertNull(discussionSiteOf("https://lobste.rs.evil.com/s/ysw16u/slug"))
        assertNull(discussionSiteOf("https://user@news.ycombinator.com/item?id=1"))
    }

    @Test
    fun rejectsPlainHttpShapes() {
        assertNull(hackerNewsItemId("http://news.ycombinator.com/item?id=1"))
        assertNull(lobstersShortId("http://lobste.rs/s/ysw16u/slug"))
        assertNull(discussionSiteOf("http://lobste.rs/s/ysw16u/slug"))
    }

    @Test
    fun rejectsNonNumericOrMissingIds() {
        assertNull(hackerNewsItemId("https://news.ycombinator.com/item?id=abc"))
        assertNull(hackerNewsItemId("https://news.ycombinator.com/item?id="))
        assertNull(hackerNewsItemId("https://news.ycombinator.com/item"))
        assertNull(hackerNewsItemId("https://news.ycombinator.com/user?id=42"))
        assertNull(hackerNewsItemId("https://news.ycombinator.com/best"))
    }

    @Test
    fun rejectsNonStoryLobstersPaths() {
        assertNull(lobstersShortId("https://lobste.rs/u/someone"))
        assertNull(lobstersShortId("https://lobste.rs/s/toolongid/slug"))
        assertNull(lobstersShortId("https://lobste.rs/s/AB12CD/slug"))
        assertNull(lobstersShortId("https://lobste.rs/top/1w.rss"))
    }

    @Test
    fun handlesNullBlankAndGarbage() {
        assertNull(discussionSiteOf(null))
        assertNull(discussionSiteOf(""))
        assertNull(discussionSiteOf("not a url at all"))
        assertNull(hackerNewsItemId(null))
        assertNull(lobstersShortId(null))
    }

    @Test
    fun buildsCanonicalUrls() {
        assertEquals("https://news.ycombinator.com/item?id=77", hackerNewsItemUrl(77L))
        assertEquals("https://lobste.rs/s/ysw16u.json", lobstersStoryJsonUrl("ysw16u"))
    }
}
