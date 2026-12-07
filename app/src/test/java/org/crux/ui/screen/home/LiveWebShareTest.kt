package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveWebShareTest {
    @Test
    fun xLinkCarriesTextAndUrl() {
        assertEquals(
            "https://x.com/intent/post?text=Hello%20world&url=https%3A%2F%2Fa.com%2Fb",
            LiveWebSite.X.shareUrl("Hello world", "https://a.com/b"),
        )
    }

    @Test
    fun linkedInPutsTheLinkInTheText() {
        assertEquals(
            "https://www.linkedin.com/feed/?shareActive=true&text=Hi%0A%0Ahttps%3A%2F%2Fa.com",
            LiveWebSite.LinkedIn.shareUrl("Hi", "https://a.com"),
        )
    }

    @Test
    fun redditLinkPostKeepsTitleAndUrlOnly() {
        assertEquals(
            "https://www.reddit.com/submit?title=Title&url=https%3A%2F%2Fa.com",
            LiveWebSite.Reddit.shareUrl("Title\nBody", "https://a.com"),
        )
    }

    @Test
    fun redditTextPostSendsBodyWithoutRepeatingTitle() {
        assertEquals(
            "https://www.reddit.com/submit?title=Title&text=Line%20one%0ALine%20two",
            LiveWebSite.Reddit.shareUrl("Title\nLine one\nLine two", ""),
        )
        assertEquals("https://www.reddit.com/submit?title=Only", LiveWebSite.Reddit.shareUrl("Only", ""))
    }

    @Test
    fun redditLinkPostCopiesBodyForFirstComment() {
        val clip = LiveWebSite.Reddit.shareClipboard("Title\n\nBody here\nmore", "https://a.com")
        assertEquals(ShareClipboard(ShareClipboardKind.RedditFirstComment, "Body here\nmore"), clip)
        assertNull(LiveWebSite.Reddit.shareClipboard("Title only", "https://a.com"))
        assertNull(LiveWebSite.Reddit.shareClipboard("Title\nBody", ""))
    }

    @Test
    fun instagramAndLinkedInCopyTheTextAndOthersDoNot() {
        assertEquals(
            ShareClipboard(ShareClipboardKind.InstagramCaption, "Hi"),
            LiveWebSite.Instagram.shareClipboard("Hi", "https://a.com"),
        )
        assertNull(LiveWebSite.Instagram.shareClipboard("  ", ""))
        assertEquals(
            ShareClipboard(ShareClipboardKind.LinkedInPaste, "Hi\n\nhttps://a.com"),
            LiveWebSite.LinkedIn.shareClipboard("Hi", "https://a.com"),
        )
        assertNull(LiveWebSite.X.shareClipboard("Hi", "https://a.com"))
        assertNull(LiveWebSite.Mastodon.shareClipboard("Hi", ""))
    }

    @Test
    fun backStepsToThePreviousSiteThenLeaves() {
        assertEquals(1, stepBackIndex(2))
        assertEquals(0, stepBackIndex(1))
        assertNull(stepBackIndex(0))
    }

    @Test
    fun instagramHasNoShareLink() {
        assertNull(LiveWebSite.Instagram.shareUrl("Hi", "https://a.com"))
    }

    @Test
    fun liveShareSitesIncludeAllSupportedPlatforms() {
        org.junit.Assert.assertTrue(LIVE_SHARE_SITES.contains(LiveWebSite.LinkedIn))
        org.junit.Assert.assertTrue(LIVE_SHARE_SITES.contains(LiveWebSite.Instagram))
        org.junit.Assert.assertTrue(LIVE_SHARE_SITES.contains(LiveWebSite.X))
        org.junit.Assert.assertTrue(LIVE_SHARE_SITES.contains(LiveWebSite.Reddit))
    }
}
