package org.crux.ui.screen.browser

import android.util.Log
import android.webkit.WebResourceResponse
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.crux.data.adblock.PageBlocker
import org.crux.data.adblock.PageRequest
import org.crux.data.adblock.RequestKind
import org.crux.data.adblock.StandIn
import org.crux.data.adblock.isLeftAlone

/** What was stopped on one page. */
internal data class Stopped(
    /** Every stopped address once, without its query: a tracker that asks ten times is one tracker. */
    val addresses: PersistentSet<String> = persistentSetOf(),
    /** Whole addresses of stopped frames and pictures, whose empty places can be folded up. */
    val empties: PersistentSet<String> = persistentSetOf(),
) {
    val count: Int get() = addresses.size

    fun with(request: PageRequest): Stopped =
        copy(
            addresses = if (addresses.size < MAX_KEPT) addresses.add(request.url.substringBefore('#').substringBefore('?')) else addresses,
            empties = if (leavesAHole(request) && empties.size < MAX_KEPT) empties.add(request.url.substringBefore('#')) else empties,
        )

    private fun leavesAHole(request: PageRequest): Boolean = request.kinds.first() == RequestKind.Frame || request.kinds.first() == RequestKind.Image

    private companion object {
        /** A page that never stops asking must not fill the phone's memory. */
        const val MAX_KEPT = 999
    }
}

/** Whether ads are stopped on the page that is showing, and why not. */
internal enum class Blocking {
    On,

    /** The person turned it off for this site, for as long as this browser page is open. */
    Off,

    /** One of the sites people sign in to: nothing is ever stopped or hidden on those. */
    LeftAlone,
}

/**
 * Stands between a page and the network: every request the page makes is shown to the blocker.
 * [answer] runs on WebView's network threads, several at once; the rest on the main thread.
 */
internal class RequestGuard(
    private val blocker: PageBlocker,
    private val standIn: (PageRequest) -> StandIn? = { null },
) {
    private val state = MutableStateFlow(Stopped())
    val stopped: StateFlow<Stopped> = state.asStateFlow()

    /** The page that asks when a request does not say so itself. */
    @Volatile
    private var page: String? = null

    /** Sites where the person let the ads through on this visit. */
    @Volatile
    private var openSites: Set<String> = emptySet()

    /** The list the page on screen had, for when the next address turns out to be no page. */
    @Volatile
    private var before: Stopped? = null

    /** The request for the page that starts next was seen, so the count is already its own. */
    @Volatile
    private var askedFor = false

    /** An address was asked for that will probably be the next page. Any thread. */
    fun pageAskedFor() {
        before = state.value
        askedFor = true
        state.value = Stopped()
    }

    /** What was asked for was a file; the old page is still there. */
    fun oldPageStays() {
        before?.let { state.value = it }
        before = null
        askedFor = false
    }

    /** A page has begun. One that a service worker handed over was never asked for here: its count starts now. */
    fun pageStarts(url: String) {
        if (!askedFor) state.value = Stopped()
        askedFor = false
        pageIs(url)
    }

    fun pageIs(url: String?) {
        page = url
        before = null
    }

    fun blockingOn(url: String?): Blocking =
        when {
            url != null && isLeftAlone(url) -> Blocking.LeftAlone
            openSites.any { sameSite(it, url) } -> Blocking.Off
            else -> Blocking.On
        }

    /** Turns blocking on or off for the whole site of [url], until this browser page is closed. */
    fun setBlocking(
        url: String,
        on: Boolean,
    ) {
        val others = openSites.filterNot { sameSite(it, url) }.toSet()
        openSites = if (on) others else others + url
    }

    /** The answer a stopped request gets, or null to let it through, as with every doubt or mistake. */
    fun answer(request: SeenRequest): WebResourceResponse? =
        try {
            readRequest(request, page)
                ?.takeIf { blockingOn(page) == Blocking.On && blocker.blocks(it) }
                ?.let { stop(it, request.header("Origin")) }
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // An exception here would end the app, and a page must never pay for a mistake of ours.
            Log.w("RequestGuard", "a request was let through unread", e)
            null
        }

    private fun stop(
        request: PageRequest,
        origin: String?,
    ): WebResourceResponse {
        val reply = standIn(request)?.let { standInAnswer(it, origin) } ?: stoppedAnswer(request.kinds, origin)
        state.update { it.with(request) }
        return reply
    }
}
