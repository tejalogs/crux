package org.crux.ui.screen.instagram

import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebView
import com.kevinnzou.web.AccompanistWebChromeClient
import com.kevinnzou.web.WebView
import org.crux.BuildConfig
import org.crux.ui.lock.AppLock

/**
 * Chrome client for the in-app web screens that cancels a page's alert, confirm, prompt and
 * beforeunload dialogs while App Lock is covering the app, so a page cannot draw over the lock
 * or keep the user's attention while it is up. Extends the library's client so its loading state
 * keeps working when passed as the `chromeClient` of com.kevinnzou.web.WebView.
 */
internal open class LockAwareWebChromeClient(
    private val isUnlocked: () -> Boolean = { AppLock.isUnlocked },
) : AccompanistWebChromeClient() {
    /**
     * Runs [block] only while the app is unlocked. Page-triggered actions (such as the bookmark
     * bridge, which opens a bottom sheet in its own window) must not draw over the App Lock cover.
     */
    internal fun runIfUnlocked(block: () -> Unit) {
        if (isUnlocked()) block()
    }

    /** True when the dialog was cancelled because the app is locked. */
    private fun cancelWhileLocked(result: JsResult?): Boolean {
        if (isUnlocked()) return false
        result?.cancel()
        return true
    }

    override fun onJsAlert(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?,
    ): Boolean = cancelWhileLocked(result) || super.onJsAlert(view, url, message, result)

    override fun onJsConfirm(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?,
    ): Boolean = cancelWhileLocked(result) || super.onJsConfirm(view, url, message, result)

    override fun onJsPrompt(
        view: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult?,
    ): Boolean = cancelWhileLocked(result) || super.onJsPrompt(view, url, message, defaultValue, result)

    override fun onJsBeforeUnload(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?,
    ): Boolean = cancelWhileLocked(result) || super.onJsBeforeUnload(view, url, message, result)

    // Page messages can carry URLs and data from a signed-in session, and returning false makes
    // WebView write them to logcat, so release builds report them as handled.
    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean =
        if (BuildConfig.DEBUG) super.onConsoleMessage(consoleMessage) else true

    // A blank 1x1 poster, so videos show no grey play-button placeholder before their first frame.
    private val emptyVideoPoster: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

    override fun getDefaultVideoPoster(): Bitmap = emptyVideoPoster
}
