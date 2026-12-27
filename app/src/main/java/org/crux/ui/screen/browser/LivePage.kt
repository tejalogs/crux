package org.crux.ui.screen.browser

import android.util.Log
import android.view.ViewGroup
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The page's rules get this long to be found before it opens without them. They follow once it has begun. */
private const val RULES_WAIT_MS = 400L

/**
 * A WebView and what belongs to it alone. When Android ends a page, a new one of these takes over
 * and the [BrowserPage] goes on. Main thread only.
 */
internal class LivePage(
    val web: WebView,
    val styler: PageStyler,
    private val work: CoroutineScope,
) {
    private var loading: Job? = null

    /** Opens [address]. Rules that are in place before the page begins leave no advert to flash up. */
    fun load(address: String) {
        loading?.cancel()
        loading =
            work.launch {
                withTimeoutOrNull(RULES_WAIT_MS) { styler.prepare(address).join() }
                web.loadUrl(address)
            }
    }

    /** Not at once, because WebView is in the middle of a call when this is decided. */
    fun stopSoon() {
        work.launch { web.stopLoading() }
    }

    /** Leaves nothing behind. A view whose page Android has [ended] already takes no order but the last. */
    fun end(ended: Boolean) {
        work.cancel()
        (web.parent as? ViewGroup)?.removeView(web)
        if (!ended) {
            quietly {
                web.stopLoading()
                web.clearCache(true)
                web.clearHistory()
                web.clearFormData()
            }
        }
        quietly { web.destroy() }
    }

    private fun quietly(tidy: () -> Unit) {
        runCatching(tidy).onFailure { Log.w("LivePage", "a closed page was not tidied up completely", it) }
    }
}
