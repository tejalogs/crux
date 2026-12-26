package org.crux.ui.screen.browser

import android.content.Context
import android.content.MutableContextWrapper
import android.util.Log
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.crux.R
import org.crux.ui.screen.home.openInSystemBrowser

/**
 * One page of Crux's browser: its WebView, its store, and the blocker's part in it. It outlives the
 * screen while another one lies on top (the reader, a post on X), so coming back finds the page as
 * it was, and it ends with the screen. Main thread only, except [answer].
 */
internal class BrowserPage(
    private val parts: BrowserParts,
    link: String?,
) {
    private val scope = MainScope()
    private val guard = RequestGuard(parts.blocker, parts.standIn)
    private val manners = PageManners()

    /** The WebView talks to whatever screen is in front, and never keeps a closed one alive. */
    private val around = MutableContextWrapper(parts.app)

    /** Places on screen that show this page: normally one, for a moment two when one slides over the other. */
    private var places = 0

    private val states = MutableStateFlow(BrowserState())
    private val views = MutableStateFlow<WebView?>(null)
    private val videos = MutableStateFlow<View?>(null)
    val state: StateFlow<BrowserState> = states.asStateFlow()
    val stopped: StateFlow<Stopped> = guard.stopped

    /** The view to put on screen, or null while there is none. */
    val view: StateFlow<WebView?> = views.asStateFlow()

    /** A video the page wants to show on the whole screen. */
    val video: StateFlow<View?> = videos.asStateFlow()
    private var videoClosed: (() -> Unit)? = null

    @Volatile
    private var live: LivePage? = null
    private var store: String? = null
    private var building: Job? = null

    private var openedByLink = link != null

    /** The last page that really opened, and the one before it in case the last turns out to be an error. */
    private var shown: String? = null
    private var shownBefore: String? = null

    /** The link as it was written, if that was with http. */
    private var written: String? = null

    /** Addresses asked for since then, so a site that sends https back to http does not go round for ever. */
    private var tried: Set<String> = emptySet()

    /** The address WebView asked for as the next page. It says so for a way back and a form, too, which [tried] never hears of. */
    @Volatile
    private var requested: String? = null

    @Volatile
    private var refusedCertificate: String? = null

    init {
        if (link != null) open(link)
    }

    // What the screen does

    /** The page has a place on screen, in [activity]. It is built now, or again if it had to make room. */
    fun appear(activity: Context) {
        places += 1
        around.setBaseContext(activity)
        if (live == null && states.value.pane == BrowserPane.Page) build()
    }

    /** That place is gone: another screen is in front, or this one is closing. */
    fun disappear() {
        places -= 1
        if (places == 0) around.setBaseContext(parts.app)
    }

    fun openTyped(address: String) {
        openedByLink = false
        open(address)
    }

    /** Opens a web address. An http one is asked for over https; what was written is kept to say so if that fails. */
    fun open(link: String) {
        val address = secureAddress(link)
        written = link.takeIf(::isUnencryptedLink)
        if (address != null && live != null && shown != null && states.value.pane == BrowserPane.Page) return goOn(address)
        states.update {
            it.copy(
                pane = if (address == null) BrowserPane.NoAnswer else BrowserPane.Page,
                address = address,
                link = link,
                title = "",
                progress = 0.takeIf { address != null },
                blocking = guard.blockingOn(address),
                visible = false,
            )
        }
        when {
            address == null -> Unit
            live != null -> load(address)
            places > 0 -> build()
        }
    }

    /**
     * From the page that is there to [address]. That page stays in sight until the new one has begun,
     * and so does its name: with an address that never answers it could otherwise put a bank's name
     * and a lock over its own password field.
     */
    private fun goOn(address: String) {
        states.update { it.copy(progress = 0) }
        load(address)
    }

    fun reload() {
        val address = states.value.address ?: return
        // The page is asked for again, whichever way that goes.
        tried = setOf(address)
        when {
            live == null -> {
                states.update { it.copy(pane = BrowserPane.Page, progress = 0) }
                build()
            }
            shown != null && states.value.pane == BrowserPane.Page -> live?.web?.reload()
            else -> open(states.value.link ?: address)
        }
    }

    /** Back in the page, or out of a video. The screen asks only while [BrowserState.canGoBack]. */
    fun goBack() {
        val underneath = pageUnderneath()
        when {
            videos.value != null -> closeVideo()
            underneath != null -> uncover(underneath)
            else -> live?.web?.goBack()
        }
        updateBack()
    }

    /** Lets the ads of this site through, or stops them again, until this page is closed. */
    fun setBlocking(on: Boolean) {
        val address = states.value.address ?: return
        guard.setBlocking(address, on)
        states.update { it.copy(blocking = guard.blockingOn(address)) }
        live?.styler?.prepareAtOnce(address)
        reload()
    }

    /** Gives the WebView and its store to a page opened later. The address stays and is opened again on return. */
    fun sleep() {
        letGo()
        states.update { it.copy(canGoBack = false, progress = null) }
    }

    /** The end: nothing the page stored is left. */
    fun close() {
        letGo()
        AwakePages.forget(this)
        scope.cancel()
    }

    // What the WebView reports

    /** A request of the page or its service worker. On WebView's network threads; null lets it through. */
    fun answer(request: WebResourceRequest): WebResourceResponse? =
        try {
            val seen = request.seen()
            if (seen.isMainFrame) {
                requested = seen.url
                refusedCertificate = null
                guard.pageAskedFor(seen.url)
                live?.styler?.prepareAndWait(seen.url)
                null
            } else {
                guard.answer(seen)
            }
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // An exception on this thread would end the app.
            Log.w(LOG_TAG, "a request was let through unread", e)
            null
        }

    /** The page wants to go to [url]. True when it must not do so by itself. */
    fun goesTo(
        url: String,
        tapped: Boolean,
        redirect: Boolean,
        mainFrame: Boolean,
    ): Boolean {
        if (tapped) manners.touched()
        val move = PageMove(url, shown, tapped, redirect, mainFrame, openedByLink, tried)
        when (val step = browserStep(move, parts.choices())) {
            BrowserStep.Stay -> return stays(url, mainFrame)
            is BrowserStep.Leave -> if (!leaves(step.ways)) return stays(url, mainFrame)
            is BrowserStep.Load -> scope.launch { open(url) }
            is BrowserStep.OnlyUnencrypted -> trouble(BrowserPane.NotEncrypted, step.link)
            is BrowserStep.OtherApp -> openInApp(step.url)
            // A link that leads nowhere is dropped; if it was the only one there is nothing to show.
            BrowserStep.Ignore -> if (mainFrame && shown == null) trouble(BrowserPane.NoAnswer, states.value.link)
        }
        if (mainFrame) guard.oldPageStays()
        return true
    }

    private fun stays(
        url: String,
        mainFrame: Boolean,
    ): Boolean {
        if (mainFrame) {
            guard.pageGoesOnTo(url)
            tried = tried + url
            refusedCertificate = null
            live?.styler?.prepareAtOnce(url)
        }
        return false
    }

    /** Opens one of the [ways] out. False when none of them works. */
    private fun leaves(ways: List<LinkWay>): Boolean {
        if (shown == null && ways.first() is LinkWay.SiteScreen) {
            // This browser goes first. That screen would lie on top of it, and be the one that is closed.
            states.update { it.copy(leaving = ways) }
            return true
        }
        return openFirstWay(parts.app, ways).also { opened -> if (opened) handedOver() }
    }

    /** A link for some other app. When the phone has none, the page it names instead opens like any other. */
    private fun openInApp(url: String) {
        val link = readAppLink(url, parts.app.packageName)
        // A page that was just asked for sent us here, and would do so again, for ever.
        val page = link.page?.takeIf { next -> tried.none { samePage(it, next) } }
        when {
            link.intent != null && startOutside(parts.app, link.intent) -> handedOver()
            page != null -> if (!goesTo(page, tapped = true, redirect = false, mainFrame = true)) scope.launch { open(page) }
            shown == null -> trouble(BrowserPane.NoAnswer, states.value.link)
            else -> say(R.string.unable_to_open_link)
        }
    }

    /** A page has begun, and [url] is where it really is. */
    fun started(url: String?) {
        if (url == null || samePage(url, refusedCertificate)) return
        guard.pageStarts(url)
        nowShown(url)
        tried = emptySet()
        requested = null
        states.update {
            it.copy(
                pane = BrowserPane.Page,
                title = "",
                blocking = guard.blockingOn(url),
                looksLikeSignIn = isSignInAddress(url),
            )
        }
        live?.styler?.pageStarted(url)
        updateBack()
    }

    /** The address changed, perhaps without a new page. */
    fun moved(url: String?) {
        if (url != null && states.value.pane == BrowserPane.Page && shown != null) nowShown(url)
        updateBack()
        settled()
    }

    private fun nowShown(url: String) {
        // WebView says it twice for a new page, in no fixed order.
        if (url != shown) shownBefore = shown
        shown = url
        guard.pageIs(url)
        states.update { it.copy(address = url, link = url) }
    }

    /**
     * The page has been drawn for the first time. Until now the last one, or nothing, was to be seen.
     * It may be that last one that says so, late, while the bar already names an address still on its way.
     */
    fun painted() {
        states.update { it.copy(visible = it.visible || (it.pane == BrowserPane.Page && it.address == shown)) }
        settled()
    }

    fun titled(title: String?) = states.update { if (it.pane == BrowserPane.Page) it.copy(title = title.orEmpty()) else it }

    fun progressed(percent: Int) =
        states.update { if (it.pane == BrowserPane.Page) it.copy(progress = percent.takeIf { percent < DONE }) else it }

    /** Something on the page may have changed: it was shown, scrolled or touched. */
    fun settled() {
        live?.styler?.nudge()
    }

    /** The person tapped the page, or pressed a key that does the same. */
    fun touched() {
        manners.touched()
        settled()
    }

    /** Whether the page may put one of a script's own questions over the screen now. */
    fun mayAsk(): Boolean = manners.mayAsk()

    /** The page asked for a file from the phone, which this browser never gives. Said, or the tap would seem lost. */
    fun wantsFile() = say(R.string.ux_browser_cannot_send)

    /** WebView is done with [url], also when no page came of it. */
    fun finished(url: String? = null) {
        guard.doneWith(url)
        states.update { it.copy(progress = null) }
        updateBack()
        painted()
    }

    /** The page itself could not be loaded. [code] is one of [WebViewClient]'s. */
    fun failed(
        url: String,
        code: Int,
    ) {
        if (samePage(url, shown)) shown = shownBefore
        when {
            samePage(url, refusedCertificate) -> trouble(BrowserPane.BadCertificate, url)
            isUnencryptedLink(url) -> trouble(BrowserPane.NotEncrypted, url)
            // Without a connection at all, nobody can tell whether the site knows https.
            samePage(url, written) && code != WebViewClient.ERROR_HOST_LOOKUP -> trouble(BrowserPane.NotEncrypted, written)
            else -> trouble(BrowserPane.NoAnswer, url)
        }
    }

    /** The site could not prove who it is. Only the page itself matters; a part of one is simply left out. */
    fun certificateRefused(url: String?) {
        if (tried.none { samePage(it, url) } && !samePage(requested, url)) return
        refusedCertificate = url
        trouble(BrowserPane.BadCertificate, url)
    }

    /** The page turned out to be a file, which the person's own browser can save. */
    fun download(url: String) {
        guard.oldPageStays()
        states.update { it.copy(progress = null, address = shown ?: it.address, link = shown ?: it.link) }
        when {
            // A link that is a file itself was tapped in Crux. A page needs a tap of its own, or it could throw people out.
            shown != null && !manners.mayPassFileOn() -> saysNoFile()
            hostOf(url) == null -> saysNoFile()
            openInSystemBrowser(parts.app, url) -> handedOver()
            shown == null -> trouble(BrowserPane.NoAnswer, states.value.link)
        }
    }

    private fun saysNoFile() {
        if (manners.maySayNoFile()) say(R.string.ux_browser_cannot_save)
    }

    fun showVideo(
        video: View,
        onClosed: () -> Unit,
    ) {
        if (videos.value != null) return onClosed()
        videoClosed = onClosed
        videos.value = video
        updateBack()
    }

    fun closeVideo() {
        videos.value = null
        // Forgotten first: WebView may answer the call by asking for the same again, before it returns.
        val closed = videoClosed
        videoClosed = null
        closed?.invoke()
        updateBack()
    }

    /** Android ended the page's process. The view is of no more use, and nothing loads again until the person asks. */
    fun ended(view: WebView) {
        if (live?.web === view) dropView(ended = true) else runCatching { view.destroy() }
        states.update { it.copy(pane = BrowserPane.Ended, progress = null, canGoBack = false) }
    }

    // Inside

    private fun build() {
        if (building?.isActive == true) return
        building =
            scope.launch {
                val name = store ?: newStore()
                val web = name?.let(::webViewFor)
                if (web == null) {
                    states.update { it.copy(pane = BrowserPane.Unavailable, progress = null) }
                    return@launch
                }
                val work = CoroutineScope(scope.coroutineContext + Job(scope.coroutineContext.job))
                live = LivePage(web, stylerFor(web, work), work)
                listenTo(web, this@BrowserPage)
                BrowserStores.watchServiceWorkers(name, ::answer)
                views.value = web
                states.value.address?.let(::load)
            }
    }

    /** A store of its own for this page, with nothing in it. */
    private suspend fun newStore(): String? {
        val name = AwakePages.wake(this) ?: return null
        store = name
        // Not for ever: some WebViews forget to say that they are done.
        withTimeoutOrNull(STORE_WAIT_MS) {
            suspendCancellableCoroutine { waiting -> BrowserStores.empty(name) { if (waiting.isActive) waiting.resume(Unit) } }
        }
        return name
    }

    /** Null when Android System WebView is missing or being updated. */
    private fun webViewFor(name: String): WebView? =
        runCatching { parts.makeWebView(around, name) }.onFailure { Log.w(LOG_TAG, "no WebView for a page", it) }.getOrNull()

    private fun stylerFor(
        web: WebView,
        work: CoroutineScope,
    ) = PageStyler(
        page = WebViewScripts(web),
        blocker = parts.blocker,
        hidesOn = { guard.blockingOn(it) == Blocking.On },
        empties = { guard.stopped.value.empties },
        onPasswordField = { asks -> if (asks) states.update { it.copy(looksLikeSignIn = true) } },
        scope = work,
        background = parts.background,
    )

    private fun load(address: String) {
        tried = tried + address
        refusedCertificate = null
        live?.load(address)
    }

    private fun trouble(
        pane: BrowserPane,
        link: String?,
    ) {
        live?.stopSoon()
        states.update { it.copy(pane = pane, address = link ?: it.address, link = link, progress = null, looksLikeSignIn = false) }
        updateBack()
    }

    /** Another app has the link now. A browser that has shown nothing itself does not stay behind. */
    private fun handedOver() {
        if (shown == null) states.update { it.copy(leaving = emptyList()) }
    }

    /** The page still in the WebView while a notice about another address covers it. */
    private fun pageUnderneath(): String? {
        val here = live?.web?.url ?: return null
        val covered = states.value.pane != BrowserPane.Page && hostOf(here) != null && !samePage(here, states.value.address)
        return here.takeIf { covered }
    }

    /** Takes the notice away; the page under it, at [address], never left. */
    private fun uncover(address: String) {
        guard.oldPageStays()
        states.update {
            it.copy(pane = BrowserPane.Page, address = address, link = address, progress = null, blocking = guard.blockingOn(address), visible = true)
        }
    }

    private fun updateBack() {
        val canGoBack = videos.value != null || pageUnderneath() != null || live?.web?.canGoBack() == true
        states.update { it.copy(canGoBack = canGoBack) }
    }

    private fun letGo() {
        building?.cancel()
        dropView()
        store?.let(BrowserStores::emptyAndGiveBack)
        store = null
    }

    private fun dropView(ended: Boolean = false) {
        closeVideo()
        val gone = live ?: return
        live = null
        views.value = null
        states.update { it.copy(visible = false) }
        gone.end(ended)
    }

    private fun say(text: Int) = Toast.makeText(parts.app, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val LOG_TAG = "BrowserPage"
        const val DONE = 100
        const val STORE_WAIT_MS = 2_000L
    }
}
