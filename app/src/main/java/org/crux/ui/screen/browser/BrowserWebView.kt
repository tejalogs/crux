package org.crux.ui.screen.browser

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.crux.ui.screen.home.configureWebViewHeadersAndDarkening
import org.crux.ui.screen.home.createThemeSafeWebView
import org.crux.ui.screen.home.pinchZoomViewportScript
import org.crux.ui.screen.home.tapToPlayScript

/** Every page from every address, the way WebView writes it. */
private val EVERYWHERE = setOf("*")

/**
 * The WebView of one page in Crux's browser: its own [store], and everything off that a page has no
 * business with. The keyboard is asked not to learn what is typed, as in every other Crux page.
 */
internal fun makeBrowserWebView(
    context: Context,
    store: String,
    allowPinchZoom: Boolean,
): WebView =
    createThemeSafeWebView(context).apply {
        BrowserStores.attach(this, store)
        settings.useSafely()
        configureWebViewHeadersAndDarkening(settings)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(this, tapToPlayScript(), EVERYWHERE)
            if (allowPinchZoom) WebViewCompat.addDocumentStartJavaScript(this, pinchZoomViewportScript(), EVERYWHERE)
        }
    }

private fun WebSettings.useSafely() {
    // Pages need script and storage to work at all. What they store goes when the page is closed.
    @Suppress("SetJavaScriptEnabled")
    javaScriptEnabled = true
    domStorageEnabled = true
    // A window opens only from a tap, and then in this same page.
    javaScriptCanOpenWindowsAutomatically = false
    setSupportMultipleWindows(false)
    mediaPlaybackRequiresUserGesture = true
    safeBrowsingEnabled = true
    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    setGeolocationEnabled(false)
    allowFileAccess = false
    allowContentAccess = false
    @Suppress("DEPRECATION")
    allowFileAccessFromFileURLs = false
    @Suppress("DEPRECATION")
    allowUniversalAccessFromFileURLs = false
    @Suppress("DEPRECATION")
    saveFormData = false
    // The layout every other browser gives a page, and two fingers to look closer.
    useWideViewPort = true
    loadWithOverviewMode = true
    builtInZoomControls = true
    displayZoomControls = false
}
