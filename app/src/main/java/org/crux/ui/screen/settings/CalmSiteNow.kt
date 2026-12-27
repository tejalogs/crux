package org.crux.ui.screen.settings

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.SiteHiding
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.msUntilNextMinute
import org.crux.ui.screen.home.rememberPausedSwitches
import org.crux.ui.screen.home.rememberSteppedBack
import org.crux.ui.screen.home.restingNow
import org.crux.ui.screen.home.siteHiding

/*
 * What a site does right now, which can differ from what the person chose: it may be turned off or
 * shown for a few minutes. The Calm page must not say that something is hidden while it is not.
 */

internal data class CalmSiteNow(
    val hiding: SiteHiding,
    /** Switches shown for a few minutes at the person's wish. */
    val resting: Set<SiteTweak> = emptySet(),
    /** Switches whose rule rests because the site changed. */
    val paused: Set<SiteTweak> = emptySet(),
)

/** Why a rule that is on does nothing on a site just now. */
internal enum class CalmRest(
    @StringRes val textRes: Int,
) {
    /** Nothing at all is hidden there. */
    SiteShows(R.string.calm_rule_site_shows),
    ShownForNow(R.string.site_sheet_resting),
    RulePaused(R.string.site_sheet_paused),
}

/** The sites on which this rule is on and yet does nothing, each with the reason. */
internal fun CalmSiteRule.rests(
    web: WebPrivacySettings,
    now: Map<LiveWebSite, CalmSiteNow>,
): List<Pair<LiveWebSite, CalmRest>> =
    sites.mapNotNull { site ->
        val today = now[site]
        if (today == null || stateOn(site, web) == RuleState.Off) null else restOn(site, web, today)?.let { site to it }
    }

private fun CalmSiteRule.restOn(
    site: LiveWebSite,
    web: WebPrivacySettings,
    now: CalmSiteNow,
): CalmRest? {
    // Videos wait for a tap even where hiding is off. Only after a notice about the account does all of Crux rest.
    if (isTapToPlay) return CalmRest.SiteShows.takeIf { now.hiding is SiteHiding.SteppedBack }
    val on = tweaksOn(site).filter { web.site(site).isOn(it) }
    return when {
        !now.hiding.hides -> CalmRest.SiteShows
        on.any { it in now.resting } -> CalmRest.ShownForNow
        now.paused.containsAll(on) -> CalmRest.RulePaused
        else -> null
    }
}

@Composable
internal fun rememberCalmSitesNow(web: WebPrivacySettings): Map<LiveWebSite, CalmSiteNow> =
    // The five sites never change, so neither does the number of things remembered in here.
    SITES_IN_ORDER.associateWith { rememberCalmSiteNow(it, web) }

@Composable
private fun rememberCalmSiteNow(
    site: LiveWebSite,
    web: WebPrivacySettings,
): CalmSiteNow {
    val shown = ShowForNow.state.collectAsState().value[site]
    val paused = rememberPausedSwitches(site)
    val steppedBack = rememberSteppedBack(site)
    val now = rememberMinutes(shown?.untilMs)
    return CalmSiteNow(
        hiding = siteHiding(web.site(site), shown, paused, now, steppedBack),
        resting = shown.restingNow,
        paused = paused,
    )
}

/** The time since the phone started, looked at again when the minutes left until [untilMs] change. */
@Composable
private fun rememberMinutes(untilMs: Long?): Long {
    var now by remember(untilMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(untilMs) {
        while (untilMs != null && now < untilMs) {
            delay(msUntilNextMinute(untilMs, now))
            now = SystemClock.elapsedRealtime()
        }
    }
    return now
}
