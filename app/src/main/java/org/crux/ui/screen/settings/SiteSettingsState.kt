package org.crux.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import org.crux.R
import org.crux.ui.screen.home.CommunityRulesStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.PageReport
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SheetSwitch
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.SiteRuleHealth
import org.crux.ui.screen.home.SiteSheetState
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.hideThings
import org.crux.ui.screen.home.rememberMinuteClock
import org.crux.ui.screen.home.rememberPausedSwitches
import org.crux.ui.screen.home.rememberSteppedBack
import org.crux.ui.screen.home.siteSheetState

/** The search id of a site's own card on "Ads and distractions". */
internal fun siteSearchId(site: LiveWebSite): String = "site_${site.name.lowercase()}"

/** The search id of one switch in a site's card, such as "site_x_xtrends". */
internal fun siteSwitchSearchId(
    site: LiveWebSite,
    switch: SheetSwitch,
): String = "${siteSearchId(site)}_${switch.key.lowercase()}"

/** What the line under a protection level says. It must be true for this site with these switches. */
@StringRes
internal fun protectionTextRes(
    site: LiveWebSite,
    level: ProtectionLevel,
    settings: SiteWebSettings,
): Int {
    // Lists never run a script on these two, so only their own data switches change what a page reads.
    val listsOnlyHide = site == LiveWebSite.Instagram || site == LiveWebSite.LinkedIn
    val changesData = settings.isOn(SiteTweak.InstagramStoryReelAdData) || settings.isOn(SiteTweak.InstagramFeedAdData)
    return when {
        level == ProtectionLevel.Strict && listsOnlyHide -> R.string.ads_strict_trackers
        level == ProtectionLevel.Strict -> R.string.ads_strict_own
        listsOnlyHide && !changesData -> R.string.ads_standard_shows
        else -> R.string.ads_standard_reads
    }
}

/**
 * Where [site] stands, in the same words as its sheet. There is no open page here, so nothing about
 * one is counted.
 */
@Composable
internal fun rememberSiteSettingsState(
    site: LiveWebSite,
    settings: SiteWebSettings,
): SiteSheetState {
    val shown = ShowForNow.state.collectAsState().value[site]
    val paused = rememberPausedSwitches(site)
    val leaks = SiteRuleHealth.leaks.collectAsState().value[site] ?: 0
    val steppedBack = rememberSteppedBack(site)
    val rules by CommunityRulesStore.rules.collectAsState()
    // A site whose switches are all off uses no list either.
    val listsHide = settings.tweaks.isNotEmpty() && rules[site]?.forSwitches(settings.tweaks)?.hideThings == true
    val now = rememberMinuteClock(shown?.untilMs)
    return remember(site, settings, now, shown, paused, leaks, steppedBack, listsHide) {
        siteSheetState(site, settings, PageReport(), now, shown, paused, leaks, steppedBack, listsHide)
    }
}
