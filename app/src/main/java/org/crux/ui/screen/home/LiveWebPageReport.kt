package org.crux.ui.screen.home

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.crux.ui.screen.home.calm.DayLog

/** Numbers above this from a page are treated as made up and ignored. */
private const val MAX_REPORTED = 100_000

/**
 * What Crux did on one open page since it was loaded, as numbers only: never an address, a name or a
 * word of what the page shows. The page's own scripts count; [PageReportTracker] keeps the result.
 */
internal data class PageReport(
    /** Ads taken out of the site's data before the page drew them. */
    val adsRemoved: Int = 0,
    /** Ads hidden on the page itself. */
    val adsHidden: Int = 0,
    /** Suggestions, prompts, trends and other extras hidden on the page. */
    val extrasHidden: Int = 0,
    /** Feed posts that have been on screen. */
    val postsSeen: Int = 0,
    /** Times a full-screen video was kept from swiping on to the next one. */
    val swipesStopped: Int = 0,
    /** Requests to known ad and tracker addresses that were not sent. Counted by the app. */
    val requestsStopped: Int = 0,
    /** Everything left in the feed is something Crux hides: the person has seen the rest. */
    val caughtUp: Boolean = false,
) {
    val ads: Int get() = adsRemoved + adsHidden

    /** What this report adds to [earlier] of the same page. */
    fun since(earlier: PageReport): PageReport =
        PageReport(
            adsRemoved = (adsRemoved - earlier.adsRemoved).coerceAtLeast(0),
            adsHidden = (adsHidden - earlier.adsHidden).coerceAtLeast(0),
            extrasHidden = (extrasHidden - earlier.extrasHidden).coerceAtLeast(0),
            postsSeen = (postsSeen - earlier.postsSeen).coerceAtLeast(0),
            swipesStopped = (swipesStopped - earlier.swipesStopped).coerceAtLeast(0),
            requestsStopped = (requestsStopped - earlier.requestsStopped).coerceAtLeast(0),
            caughtUp = caughtUp,
        )
}

/** Sent by the page engine, followed by ":" and [PageStats] as six numbers. */
internal fun bridgeStatsPrefix(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("stats", bridgeToken)

/** Sent by the ad data filters, followed by ":" and how many ads one answer lost. */
internal fun bridgeAdsRemovedPrefix(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("ads-removed", bridgeToken)

/** The page engine's running totals for the page it runs on. */
internal data class PageStats(
    val adsHidden: Int,
    val extrasHidden: Int,
    val postsSeen: Int,
    val swipesStopped: Int,
    val caughtUp: Boolean,
)

/** Reads "<adsHidden>,<extrasHidden>,<postsSeen>,<swipesStopped>,<caughtUp 0 or 1>"; null for anything else. */
internal fun parsePageStatsMessage(
    message: String?,
    bridgeToken: String,
): PageStats? {
    val prefix = bridgeStatsPrefix(bridgeToken) + ":"
    if (message == null || !message.startsWith(prefix)) return null
    val numbers = message.substring(prefix.length).split(',').map { it.toIntOrNull()?.takeIf { n -> n in 0..MAX_REPORTED } }
    if (numbers.size != 5 || numbers.any { it == null }) return null
    val (ads, extras, posts, swipes, end) = numbers.filterNotNull()
    if (end > 1) return null
    return PageStats(ads, extras, posts, swipes, caughtUp = end == 1)
}

/** How many ads the data filter took out of one answer, or null when it is not that message. */
internal fun parseAdsRemovedMessage(
    message: String?,
    bridgeToken: String,
): Int? {
    val prefix = bridgeAdsRemovedPrefix(bridgeToken) + ":"
    if (message == null || !message.startsWith(prefix)) return null
    return message.substring(prefix.length).toIntOrNull()?.takeIf { it in 1..MAX_REPORTED }
}

/**
 * Keeps the [PageReport] of one open page and adds what is new to the day's totals. Every screen that
 * shows a site has one: it calls [onPageStarted] when a page starts loading, [onMessage] for each
 * console message of the site's own page, and [onRequestStopped] for each request it refused.
 */
internal class PageReportTracker(
    private val site: LiveWebSite,
    private val dayLog: DayLog,
) {
    private val state = MutableStateFlow(PageReport())

    val report: StateFlow<PageReport> = state.asStateFlow()

    fun onPageStarted() {
        state.value = PageReport()
    }

    /** True when [message] was one of the page's reports, so the caller handles it no further. */
    fun onMessage(
        message: String?,
        bridgeToken: String,
    ): Boolean {
        val removed = parseAdsRemovedMessage(message, bridgeToken)
        if (removed != null) {
            change { it.copy(adsRemoved = (it.adsRemoved + removed).coerceAtMost(MAX_REPORTED)) }
            return true
        }
        val stats = parsePageStatsMessage(message, bridgeToken) ?: return false
        change {
            it.copy(
                adsHidden = stats.adsHidden,
                extrasHidden = stats.extrasHidden,
                postsSeen = stats.postsSeen,
                swipesStopped = stats.swipesStopped,
                caughtUp = stats.caughtUp,
            )
        }
        return true
    }

    /** Requests are refused on the browser's own threads, so this may be called from any thread. */
    fun onRequestStopped() {
        state.update { it.copy(requestsStopped = it.requestsStopped + 1) }
    }

    private fun change(transform: (PageReport) -> PageReport) {
        val before = state.value
        val after = transform(before)
        state.update(transform)
        val added = after.since(before)
        dayLog.add(site) {
            it.copy(
                adsRemoved = it.adsRemoved + added.ads,
                hidden = it.hidden + added.extrasHidden,
                posts = it.posts + added.postsSeen,
                swipesStopped = it.swipesStopped + added.swipesStopped,
            )
        }
    }
}
