package org.crux.ui.presenter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.crux.common.JSON
import org.crux.data.privacy.PrivacySettings
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WEB_PRIVACY_SCHEMA_VERSION
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings

class PrivacyBackupTest {
    @Test
    fun appLockNeverTurnsOffAndHostsAreUnioned() {
        val local = PrivacySettings(requireAppLock = true, blockedHosts = setOf("a.com"))
        val backup = PrivacyBackup(requireAppLock = false, blockedHosts = listOf("https://B.com/x", "  ", "a.com"))
        val merged = local.mergedWith(backup)
        assertTrue(merged.requireAppLock)
        assertEquals(setOf("a.com", "b.com"), merged.blockedHosts)
    }

    @Test
    fun importedAppLockTurnsOn() {
        assertTrue(PrivacySettings.Default.mergedWith(PrivacyBackup(requireAppLock = true)).requireAppLock)
    }

    @Test
    fun scrubStaysOnIfLocalHasItOn() {
        val merged = PrivacySettings(scrubTrackingParameters = true).mergedWith(PrivacyBackup(scrubTrackingParameters = false))
        assertTrue(merged.scrubTrackingParameters)
    }

    @Test
    fun blockedHostsAreCapped() {
        val hosts = (0 until MAX_IMPORTED_BLOCKED_HOSTS + 50).map { "h$it.com" }
        val merged = PrivacySettings.Default.mergedWith(PrivacyBackup(blockedHosts = hosts))
        assertEquals(MAX_IMPORTED_BLOCKED_HOSTS, merged.blockedHosts.size)
    }

    @Test
    fun webPrivacyRoundTripsThroughJson() {
        val original =
            WebPrivacySettings.Default
                .copy(blockThirdPartyCookies = true, secureWindow = true)
                .updateSite(LiveWebSite.X) { it.withProtection(ProtectionLevel.Strict) }
        val json = JSON.encodeToString(WebPrivacyBackup.serializer(), original.toBackup())
        val decoded = JSON.decodeFromString(WebPrivacyBackup.serializer(), json)
        val restored = WebPrivacySettings.Default.mergedWith(decoded)
        assertTrue(restored.blockThirdPartyCookies)
        assertTrue(restored.secureWindow)
        assertEquals(ProtectionLevel.Strict, restored.site(LiveWebSite.X).protection)
    }

    @Test
    fun aBackupFrom21KeepsXAdRemovalOnButANewerOffStaysOff() {
        // 2.1.x wrote every off switch, including X's ad data switch whose default was then off.
        val old = WebPrivacySettings.Default.updateSite(LiveWebSite.X) { it.copy(tweaks = it.tweaks - SiteTweak.XFilterAdData) }.toBackup()
        val from21 = JSON.decodeFromString(WebPrivacyBackup.serializer(), JSON.encodeToString(WebPrivacyBackup.serializer(), old.copy(schema = null)))
        assertTrue(WebPrivacySettings.Default.mergedWith(from21).site(LiveWebSite.X).isOn(SiteTweak.XFilterAdData))

        // Written now: the schema is in the file, so a chosen off is kept.
        val json = JSON.encodeToString(WebPrivacyBackup.serializer(), old)
        assertTrue(json.contains("\"schema\":$WEB_PRIVACY_SCHEMA_VERSION"))
        val now = JSON.decodeFromString(WebPrivacyBackup.serializer(), json)
        assertFalse(WebPrivacySettings.Default.mergedWith(now).site(LiveWebSite.X).isOn(SiteTweak.XFilterAdData))
    }

    @Test
    fun aBackupFromBeforeTheCalmDefaultsDoesNotUndoThem() {
        // 2.4 (schema 5) wrote these three because they were the defaults then, not because anyone chose them.
        val old =
            WebPrivacySettings.Default
                .updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramSuggested, false).withBlockAutoplay(false) }
                .updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XHideForYou, false).withBlockAutoplay(false) }
                .toBackup()
        val from24 = WebPrivacySettings.Default.mergedWith(old.copy(schema = 5))
        assertTrue(from24.site(LiveWebSite.Instagram).isOn(SiteTweak.InstagramSuggested))
        assertTrue(from24.site(LiveWebSite.Instagram).blockAutoplay)
        assertTrue(from24.site(LiveWebSite.X).isOn(SiteTweak.XHideForYou))
        assertFalse(from24.site(LiveWebSite.X).blockAutoplay, "X already waited for a tap in 2.4, so that off was chosen")

        val now = WebPrivacySettings.Default.mergedWith(old)
        assertFalse(now.site(LiveWebSite.Instagram).isOn(SiteTweak.InstagramSuggested))
        assertFalse(now.site(LiveWebSite.Instagram).blockAutoplay)
    }

    @Test
    fun aBackupFrom24WithEverySwitchOffLeavesThatSiteAsItIs() {
        val names = SiteTweak.forSite(LiveWebSite.X).map { it.name } - SiteTweak.XVideoViewer.name - SiteTweak.XOpenOnFollowing.name
        val from24 = WebPrivacyBackup(sites = mapOf(LiveWebSite.X.name to SiteWebBackup(offTweaks = names)), schema = 5)
        val merged = WebPrivacySettings.Default.mergedWith(from24)
        assertTrue(merged.site(LiveWebSite.X).tweaks.isEmpty())
        assertTrue(merged.site(LiveWebSite.Instagram).tweaks.isNotEmpty())
    }

    @Test
    fun theWholeSiteSwitchAndWhereLinksOpenComeBackFromABackup() {
        val chosen =
            WebPrivacySettings.Default
                .copy(openLinksInCrux = false)
                .updateSite(LiveWebSite.Reddit) { it.withHiding(false) }
        val restored = WebPrivacySettings.Default.mergedWith(chosen.toBackup())
        assertFalse(restored.openLinksInCrux)
        assertFalse(restored.site(LiveWebSite.Reddit).hiding)
        // A file from before 2.5 says neither, so what this phone has stays.
        val silent = chosen.mergedWith(WebPrivacyBackup(sites = mapOf(LiveWebSite.Reddit.name to SiteWebBackup())))
        assertFalse(silent.openLinksInCrux)
        assertFalse(silent.site(LiveWebSite.Reddit).hiding)
    }

    @Test
    fun aBackupFrom23WithInstagramAdHidingOffKeepsInstagramAdDataOff() {
        val adData = listOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData)
        val adsOff = WebPrivacySettings.Default.updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramAds, false) }.toBackup()
        // 2.3.0 wrote schema 4 and had never heard of the two data switches.
        val instagram23 = adsOff.sites.getValue(LiveWebSite.Instagram.name).let { site ->
            site.copy(tweaks = site.tweaks - adData.map { it.name }.toSet(), offTweaks = site.offTweaks - adData.map { it.name }.toSet())
        }
        val from23 = adsOff.copy(schema = 4, sites = adsOff.sites + (LiveWebSite.Instagram.name to instagram23))
        val merged = WebPrivacySettings.Default.mergedWith(from23).site(LiveWebSite.Instagram)
        assertFalse(merged.isOn(SiteTweak.InstagramAds))
        adData.forEach { assertFalse(merged.isOn(it), "$it follows the earlier off") }

        // A 2.3.0 backup with ad hiding on leaves them on.
        val adsOn = from23.copy(sites = from23.sites + (LiveWebSite.Instagram.name to instagram23.copy(
            tweaks = instagram23.tweaks + SiteTweak.InstagramAds.name, offTweaks = instagram23.offTweaks - SiteTweak.InstagramAds.name)))
        adData.forEach { assertTrue(WebPrivacySettings.Default.mergedWith(adsOn).site(LiveWebSite.Instagram).isOn(it)) }

        // Written now, the file names the switches, so they are restored as saved.
        val now = WebPrivacySettings.Default
            .updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramAds, false).withTweak(SiteTweak.InstagramFeedAdData, true) }
            .toBackup()
        assertTrue(WebPrivacySettings.Default.mergedWith(now).site(LiveWebSite.Instagram).isOn(SiteTweak.InstagramFeedAdData))
    }

    @Test
    fun webMergeNeverWeakensAndSkipsUnknownNames() {
        val local = WebPrivacySettings.Default.copy(secureWindow = true, sendGlobalPrivacyControl = true)
        val backup =
            WebPrivacyBackup(
                sites =
                    mapOf(
                        "Nope" to SiteWebBackup(protection = "Strict", blockAutoplay = true),
                        LiveWebSite.X.name to SiteWebBackup(
                                protection = "Bogus",
                                tweaks = listOf("XTrends", "Bogus", SiteTweak.InstagramAds.name),
                                blockAutoplay = false,
                            ),
                    ),
                cleanOutgoingLinks = false,
                openLinksInReader = false,
                blockThirdPartyCookies = false,
                rememberTabPosition = true,
                hideEngagementCounts = false,
                secureWindow = false,
                sendGlobalPrivacyControl = false,
            )
        val merged = local.mergedWith(backup)
        assertTrue(merged.secureWindow)
        assertTrue(merged.sendGlobalPrivacyControl)
        assertTrue(merged.cleanOutgoingLinks)
        val x = merged.site(LiveWebSite.X)
        assertTrue(SiteTweak.XTrends in x.tweaks)
        assertEquals(local.site(LiveWebSite.X).tweaks, x.tweaks)
        assertFalse(SiteTweak.InstagramAds in x.tweaks)
        assertEquals(local.site(LiveWebSite.X).protection, x.protection)
        assertFalse(x.blockAutoplay)
    }

    @Test
    fun partialBackupWithMissingFieldsStillDecodes() {
        val decoded =
            JSON.decodeFromString(
                WebPrivacyBackup.serializer(),
                """{"sites":{"X":{"tweaks":["XTrends"]}},"secureWindow":true}""",
            )
        assertTrue(decoded.secureWindow)
        assertEquals(WebPrivacySettings.Default.cleanOutgoingLinks, decoded.cleanOutgoingLinks)
        assertEquals(listOf("XTrends"), decoded.sites.getValue("X").tweaks)
        assertTrue(decoded.sites.getValue("X").offTweaks.isEmpty())
        assertEquals(WebPrivacySettings.Default.mergedWith(decoded).site(LiveWebSite.X).protection, ProtectionLevel.Standard)
    }

    @Test
    fun oldBackupWithoutOffTweaksKeepsUnknownDefaultOnTweak() {
        val local = WebPrivacySettings.Default
        val backup = WebPrivacyBackup(sites = mapOf(LiveWebSite.X.name to SiteWebBackup(tweaks = listOf("XTrends"))))
        val x = local.mergedWith(backup).site(LiveWebSite.X)
        assertTrue(SiteTweak.XDiscoverMore in x.tweaks)
        assertTrue(SiteTweak.XTrends in x.tweaks)
    }

    @Test
    fun tweakMentionedAsOffStaysOffAndUnmentionedDefaultOnIsKept() {
        val local = WebPrivacySettings.Default
        val backup =
            WebPrivacyBackup(
                sites =
                    mapOf(
                        LiveWebSite.X.name to
                            SiteWebBackup(tweaks = listOf("XTrends"), offTweaks = listOf("XPromoted")),
                    ),
            )
        val x = local.mergedWith(backup).site(LiveWebSite.X)
        assertFalse(SiteTweak.XPromoted in x.tweaks)
        assertTrue(SiteTweak.XTrends in x.tweaks)
        assertTrue(SiteTweak.XSpaces in x.tweaks)
        assertFalse(SiteTweak.XHideVideos in x.tweaks)
    }

    @Test
    fun entryWithOffTweaksKeepsLocalValueForUnmentionedTweaks() {
        val local = WebPrivacySettings.Default.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XHideVideos, true) }
        val backup =
            WebPrivacyBackup(
                sites = mapOf(LiveWebSite.X.name to SiteWebBackup(tweaks = listOf("XTrends"), offTweaks = listOf("XPromoted"))),
            )
        assertTrue(SiteTweak.XHideVideos in local.mergedWith(backup).site(LiveWebSite.X).tweaks)
        val legacy = WebPrivacyBackup(sites = mapOf(LiveWebSite.X.name to SiteWebBackup(tweaks = listOf("XTrends"))))
        assertFalse(SiteTweak.XHideVideos in local.mergedWith(legacy).site(LiveWebSite.X).tweaks)
    }

    @Test
    fun missingNonProtectiveFieldsKeepLocalValues() {
        val local =
            WebPrivacySettings.Default
                .copy(openLinksInReader = true, rememberTabPosition = false, hideEngagementCounts = true)
                .updateSite(LiveWebSite.X) { it.copy(blockAutoplay = false) }
        val backup = WebPrivacyBackup(sites = mapOf(LiveWebSite.X.name to SiteWebBackup()))
        val merged = local.mergedWith(backup)
        assertTrue(merged.openLinksInReader)
        assertFalse(merged.rememberTabPosition)
        assertTrue(merged.hideEngagementCounts)
        assertFalse(merged.site(LiveWebSite.X).blockAutoplay)
        val decoded = JSON.decodeFromString(WebPrivacyBackup.serializer(), "{}")
        assertTrue(local.mergedWith(decoded).openLinksInReader)
    }

    @Test
    fun pinchZoomRoundTripsAndAnOlderBackupKeepsTheLocalValue() {
        val on = WebPrivacySettings.Default.copy(allowPinchZoom = true)
        assertTrue(WebPrivacySettings.Default.mergedWith(on.toBackup()).allowPinchZoom)
        val decoded = JSON.decodeFromString(WebPrivacyBackup.serializer(), "{}")
        assertNull(decoded.allowPinchZoom)
        assertTrue(on.mergedWith(decoded).allowPinchZoom)
        assertFalse(WebPrivacySettings.Default.mergedWith(decoded).allowPinchZoom)
    }

    @Test
    fun exportListsOffTweaksSoRoundTripPreservesThem() {
        val original =
            WebPrivacySettings.Default.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XPromoted, false) }
        val restored = WebPrivacySettings.Default.mergedWith(original.toBackup())
        assertFalse(SiteTweak.XPromoted in restored.site(LiveWebSite.X).tweaks)
    }

    @Test
    fun aBackupCarriesTheCalmRulesAndTheFeedChoiceAndAnOlderOneSaysNothing() {
        val payload = CruxBackupPayload(calm = CalmSettings(pauseSeconds = 0, dailyMinutes = 60), hideSponsoredFeedPosts = false)
        val read = JSON.decodeFromString(CruxBackupPayload.serializer(), JSON.encodeToString(CruxBackupPayload.serializer(), payload))
        assertEquals(payload.calm, read.calm)
        assertEquals(false, read.hideSponsoredFeedPosts)
        val older = JSON.decodeFromString(CruxBackupPayload.serializer(), """{"version":3}""")
        assertNull(older.calm)
        assertNull(older.hideSponsoredFeedPosts)
    }
}
