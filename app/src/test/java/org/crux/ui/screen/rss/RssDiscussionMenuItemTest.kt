package org.crux.ui.screen.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RssDiscussionMenuItemTest {
    private val hn = "https://news.ycombinator.com/item?id=42"
    private val lobsters = "https://lobste.rs/s/abc123/some_story"

    @Test
    fun offersHackerNewsAndLobstersThreads() {
        assertEquals(hn, discussionUrlToOffer(hn, "https://example.com/post"))
        assertEquals(lobsters, discussionUrlToOffer(lobsters, "https://example.com/post"))
    }

    @Test
    fun offersNothingWhenAlreadyOnTheDiscussion() {
        assertNull(discussionUrlToOffer(hn, hn))
    }

    @Test
    fun offersNothingForOtherCommentLinks() {
        assertNull(discussionUrlToOffer("https://www.quantamagazine.org/some-article/#respond", "https://example.com"))
        assertNull(discussionUrlToOffer(null, "https://example.com"))
    }
}
