package org.crux.ui.screen.settings

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import kotlinx.serialization.Serializable
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.AWAY_MINUTES
import org.crux.ui.screen.home.calm.BREAK_MINUTES
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.EXTRA_MINUTES

/*
 * The Calm page as plain values: its rules, what each stands for, and what a tap changes. The rules
 * are the ones of docs/CALM_RULES.md; the switches behind them are the same ones a site's card and
 * its sheet show, so a change here shows there.
 */

internal enum class CalmSection(
    @StringRes val titleRes: Int,
) {
    Video(R.string.web_tweak_group_short_video),
    Feeds(R.string.calm_section_feeds),
    Pauses(R.string.calm_section_pauses),
    Time(R.string.calm_section_time),
    Look(R.string.calm_section_look),
}

/** How well a rule is backed, in the three steps docs/CALM_RULES.md uses. */
internal enum class HowSure(
    /** Null where the reason itself says that it is our own choice. */
    @StringRes val textRes: Int?,
) {
    Some(R.string.calm_sure_some),
    Little(R.string.calm_sure_little),
    None(null),
}

/** The reason behind a rule, word for word from docs/CALM_RULES.md. */
internal enum class CalmWhy(
    @StringRes val textRes: Int,
    val howSure: HowSure,
) {
    ShortVideo(R.string.calm_why_short_video, HowSure.Little),
    TapToPlay(R.string.calm_why_tap_to_play, HowSure.Some),
    Following(R.string.calm_why_following, HowSure.Some),
    SideContent(R.string.calm_why_side_content, HowSure.Little),
    FeedEnd(R.string.calm_why_feed_end, HowSure.Little),
    Pause(R.string.calm_why_pause, HowSure.Some),
    Check(R.string.calm_why_check, HowSure.Some),
    Limit(R.string.calm_why_limit, HowSure.Some),
    Nights(R.string.calm_why_nights, HowSure.Little),
    Counts(R.string.calm_why_counts, HowSure.Little),
    Grayscale(R.string.calm_why_grayscale, HowSure.Little),
    PaperTint(R.string.calm_why_paper_tint, HowSure.None),
    OwnChoice(R.string.calm_why_own_choice, HowSure.None),
}

/** A rule that hides or changes something on one site or several. */
internal enum class CalmSiteRule(
    /** The row's name for the search in Settings. */
    val id: String,
    val section: CalmSection,
    @StringRes val titleRes: Int,
    @StringRes val textRes: Int,
    val why: CalmWhy,
    /** The switches it stands for. None for "Videos wait for a tap", which is a setting of every site. */
    val tweaks: List<SiteTweak>,
) {
    Reels(
        "calm_reels",
        CalmSection.Video,
        R.string.calm_rule_reels,
        R.string.calm_rule_reels_text,
        CalmWhy.ShortVideo,
        listOf(SiteTweak.InstagramReels),
    ),
    VideoViewer(
        "calm_video_viewer",
        CalmSection.Video,
        R.string.web_tweak_x_video_viewer,
        R.string.calm_rule_video_viewer_text,
        CalmWhy.ShortVideo,
        listOf(SiteTweak.XVideoViewer),
    ),
    TapToPlay(
        "calm_tap_to_play",
        CalmSection.Video,
        R.string.site_sheet_tap_to_play,
        R.string.site_sheet_tap_to_play_description,
        CalmWhy.TapToPlay,
        emptyList(),
    ),
    HideVideos(
        "calm_hide_videos",
        CalmSection.Video,
        R.string.calm_rule_hide_videos,
        R.string.calm_rule_hide_videos_text,
        CalmWhy.OwnChoice,
        listOf(SiteTweak.InstagramHideVideos, SiteTweak.XHideVideos),
    ),
    Following(
        "calm_following",
        CalmSection.Feeds,
        R.string.web_tweak_instagram_open_on_following,
        R.string.calm_rule_following_text,
        CalmWhy.Following,
        listOf(SiteTweak.InstagramOpenOnFollowing, SiteTweak.XOpenOnFollowing),
    ),
    Suggested(
        "calm_suggested",
        CalmSection.Feeds,
        R.string.web_tweak_instagram_suggested,
        R.string.calm_rule_suggested_text,
        CalmWhy.SideContent,
        listOf(
            SiteTweak.InstagramSuggested,
            SiteTweak.XWhoToFollow,
            SiteTweak.XDiscoverMore,
            SiteTweak.LinkedInSuggested,
            SiteTweak.RedditRecommended,
        ),
    ),
    Explore(
        "calm_explore",
        CalmSection.Feeds,
        R.string.web_tweak_instagram_explore,
        R.string.calm_rule_explore_text,
        CalmWhy.SideContent,
        listOf(SiteTweak.InstagramExplore),
    ),
    ForYou(
        "calm_for_you",
        CalmSection.Feeds,
        R.string.web_tweak_x_hide_for_you,
        R.string.calm_rule_for_you_text,
        CalmWhy.SideContent,
        listOf(SiteTweak.XHideForYou),
    ),
    Trends(
        "calm_trends",
        CalmSection.Feeds,
        R.string.calm_rule_trends,
        R.string.calm_rule_trends_text,
        CalmWhy.SideContent,
        listOf(SiteTweak.XTrends, SiteTweak.LinkedInNews, SiteTweak.RedditTrending, SiteTweak.MastodonTrending),
    ),
    Games(
        "calm_games",
        CalmSection.Feeds,
        R.string.calm_rule_games,
        R.string.calm_rule_games_text,
        CalmWhy.OwnChoice,
        listOf(SiteTweak.LinkedInJobsAndGames),
    ),
    Stories(
        "calm_stories",
        CalmSection.Feeds,
        R.string.calm_rule_stories,
        R.string.calm_rule_stories_text,
        CalmWhy.OwnChoice,
        listOf(SiteTweak.InstagramStories),
    ),
    ;

    val isTapToPlay: Boolean get() = tweaks.isEmpty()

    val sites: List<LiveWebSite>
        get() = if (isTapToPlay) SITES_IN_ORDER else SITES_IN_ORDER.filter { site -> tweaks.any { it.site == site } }

    fun tweaksOn(site: LiveWebSite): List<SiteTweak> = tweaks.filter { it.site == site }
}

/** A rule with a number, where 0 means off. */
internal enum class CalmChoiceRule(
    val id: String,
    val section: CalmSection,
    @StringRes val titleRes: Int,
    @StringRes val textRes: Int,
    /** The number its text names, or null when it names none. */
    val textNumber: Int?,
    val why: CalmWhy,
    val choices: List<Int>,
    @PluralsRes val unitRes: Int,
    val read: (CalmSettings) -> Int,
    val write: (CalmSettings, Int) -> CalmSettings,
) {
    FeedEnd(
        "calm_feed_end",
        CalmSection.Feeds,
        R.string.calm_rule_feed_end,
        R.string.calm_rule_feed_end_text,
        null,
        CalmWhy.FeedEnd,
        CalmSettings.FEED_END_CHOICES,
        R.plurals.calm_choice_posts,
        { it.feedEndPosts },
        { settings, posts -> settings.copy(feedEndPosts = posts) },
    ),
    Pause(
        "calm_pause",
        CalmSection.Pauses,
        R.string.calm_rule_pause,
        R.string.calm_rule_pause_text,
        AWAY_MINUTES,
        CalmWhy.Pause,
        CalmSettings.PAUSE_CHOICES,
        R.plurals.calm_choice_seconds,
        { it.pauseSeconds },
        { settings, seconds -> settings.copy(pauseSeconds = seconds) },
    ),
    Check(
        "calm_check",
        CalmSection.Pauses,
        R.string.calm_rule_check,
        R.string.calm_rule_check_text,
        BREAK_MINUTES,
        CalmWhy.Check,
        CalmSettings.CHECK_IN_CHOICES,
        R.plurals.calm_minutes,
        { it.checkInMinutes },
        { settings, minutes -> settings.copy(checkInMinutes = minutes) },
    ),
    Limit(
        "calm_limit",
        CalmSection.Time,
        R.string.calm_rule_limit,
        R.string.calm_rule_limit_text,
        EXTRA_MINUTES,
        CalmWhy.Limit,
        CalmSettings.DAILY_CHOICES,
        R.plurals.calm_minutes,
        { it.dailyMinutes },
        { settings, minutes -> settings.copy(dailyMinutes = minutes) },
    ),
}

/** How things look; none of it hides anything. */
internal enum class CalmLookRule(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val textRes: Int,
    val why: CalmWhy,
    val isOn: (CalmPageState) -> Boolean,
) {
    Counts("calm_counts", R.string.web_tweaks_calm_metrics, R.string.calm_rule_counts_text, CalmWhy.Counts, { it.hideCounts }),
    Grayscale("calm_grayscale", R.string.crux_grayscale_title, R.string.calm_rule_grayscale_text, CalmWhy.Grayscale, { it.grayscale }),
    PaperTint("calm_paper_tint", R.string.crux_paper_tint_title, R.string.calm_rule_paper_tint_text, CalmWhy.PaperTint, { it.paperTint }),
}

internal enum class RuleState { On, Partly, Off }

private fun stateOf(parts: List<Boolean>): RuleState =
    when {
        parts.all { it } -> RuleState.On
        parts.none { it } -> RuleState.Off
        else -> RuleState.Partly
    }

/** What the person chose for this rule on [site], whether or not the site hides anything right now. */
internal fun CalmSiteRule.stateOn(
    site: LiveWebSite,
    web: WebPrivacySettings,
): RuleState = stateOf(partsOn(site, web))

internal fun CalmSiteRule.stateIn(web: WebPrivacySettings): RuleState = stateOf(sites.flatMap { partsOn(it, web) })

/** On how many of its sites the rule does at least a part of its work. */
internal fun CalmSiteRule.sitesOnIn(web: WebPrivacySettings): Int = sites.count { stateOn(it, web) != RuleState.Off }

private fun CalmSiteRule.partsOn(
    site: LiveWebSite,
    web: WebPrivacySettings,
): List<Boolean> = web.site(site).let { own -> if (isTapToPlay) listOf(own.blockAutoplay) else tweaksOn(site).map(own::isOn) }

/** The settings after [rule] was turned [on] or off on [sites]. */
internal fun WebPrivacySettings.withCalmRule(
    rule: CalmSiteRule,
    on: Boolean,
    sites: List<LiveWebSite> = rule.sites,
): WebPrivacySettings =
    sites.fold(this) { all, site ->
        all.updateSite(site) { own ->
            if (rule.isTapToPlay) own.withBlockAutoplay(on) else rule.tweaksOn(site).fold(own) { next, tweak -> next.withTweak(tweak, on) }
        }
    }

private val PAGE_TWEAKS: Set<SiteTweak> = CalmSiteRule.entries.flatMap { it.tweaks }.toSet()
private val RECOMMENDED_TWEAKS: Set<SiteTweak> = PAGE_TWEAKS.filter { it.defaultOn }.toSet()

/** Everything this page can change and nothing else, so that its two big buttons can be taken back. */
@Serializable
internal data class CalmPageState(
    val tweaks: Set<SiteTweak>,
    val tapToPlay: Set<LiveWebSite>,
    val calm: CalmSettings,
    val hideCounts: Boolean,
    val grayscale: Boolean,
    val paperTint: Boolean,
) {
    /**
     * What docs/CALM_RULES.md recommends for everybody. Limits, nights, the look and the rules that
     * are a matter of taste stay as the person set them: a button must not loosen someone's own limit.
     */
    fun recommended(): CalmPageState {
        val defaults = CalmSettings()
        return copy(
            tweaks = tweaks + RECOMMENDED_TWEAKS,
            tapToPlay = LiveWebSite.entries.toSet(),
            calm =
                calm.copy(
                    pauseSeconds = defaults.pauseSeconds,
                    checkInMinutes = defaults.checkInMinutes,
                    feedEndPosts = defaults.feedEndPosts,
                ),
        )
    }

    fun allOff(): CalmPageState =
        CalmPageState(
            tweaks = emptySet(),
            tapToPlay = emptySet(),
            calm = calm.off(),
            hideCounts = false,
            grayscale = false,
            paperTint = false,
        )

    val isRecommended: Boolean get() = this == recommended()

    val isAllOff: Boolean get() = this == allOff()

    /** [web] with this page's part of it as it is here. */
    fun applyTo(web: WebPrivacySettings): WebPrivacySettings =
        LiveWebSite.entries
            .fold(web) { all, site ->
                all.updateSite(site) { own ->
                    own.copy(
                        tweaks = own.tweaks - PAGE_TWEAKS + tweaks.filter { it.site == site },
                        blockAutoplay = site in tapToPlay,
                    )
                }
            }.copy(hideEngagementCounts = hideCounts)

    fun applyTo(current: CalmSettings): CalmSettings = calm.copy(introSeen = current.introSeen)

    companion object {
        fun of(
            web: WebPrivacySettings,
            calm: CalmSettings,
            grayscale: Boolean,
            paperTint: Boolean,
        ): CalmPageState =
            CalmPageState(
                tweaks = PAGE_TWEAKS.filter { web.site(it.site).isOn(it) }.toSet(),
                tapToPlay = LiveWebSite.entries.filter { web.site(it).blockAutoplay }.toSet(),
                // What the person has been told is no setting, and must not get in the way of a comparison.
                calm = calm.copy(introSeen = 0),
                hideCounts = web.hideEngagementCounts,
                grayscale = grayscale,
                paperTint = paperTint,
            )
    }
}

internal enum class CalmPageButton { Recommended, AllOff }

/** What one of the two big buttons did, kept so that it can be taken back. */
@Serializable
internal data class CalmPageChange(
    val before: CalmPageState,
    val after: CalmPageState,
    val button: CalmPageButton,
) {
    /** Once something else was changed, going back would throw that away. */
    fun canBeUndoneFrom(now: CalmPageState): Boolean = now == after
}
