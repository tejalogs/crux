package org.crux.ui.screen.home

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import org.crux.data.network.PublicUrlValidator
import java.net.URI
import java.net.URLDecoder

/**
 * "Forwarding addresses": keyword domains (whatwentviraltoday.com) that exist only to redirect to
 * another company's page, adding tracking tags on the way. The browser would follow that redirect
 * after Crux hands the link over, so Crux could never clean the tags. When a tapped link is a bare
 * domain, Crux asks that one host where it goes first (the host the browser would contact anyway),
 * and opens the final address, cleaned, directly.
 */

/** Redirects followed on the tapped site itself (http to https, apex to www) before the forward. */
internal const val FORWARD_MAX_HOPS = 3

/** Budget for the check; after it the link opens as it would have without the check. */
internal const val FORWARD_TIMEOUT_MS = 2_500L

/** Less budget than this left after a shortener lookup: skip the check rather than make the tap wait. */
private const val FORWARD_MIN_BUDGET_MS = 300L

/** What Crux tells the person after skipping a forwarding address. */
internal data class ForwardNotice(
    /** The site that was tapped, as a registrable domain. */
    val from: String,
    /** The site it forwards to, as a registrable domain. */
    val to: String,
)

/** A forwarding address's real target and the notice for it. */
internal data class Forward(
    val target: String,
    val notice: ForwardNotice,
)

/** The link to open for a tap, and a notice when a forwarding address was skipped. */
internal data class OutboundLookup(
    val url: String,
    val notice: ForwardNotice? = null,
)

/**
 * Crux opens these sites itself, and Instagram's and LinkedIn's other addresses are never asked
 * anything by Crux's own client, so their links are never checked.
 */
private val NO_FORWARD_CHECK_DOMAINS: Set<String> by lazy {
    LiveWebSite.entries.flatMap { it.allowedHosts }.map(::registrableDomain).toSet() +
        setOf("instagr.am", "ig.me", "threads.net", "threads.com", "facebook.com", "fb.com", "fb.me", "meta.com", "linkedin.cn")
}

private fun hostOf(url: String): String? =
    runCatching { URI(url.trim()).host }.getOrNull()?.lowercase()?.trimEnd('.')?.takeIf { it.isNotBlank() }

/**
 * True for an http(s) link to a site's front page only (no path), the shape of a forwarding address.
 * Shorteners and the sites Crux opens itself are left to their own handling.
 */
internal fun isBareDomainLink(url: String): Boolean {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false
    if (uri.rawUserInfo != null) return false
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    if ('.' !in host || host.all { it.isDigit() || it == '.' }) return false
    val path = uri.rawPath.orEmpty()
    if (path.isNotEmpty() && path != "/") return false
    if (isShortLinkHost(host)) return false
    return registrableDomain(host) !in NO_FORWARD_CHECK_DOMAINS
}

private fun queryParams(url: String): Map<String, String> {
    val query = runCatching { URI(url).rawQuery }.getOrNull() ?: return emptyMap()
    return query
        .split('&')
        .mapNotNull { part ->
            val key = part.substringBefore('=')
            if (key.isEmpty()) return@mapNotNull null
            val value = runCatching { URLDecoder.decode(part.substringAfter('=', ""), "UTF-8") }.getOrDefault("")
            key.lowercase() to value.trim().lowercase()
        }.toMap()
}

/**
 * True when [target]'s own tags say it is a marketing address for another site: a "vanity" campaign or
 * a "domain" medium. A source tag naming the tapped site alone is not enough, since a renamed site's
 * old domain may add one to its redirect.
 */
internal fun isAdForward(target: String): Boolean {
    val params = queryParams(target)
    if (params["utm_campaign"]?.contains("vanity") == true) return true
    return params["utm_medium"] == "domain" || params["utm_medium"] == "vanity"
}

private val forwardLookupScope = CoroutineScope(SupervisorJob())

/**
 * Where a bare-domain link ([isBareDomainLink]) forwards to, or null when it is a site of its own.
 * Asks only [url]'s host, with one cookie-less HEAD request per hop (the shortener client), checking
 * every address with [isSafe] first; redirects that stay on the same site are followed up to
 * [maxHops]. Only a redirect to a different site that is an ad address counts: its own tags say so
 * ([isAdForward]) or the tapped domain is in [known]. Any other redirect, such as a sign-in page or a
 * consent wall that a browser without cookies is sent to, is left for the browser to follow, since
 * opening it directly could break the sign-in. Null on any error or after [timeoutMs].
 */
internal suspend fun resolveForwardingAddress(
    url: String,
    fetcher: ShortLinkFetcher = PublicShortLinkFetcher,
    isSafe: (String) -> Boolean = PublicUrlValidator::isSafePublicHttpUrl,
    maxHops: Int = FORWARD_MAX_HOPS,
    timeoutMs: Long = FORWARD_TIMEOUT_MS,
    known: Set<String> = KNOWN_FORWARDING_DOMAINS.keys,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Forward? {
    val start = url.trim()
    if (!isBareDomainLink(start) || timeoutMs <= 0) return null
    val lookup = forwardLookupScope.async(dispatcher) { followForward(start, fetcher, isSafe, maxHops, known) }
    return try {
        withTimeoutOrNull(timeoutMs) { lookup.await() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        lookup.cancel()
    }
}

private suspend fun followForward(
    start: String,
    fetcher: ShortLinkFetcher,
    isSafe: (String) -> Boolean,
    maxHops: Int,
    known: Set<String>,
): Forward? {
    val startHost = hostOf(start) ?: return null
    val fromDomain = registrableDomain(startHost)
    val isKnown = startHost.removePrefix("www.") in known || fromDomain in known
    var current = start
    repeat(maxHops) {
        if (!safeCheck(current, isSafe)) return null
        val hop = fetcher.fetch(current, head = true, readPage = false) ?: return null
        if (hop.status !in REDIRECT_STATUSES) return null
        val next = resolveRedirectTarget(current, hop.location ?: return null) ?: return null
        val toDomain = registrableDomain(hostOf(next) ?: return null)
        if (toDomain != fromDomain) {
            if (!isKnown && !isAdForward(next)) return null
            if (!safeCheck(next, isSafe)) return null
            return Forward(next, ForwardNotice(fromDomain, toDomain))
        }
        current = next
    }
    return null
}

/**
 * The link to open for a tapped [url]: a shortener is expanded ([resolveShort]); a bare domain that
 * is an ad address for another site is replaced by its target ([resolveForward], given the budget
 * left), with a notice. Both steps together stay within [budgetMs]. Tracking is removed when [clean]
 * is set. When nothing changes, or a lookup fails, [url] comes back unchanged so the normal opener
 * cleans it as before.
 */
internal suspend fun lookupOutboundLink(
    url: String,
    clean: Boolean,
    resolveShort: suspend (String) -> String? = { resolveShortLink(it) },
    resolveForward: suspend (String, Long) -> Forward? = { link, budget -> resolveForwardingAddress(link, timeoutMs = budget) },
    budgetMs: Long = SHORT_LINK_TIMEOUT_MS,
    now: () -> Long = { System.nanoTime() / 1_000_000 },
): OutboundLookup {
    val started = now()
    val trimmed = url.trim()
    var current = trimmed
    if (isShortLinkUrl(trimmed)) current = quietly { resolveShort(trimmed) } ?: return OutboundLookup(url)
    var notice: ForwardNotice? = null
    val left = minOf(FORWARD_TIMEOUT_MS, budgetMs - (now() - started))
    if (isBareDomainLink(current) && left >= FORWARD_MIN_BUDGET_MS) {
        quietly { resolveForward(current, left) }?.let {
            current = it.target
            notice = it.notice
        }
    }
    if (current == trimmed) return OutboundLookup(url)
    return OutboundLookup(if (clean) cleanOutgoingLink(current) else current, notice)
}

private suspend fun <T> quietly(block: suspend () -> T?): T? =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
