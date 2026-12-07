package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTabRestoreTest {
    private val ids = listOf("rss", "x", "reddit")

    @Test
    fun savedTabIsReopenedWhenStillPresent() {
        assertEquals(2, initialHomeTabIndex(ids, "reddit"))
        assertEquals(1, initialHomeTabIndex(ids, "x"))
    }

    @Test
    fun missingEmptyOrUnsetFallsBackToFirstTab() {
        assertEquals(0, initialHomeTabIndex(ids, "gone"))
        assertEquals(0, initialHomeTabIndex(ids, ""))
        assertEquals(0, initialHomeTabIndex(ids, null))
        assertEquals(0, initialHomeTabIndex(emptyList(), "x"))
    }

    @Test
    fun mastodonReselectSignedInGoesHomeFromExplore() {
        val explore = "https://mastodon.social/explore"
        assertFalse(isAtSiteHomeUrl(LiveWebSite.Mastodon, explore, signedIn = true))
        assertTrue(isAtSiteHomeUrl(LiveWebSite.Mastodon, "https://mastodon.social/home", signedIn = true))
        assertFalse(isAtSiteHomeUrl(LiveWebSite.Mastodon, "https://mastodon.social/", signedIn = true))
    }

    @Test
    fun mastodonSignedOutKeepsExploreAsHome() {
        assertTrue(isAtSiteHomeUrl(LiveWebSite.Mastodon, "https://mastodon.social/explore", signedIn = false))
        assertTrue(isAtSiteHomeUrl(LiveWebSite.Mastodon, "https://mastodon.social/explore"))
    }
}
