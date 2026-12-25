package org.crux.ui.screen.home

import androidx.annotation.StringRes
import org.crux.R

/** One switch in a site's sheet: a [SiteTweak], or "Videos wait for a tap", which is a setting of its own. */
internal data class SheetSwitch(
    /** Null for "Videos wait for a tap". */
    val tweak: SiteTweak?,
    val isOn: Boolean,
    /** Turned on, but the page engine let it rest because the site changed under it. */
    val isPaused: Boolean = false,
    /** Turned on, but shown for a few minutes at the person's wish. */
    val isResting: Boolean = false,
) {
    val group: TweakGroup get() = tweak?.group ?: TweakGroup.ShortVideo

    /** Stable while the sheet is open, for lists that keep their rows apart by it. */
    val key: String get() = tweak?.name ?: "TapToPlay"

    @get:StringRes
    val labelRes: Int get() = tweak?.labelRes() ?: R.string.site_sheet_tap_to_play

    @get:StringRes
    val descriptionRes: Int?
        get() = if (tweak == null) R.string.site_sheet_tap_to_play_description else tweak.descriptionRes()
}

internal data class SheetSwitchGroup(
    val group: TweakGroup,
    val switches: List<SheetSwitch>,
)

/** The switches of one site, by group: the few most people come for, and all of them. */
internal data class SheetSwitches(
    val few: List<SheetSwitchGroup>,
    val all: List<SheetSwitchGroup>,
    val onCount: Int,
    val count: Int,
    /** The other switches are saved but do nothing now: the site is turned off or shown for a while. */
    val othersKept: Boolean,
) {
    /** Whether "Show all switches" has anything to show. */
    val hasMore: Boolean get() = few != all
}

/** So few switches that hiding some behind one more tap would only cost that tap. */
private const val SHOW_ALL_UP_TO = 7

/**
 * The switches a long list shows first: the ones about ads, short video and strangers' posts, which
 * is what a person opens the sheet for. The rest is one tap away.
 */
private val SHOWN_FIRST =
    setOf(
        SiteTweak.InstagramAds,
        SiteTweak.InstagramReels,
        SiteTweak.InstagramSuggested,
        SiteTweak.InstagramOpenOnFollowing,
        SiteTweak.XPromoted,
        SiteTweak.XVideoViewer,
        SiteTweak.XHideForYou,
        SiteTweak.XOpenOnFollowing,
        SiteTweak.LinkedInPromoted,
        SiteTweak.LinkedInSuggested,
        SiteTweak.LinkedInNews,
        SiteTweak.LinkedInAi,
    )

internal fun sheetSwitches(
    site: LiveWebSite,
    settings: SiteWebSettings,
    hiding: SiteHiding = SiteHiding.On(emptyList()),
    resting: Set<SiteTweak> = emptySet(),
    paused: Set<SiteTweak> = emptySet(),
): SheetSwitches {
    val tapToPlay = SheetSwitch(tweak = null, isOn = settings.blockAutoplay)
    val tweaks =
        SiteTweak.forSite(site).map { tweak ->
            val on = settings.isOn(tweak)
            SheetSwitch(tweak, isOn = on, isPaused = on && tweak in paused, isResting = on && tweak in resting)
        }
    val offered =
        when {
            hiding.hides -> tweaks + tapToPlay
            // After a notice about the account nothing of Crux runs in the page.
            hiding is SiteHiding.SteppedBack -> emptyList()
            // While the site shows as it is, only "Videos wait for a tap" still counts.
            else -> listOf(tapToPlay)
        }
    val few =
        if (offered.size <= SHOW_ALL_UP_TO) {
            offered
        } else {
            offered.filter { it.tweak == null || it.tweak in SHOWN_FIRST || it.isPaused || it.isResting }
        }
    return SheetSwitches(
        few = few.inGroups(),
        all = offered.inGroups(),
        onCount = offered.count { it.isOn },
        count = offered.size,
        othersKept = !hiding.hides && tweaks.isNotEmpty(),
    )
}

private fun List<SheetSwitch>.inGroups(): List<SheetSwitchGroup> =
    TweakGroup.entries.mapNotNull { group ->
        filter { it.group == group }.takeIf { it.isNotEmpty() }?.let { SheetSwitchGroup(group, it) }
    }

/** The settings after [switch] was turned [on] or off in [site]'s sheet. */
internal fun WebPrivacySettings.withSheetSwitch(
    site: LiveWebSite,
    switch: SheetSwitch,
    on: Boolean,
): WebPrivacySettings =
    updateSite(site) { if (switch.tweak == null) it.withBlockAutoplay(on) else it.withTweak(switch.tweak, on) }

/** The settings with everything on [site] as it came: its switches, its protection level and the whole-site switch. */
internal fun WebPrivacySettings.withSiteReset(site: LiveWebSite): WebPrivacySettings =
    updateSite(site) { SiteWebSettings.defaultsFor(site) }
