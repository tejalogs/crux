package org.crux.ui.screen.settings

import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.withSiteReset

/** The five sites in the order the app lists them everywhere. */
internal val SITES_IN_ORDER: List<LiveWebSite> = CruxPlatform.entries.mapNotNull { it.site }

/** What some sites had before "Reset", for as long as nothing on them was changed since. */
internal data class SiteResetUndo(
    val before: Map<LiveWebSite, SiteWebSettings>,
) {
    fun isPossible(now: WebPrivacySettings): Boolean =
        before.isNotEmpty() && before.keys.all { now.site(it) == SiteWebSettings.defaultsFor(it) }

    fun undo(now: WebPrivacySettings): WebPrivacySettings =
        before.entries.fold(now) { all, (site, settings) -> all.updateSite(site) { settings } }
}

/**
 * The sites a reset would change. Never one Crux has stepped back from after a notice about the
 * account: a reset would quietly turn on again what that notice turned off.
 */
internal fun WebPrivacySettings.sitesToReset(
    among: Collection<LiveWebSite>,
    steppedBack: Set<LiveWebSite>,
): List<LiveWebSite> = among.filter { it !in steppedBack && site(it) != SiteWebSettings.defaultsFor(it) }

/** These settings with everything on [sites] as it came. Links, cookies and the look are not touched. */
internal fun WebPrivacySettings.withSitesReset(sites: Collection<LiveWebSite>): WebPrivacySettings =
    sites.fold(this) { all, site -> all.withSiteReset(site) }

internal fun WebPrivacySettings.undoFor(sites: Collection<LiveWebSite>): SiteResetUndo = SiteResetUndo(sites.associateWith { site(it) })
