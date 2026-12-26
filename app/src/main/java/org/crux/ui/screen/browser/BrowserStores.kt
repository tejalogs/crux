package org.crux.ui.screen.browser

import android.annotation.SuppressLint
import android.webkit.ServiceWorkerClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.crux.data.adblock.RequestKind
import org.crux.ui.screen.home.multiProfileSupported

/** Which of a few stores are free. A page keeps its own until it is closed, so two never share cookies. */
internal data class StorePool(
    val names: List<String>,
    val taken: Set<String> = emptySet(),
    /** What was left in the others when the app last ended has been dealt with. */
    val swept: Boolean = false,
) {
    /** The first free store, or null when every one belongs to an open page. */
    fun firstFree(): String? = names.firstOrNull { it !in taken }

    fun take(name: String): StorePool = copy(taken = taken + name)

    fun giveBack(name: String): StorePool = copy(taken = taken - name)

    /** Free stores nobody has emptied since the app started. An app that was killed may have left something in them. */
    fun leftBehind(): List<String> = if (swept) emptyList() else names - taken
}

/**
 * Where pages in Crux's browser keep cookies and everything else they store: a WebView profile of
 * its own for each open page, apart from the signed-in sites and emptied both before a page opens
 * and after it closes. Before, too, because an app that is killed never gets to the closing part.
 * Main thread only.
 */
internal object BrowserStores {
    /** The first name is the one Crux's browser always had, so what an older version left is emptied as well. */
    private var pool = StorePool(listOf("HardenedBrowser", "HardenedBrowser2", "HardenedBrowser3"))

    /**
     * A store no open page uses, or null when all are taken. The page empties it before use; the first
     * time, the others are emptied here, because a second page may not open for weeks.
     */
    fun take(): String? {
        val name = pool.firstFree() ?: return null
        val taken = pool.take(name)
        pool = taken.copy(swept = true)
        taken.leftBehind().filter(::isOnThePhone).forEach { empty(it) }
        return name
    }

    /** For a page that is closed. Whoever takes the store next empties it again before using it. */
    fun emptyAndGiveBack(name: String) {
        silenceServiceWorkers(name)
        empty(name)
        pool = pool.giveBack(name)
    }

    /** Empties the store called [name]. [onDone] runs once it is empty, or at once if it cannot be reached. */
    fun empty(
        name: String,
        onDone: () -> Unit = {},
    ) {
        val started =
            runCatching {
                val profile = profile(name)
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                    // Cookies, storage, service workers and the cache in one go.
                    WebStorageCompat.deleteBrowsingData(profile.webStorage) { onDone() }
                } else {
                    profile.webStorage.deleteAllData()
                    profile.cookieManager.removeAllCookies {
                        profile.cookieManager.flush()
                        onDone()
                    }
                }
            }.isSuccess
        if (!started) onDone()
    }

    /** Gives [webView] the store called [name], with no cookies for other sites inside a page. Before anything loads. */
    fun attach(
        webView: WebView,
        name: String,
    ) {
        check(multiProfileSupported) { "Crux's browser needs a store of its own" }
        val profile = profile(name)
        WebViewCompat.setProfile(webView, name)
        profile.cookieManager.setAcceptThirdPartyCookies(webView, false)
        // The cache is not part of the store on older WebViews; it is emptied through the page.
        webView.clearCache(true)
    }

    /**
     * A page's service workers make requests of their own, which the page's client never sees. They
     * go through the same [answer], and do not name Crux to every server.
     */
    @SuppressLint("RestrictedApi")
    fun watchServiceWorkers(
        name: String,
        answer: (WebResourceRequest) -> WebResourceResponse?,
    ) {
        runCatching {
            val controller = profile(name).serviceWorkerController
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                runCatching {
                    androidx.webkit.internal
                        .ServiceWorkerWebSettingsImpl(controller.serviceWorkerWebSettings)
                        .setRequestedWithHeaderOriginAllowList(emptySet())
                }
            }
            controller.setServiceWorkerClient(
                object : ServiceWorkerClient() {
                    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? = answer(request)
                },
            )
        }
    }

    /** What a closed page left running asks for nothing more, and no longer holds on to that page. */
    private fun silenceServiceWorkers(name: String) {
        runCatching { profile(name).serviceWorkerController.setServiceWorkerClient(NothingMore) }
    }

    private object NothingMore : ServiceWorkerClient() {
        override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse = stoppedAnswer(listOf(RequestKind.Script), null)
    }

    /** Whether the store was ever used. One that was not needs no emptying, which would only create it. */
    private fun isOnThePhone(name: String): Boolean = runCatching { name in ProfileStore.getInstance().allProfileNames }.getOrDefault(false)

    private fun profile(name: String): Profile = ProfileStore.getInstance().getOrCreateProfile(name)
}
