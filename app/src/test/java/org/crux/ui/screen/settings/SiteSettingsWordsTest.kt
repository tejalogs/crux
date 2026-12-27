package org.crux.ui.screen.settings

import org.crux.R
import org.crux.ui.screen.home.CommunityRules
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.RefreshResult
import org.crux.ui.screen.home.RulesCheck
import org.crux.ui.screen.home.RulesInForce
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.junit.Assert.assertEquals
import org.junit.Test

/** The lines of "Ads and distractions" that must be true for the site they stand on. */
class SiteSettingsWordsTest {
    private fun line(
        site: LiveWebSite,
        level: ProtectionLevel,
        settings: SiteWebSettings = SiteWebSettings.defaultsFor(site),
    ) = protectionTextRes(site, level, settings)

    @Test
    fun strictSaysWhatItStopsOnEachSite() {
        // Lists never stop the site's own requests on these two.
        assertEquals(R.string.ads_strict_trackers, line(LiveWebSite.Instagram, ProtectionLevel.Strict))
        assertEquals(R.string.ads_strict_trackers, line(LiveWebSite.LinkedIn, ProtectionLevel.Strict))
        listOf(LiveWebSite.X, LiveWebSite.Reddit, LiveWebSite.Mastodon).forEach {
            assertEquals(it.name, R.string.ads_strict_own, line(it, ProtectionLevel.Strict))
        }
    }

    @Test
    fun standardOnInstagramFollowsItsTwoDataSwitches() {
        val on = SiteWebSettings.defaultsFor(LiveWebSite.Instagram)
        val none = on.withTweak(SiteTweak.InstagramStoryReelAdData, false).withTweak(SiteTweak.InstagramFeedAdData, false)
        assertEquals(R.string.ads_standard_reads, line(LiveWebSite.Instagram, ProtectionLevel.Standard, on))
        assertEquals(R.string.ads_standard_shows, line(LiveWebSite.Instagram, ProtectionLevel.Standard, none))
    }

    @Test
    fun standardOnLinkedInOnlyChangesWhatIsShown() =
        assertEquals(R.string.ads_standard_shows, line(LiveWebSite.LinkedIn, ProtectionLevel.Standard))

    private val old = LiveWebSite.entries.associateWith { RulesInForce("2026-12-01", CommunityRules.Empty) }

    @Test
    fun newRulesForOneSiteAreNewsForThePage() {
        val after = old + (LiveWebSite.Reddit to RulesInForce("2026-12-01", CommunityRules(css = listOf(".ad"))))
        assertEquals(RulesCheck.NewOnes, rulesCheckOverSites(old, after, listOf(RefreshResult.NotModified, RefreshResult.Updated("1"))))
    }

    @Test
    fun aCheckThatFoundNothingSaysSo() =
        assertEquals(RulesCheck.Newest, rulesCheckOverSites(old, old, listOf(RefreshResult.NotModified, RefreshResult.NotModified)))

    @Test
    fun aCheckThatDidNotGetThroughSaysSo() =
        assertEquals(RulesCheck.Failed, rulesCheckOverSites(old, old, listOf(RefreshResult.NotModified, RefreshResult.Failed("no network"))))
}
