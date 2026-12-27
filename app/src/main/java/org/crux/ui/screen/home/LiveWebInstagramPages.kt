package org.crux.ui.screen.home

/** Instagram's page of nothing but Reels. The app turns back from it while Reels are off. */
internal const val INSTAGRAM_REELS_URL: String = "https://www.instagram.com/reels/"

/**
 * URL paths where Instagram wants an answer from the person: a notice about the account, a check, a
 * consent, a code. Shared by the page script and the app. Plain syntax only (no backslashes, no
 * lookaround), so the same text works in JavaScript and Kotlin; match it case-insensitively.
 *
 * Kept apart from [AUTH_PATH_PATTERN] on purpose: that list also decides when a signed-in tab is
 * taken home, and from these pages nobody may be taken away.
 */
internal const val INSTAGRAM_ANSWER_PATH_PATTERN: String =
    "^/(accounts/(scraping_warning|disabled|suspended|update_risky_contactpoint|login/two_factor)|" +
        "challenge|checkpoint|consent|privacy/consent|terms/unblock|auth_platform|two_factor|two_step)(/|$)"

private val ANSWER_PATH = Regex(INSTAGRAM_ANSWER_PATH_PATTERN, RegexOption.IGNORE_CASE)

// Read with a pattern instead of java.net.URI, which refuses addresses with a space or a "|" in them.
private val INSTAGRAM_ADDRESS =
    Regex("^https?://((?:[a-z0-9-]+\\.)*)instagram\\.com(?::\\d+)?(/[^?#]*)?(?:[?#].*)?$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

/** Where the feed and the Reels page live; help and business pages have other names in front. */
private val APP_SUBDOMAINS = setOf("", "www.", "m.")

private val REELS_PAGE = Regex("^/reels/?$", RegexOption.IGNORE_CASE)

/** A notice about the person's account that Instagram shows as a page of its own. */
internal enum class InstagramNotice(
    private val path: Regex,
) {
    /** "We suspect automated behaviour on your account." It has a button to dismiss it. */
    Automation(Regex("^/accounts/scraping_warning(/|$)", RegexOption.IGNORE_CASE)),
    Suspended(Regex("^/accounts/suspended(/|$)", RegexOption.IGNORE_CASE)),
    Disabled(Regex("^/accounts/disabled(/|$)", RegexOption.IGNORE_CASE)),

    /** Instagram wants to know that it is really the person: a code, a phone number, an e-mail. */
    Check(Regex("^/(challenge|checkpoint|accounts/update_risky_contactpoint)(/|$)", RegexOption.IGNORE_CASE)),
    ;

    internal fun isAt(path: String): Boolean = this.path.containsMatchIn(path)
}

/** The path of an address on instagram.com or one of its subdomains, else null. */
private fun instagramPath(
    url: String?,
    subdomains: Set<String>? = null,
): String? {
    val address = INSTAGRAM_ADDRESS.find(url?.trim().orEmpty()) ?: return null
    if (subdomains != null && address.groupValues[1].lowercase() !in subdomains) return null
    return address.groupValues[2].ifEmpty { "/" }
}

/** True for the bare Reels page only: never one Reel, a profile's own Reels or the page of a sound. */
internal fun isInstagramReelsPage(url: String?): Boolean =
    instagramPath(url, APP_SUBDOMAINS)?.let(REELS_PAGE::matches) == true

/** The notice about the account that [url] shows, or null. */
internal fun instagramAccountNotice(url: String?): InstagramNotice? {
    val path = instagramPath(url) ?: return null
    return InstagramNotice.entries.firstOrNull { it.isAt(path) }
}

/**
 * True on a page where Instagram waits for the person's answer. The app never reloads it, hides
 * anything on it or takes the person away from it.
 */
internal fun instagramNeedsAnAnswer(url: String?): Boolean =
    instagramPath(url)?.let(ANSWER_PATH::containsMatchIn) == true

/** Every page Crux keeps its hands off: the ones above, and signing in. */
internal fun isInstagramHandsOffPage(url: String?): Boolean {
    val path = instagramPath(url) ?: return false
    return ANSWER_PATH.containsMatchIn(path) || LiveWebSessionState.isAuthPath("www.instagram.com", path)
}
