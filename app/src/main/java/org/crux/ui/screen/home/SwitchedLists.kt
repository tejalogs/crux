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
                    SUGGESTION_WORDS.containsMatchIn(rule) || isAboutSuggestions(rule) -> suggestionSwitch(site, rule)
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

private val WHO_TO_FOLLOW = Regex("who.{1,3}to.{1,3}follow|/connect_people", RegexOption.IGNORE_CASE)
private val DISCOVER_MORE = Regex("discover.{1,3}more", RegexOption.IGNORE_CASE)

/**
 * What only ever heads suggestions, also looked for in the text a rule reads. The words above are not:
 * "recommended" and its translations stand in the lists' long rows of labels for adverts.
 */
private val SUGGESTION_HEADINGS =
    listOf(WHO_TO_FOLLOW, DISCOVER_MORE, Regex("(?<![a-z])suggested(?![a-z])|people.{1,3}you.{1,3}may.{1,3}know", RegexOption.IGNORE_CASE))

/** True for a rule that hides suggestions, whether it finds them by name or by their heading. */
internal fun isAboutSuggestions(rule: String): Boolean =
    SUGGESTION_WORDS.containsMatchIn(withoutTextArguments(rule)) || SUGGESTION_HEADINGS.any { it.containsMatchIn(rule) }

/**
 * The switch a [rule] about suggestions follows, whichever list it is on, or null when the site has none
 * for them. X has one for "Who to follow" and one for "Discover more", but none for posts it slips into the feed.
 */
internal fun suggestionSwitch(
    site: LiveWebSite,
    rule: String,
): SiteTweak? =
    when (site) {
        LiveWebSite.Instagram -> SiteTweak.InstagramSuggested
        LiveWebSite.LinkedIn -> SiteTweak.LinkedInSuggested
        LiveWebSite.Reddit -> SiteTweak.RedditRecommended
        LiveWebSite.X ->
            when {
                WHO_TO_FOLLOW.containsMatchIn(rule) -> SiteTweak.XWhoToFollow
                DISCOVER_MORE.containsMatchIn(rule) -> SiteTweak.XDiscoverMore
                else -> null
            }
        LiveWebSite.Mastodon -> null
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
