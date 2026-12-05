package org.crux.ui.screen.rss

import kotlin.test.Test
import kotlin.test.assertEquals

class SharedFeedUrlTest {
    @Test
    fun bareUrlIsKept() {
        assertEquals("https://example.com/feed.xml", sharedFeedUrl("https://example.com/feed.xml"))
    }

    @Test
    fun firstUrlIsPulledOutOfSharedText() {
        assertEquals(
            "https://example.com/post",
            sharedFeedUrl("Great read: https://example.com/post via @someone https://other.example/x"),
        )
    }

    @Test
    fun trailingPunctuationIsDropped() {
        assertEquals("https://example.com/post", sharedFeedUrl("Read this (https://example.com/post)."))
    }

    @Test
    fun textWithoutSchemeIsTrimmedAndKept() {
        assertEquals("example.com", sharedFeedUrl("  example.com \n"))
    }

    @Test
    fun balancedClosingParenthesisIsKept() {
        val url = "https://en.wikipedia.org/wiki/Foo_(bar)"
        assertEquals(url, sharedFeedUrl(url))
        assertEquals(url, sharedFeedUrl("See $url."))
    }

    @Test
    fun unbalancedClosingParenthesisIsDropped() {
        assertEquals("https://example.com/feed", sharedFeedUrl("(see https://example.com/feed)"))
    }

    @Test
    fun markdownEmphasisIsDropped() {
        assertEquals("https://example.com/feed", sharedFeedUrl("**https://example.com/feed**"))
        assertEquals("https://example.com/feed", sharedFeedUrl("_https://example.com/feed_"))
    }

    @Test
    fun cjkClosingPunctuationIsDropped() {
        assertEquals("https://example.jp/feed", sharedFeedUrl("\u300Chttps://example.jp/feed\u300D"))
        assertEquals("https://example.jp/feed", sharedFeedUrl("https://example.jp/feed\u3002"))
    }

    @Test
    fun feedSchemeInSharedTextIsRewritten() {
        assertEquals("https://example.com/rss", rewriteFeedScheme(sharedFeedUrl("feed://example.com/rss")))
        assertEquals("https://example.com/rss", rewriteFeedScheme(sharedFeedUrl("rss://example.com/rss")))
        assertEquals("https://example.com/rss", rewriteFeedScheme(sharedFeedUrl("feed:https://example.com/rss")))
    }

    @Test
    fun trailingSlashAndQueryCharactersAreKept() {
        assertEquals("https://example.com/feed/", sharedFeedUrl("https://example.com/feed/"))
        assertEquals("https://example.com/feed?a=1&b=", sharedFeedUrl("https://example.com/feed?a=1&b="))
        assertEquals("https://example.com/page#", sharedFeedUrl("https://example.com/page#"))
    }
}
