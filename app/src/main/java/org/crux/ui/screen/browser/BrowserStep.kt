package org.crux.ui.screen.browser

import java.util.Locale

/** A page in Crux's browser wants to go somewhere else. */
internal data class PageMove(
    val url: String,
    /** The page on screen, or null as long as nothing has been shown. */
    val from: String?,
    /** A finger on the page started this. */
    val tapped: Boolean,
    /** A server passed the load on to another address. */
    val redirect: Boolean = false,
    val mainFrame: Boolean = true,
    /** This browser was opened by a link, not by an address typed into it. */
    val openedByLink: Boolean = true,
    /** Addresses already asked for since the last page was shown. */
    val tried: Set<String> = emptySet(),
)

/** What happens with a [PageMove]. */
internal sealed interface BrowserStep {
    /** The page goes there by itself. */
    data object Stay : BrowserStep

    /** This address is loaded instead: the secure form of an http one. */
    data class Load(
        val url: String,
    ) : BrowserStep

    /** The site insists on http, which this browser does not load. */
    data class OnlyUnencrypted(
        val link: String,
    ) : BrowserStep

    /** These ways out are tried first; when none of them opens, the page goes there by itself. */
    data class Leave(
        val ways: List<LinkWay>,
    ) : BrowserStep

    /** No web page: a mail address, a telephone number, an app's own kind of link. */
    data class OtherApp(
        val url: String,
    ) : BrowserStep

    /** Nothing happens. */
    data object Ignore : BrowserStep
}

/** Contents a page makes for its own frames. */
private val FRAME_SCHEMES = setOf("about", "data", "blob")

/** Never handed to any app: Crux's own links, files on the phone, and code instead of an address. */
private val NEVER_OUTSIDE =
    setOf(
        "crux", "flare-event", "file", "content", "filesystem", "javascript", "data", "blob", "about",
        "view-source", "chrome", "android.resource", "package", "http", "https", "ws", "wss",
    )

/**
 * Where a page may go. A tap that leaves the site follows the same order as a tap in a feed, except
 * that it never hops into the reader: the person is already reading here. A page that moves on
 * without a tap stays in this browser and starts nothing. The first load is the exception: it was
 * a tap in a feed, so a shortener's redirect to a shop's app or an X post still ends up there.
 */
internal fun browserStep(
    move: PageMove,
    choices: LinkChoices,
): BrowserStep {
    val secure = secureAddress(move.url) ?: return otherScheme(move)
    if (!move.mainFrame) return BrowserStep.Stay
    if (isUnencryptedLink(move.url)) {
        val triedAlready = move.tried.any { samePage(it, secure) }
        return if (triedAlready) BrowserStep.OnlyUnencrypted(move.url) else BrowserStep.Load(secure)
    }
    if (!startedByAPerson(move) || sameSite(move.from, move.url)) return BrowserStep.Stay
    val out = linkWays(move.url, choices.copy(inReader = false, inCrux = true)).filterNot { it is LinkWay.CruxBrowser }
    return if (out.isEmpty()) BrowserStep.Stay else BrowserStep.Leave(out)
}

/** A tap on the page, or the tap in a feed that opened this browser and is still being passed on. */
private fun startedByAPerson(move: PageMove): Boolean = move.tapped || (move.from == null && move.redirect && move.openedByLink)

private fun otherScheme(move: PageMove): BrowserStep {
    val scheme = schemeOf(move.url)
    return when {
        !move.mainFrame && scheme in FRAME_SCHEMES -> BrowserStep.Stay
        !startedByAPerson(move) || scheme.isEmpty() || scheme in NEVER_OUTSIDE -> BrowserStep.Ignore
        else -> BrowserStep.OtherApp(move.url)
    }
}

/** Whether an address with this [scheme] belongs to some app, and not to the web, the phone or Crux itself. */
internal fun isAppScheme(scheme: String?): Boolean {
    val name = scheme?.lowercase(Locale.ROOT).orEmpty()
    return name.isNotEmpty() && name !in NEVER_OUTSIDE
}

private fun schemeOf(url: String): String = url.trim().substringBefore(':', "").lowercase(Locale.ROOT)
