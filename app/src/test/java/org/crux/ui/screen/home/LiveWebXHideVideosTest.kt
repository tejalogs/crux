package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWebXHideVideosTest {
    private fun script(tweaks: Set<SiteTweak>): String = requireNotNull(buildSiteScript(LiveWebSite.X, tweaks))

    @Test
    fun hideVideosIsAnOptInXTweakAppendedAtTheEnd() {
        val order = SiteTweak.entries.map { it.name }
        assertTrue("appended after XDiscoverMore", order.indexOf("XHideVideos") > order.indexOf("XDiscoverMore"))
        assertEquals(LiveWebSite.X, SiteTweak.XHideVideos.site)
        assertFalse(SiteTweak.XHideVideos.defaultOn)
        assertFalse(SiteTweak.XHideVideos in SiteWebSettings.defaultsFor(LiveWebSite.X).tweaks)
        assertTrue(SiteTweak.XHideVideos in SiteTweak.forSite(LiveWebSite.X))
    }

    @Test
    fun theRuleHidesTheWholeCellOfAPostWithAVideoPlayer() {
        assertEquals(listOf(X_VIDEO_CELL), SiteTweak.XHideVideos.rule.css)
        assertTrue(X_VIDEO_CELL.startsWith("div[data-testid=\"cellInnerDiv\"]:has("))
        assertTrue(X_VIDEO_CELL.contains("[data-testid=\"videoPlayer\"]"))
        assertTrue(X_VIDEO_CELL.contains("[data-testid=\"videoComponent\"]"))
    }

    @Test
    fun aVideoOpenedOnItsOwnPageStays() {
        assertTrue(X_VIDEO_CELL.endsWith(":not(:has(article[tabindex=\"-1\"]))"))
    }

    @Test
    fun theSelectorIsOnlyInTheScriptWhenTheTweakIsOn() {
        val defaults = SiteWebSettings.defaultsFor(LiveWebSite.X).tweaks
        fun players(js: String) = Regex("videoComponent").findAll(js).count()
        assertTrue(players(script(defaults + SiteTweak.XHideVideos)) > players(script(defaults)))
    }
}
