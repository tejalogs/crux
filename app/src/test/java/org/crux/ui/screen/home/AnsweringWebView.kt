package org.crux.ui.screen.home

import android.webkit.ValueCallback
import android.webkit.WebView
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWebView

/** A WebView whose page says at once whether something is typed on it. Put [holdsText] back to false after a test. */
@Implements(WebView::class)
class AnsweringWebView : ShadowWebView() {
    /** Every script the app ran in this page, the oldest first. */
    val scripts = mutableListOf<String>()

    /** Every address the app sent this page to. */
    val loads = mutableListOf<String>()

    var isPaused = false
        private set

    @Implementation
    override fun loadUrl(url: String?) {
        super.loadUrl(url)
        url?.let(loads::add)
    }

    @Implementation
    override fun onPause() {
        super.onPause()
        isPaused = true
    }

    @Implementation
    override fun onResume() {
        super.onResume()
        isPaused = false
    }

    @Implementation
    override fun evaluateJavascript(
        script: String?,
        callback: ValueCallback<String>?,
    ) {
        super.evaluateJavascript(script, callback)
        script?.let(scripts::add)
        if (script == TYPED_TEXT_CHECK_JS) callback?.onReceiveValue(holdsText.toString())
    }

    companion object {
        var holdsText = false

        fun of(view: WebView): AnsweringWebView = Shadow.extract(view)
    }
}
