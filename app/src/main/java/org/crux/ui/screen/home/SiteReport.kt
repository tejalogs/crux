package org.crux.ui.screen.home

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import java.net.URI
import org.crux.BuildConfig
import org.crux.R

/*
 * What a report about an ad may say about the page it was seen on: which kind of page, and never
 * its address, since an address can name a person or a post.
 */

/** Where on a page the person still saw an ad. [reportName] goes into the report, which is in English. */
internal enum class AdSpot(
    val reportName: String,
    @StringRes val labelRes: Int,
) {
    Post("an ad as a post in the feed", R.string.site_report_spot_post),
    Between("an ad between stories or Reels", R.string.site_report_spot_between),
    Replies("an ad in the replies", R.string.site_report_spot_replies),
    Prompt("a prompt or pop-up", R.string.site_report_spot_prompt),
    Other("something else", R.string.site_report_spot_other),
    ;

    companion object {
        /** Only Instagram has stories and Reels, so nobody else is asked about them. */
        fun forSite(site: LiveWebSite): List<AdSpot> = entries.filter { it != Between || site == LiveWebSite.Instagram }
    }
}

/** The kind of page a report names. */
internal enum class SitePlace(
    val reportName: String,
) {
    Feed("feed"),
    Stories("stories"),
    Video("Reels or full-screen video"),
    Post("one post"),
    Explore("explore or search"),
    Community("a community or list"),
    Profile("a profile"),
    Messages("messages"),
    Other("another page"),
}

private val INSTAGRAM_OWN_PATHS =
    setOf("accounts", "about", "legal", "privacy", "terms", "challenge", "checkpoint", "consent", "notifications", "your_activity")
private val X_OWN_PATHS = setOf("notifications", "settings", "i", "compose", "login", "logout", "account", "tos", "privacy", "jobs")
private val REDDIT_FEEDS = setOf("best", "hot", "new", "top", "rising")

/** Which kind of [site]'s pages [url] is. Anything not recognised is "another page", never a guess. */
internal fun sitePlace(
    site: LiveWebSite,
    url: String?,
): SitePlace {
    val uri = url?.trim()?.let { runCatching { URI(it) }.getOrNull() } ?: return SitePlace.Other
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return SitePlace.Other
    // Another company's sign-in page belongs to the site's sign-in, not to its feed.
    if (site.cookieDomains.none { host == it || host.endsWith(".$it") }) return SitePlace.Other
    val path = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }.map { it.lowercase() }
    return when (site) {
        LiveWebSite.Instagram -> instagramPlace(path)
        LiveWebSite.X -> xPlace(path)
        LiveWebSite.LinkedIn -> linkedInPlace(path)
        LiveWebSite.Reddit -> if (host.startsWith("chat.")) SitePlace.Messages else redditPlace(path)
        LiveWebSite.Mastodon -> mastodonPlace(path)
    }
}

private fun instagramPlace(path: List<String>): SitePlace =
    when (path.firstOrNull()) {
        null -> SitePlace.Feed
        "stories" -> SitePlace.Stories
        "reel", "reels" -> SitePlace.Video
        "p", "tv" -> SitePlace.Post
        "explore" -> SitePlace.Explore
        "direct" -> SitePlace.Messages
        in INSTAGRAM_OWN_PATHS -> SitePlace.Other
        else ->
            when (path.getOrNull(1)) {
                "p" -> SitePlace.Post
                "reel" -> SitePlace.Video
                else -> SitePlace.Profile
            }
    }

private fun xPlace(path: List<String>): SitePlace =
    when {
        path.isEmpty() || path.first() == "home" -> SitePlace.Feed
        "mediaviewer" in path -> SitePlace.Video
        "status" in path -> if ("video" in path) SitePlace.Video else SitePlace.Post
        path.first() == "messages" || path.take(2) == listOf("i", "chat") -> SitePlace.Messages
        path.first() == "explore" || path.first() == "search" || path.first() == "hashtag" -> SitePlace.Explore
        path.first() == "i" && path.getOrNull(1) in setOf("lists", "communities") -> SitePlace.Community
        path.first() in X_OWN_PATHS -> SitePlace.Other
        else -> SitePlace.Profile
    }

private fun linkedInPlace(path: List<String>): SitePlace =
    when (path.firstOrNull()) {
        null -> SitePlace.Feed
        "feed" -> if (path.getOrNull(1) == "update") SitePlace.Post else SitePlace.Feed
        "posts", "pulse" -> SitePlace.Post
        "messaging" -> SitePlace.Messages
        "search" -> SitePlace.Explore
        "groups" -> SitePlace.Community
        "in", "company", "school" -> SitePlace.Profile
        else -> SitePlace.Other
    }

private fun redditPlace(path: List<String>): SitePlace =
    when (path.firstOrNull()) {
        null, in REDDIT_FEEDS -> SitePlace.Feed
        "r" ->
            when {
                "comments" in path -> SitePlace.Post
                path.getOrNull(1) in setOf("popular", "all") -> SitePlace.Feed
                else -> SitePlace.Community
            }
        "user", "u" -> if ("comments" in path) SitePlace.Post else SitePlace.Profile
        "search", "explore" -> SitePlace.Explore
        "chat", "message" -> SitePlace.Messages
        else -> SitePlace.Other
    }

private fun mastodonPlace(path: List<String>): SitePlace {
    val first = path.firstOrNull() ?: return SitePlace.Feed
    return when {
        first == "home" || first == "public" -> SitePlace.Feed
        first == "explore" || first == "search" || first == "tags" -> SitePlace.Explore
        first == "lists" -> SitePlace.Community
        first == "conversations" -> SitePlace.Messages
        first.startsWith("@") -> if (path.size > 1 && path[1].all { it.isDigit() }) SitePlace.Post else SitePlace.Profile
        else -> SitePlace.Other
    }
}

/** The answer most likely to be right for this page, chosen for the person to change. */
internal fun likelyAdSpot(
    site: LiveWebSite,
    place: SitePlace,
): AdSpot =
    when (place) {
        SitePlace.Post -> if (site == LiveWebSite.Instagram) AdSpot.Post else AdSpot.Replies
        SitePlace.Stories, SitePlace.Video -> if (site == LiveWebSite.Instagram) AdSpot.Between else AdSpot.Post
        SitePlace.Feed, SitePlace.Explore, SitePlace.Community, SitePlace.Profile -> AdSpot.Post
        SitePlace.Messages, SitePlace.Other -> AdSpot.Other
    }

/** The report for the page in front: this install's versions and switches, the page's kind and its counts. */
internal fun siteReportInfo(
    context: Context,
    site: LiveWebSite,
    settings: SiteWebSettings,
    report: PageReport,
    place: SitePlace,
    spot: AdSpot?,
): SiteReportInfo =
    SiteReportInfo(
        site = site,
        appVersion = BuildConfig.VERSION_NAME,
        appVersionCode = BuildConfig.VERSION_CODE,
        androidSdk = Build.VERSION.SDK_INT,
        protection = settings.protection,
        switchesOn = SiteTweak.forSite(site).filter { settings.isOn(it) },
        siteFixesOn = SiteRulesPrefs.get(context).enabled.value,
        siteFixesVersion = SiteRulesStore.overlay.value.version,
        leaksThisSession = SiteRuleHealth.leaks.value[site] ?: 0,
        spot = spot,
        place = place,
        counts = report,
        paused = SiteRuleHealth.paused.value[site].orEmpty(),
        listRules = CommunityRulesStore.rules.value[site]?.let { it.css.size + it.procedural.size + it.scriptlets.size } ?: 0,
    )
