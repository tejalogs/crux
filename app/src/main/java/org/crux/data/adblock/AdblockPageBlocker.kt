package org.crux.data.adblock

import kotlinx.coroutines.flow.StateFlow
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.hostMatchesAny
import java.util.Locale

/**
 * [PageBlocker] with Brave's engine behind it. While there is no engine (the lists are not fetched
 * yet, this build has no library, or something failed) the built-in list of ad and tracker hosts
 * decides instead, and [status] says so.
 */
internal class AdblockPageBlocker(
    private val engine: CurrentEngine,
    override val status: StateFlow<BlockerStatus>,
    /** The built-in list: whether it knows a host. */
    private val hostList: (String) -> Boolean,
    /** Told on every question; see [EngineKeeper.used]. */
    private val onUse: () -> Unit,
    private val log: (String) -> Unit = {},
) : PageBlocker {
    override fun blocks(request: PageRequest): Boolean =
        quietly(false) {
            onUse()
            when {
                // Whoever opens a page gets it, whatever the lists say about its address.
                RequestKind.Document in request.kinds -> false

                isLeftAlone(request.pageUrl) -> false

                else -> engine.blocks(request) ?: hostList(hostIn(request.url))
            }
        }

    override fun cosmetics(pageUrl: String): PageCosmetics =
        quietly(PageCosmetics.None) {
            onUse()
            if (isLeftAlone(pageUrl)) return@quietly PageCosmetics.None
            val (css, script, exceptions, skipGeneral) = engine.cosmetics(pageUrl) ?: return@quietly HOST_LIST_COSMETICS
            PageCosmetics(
                css = css,
                script = script,
                exceptions = exceptions.split('\n').filterTo(LinkedHashSet()) { it.isNotEmpty() },
                skipGeneral = skipGeneral.isNotEmpty(),
            )
        }

    override fun moreCss(
        classes: Collection<String>,
        ids: Collection<String>,
        exceptions: Set<String>,
    ): String =
        quietly("") {
            if (classes.isEmpty() && ids.isEmpty()) return@quietly ""
            engine.moreCss(classes.take(MAX_NAMES), ids.take(MAX_NAMES), exceptions).orEmpty()
        }

    /** [PageBlocker]'s promise: whatever goes wrong, the page loads as if there were no blocker. */
    private inline fun <T> quietly(
        harmless: T,
        work: () -> T,
    ): T =
        try {
            work()
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log("no answer from the blocker: $e")
            harmless
        }

    private companion object {
        /** A page can make up names without end. The largest real ones have a few thousand. */
        const val MAX_NAMES = 20_000
    }
}

/**
 * What the built-in host list hides: the containers of the large ad networks it refuses, so no
 * empty boxes stay behind.
 */
private val HOST_LIST_COSMETICS =
    PageCosmetics(
        css =
            "ins.adsbygoogle,[id^=\"google_ads_iframe\"],[id^=\"div-gpt-ad-\"],[data-ad-slot],.taboola-container," +
                "#taboola-below-article-thumbnails,.trc_rbox_container,.OUTBRAIN,[data-widget-id*=\"outbrain\"]," +
                "[aria-label=\"Advertisement\"],[data-testid=\"ad-slot\"]{display:none!important}",
        script = "",
        exceptions = emptySet(),
        skipGeneral = true,
    )

private val SIGNED_IN_HOSTS: Set<String> = LiveWebSite.entries.flatMapTo(HashSet()) { it.cookieDomains }

/**
 * Whether the page is one of the five sites people sign in to. Their accounts notice changed pages
 * and missing requests, so no list ever touches them here, not even when someone opens one in this
 * browser.
 */
internal fun isLeftAlone(pageUrl: String): Boolean = hostMatchesAny(hostIn(pageUrl), SIGNED_IN_HOSTS)

/**
 * The host of a web address, or "". Cut out by hand: `java.net.URI` refuses many of the addresses
 * adverts use, and those are the ones that matter here. WebView has cleaned up the address already.
 */
internal fun hostIn(url: String): String {
    val afterScheme = url.substringAfter("://", missingDelimiterValue = "")
    val authority = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' }
    return authority
        .substringAfterLast('@')
        .substringBefore(':')
        .lowercase(Locale.ROOT)
        .trimEnd('.')
}
