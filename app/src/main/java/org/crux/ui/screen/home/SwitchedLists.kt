package org.crux.ui.screen.home

/**
 * AdGuard's lists for what the four main lists leave alone: "use the app" prompts, notices a site
 * advertises itself with, and ads on phone pages. Crux takes a line only when one of the person's own
 * switches says the same thing, and uses it only while that switch is on (see
 * [CommunityRules.forSwitches]). So a list never hides a kind of thing the person asked to see.
 *
 * They come through Crux's own mirror alone (tools/list-mirror), marked `!~ <id> <line>`. To every
 * other reader, an older Crux included, such a line is a comment.
 */
internal enum class SwitchedList(
    val id: String,
) {
    AppBanners("adguard-app-banners"),
    OtherAnnoyances("adguard-other-annoyances"),
    MobileAds("adguard-mobile-ads"),
    ;

    /** The switch [rule] belongs to on [site], or null when none says what it does: then it is not used. */
    fun switchFor(
        site: LiveWebSite,
        rule: String,
    ): SiteTweak? =
        when (this) {
            // A prompt inside a post is that post's own link to an app, not the site's prompt.
            AppBanners -> appPromptSwitch(site).takeUnless { site == LiveWebSite.X && X_POST_PART.containsMatchIn(rule) }
            OtherAnnoyances ->
                when {
                    SUGGESTION_WORDS.containsMatchIn(rule) -> suggestionSwitch(site)
                    ADVERTISE_WORDS.containsMatchIn(rule) -> adSwitch(site)
                    UPSELL_WORDS.containsMatchIn(rule) -> upsellSwitch(site)
                    else -> null
                }
            MobileAds -> adSwitch(site)
        }
}

private const val MARK = "!~ "

/** One line of a [SwitchedList]. */
internal data class SwitchedLine(
    val list: SwitchedList,
    val line: String,
)

/** The marked line [raw] holds, or null when it is an ordinary line, a comment, or of an unknown list. */
internal fun readSwitchedLine(raw: String): SwitchedLine? {
    if (!raw.startsWith(MARK)) return null
    val id = raw.removePrefix(MARK).substringBefore(' ')
    val list = SwitchedList.entries.firstOrNull { it.id == id } ?: return null
    return SwitchedLine(list, raw.substring(MARK.length + id.length).trim())
}

private val X_POST_PART = Regex("\\barticle\\b|\"tweet")
private val SUGGESTION_WORDS =
    Regex("suggest|recommend|might[-_ ]?like|may[-_ ]?know|/explore/people|lyndaCourse|learning", RegexOption.IGNORE_CASE)
private val ADVERTISE_WORDS = Regex("advertis|sponsor|promoted", RegexOption.IGNORE_CASE)
private val UPSELL_WORDS = Regex("upsell|premium|newsletter|rail_banner", RegexOption.IGNORE_CASE)

/**
 * The switch a rule about suggestions follows, whichever list it is on, or null when [rule] is about
 * something else or the site has no such switch.
 */
internal fun suggestionSwitchFor(
    site: LiveWebSite,
    rule: String,
): SiteTweak? = suggestionSwitch(site).takeIf { SUGGESTION_WORDS.containsMatchIn(withoutTextArguments(rule)) }

/** X has a switch for "Who to follow" and one for "Discover more", but none for posts it slips into the feed. */
private fun suggestionSwitch(site: LiveWebSite): SiteTweak? =
    when (site) {
        LiveWebSite.Instagram -> SiteTweak.InstagramSuggested
        LiveWebSite.LinkedIn -> SiteTweak.LinkedInSuggested
        LiveWebSite.Reddit -> SiteTweak.RedditRecommended
        LiveWebSite.X, LiveWebSite.Mastodon -> null
    }

private fun appPromptSwitch(site: LiveWebSite): SiteTweak? =
    when (site) {
        LiveWebSite.Instagram -> SiteTweak.InstagramAppPrompts
        LiveWebSite.X -> SiteTweak.XAppPrompts
        LiveWebSite.LinkedIn -> SiteTweak.LinkedInAppPrompts
        LiveWebSite.Reddit -> SiteTweak.RedditNags
        LiveWebSite.Mastodon -> null
    }

private fun adSwitch(site: LiveWebSite): SiteTweak? =
    when (site) {
        LiveWebSite.Instagram -> SiteTweak.InstagramAds
        LiveWebSite.X -> SiteTweak.XPromoted
        LiveWebSite.LinkedIn -> SiteTweak.LinkedInPromoted
        LiveWebSite.Reddit -> SiteTweak.RedditPromoted
        LiveWebSite.Mastodon -> null
    }

/** LinkedIn is left out: its notices about search and message limits carry the same "Try Premium" box. */
private fun upsellSwitch(site: LiveWebSite): SiteTweak? =
    when (site) {
        LiveWebSite.X -> SiteTweak.XPremiumGrok
        LiveWebSite.Reddit -> SiteTweak.RedditNags
        else -> null
    }
