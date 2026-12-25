package org.crux.ui.screen.home

/**
 * Posts from the accounts the person follows, newest first. It is Instagram's own address for that
 * feed. Some accounts see the usual feed under it, so the app never says which feed is showing.
 */
internal const val INSTAGRAM_FOLLOWING_URL: String = "https://www.instagram.com/?variant=following"

/** The feeds a person chooses inside Instagram. They open again as they were. */
private val CHOSEN_VARIANT = Regex("[?&]variant=(following|favorites)(&|#|$)", RegexOption.IGNORE_CASE)

/** The home feed, whatever follows the path. */
private val HOME_FEED = Regex("^https?://(?:www\\.|m\\.)?instagram\\.com/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)

/**
 * Where Instagram opens, and what tapping its tab again loads from another page of the site. Only
 * the app's own loads use this: Instagram's Home button still opens Instagram's usual feed, where
 * the stories are.
 */
internal fun instagramStartUrl(
    tweaks: Set<SiteTweak>,
    signedIn: Boolean,
): String =
    when {
        !signedIn -> LiveWebSite.Instagram.loginUrl
        SiteTweak.InstagramOpenOnFollowing in tweaks -> INSTAGRAM_FOLLOWING_URL
        else -> LiveWebSite.Instagram.homeUrl
    }

/**
 * Where Instagram opens after the app was closed: the page the person left, except the usual home
 * feed while "Open on Following" is on. Not for a page that is only built again because a setting
 * changed: that one keeps its address.
 */
internal fun instagramReopenUrl(
    savedUrl: String?,
    tweaks: Set<SiteTweak>,
    signedIn: Boolean,
): String {
    val saved = savedUrl?.trim().orEmpty()
    if (saved.isEmpty()) return instagramStartUrl(tweaks, signedIn)
    val opensOnFollowing = signedIn && SiteTweak.InstagramOpenOnFollowing in tweaks
    val usualFeed = HOME_FEED.matches(saved) && !CHOSEN_VARIANT.containsMatchIn(saved)
    return if (opensOnFollowing && usualFeed) INSTAGRAM_FOLLOWING_URL else saved
}

/** Where a link to Instagram leads: while Reels are off, the bare Reels page opens the feed instead. */
internal fun instagramOpenUrl(
    askedUrl: String,
    tweaks: Set<SiteTweak>,
    signedIn: Boolean,
): String =
    if (SiteTweak.InstagramReels in tweaks && isInstagramReelsPage(askedUrl)) instagramStartUrl(tweaks, signedIn) else askedUrl
