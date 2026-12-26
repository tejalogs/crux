package org.crux.ui.screen.browser

import android.icu.text.IDNA
import java.net.URLDecoder
import java.util.Locale
import org.crux.ui.screen.home.registrableDomain

private const val HTTP_PORT = "80"
private const val HTTPS_PORT = "443"

/**
 * Scheme, optional name and password, host, port and the rest. A backslash counts for nothing in
 * front of the path: browsers read it as a slash, so "https://a\@b" would name another host there.
 */
private val WEB_ADDRESS =
    Regex(
        "^(https?)://(?:[^/?#@\\\\]*@)?(\\[[0-9a-f:.]+]|[^/?#:@\\[\\]\\\\\\s%]+)(?::(\\d{0,5}))?(|[/?#].*)$",
        RegexOption.IGNORE_CASE,
    )

private val HOST_NAME = Regex("^[a-z0-9_-]+(?:\\.[a-z0-9_-]+)*\\.?$")

/** Characters feeds leave in links as they are. Browsers accept them, the rest of Android does not. */
private const val LEFT_UNESCAPED = " \"<>\\^`{|}"

private class WebAddress(
    val scheme: String,
    val host: String,
    val port: String?,
    val rest: String,
) {
    val authority: String get() = if (port == null) host else "$host:$port"
}

/** [address] taken apart, or null when it is not a web address with a host. */
private fun webAddress(address: String?): WebAddress? {
    val text = address?.trim().orEmpty()
    if (text.any { it.code < ' '.code }) return null
    val (scheme, rawHost, rawPort, rest) = WEB_ADDRESS.matchEntire(text)?.destructured ?: return null
    val host = asciiHost(rawHost) ?: return null
    // An http address moves to https, so either usual port means "the usual one" here.
    val port = rawPort.takeUnless { it.isEmpty() || it == HTTP_PORT || it == HTTPS_PORT }
    return WebAddress(scheme.lowercase(Locale.ROOT), host, port, rest)
}

/**
 * How names of other scripts become ASCII, by the rules every current browser follows (UTS 46). By the
 * older ones of `java.net.IDN`, faß.de would be fass.de, which is somebody else's site.
 */
private val NAME_RULES: IDNA by lazy {
    IDNA.getUTS46Instance(IDNA.NONTRANSITIONAL_TO_ASCII or IDNA.CHECK_BIDI or IDNA.CHECK_CONTEXTJ)
}

/** The host as the network knows it, or null when it is no name a site can have. */
private fun asciiHost(raw: String): String? {
    if (raw.startsWith("[")) return raw.lowercase(Locale.ROOT)
    val ascii = if (raw.all { it.code < 0x80 }) raw else asciiName(raw)
    return ascii?.lowercase(Locale.ROOT)?.takeIf(HOST_NAME::matches)
}

private fun asciiName(raw: String): String? {
    val problems = IDNA.Info()
    val name = NAME_RULES.nameToASCII(raw, StringBuilder(), problems)
    return name.toString().takeUnless { problems.hasErrors() }
}

/**
 * The secure address for a link: http becomes https, because Crux loads no unencrypted page (see
 * network_security_config.xml). Null for anything that is not a web address with a host.
 */
internal fun secureAddress(link: String): String? {
    val address = webAddress(link) ?: return null
    val rest = address.rest.map { if (it in LEFT_UNESCAPED) "%%%02X".format(Locale.ROOT, it.code) else it.toString() }
    return "https://${address.authority}${rest.joinToString("")}"
}

/** The address a person typed into the empty browser, with or without https://; null when it is not one. */
internal fun typedAddress(raw: String): String? {
    val typed = raw.trim()
    if (typed.isEmpty() || typed.any { it.isWhitespace() }) return null
    if ("://" in typed) return secureAddress(typed)
    // "someone@example.com" is a mail address, not the site example.com.
    if ('@' in typed.substringBefore('/')) return null
    // One bare word is a search or a slip, and this browser has no search.
    return secureAddress("https://$typed")?.takeIf { '.' in hostOf(it).orEmpty() }
}

/** True for a link that was written with http, so a page that fails to open can say why. */
internal fun isUnencryptedLink(link: String?): Boolean = webAddress(link)?.scheme == "http"

/** The host of a web address in lower case, or null. */
internal fun hostOf(address: String?): String? = webAddress(address)?.host?.trimEnd('.')

/** The site as people say it: the host without `www.`, or empty for anything that is not a web address. */
internal fun siteName(address: String?): String = hostOf(address)?.removePrefix("www.").orEmpty()

/** Whether two addresses belong to one site, such as a shop's front page and its help pages. */
internal fun sameSite(
    one: String?,
    other: String?,
): Boolean {
    val first = hostOf(one) ?: return false
    val second = hostOf(other) ?: return false
    return registrableDomain(first) == registrableDomain(second)
}

/**
 * Whether two addresses mean one page, whatever the browser did to them on the way: http or https, a
 * slash after the host, letters written as they are or as `%C3%A9`, a jump mark at the end.
 */
internal fun samePage(
    one: String?,
    other: String?,
): Boolean {
    val first = webAddress(one) ?: return false
    val second = webAddress(other) ?: return false
    return first.authority.trimEnd('.') == second.authority.trimEnd('.') && plainPath(first) == plainPath(second)
}

private fun plainPath(address: WebAddress): String {
    val rest = address.rest.substringBefore('#').let { if (it.startsWith("/")) it else "/$it" }
    return runCatching { URLDecoder.decode(rest, "UTF-8") }.getOrDefault(rest)
}

/** Parts of an address that sites use for the page where people sign in. */
private val SIGN_IN_WORDS =
    setOf(
        "login", "log-in", "log_in", "logon", "signin", "sign-in", "sign_in", "signup", "sign-up", "sign_up",
        "oauth", "oauth2", "sso", "authorize", "authenticate",
    )

/** Whether an address looks like the page where people sign in: `/login`, `accounts.example.com/signin/v2`, `login.example.com`. */
internal fun isSignInAddress(address: String?): Boolean {
    val parts = webAddress(address) ?: return false
    val path = parts.rest.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
    return parts.host.substringBefore('.') in SIGN_IN_WORDS || path.split('/').any { it.substringBefore('.') in SIGN_IN_WORDS }
}

/** `https://host[:port]`, the form WebView's origin rules take; null when there is no host. */
internal fun originOf(address: String?): String? = webAddress(address)?.let { "https://${it.authority}" }
