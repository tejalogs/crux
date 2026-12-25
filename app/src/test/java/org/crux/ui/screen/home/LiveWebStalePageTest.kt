package org.crux.ui.screen.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWebStalePageTest {
    private val feed = "https://x.com/home"

    @Test
    fun aPageHiddenForHoursReloadsWhenShown() {
        assertTrue(shouldReloadOnShow(hiddenAtMs = 0, nowMs = STALE_PAGE_AFTER_MS, url = feed))
        assertFalse(shouldReloadOnShow(hiddenAtMs = 0, nowMs = STALE_PAGE_AFTER_MS - 1, url = feed))
    }

    @Test
    fun aCodeLoadFailureReloadsAtMostOncePerGap() {
        assertTrue(shouldReloadAfterFailure(lastReloadMs = null, nowMs = 5, url = feed))
        assertFalse(shouldReloadAfterFailure(lastReloadMs = 0, nowMs = STALE_RELOAD_GAP_MS - 1, url = feed))
        assertTrue(shouldReloadAfterFailure(lastReloadMs = 0, nowMs = STALE_RELOAD_GAP_MS, url = feed))
    }

    @Test
    fun neverReloadsWhereTypingOrSignInWouldBeLost() {
        listOf(
            "https://x.com/compose/post",
            "https://x.com/messages/123",
            "https://www.instagram.com/direct/inbox/",
            "https://www.linkedin.com/messaging/",
            "https://www.reddit.com/r/android/submit",
            "https://x.com/i/flow/login",
            "https://www.instagram.com/accounts/login/",
            "https://www.instagram.com/accounts/scraping_warning/",
            "https://www.instagram.com/consent/?flow=ad_free_subscription",
            "about:blank",
            null,
        ).forEach { assertFalse(it.toString(), mayReloadUnasked(it)) }
        assertTrue(mayReloadUnasked("https://www.reddit.com/r/android/"))
    }

    @Test
    fun everyEngineReportsStaleCodeOnlyForTheSitesOwnCodeHost() {
        LiveWebSite.entries.forEach { site ->
            val js = requireNotNull(buildSiteScript(site, SiteTweak.forSite(site).toSet(), bridgeToken = "t"))
            assertTrue("$site reports stale code", js.contains("reportStale"))
            assertFalse("$site placeholder filled", js.contains("__CODEHOSTRX__") || js.contains("__BRIDGE_STALE__"))
        }
        val x = Regex(siteCodeUrlPattern(LiveWebSite.X))
        assertTrue(x.containsMatchIn("https://abs.twimg.com/responsive-web/client-web/main.abc.js"))
        assertFalse(x.containsMatchIn("https://ads-twitter.com/uwt.js"))
    }

    @Test
    fun xPromotedCarriesTheNewAdMarkers() {
        val js = requireNotNull(buildSiteScript(LiveWebSite.X, setOf(SiteTweak.XPromoted), bridgeToken = "t"))
        assertTrue(js.contains("Ad from"))
        assertFalse(requireNotNull(buildSiteScript(LiveWebSite.X, setOf(SiteTweak.XTrends), bridgeToken = "t")).contains("Ad from"))
    }
}
