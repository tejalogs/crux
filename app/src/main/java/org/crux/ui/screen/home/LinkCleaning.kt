package org.crux.ui.screen.home

import java.net.URI
import java.net.URLDecoder

/*
 * Takes the tracking out of links. The names come from Brave's lists (LinkCleaningRules.kt); this file
 * adds the few Brave does not remove by itself, the addresses nothing may be removed from, and the way
 * through the sites' own click counters. A parameter no rule names is never touched.
 */

private const val EVERYWHERE = "*://*/*"

private fun patterns(vararg addresses: String): List<AddressPattern> = addresses.map { requireNotNull(AddressPattern.parse(it)) { it } }

private fun ownRule(
    addresses: List<AddressPattern>,
    params: Set<String>,
): LinkRule = LinkRule(addresses, emptyList(), params)

/** The campaign names Google Analytics defines, and the ones built on them that are in wide use. */
private val UTM_PARAMS =
    listOf(
        "source", "medium", "campaign", "term", "content", "id", "name", "cid", "reader", "referrer", "social",
        "social-type", "brand", "pubreferrer", "swu", "viz_id", "source_platform", "creative_format", "marketing_tactic",
        "channel", "keyword", "place", "userid", "campaignid", "campaigncode", "creative", "device", "ad", "affiliate",
        "ag", "custom1", "custom2", "emcid", "emmid", "internal", "mailing", "product", "serial", "session", "siteid",
        "supplier", "umguk",
    ).map { "utm_$it" }

/** Click and reader numbers of advertising and mailing companies, unmistakable on any site. */
private val CLICK_PARAMS =
    listOf(
        "fbclid", "gclid", "gbraid", "wbraid", "msclkid", "dclid", "yclid", "ttclid", "twclid", "li_fat_id", "rdt_cid",
        "mibextid", "igsh", "igshid", "mc_eid", "mc_cid", "_hsenc", "_hsmi",
    )

/**
 * Names Crux removes besides Brave's. Short or everyday ones only on the site that uses them that way:
 * elsewhere `s` is a search, `t` a time, `eid` a calendar entry and `trackingId` a parcel.
 */
private val OWN_RULES: List<LinkRule> =
    listOf(
        ownRule(patterns(EVERYWHERE), (UTM_PARAMS + CLICK_PARAMS).toSet()),
        // Who shared the post, and from where. Both are also in Brave's lists.
        ownRule(patterns("*://*.x.com/*", "*://*.twitter.com/*"), setOf("s", "t", "ref_src", "ref_url")),
        ownRule(patterns("*://*.youtube.com/*", "*://youtu.be/*", "*://*.spotify.com/*"), setOf("si")),
        ownRule(patterns("*://*.reddit.com/*"), setOf("share_id", "rdt")),
        // The member a post was shared by (rcm), and who opened which of LinkedIn's e-mails.
        ownRule(
            patterns("*://*.linkedin.com/*"),
            setOf("rcm", "trk", "trkInfo", "trkEmail", "trackingId", "lipi", "lici", "refId", "midSig", "midToken", "eid", "otep"),
        ),
    )

/**
 * Addresses that are left whole, because their parameters are signed or are what the page works by:
 * - X's e-mail links: `t` and `s` are the signature, and without them X shows an error.
 * - X's sign-in and account pages.
 * - LinkedIn's job search, which carries the search itself under names it also tracks with.
 * - Proofpoint's link checker, where the address inside is part of a signature.
 */
private val LEFT_WHOLE: List<AddressPattern> =
    listOf("*://*.x.com", "*://*.twitter.com")
        .flatMap { site -> listOf("/i/redirect*", "/i/flow/*", "/i/oauth2/*", "/oauth/*", "/account/*").map { site + it } }
        .plus(listOf("*://*.linkedin.com/jobs/search*", "*://*.linkedin.com/comm/jobs/search*", "*://urldefense.com/*"))
        .flatMap { patterns(it) }

private const val MAX_REDIRECT_UNWRAP_DEPTH = 3

/**
 * A link that is about to open: follows the site's click-tracking redirect to the real address, then
 * drops what [LinkUse.Open] allows. Cleaning a clean link changes nothing.
 */
internal fun cleanOutgoingLink(url: String): String = cleanLink(url, LinkUse.Open, LinkCleaningStore.rules)

/** A link the person shares or copies: the same, and everything Brave's "Copy clean link" drops. */
internal fun cleanLinkToShare(url: String): String = cleanLink(url, LinkUse.Share, LinkCleaningStore.rules)

internal fun cleanLink(
    url: String,
    use: LinkUse,
    rules: LinkCleaningRules,
    depth: Int = 0,
): String {
    val uri = runCatching { URI(url) }.getOrNull() ?: return url
    val target = if (depth < MAX_REDIRECT_UNWRAP_DEPTH) redirectTarget(uri) else null
    if (target != null) {
        // Refuse to unwrap into non-web schemes (crux://, file://, intent://, javascript:, etc.).
        return if (isWebAddress(target)) cleanLink(target, use, rules, depth + 1) else url
    }
    return withoutTracking(url, uri, use, rules)
}

private fun isWebAddress(link: String): Boolean {
    val uri = runCatching { URI(link) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}

private fun withoutTracking(
    url: String,
    uri: URI,
    use: LinkUse,
    rules: LinkCleaningRules,
): String {
    val query = uri.rawQuery ?: return url
    val address =
        LinkAddress(
            scheme = uri.scheme?.lowercase() ?: return url,
            host = uri.host?.lowercase()?.trimEnd('.') ?: return url,
            pathAndQuery = uri.rawPath.orEmpty().ifEmpty { "/" } + "?" + query,
        )
    if (LEFT_WHOLE.any { it.matches(address) }) return url
    val inForce = OWN_RULES.filter { it.appliesTo(address) } + rules.rulesFor(address, use)
    val params = query.split("&")
    val kept = params.filterNot { param -> param.substringBefore("=").let { name -> inForce.any { name in it } } }
    if (kept.size == params.size) return url
    val base = url.substringBefore("?")
    val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
    return if (kept.isEmpty()) "$base$fragment" else "$base?${kept.joinToString("&")}$fragment"
}

/** `/CL0/<address>/...`, the click counter in Reddit's e-mails (Brave's debounce.json knows it too). */
private val REDDIT_MAIL_PATH = Regex("^/CL0/([^/]+)/.*$")

/** The address a site's own click counter leads to, or null when [uri] is no such counter. */
private fun redirectTarget(uri: URI): String? {
    val host = uri.host?.lowercase() ?: return null
    val path = uri.path.orEmpty()
    return when {
        host == "l.instagram.com" || host == "l.facebook.com" || host == "lm.facebook.com" -> queryParam(uri.rawQuery, "u")
        host == "out.reddit.com" -> queryParam(uri.rawQuery, "url")
        host == "click.redditmail.com" -> REDDIT_MAIL_PATH.find(uri.rawPath.orEmpty())?.groupValues?.get(1)?.let(::decoded)
        (host == "linkedin.com" || host.endsWith(".linkedin.com")) && (path.startsWith("/safety/go") || path.startsWith("/redir/")) ->
            queryParam(uri.rawQuery, "url")
        else -> null
    }?.trim()
}

private fun queryParam(
    query: String?,
    name: String,
): String? =
    query
        ?.split("&")
        ?.firstOrNull { it.startsWith("$name=") }
        ?.substringAfter("=")
        ?.let(::decoded)

/** Null for a malformed escape such as %zz: the link then stays as it was. */
private fun decoded(value: String): String? = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrNull()
