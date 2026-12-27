package org.crux.ui.screen.browser

import java.net.URI
import org.crux.ui.screen.home.LinkTarget
import org.crux.ui.screen.home.hostMatchesAny
import org.crux.ui.screen.home.initialLink
import org.crux.ui.screen.home.isReaderEligibleUrl
import org.crux.ui.screen.home.liveWebLinkRoute
import org.crux.ui.screen.home.resolveLinkTarget

/** One way a tapped link can open. */
internal sealed interface LinkWay {
    /** Crux's own screen for a site it shows itself, with that site's sign-in. */
    data class SiteScreen(
        val link: String,
    ) : LinkWay

    /** Crux's reader: the text of an article and nothing else. */
    data class Reader(
        val url: String,
    ) : LinkWay

    /** The one app that claims this address for itself, if the phone has such an app. */
    data class ClaimingApp(
        val url: String,
    ) : LinkWay

    /** Crux's own browser, with ads and trackers stopped. */
    data class CruxBrowser(
        val url: String,
    ) : LinkWay

    /** Whatever the phone opens this with, normally the person's own browser. */
    data class Phone(
        val url: String,
    ) : LinkWay
}

/** What the person has set about links. */
internal data class LinkChoices(
    val clean: Boolean,
    val inReader: Boolean,
    val inCrux: Boolean,
    /** Sites they always open in their own browser. */
    val phoneSites: Set<String> = emptySet(),
)

/**
 * Longer than any link that is meant to be opened. Every open screen keeps its link while the app is in
 * the background, and Android ends an app that has too much to keep.
 */
private const val LONGEST_LINK = 32_000

internal fun isTooLongToOpen(link: String): Boolean = link.length > LONGEST_LINK

/** Files no web page can show. In Crux's browser they would leave an empty page behind. */
private val FILE_PATH =
    Regex("\\.(?:pdf|apks?|xapk|zip|rar|7z|t?gz|tar|epub|mobi|docx?|xlsx?|pptx?|exe|msi|dmg|iso)$", RegexOption.IGNORE_CASE)

/**
 * Where a tapped link goes: the ways to try, in order, until one works. Empty when nothing sensible
 * can open it. The order: a site Crux shows itself; a site the person sends to their own browser;
 * the reader; an app that claims the address (maps, a shop, a video app); Crux's browser; the phone.
 *
 * With Crux's browser off the phone gets the link as it always did, and Android hands it to a
 * claiming app by itself. A page that moves on without a tap ([tapped] false) never starts an app.
 */
internal fun linkWays(
    link: String,
    choices: LinkChoices,
    tapped: Boolean = true,
): List<LinkWay> =
    when (val target = resolveLinkTarget(link, choices.clean)) {
        LinkTarget.Invalid, is LinkTarget.InternalDeepLink -> emptyList()
        is LinkTarget.LiveWebScreen -> listOf(LinkWay.SiteScreen(target.route.initialLink() ?: link))
        is LinkTarget.SystemBrowser -> webLinkWays(target.url, choices, tapped)
    }

private fun webLinkWays(
    url: String,
    choices: LinkChoices,
    tapped: Boolean,
): List<LinkWay> {
    val isPage = url.startsWith("http", ignoreCase = true) && !isFile(url)
    return when {
        !isPage || hostMatchesAny(hostOf(url), choices.phoneSites) -> listOf(LinkWay.Phone(url))
        choices.inReader && isReaderEligibleUrl(url) -> listOf(LinkWay.Reader(url))
        !choices.inCrux -> listOf(LinkWay.Phone(url))
        tapped -> listOf(LinkWay.ClaimingApp(url), LinkWay.CruxBrowser(url))
        else -> listOf(LinkWay.CruxBrowser(url))
    }
}

/** Whether links to [site] open in the tab Crux has for it, whatever else is set about links. */
internal fun opensInItsOwnTab(site: String): Boolean = liveWebLinkRoute("https://$site/") != null

private fun isFile(url: String): Boolean = FILE_PATH.containsMatchIn(runCatching { URI(url).path }.getOrNull().orEmpty())
