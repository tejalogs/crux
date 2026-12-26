package org.crux.ui.screen.settings

import java.time.LocalDate
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ShownForNow
import org.crux.ui.screen.home.SiteHiding
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.DayTotals
import org.crux.ui.screen.home.calm.SiteDay
import org.crux.ui.screen.home.siteHiding

/*
 * The numbers Settings shows about hiding, worked out from plain values. They come from the day log
 * on this phone. The log counts an ad that was taken out of a page's data and one that was hidden on
 * the page as the same thing, so the words say "hidden", which is true of both.
 */

/** Today and the six days before it. */
internal const val WEEK_DAYS = 7

/** Each site's numbers of the last [WEEK_DAYS] days added up. Days after [today] (a moved clock) don't count. */
internal fun DayTotals.lastWeek(today: LocalDate): Map<LiveWebSite, SiteDay> =
    (0L until WEEK_DAYS)
        .mapNotNull { this[today.minusDays(it).toString()] }
        .fold(emptyMap()) { sum, day -> day.entries.fold(sum) { all, (site, numbers) -> all + (site to (all[site] ?: SiteDay()) + numbers) } }

/** What Settings' front page says under "Ads and distractions". */
internal data class AdsHomeLine(
    val ads: Int,
    /** Sites with at least one of those ads. */
    val adSites: Int,
    /** Turned off by the person, all at once or switch by switch. */
    val off: List<LiveWebSite>,
    /** Shown as they are for a while: at the person's wish, or after a notice about the account. */
    val shownForNow: List<LiveWebSite>,
) {
    val allOff: Boolean get() = off.size == LiveWebSite.entries.size

    /** Nothing to count yet and nothing turned off, so the line can say that it is at work. */
    val onEverywhere: Boolean get() = ads == 0 && off.isEmpty() && shownForNow.isEmpty()
}

/** The sites whose person asked to see everything. Where only one switch rests, such as Reels, ads stay hidden. */
internal fun Map<LiveWebSite, ShownForNow>.showingEverything(): Set<LiveWebSite> = filterValues { it.tweaks == null && !it.waits }.keys

/** [shownForNow] holds the sites that show everything for a while, whatever their switches say. */
internal fun adsHomeLine(
    settings: WebPrivacySettings,
    week: Map<LiveWebSite, SiteDay>,
    shownForNow: Set<LiveWebSite>,
): AdsHomeLine {
    val withAds = week.values.filter { it.adsRemoved > 0 }
    val off = SITES_IN_ORDER.filter { settings.site(it).isTurnedOff() }
    return AdsHomeLine(
        ads = withAds.sumOf { it.adsRemoved },
        adSites = withAds.size,
        off = off,
        shownForNow = SITES_IN_ORDER.filter { it in shownForNow && it !in off },
    )
}

/** Whether nothing is hidden here because the person wanted it so. With any switch on, the public lists still hide something. */
private fun SiteWebSettings.isTurnedOff(): Boolean {
    val hiding = siteHiding(this, shown = null, paused = emptySet(), nowMs = 0L, listsHide = tweaks.isNotEmpty())
    return hiding is SiteHiding.Off || hiding.isOff
}
