package org.crux.ui.screen.settings

import org.crux.R
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SheetSwitch
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.TweakGroup
import org.crux.ui.screen.home.label
import org.crux.ui.screen.home.sheetSwitches

/*
 * "Ads and distractions" in the search of Settings: the page, each site's card and every single
 * switch. The switches come from the same list as the cards, so a new one is found without a line here.
 */

private val PAGE_WORDS =
    listOf("ads", "adverts", "block", "blocker", "ad blocker", "sponsored", "promoted", "reels", "suggestions", "protection", "tweaks", "focus", "ublock", "easylist", "brave")

/** What people may type for a whole kind of switch, beside the words its name already has. */
private val TweakGroup.words: List<String>
    get() =
        when (this) {
            TweakGroup.Ads -> listOf("ads", "adverts", "sponsored", "promoted", "block")
            TweakGroup.ShortVideo -> listOf("reels", "video", "short video", "shorts")
            TweakGroup.Suggestions -> listOf("suggested", "suggestions", "recommended", "feed")
            TweakGroup.Prompts -> listOf("app", "prompts", "ai", "banner")
        }

/** The words for one switch that neither its name nor its kind has. Null stands for "Videos wait for a tap". */
private fun wordsFor(tweak: SiteTweak?): List<String> =
    when (tweak) {
        null -> listOf("autoplay", "auto-play", "play by itself")
        SiteTweak.InstagramOpenOnFollowing, SiteTweak.XOpenOnFollowing -> listOf("newest first", "chronological", "latest", "home")
        SiteTweak.XHideForYou -> listOf("algorithm", "home", "following")
        SiteTweak.XWhoToFollow, SiteTweak.XDiscoverMore -> listOf("strangers", "people")
        SiteTweak.LinkedInSuggested -> listOf("people you may know", "celebrations")
        SiteTweak.XTrends, SiteTweak.RedditTrending, SiteTweak.MastodonTrending -> listOf("trending", "news", "hashtags")
        SiteTweak.XPremiumGrok, SiteTweak.LinkedInPremium -> listOf("premium", "subscription", "upsell")
        SiteTweak.InstagramAi, SiteTweak.LinkedInAi, SiteTweak.RedditAi -> listOf("artificial intelligence", "assistant", "chatbot")
        SiteTweak.RedditUnblurNsfw -> listOf("mature", "adult")
        else -> emptyList()
    }

private val LiveWebSite.words: List<String>
    get() = listOf("standard", "strict", "protection", "hide", "ads") + if (this == LiveWebSite.X) listOf("twitter") else emptyList()

/** Every switch [site]'s card has while the site hides things. */
internal fun switchesOf(site: LiveWebSite): List<SheetSwitch> =
    sheetSwitches(site, SiteWebSettings.defaultsFor(site)).all.flatMap { it.switches }

/** The ids of single switches. Their rows are named by [siteSwitchSearchId], not one by one in the code. */
internal val SITE_SWITCH_IDS: Set<String> =
    SITES_IN_ORDER.flatMap { site -> switchesOf(site).map { siteSwitchSearchId(site, it) } }.toSet()

internal fun adsSearchEntries(text: (Int) -> String): List<SettingsSearchEntry> {
    val page = text(R.string.web_tweaks_title)
    val rules = text(R.string.ads_rules)

    fun row(
        id: String,
        titleRes: Int,
        path: List<String>,
        vararg words: String,
    ) = SettingsSearchEntry(id, text(titleRes), path, Route.Settings.PrivacyTweaks(), keywords = words.toList())

    return listOf(SettingsSearchEntry("site_tweaks", page, emptyList(), Route.Settings.PrivacyTweaks(), keywords = PAGE_WORDS)) +
        SITES_IN_ORDER.flatMap { site -> siteEntries(site, page, text) } +
        row("hide_sponsored", R.string.feeds_hide_sponsored_title, listOf(page, text(R.string.ads_feeds)), "ads", "adverts", "rss", "promoted") +
        row("site_fixes", R.string.settings_site_fixes, listOf(page, rules), "update", "lists", "fixes", "broken", "ublock", "easylist", "brave", "adguard") +
        row("reset_web_tweaks", R.string.ads_reset_all, listOf(page), "defaults", "tweaks", "start over")
}

private fun siteEntries(
    site: LiveWebSite,
    page: String,
    text: (Int) -> String,
): List<SettingsSearchEntry> {
    val route = Route.Settings.PrivacyTweaks(site.name)
    val card = SettingsSearchEntry(siteSearchId(site), site.label, listOf(page), route, keywords = site.words)
    return listOf(card) +
        switchesOf(site).map { switch ->
            SettingsSearchEntry(
                id = siteSwitchSearchId(site, switch),
                title = text(switch.labelRes),
                path = listOf(page, site.label),
                route = route,
                keywords = switch.group.words + wordsFor(switch.tweak) + if (site == LiveWebSite.X) listOf("twitter") else emptyList(),
            )
        }
}
