package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ReselectHomeUrlTest {
    @Test
    fun mastodonSignedInLoadsHomeDirectly() {
        assertEquals("https://mastodon.social/home", reselectHomeUrl(LiveWebSite.Mastodon, signedIn = true))
    }

    @Test
    fun mastodonSignedOutAndOtherSitesUseSiteHome() {
        assertEquals(LiveWebSite.Mastodon.homeUrl, reselectHomeUrl(LiveWebSite.Mastodon, signedIn = false))
        assertEquals(LiveWebSite.X.homeUrl, reselectHomeUrl(LiveWebSite.X, signedIn = true))
    }
}
