package org.crux.ui.screen.home.calm

import org.crux.ui.screen.home.LiveWebSessionState
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.isExternalOAuthUrl

/**
 * What a page of a site is for. The calm rules hold up feeds and video only; time also counts on
 * single posts. Messages, writing, signing in and settings are always left alone.
 */
internal enum class PageKind {
    /** The home feed, explore, search results, a profile or a community. */
    Feed,

    /** Reels, a video viewer or stories. */
    Video,

    /** One post with its replies. */
    Post,
    Messages,
    Compose,

    /** Signing in, account checks and warnings, account and settings pages. */
    SignIn,
    Other,
}

/** The kinds a pause or a stop may cover. */
internal val PageKind.isFeedLike: Boolean
    get() = this == PageKind.Feed || this == PageKind.Video

/** The kinds that count as time on the site. */
internal val PageKind.countsAsTime: Boolean
    get() = isFeedLike || this == PageKind.Post

/**
 * What [url] is on [site]. Paths are read per site, because one site's own page is an account name
 * on the next (x.com/reels, instagram.com/messages). Anything unknown is [PageKind.Other], which no
 * calm rule touches.
 */
internal fun sitePageKind(
    site: LiveWebSite,
    url: String?,
): PageKind {
    val address = pageAddress(url) ?: return PageKind.Other
    if (!site.allows(address.host)) return PageKind.Other
    if (isAccountHost(site, address.host)) return PageKind.SignIn
    if (site == LiveWebSite.Reddit && address.host == REDDIT_CHAT_HOST) return PageKind.Messages
    val pages = pagesOf(site)
    if (!pages.host.matches(address.host)) return PageKind.Other
    if (site == LiveWebSite.LinkedIn) linkedInFeedOverlay(address)?.let { return it }
    return pages.kindOf(address.host, address.path)
}

/** Instagram's stories: a tray someone opened is watched to its end, so no stop comes over it. */
internal fun isStoryPage(url: String?): Boolean {
    val address = pageAddress(url) ?: return false
    return INSTAGRAM.host.matches(address.host) && INSTAGRAM_STORY_PATH.containsMatchIn(address.path)
}

/** What a site's own buttons lead to: its feeds, explore and search, on every site by much the same words. */
private val OWN_FEED_PATH =
    Regex(
        "^/(?:deck/?)?(?:|home|feed|reels?|new|hot|best|top|rising|controversial|r/(?:popular|all)|" +
            "(?:explore|search|public)(?:/.*)?)$",
        RegexOption.IGNORE_CASE,
    )

/** False for a page about something of its own, such as a person, a community or one Reel. */
internal fun isSitesOwnFeed(url: String?): Boolean = pageAddress(url)?.let { OWN_FEED_PATH.matches(it.path) } == true

/**
 * The page itself, however its address is written: a site moves twitter.com to x.com and /u/ to
 * /user/ on the way in, and a post keeps its id at every address it has, its video's too. Null for
 * a link that only leads on to a page, and for anything that is not a web page.
 */
internal fun calmPageKey(
    site: LiveWebSite,
    url: String?,
): String? {
    val address = pageAddress(url) ?: return null
    val pages = pagesOf(site)
    val postId = pages.postIdIn(address.path)
    return when {
        address.host == REDDIT_SHORT_LINK_HOST || pages.leadsOn(address.path) -> null
        postId != null -> "/post/$postId"
        address.path.startsWith("/u/") -> "/user/" + address.path.removePrefix("/u/")
        else -> address.path
    }
}

private class PageAddress(
    val host: String,
    val path: String,
    val query: String,
)

/**
 * Split by hand: java.net.URI throws on characters Chromium leaves as they are in a query
 * ("?q=clay|glaze"), and a search page must not turn into an unknown one because of that.
 */
private fun pageAddress(url: String?): PageAddress? {
    val text = url?.trim().orEmpty()
    val scheme = text.substringBefore("://", missingDelimiterValue = "").lowercase()
    if (scheme != "https" && scheme != "http") return null
    val address = text.substringAfter("://").substringBefore('#')
    val hostAndPath = address.substringBefore('?')
    val host =
        hostAndPath
            .substringBefore('/')
            .substringAfterLast('@')
            .substringBefore(':')
            .lowercase()
            .trimEnd('.')
    if (host.isEmpty()) return null
    val path = "/" + hostAndPath.substringAfter('/', missingDelimiterValue = "").trim('/')
    return PageAddress(host = host, path = path, query = address.substringAfter('?', missingDelimiterValue = ""))
}

private const val REDDIT_CHAT_HOST = "chat.reddit.com"
private const val REDDIT_SHORT_LINK_HOST = "redd.it"
private const val ACCOUNT_HOST_PREFIX = "accounts."

/** Meta's own account pages, which Instagram opens for signing in and for account settings. */
private val INSTAGRAM_ACCOUNT_HOSTS = listOf("accountscenter.instagram.com", "auth.meta.com", "facebook.com")

private fun isAccountHost(
    site: LiveWebSite,
    host: String,
): Boolean =
    host.startsWith(ACCOUNT_HOST_PREFIX) ||
        isExternalOAuthUrl("https://$host/") ||
        (site == LiveWebSite.Instagram && INSTAGRAM_ACCOUNT_HOSTS.any { host == it || host.endsWith(".$it") })

/** LinkedIn lays its composer and a post from a notification over the feed and says so in the query only. */
private fun linkedInFeedOverlay(address: PageAddress): PageKind? =
    when {
        address.path != "/feed" -> null
        address.query.contains("shareActive=true", ignoreCase = true) -> PageKind.Compose
        address.query.contains("highlightedUpdateUrn", ignoreCase = true) -> PageKind.Post
        else -> null
    }

/** Matches no path at all. */
private const val NONE = "(?!)"

/**
 * One site's pages. Paths have no trailing slash; the first pattern that fits decides, in the order
 * of [kindOf]. [postId] is a post's id at any of its addresses, [forwards] a link that leads on.
 */
private class SitePages(
    host: String,
    video: String,
    post: String,
    account: String,
    messages: String,
    compose: String,
    other: String,
    feed: String,
    postId: String = NONE,
    forwards: String = NONE,
) {
    val host = Regex(host)
    private val video = path(video)
    private val post = path(post)
    private val account = path(account)
    private val messages = path(messages)
    private val compose = path(compose)
    private val other = path(other)
    private val feed = path(feed)
    private val postId = path(postId)
    private val forwards = path(forwards)

    fun postIdIn(path: String): String? =
        postId
            .find(path)
            ?.groupValues
            ?.get(1)

    fun leadsOn(path: String): Boolean = forwards.containsMatchIn(path)

    fun kindOf(
        host: String,
        path: String,
    ): PageKind =
        when {
            // First, because /share/reel/<id> would pass for a Reel by someone called "share".
            leadsOn(path) -> PageKind.Other
            video.containsMatchIn(path) -> PageKind.Video
            post.containsMatchIn(path) -> PageKind.Post
            account.containsMatchIn(path) -> PageKind.SignIn
            messages.containsMatchIn(path) -> PageKind.Messages
            compose.containsMatchIn(path) -> PageKind.Compose
            other.containsMatchIn(path) -> PageKind.Other
            // Before the feeds, because a single word is read as an account name there.
            isSignInWord(host, path) -> PageKind.SignIn
            feed.containsMatchIn(path) -> PageKind.Feed
            else -> PageKind.Other
        }

    private fun path(pattern: String) = Regex("^/(?:$pattern)(?:/|$)", RegexOption.IGNORE_CASE)
}

private val HASHTAG_PATH = Regex("/hashtag/", RegexOption.IGNORE_CASE)

/** The app's shared sign-in words. A LinkedIn hashtag (/feed/hashtag/challenge) is not one of them. */
private fun isSignInWord(
    host: String,
    path: String,
): Boolean = LiveWebSessionState.isAuthPath(host, path) && !HASHTAG_PATH.containsMatchIn(path)

private fun pagesOf(site: LiveWebSite): SitePages =
    when (site) {
        LiveWebSite.Instagram -> INSTAGRAM
        LiveWebSite.LinkedIn -> LINKEDIN
        LiveWebSite.X -> X
        LiveWebSite.Reddit -> REDDIT
        LiveWebSite.Mastodon -> MASTODON
    }

private val INSTAGRAM_STORY_PATH = Regex("^/stories(?:/|$)", RegexOption.IGNORE_CASE)

private val INSTAGRAM =
    SitePages(
        host = "(?:www\\.|m\\.)?instagram\\.com",
        // /reels/audio/<id> is a grid of Reels with one sound, and /<user>/reels a grid of theirs.
        video = "reels?(?!/audio(?:/|$))|tv|stories|[^/]+/(?:reel/[^/]+|live)",
        post = "(?:[^/]+/)?p/[^/]+",
        account = "accounts|challenge|checkpoint|consent|privacy/consent|terms/unblock|auth_platform|login|logout",
        messages = "direct",
        compose = "create",
        other =
            "notifications|your_activity|archive|legal|about|developer|press|privacy|terms|emails|qr|nametag|" +
                "[^/]+/(?:saved|followers|following|similar_accounts)",
        feed = "|explore(?:/.*)?|reels?/audio/.*|[a-z0-9._]+(?:/(?:reels|tagged|reposts|guides|channel))?",
        postId = "(?:[^/]+/)?(?:p|reels?|tv)/(?!audio(?:/|$))([^/]+)",
        // What Instagram's own "Copy link" gives, a highlight, and a profile opened by another app.
        forwards = "(?:share|s|_u)/.+",
    )

private val X =
    SitePages(
        host = "(?:www\\.|mobile\\.|m\\.)?(?:x|twitter)\\.com",
        video = "(?:[^/]+|i/web)/status/\\d+/(?:video|mediaviewer)|i/mediaviewer|i/broadcasts",
        post = "(?:[^/]+|i/web)/status/\\d+|[^/]+/article/\\d+",
        account = "login|logout|signup|account|oauth|settings|i/flow|i/oauth2",
        messages = "messages|i/chat|i/messages",
        compose = "compose|intent|share|i/compose",
        other =
            "notifications|jobs|tos|privacy|about|download|i/(?!lists/|communities/|trending/|topics/|events/)[^/]+|" +
                // "i" is X's own folder and never a person.
                "(?!i/)[^/]+/(?:followers|verified_followers|followers_you_follow|following|lists|photo|header_photo)",
        feed =
            "|explore(?:/.*)?|hashtag/.+|i/(?:lists|communities|trending|topics|events)/.+|" +
                "[a-z0-9_]+(?:/(?:with_replies|media|highlights|articles|likes|communities))?",
        postId = "(?:[^/]+|i/web)/status/(\\d+)",
    )

private val LINKEDIN =
    SitePages(
        // Country hosts (in.linkedin.com) serve the same pages.
        host = "(?:(?:www|m|[a-z]{2})\\.)?linkedin\\.com",
        video = "video",
        post = "feed/update/[^/]+|posts/[^/]+|pulse/[^/]+|embed/feed/update/[^/]+",
        account = "login|logout|uas|checkpoint|authwall|signup|mypreferences|psettings|in/[^/]+/edit",
        messages = "messaging",
        compose = "post/new|sharing|sharearticle|article/(?:new|edit)",
        other = "company/[^/]+/(?:admin|jobs|people|about|life|insights)",
        feed = "|feed(?:/.*)?|(?:in|company|school|showcase|groups)/.+|search/results(?:/.*)?",
        // Links in LinkedIn's e-mails.
        forwards = "comm/.+",
    )

private val REDDIT =
    SitePages(
        host = "(?:(?:www|old|new|sh|np|m|[a-z]{2})\\.)?reddit\\.com",
        video = "video/[^/]+",
        // /user/<name>/comments is a list of someone's comments; with an id it is a post.
        post = "(?:(?:r|u|user)/[^/]+/)?comments/[^/]+|gallery/[^/]+",
        account = "login|register|account|settings|prefs|password",
        messages = "chat|message",
        compose = "(?:(?:r|u|user)/[^/]+/)?submit",
        other =
            "(?:u|user)/[^/]+/(?:saved|hidden|upvoted|downvoted|gilded)|" +
                "r/[^/]+/(?:wiki|about|mod|collection)",
        feed = "|(?:new|hot|best|top|rising|controversial|explore|search)|(?:r|u|user|t|topics)/.+",
        postId = "(?:(?:r|u|user)/[^/]+/)?comments/([^/]+)",
        forwards = "r/[^/]+/s/[^/]+",
    )

private val MASTODON =
    SitePages(
        host = "(?:www\\.)?mastodon\\.social",
        // No video viewer of its own: a video opens over its post.
        video = NONE,
        // /deck is the same site in its column layout.
        post = "(?:deck/)?(?:@[^/]+/\\d+|(?:ap/)?users/[^/]+/statuses/\\d+|statuses/\\d+)",
        account = "auth|settings|oauth",
        messages = "(?:deck/)?conversations",
        compose = "(?:deck/)?(?:publish|share)",
        other = "(?:deck/)?@[^/]+/(?:followers|following)",
        feed = "(?:deck/)?(?:|home|explore(?:/.*)?|public(?:/.*)?|search|(?:tags|links|lists)/.+|@[^/]+(?:/.*)?)",
    )
