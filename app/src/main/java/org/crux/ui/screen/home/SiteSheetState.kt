package org.crux.ui.screen.home

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import org.crux.R

/*
 * What a site's sheet says, worked out from plain values, so every sentence can be tested without a
 * screen. The sheet must never claim more than is true: a switch the page engine paused, or one that
 * rests for a few minutes, does not count as hiding anything.
 */

/** The big things a site's switches hide, in the words the sheet's sentence uses, most important first. */
internal enum class HiddenThing(
    @StringRes val nameRes: Int,
    /** The word for it while it is shown for a few minutes. */
    @StringRes val shownNameRes: Int = nameRes,
) {
    Ads(R.string.site_sheet_thing_ads),
    Reels(R.string.site_sheet_thing_reels, shownNameRes = R.string.site_sheet_thing_reels_shown),
    Videos(R.string.site_sheet_thing_videos),
    Suggestions(R.string.site_sheet_thing_suggestions),
    Trends(R.string.site_sheet_thing_trends),
    News(R.string.site_sheet_thing_news),
    Prompts(R.string.site_sheet_thing_prompts),
}

/**
 * What this switch lets the sentence say. Null for a switch that covers only a part (story ads, the
 * Explore grid), so that alone it would promise too much, and for one that hides nothing (where the
 * site opens, the video viewer's stop, the blur on Reddit's previews).
 */
internal val SiteTweak.hides: HiddenThing?
    get() =
        when (this) {
            SiteTweak.InstagramAds,
            SiteTweak.InstagramFeedAdData,
            SiteTweak.XPromoted,
            SiteTweak.XFilterAdData,
            SiteTweak.LinkedInPromoted,
            SiteTweak.RedditPromoted,
            -> HiddenThing.Ads

            SiteTweak.InstagramReels -> HiddenThing.Reels

            SiteTweak.InstagramHideVideos,
            SiteTweak.XHideVideos,
            -> HiddenThing.Videos

            SiteTweak.InstagramSuggested,
            SiteTweak.XWhoToFollow,
            SiteTweak.XDiscoverMore,
            SiteTweak.LinkedInSuggested,
            SiteTweak.RedditRecommended,
            -> HiddenThing.Suggestions

            SiteTweak.XTrends,
            SiteTweak.RedditTrending,
            SiteTweak.MastodonTrending,
            -> HiddenThing.Trends

            SiteTweak.LinkedInNews -> HiddenThing.News

            SiteTweak.InstagramAppPrompts,
            SiteTweak.XAppPrompts,
            SiteTweak.LinkedInAppPrompts,
            SiteTweak.RedditNags,
            -> HiddenThing.Prompts

            SiteTweak.InstagramStoryReelAdData,
            SiteTweak.InstagramExplore,
            SiteTweak.InstagramAi,
            SiteTweak.InstagramStories,
            SiteTweak.InstagramOpenOnFollowing,
            SiteTweak.XPremiumGrok,
            SiteTweak.XSpaces,
            SiteTweak.XHideForYou,
            SiteTweak.XPromoReplies,
            SiteTweak.XPaidPartnerships,
            SiteTweak.XVideoViewer,
            SiteTweak.XOpenOnFollowing,
            SiteTweak.LinkedInPremium,
            SiteTweak.LinkedInAi,
            SiteTweak.LinkedInJobsAndGames,
            SiteTweak.RedditAi,
            SiteTweak.RedditUnblurNsfw,
            -> null
        }

/** On, these change where a site opens, stop a viewer or show more. Nothing leaves the page because of them. */
private val HIDES_NOTHING =
    setOf(SiteTweak.InstagramOpenOnFollowing, SiteTweak.XOpenOnFollowing, SiteTweak.XVideoViewer, SiteTweak.RedditUnblurNsfw)

/** Longer than this and the sentence stops being one. */
internal const val MAX_HIDDEN_THINGS = 3

/** What [tweaks] hide, most important first, for one short sentence. */
internal fun hiddenThings(tweaks: Set<SiteTweak>): List<HiddenThing> =
    tweaks
        .mapNotNull { it.hides }
        .distinct()
        .sortedBy { it.ordinal }
        .take(MAX_HIDDEN_THINGS)

/** What the sentence says when hiding is on but there is no big thing to name. */
internal enum class NothingBig(
    @StringRes val textRes: Int,
) {
    /** A switch still hides something smaller, so "nothing" would be wrong. */
    SmallThings(R.string.site_sheet_hides_parts),

    /** No switch hides anything, but the public lists do as long as any switch is on. */
    OnlyLists(R.string.site_sheet_hides_lists),

    /** The switches that hide things are on, but their rules rest because the site changed. */
    Paused(R.string.site_sheet_hides_paused),

    /** The switches that hide things are off. */
    SwitchesOff(R.string.site_sheet_hides_nothing),
}

/** Where a site stands right now: the one sentence at the top of its sheet. */
internal sealed interface SiteHiding {
    /** Hiding is on. [things] is what the sentence names; when there are none, [nothingBig] is what it says. */
    data class On(
        val things: List<HiddenThing>,
        val nothingBig: NothingBig? = null,
    ) : SiteHiding

    /** The person turned the whole site off. */
    data object Off : SiteHiding

    /**
     * "Show everything" runs. No [minutesLeft] means the time is up and everything still shows, since
     * nothing changes under the person's finger until they leave the tab. While it still [waits], the
     * page hides as before.
     */
    data class AllShown(
        val minutesLeft: Int,
        val waits: Boolean = false,
    ) : SiteHiding

    /** Only something, such as Reels, is shown for a few minutes; the rest stays hidden. */
    data class PartShown(
        val things: List<HiddenThing>,
        val minutesLeft: Int,
        val waits: Boolean = false,
    ) : SiteHiding

    /**
     * Instagram showed a notice about the account, so Crux leaves its pages alone until [untilMs]
     * (the phone's clock). Null once that is over: hiding starts again when the person leaves the tab.
     */
    data class SteppedBack(
        val untilMs: Long?,
    ) : SiteHiding

    /** True while the switches count, so what they hide is really hidden. */
    val hides: Boolean get() = this is On || this is PartShown || (this is AllShown && waits)

    /** The person turned off whatever hides something here, all at once or switch by switch. */
    val isOff: Boolean get() = this is Off || (this is On && nothingBig == NothingBig.SwitchesOff)

    /** Rules are at work here, or would be if the site's changes did not make them rest. */
    val usesRules: Boolean get() = hides && !isOff

    /** The site shows as it is, for whatever reason. */
    val hidesNothing: Boolean get() = !hides || isOff || (this is On && nothingBig == NothingBig.Paused)
}

/** The switches that rest for a few minutes, once they really do. */
internal val ShownForNow?.restingNow: Set<SiteTweak> get() = this?.takeUnless { it.waits }?.tweaks.orEmpty()

private const val MS_PER_MINUTE = 60_000L

/** Whole minutes until [untilMs], the started one included; 0 once the time is up. */
internal fun minutesLeft(
    untilMs: Long,
    nowMs: Long,
): Int = ((untilMs - nowMs + MS_PER_MINUTE - 1) / MS_PER_MINUTE).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/** How long until [minutesLeft] changes, so the sheet looks again exactly then. */
internal fun msUntilNextMinute(
    untilMs: Long,
    nowMs: Long,
): Long = if (untilMs <= nowMs) 0L else (untilMs - nowMs - 1) % MS_PER_MINUTE + 1

internal fun siteHiding(
    settings: SiteWebSettings,
    shown: ShownForNow?,
    paused: Set<SiteTweak>,
    nowMs: Long,
    steppedBack: SiteHiding.SteppedBack? = null,
    listsHide: Boolean = false,
): SiteHiding {
    val restingNow = shown?.tweaks
    return when {
        !settings.hiding -> SiteHiding.Off
        // It outlasts any few minutes the person asked for, so it is what the sheet talks about.
        steppedBack != null -> steppedBack
        shown == null -> hidingWith(settings.tweaks, paused, listsHide)
        restingNow == null -> SiteHiding.AllShown(minutesLeft(shown.untilMs, nowMs), shown.waits)
        // Something the person had not hidden in the first place is no news to them.
        (restingNow intersect settings.tweaks).isEmpty() -> hidingWith(settings.tweaks, paused, listsHide)
        else -> SiteHiding.PartShown(hiddenThings(restingNow intersect settings.tweaks), minutesLeft(shown.untilMs, nowMs), shown.waits)
    }
}

private fun hidingWith(
    tweaks: Set<SiteTweak>,
    paused: Set<SiteTweak>,
    listsHide: Boolean,
): SiteHiding.On {
    val on = tweaks - HIDES_NOTHING
    val working = on - paused
    val things = hiddenThings(working)
    val nothingBig =
        when {
            things.isNotEmpty() -> null
            working.isNotEmpty() -> NothingBig.SmallThings
            listsHide -> NothingBig.OnlyLists
            on.isNotEmpty() -> NothingBig.Paused
            else -> NothingBig.SwitchesOff
        }
    return SiteHiding.On(things, nothingBig)
}

/** One line about the open page: "12 ads hidden". Never one total, since the kinds mean different things. */
internal data class SheetCount(
    val kind: Kind,
    val count: Int,
) {
    enum class Kind(
        @PluralsRes val textRes: Int,
    ) {
        Ads(R.plurals.site_sheet_ads_hidden),
        Extras(R.plurals.site_sheet_extras_hidden),
        Requests(R.plurals.site_sheet_requests_stopped),
        Swipes(R.plurals.site_sheet_swipes_stopped),
    }
}

/**
 * What happened on the page so far, without the lines that would say zero. Ads are "hidden" whether
 * they never reached the page or were covered on it: true of both, and the word Settings uses too.
 */
internal fun sheetCounts(report: PageReport): List<SheetCount> =
    listOf(
        SheetCount(SheetCount.Kind.Ads, report.ads),
        SheetCount(SheetCount.Kind.Extras, report.extrasHidden),
        SheetCount(SheetCount.Kind.Requests, report.requestsStopped),
        SheetCount(SheetCount.Kind.Swipes, report.swipesStopped),
    ).filter { it.count > 0 }

/** The small print about requests, for the two sites where that matters most to an account. */
internal enum class RequestsNote(
    @StringRes val textRes: Int,
) {
    /** Only the page's looks change. */
    ShowsOnly(R.string.site_sheet_requests_shows),

    /** One of Instagram's ad-data switches is on, so what the page reads changes as well. */
    ReadsAndShows(R.string.site_sheet_requests_reads),

    /** The person chose Strict, so the line above would be untrue. */
    Strict(R.string.site_sheet_requests_strict),
}

private val AD_DATA_SWITCHES = setOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData)

internal fun requestsNote(
    site: LiveWebSite,
    settings: SiteWebSettings,
    hiding: SiteHiding,
): RequestsNote? =
    when {
        site != LiveWebSite.Instagram && site != LiveWebSite.LinkedIn -> null
        !hiding.hides -> null
        settings.protection == ProtectionLevel.Strict -> RequestsNote.Strict
        // Nothing on the page changes then, so there is no "only" to explain.
        hiding.hidesNothing -> null
        settings.tweaks.any { it in AD_DATA_SWITCHES } -> RequestsNote.ReadsAndShows
        else -> RequestsNote.ShowsOnly
    }

/** What "Reset this site" can do right now. */
internal enum class SiteReset {
    /** Something here differs from how it came. */
    Offered,

    /** Everything here is as it came. */
    NothingToDo,

    /**
     * Not after a notice about the account, while Crux has stepped back: it would change nothing to
     * see, and would quietly turn the switches that edit Instagram's data on again, which that notice
     * turned off.
     */
    NotNow,
}

/** Everything the first page of a site's sheet shows. */
internal data class SiteSheetState(
    val site: LiveWebSite,
    val hiding: SiteHiding,
    val counts: List<SheetCount>,
    val requestsNote: RequestsNote?,
    val switches: SheetSwitches,
    /** The site changed under some rules, or ads got past them, in this session. */
    val siteChanged: Boolean,
    val reset: SiteReset,
) {
    /** Something hides here and had nothing to do yet, which is good news worth a line. */
    val nothingYet: Boolean get() = !hiding.hidesNothing && counts.isEmpty()

    /** Whether the card about the open page has anything to tell. */
    val showsCounts: Boolean get() = hiding.hides && (counts.isNotEmpty() || nothingYet || requestsNote != null)

    /** A page that is meant to show everything has no ad to report. One whose switches are paused may well have. */
    val canReport: Boolean get() = hiding.usesRules

    /** "Show everything" is for whoever has something hidden. */
    val canShowEverything: Boolean get() = hiding is SiteHiding.On && !hiding.hidesNothing
}

internal fun siteSheetState(
    site: LiveWebSite,
    settings: SiteWebSettings,
    report: PageReport,
    nowMs: Long,
    shown: ShownForNow? = null,
    paused: Set<SiteTweak> = emptySet(),
    leaks: Int = 0,
    steppedBack: SiteHiding.SteppedBack? = null,
    listsHide: Boolean = false,
): SiteSheetState {
    val hiding = siteHiding(settings, shown, paused, nowMs, steppedBack, listsHide)
    return SiteSheetState(
        site = site,
        hiding = hiding,
        counts = sheetCounts(report),
        requestsNote = requestsNote(site, settings, hiding),
        switches =
            sheetSwitches(
                site = site,
                settings = settings,
                hiding = hiding,
                resting = shown.restingNow,
                paused = paused,
            ),
        // Rules that are off cannot be out of date.
        siteChanged = hiding.usesRules && (paused.any { settings.isOn(it) } || leaks > 0),
        reset =
            when {
                steppedBack != null -> SiteReset.NotNow
                settings == SiteWebSettings.defaultsFor(site) -> SiteReset.NothingToDo
                else -> SiteReset.Offered
            },
    )
}
