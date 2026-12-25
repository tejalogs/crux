package org.crux.ui.screen.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.view.MotionEvent
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.crux.ui.screen.instagram.LockAwareWebChromeClient

/** Passes everything [web] reports on to [page]. */
@SuppressLint("ClickableViewAccessibility")
internal fun listenTo(
    web: WebView,
    page: BrowserPage,
) {
    web.webViewClient = BrowserWebViewClient(page)
    web.webChromeClient = BrowserChromeClient(page)
    web.setDownloadListener { url, _, _, _, _ -> page.download(url) }
    // Only to know that somebody is there and the page may have changed. The finger stays the page's own.
    web.setOnScrollChangeListener { _, _, _, _, _ -> page.settled() }
    web.setOnTouchListener { _, event ->
        if (event.actionMasked == MotionEvent.ACTION_UP) page.touched()
        false
    }
}

private class BrowserWebViewClient(
    private val page: BrowserPage,
) : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? = page.answer(request)

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean =
        page.goesTo(
            url = request.url.toString(),
            tapped = request.hasGesture(),
            redirect = request.isRedirect,
            mainFrame = request.isForMainFrame,
        )

    override fun onPageStarted(
        view: WebView,
        url: String?,
        favicon: Bitmap?,
    ) = page.started(url)

    override fun onPageCommitVisible(
        view: WebView,
        url: String?,
    ) = page.painted()

    override fun doUpdateVisitedHistory(
        view: WebView,
        url: String?,
        isReload: Boolean,
    ) = page.moved(url)

    override fun onPageFinished(
        view: WebView,
        url: String?,
    ) = page.finished()

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        if (request.isForMainFrame) page.failed(request.url.toString(), error.errorCode)
    }

    /** Never waved through: without a valid certificate nobody can tell who is answering. */
    override fun onReceivedSslError(
        view: WebView,
        handler: SslErrorHandler,
        error: SslError?,
    ) {
        handler.cancel()
        page.certificateRefused(error?.url)
    }

    /** Without this, Android ends the whole app together with the page. */
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        page.ended(view)
        return true
    }
}

/**
 * Title, progress and video on the whole screen. A page's own dialogs are cancelled while the app
 * is locked and when they come one after the other ([PageManners]), and it is never asked whether it may use the camera, the microphone or the location:
 * the answer is no.
 */
private class BrowserChromeClient(
    private val page: BrowserPage,
) : LockAwareWebChromeClient() {
    // The base class keeps these three in the state of a component this browser does not use, so
    // they are not passed on to it.
    override fun onReceivedTitle(
        view: WebView,
        title: String?,
    ) = page.titled(title)

    override fun onReceivedIcon(
        view: WebView,
        icon: Bitmap?,
    ) = Unit

    override fun onProgressChanged(
        view: WebView,
        newProgress: Int,
    ) = page.progressed(newProgress)

    override fun onJsAlert(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?,
    ): Boolean = unheard(result) || super.onJsAlert(view, url, message, result)

    override fun onJsConfirm(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?,
    ): Boolean = unheard(result) || super.onJsConfirm(view, url, message, result)

    override fun onJsPrompt(
        view: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult?,
    ): Boolean = unheard(result) || super.onJsPrompt(view, url, message, defaultValue, result)

    /** True when the page has asked too often in a row. Its script goes on as if the person had said no. */
    private fun unheard(result: JsResult?): Boolean {
        if (page.mayAsk()) return false
        result?.cancel()
        return true
    }

    override fun onShowCustomView(
        view: View?,
        callback: CustomViewCallback?,
    ) {
        if (view == null) callback?.onCustomViewHidden() else page.showVideo(view) { callback?.onCustomViewHidden() }
    }

    override fun onHideCustomView() = page.closeVideo()

    override fun onGeolocationPermissionsShowPrompt(
        origin: String?,
        callback: GeolocationPermissions.Callback?,
    ) {
        callback?.invoke(origin, false, false)
    }

    override fun onPermissionRequest(request: PermissionRequest) = request.deny()

    override fun onShowFileChooser(
        view: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean {
        page.wantsFile()
        // Null is "nothing chosen", so the page's button works again.
        filePathCallback.onReceiveValue(null)
        return true
    }
}

/** The style code's way into a real page. */
internal class WebViewScripts(
    private val web: WebView,
) : ScriptablePage {
    override fun run(
        script: String,
        onResult: (String?) -> Unit,
    ) = web.evaluateJavascript(script) { onResult(it) }

    override fun runAtStart(
        origin: String,
        script: String,
    ): (() -> Unit)? {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return null
        // An address WebView does not take as a rule is no reason to stop: the page gets its rules once it has begun.
        val placed = runCatching { WebViewCompat.addDocumentStartJavaScript(web, script, setOf(origin)) }.getOrNull() ?: return null
        return { runCatching { placed.remove() } }
    }
}
