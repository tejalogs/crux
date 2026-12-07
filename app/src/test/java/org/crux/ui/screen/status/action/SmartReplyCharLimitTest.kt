package org.crux.ui.screen.status.action

import org.crux.data.ai.scribe.SmartReplyPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SmartReplyCharLimitTest {
    @Test
    fun eachPlatformHasItsOwnLimit() {
        assertEquals(280, SmartReplyPlatform.X.charLimit)
        assertEquals(500, SmartReplyPlatform.Mastodon.charLimit)
        assertEquals(1250, SmartReplyPlatform.LinkedIn.charLimit)
        assertEquals(10000, SmartReplyPlatform.Reddit.charLimit)
        assertNull(SmartReplyPlatform.Other.charLimit)
    }

    @Test
    fun limitFollowsTheStatusKeyHost() {
        assertEquals(1250, SmartReplyPlatform.fromHost("linkedin").charLimit)
        assertEquals(500, SmartReplyPlatform.fromHost("mastodon").charLimit)
    }

    @Test
    fun xCountsLinksAndEmojiItsOwnWay() {
        val text = "see https://example.com/a/very/long/path 😀"
        assertEquals(4 + 23 + 1 + 2, smartReplyCharCount(SmartReplyPlatform.X, text))
    }

    @Test
    fun otherPlatformsCountPlainLength() {
        val text = "see https://example.com/a/very/long/path"
        assertEquals(text.length, smartReplyCharCount(SmartReplyPlatform.Mastodon, text))
        assertEquals(text.length, smartReplyCharCount(SmartReplyPlatform.LinkedIn, text))
    }

    @Test
    fun longDraftIsNeverTruncatedByTheCounter() {
        val text = "a".repeat(600)
        assertEquals(600, smartReplyCharCount(SmartReplyPlatform.X, text))
    }
}
