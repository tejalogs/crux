package org.crux.ui.screen.home.calm

import android.view.View
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.delay
import org.crux.ui.screen.home.mediaFreezeScripts
import java.util.WeakHashMap

/** How often media is stopped again on a WebView that cannot be muted as a whole. */
private const val FREEZE_AGAIN_MS = 1_000L

/** How still the page under a stop has to be. [CalmGate] says it; the screen that owns the page does it. */
internal enum class CalmHold {
    None,

    /** Sound and video stop, and the page goes on loading behind the pause or stays under the card. */
    Quiet,

    /** The page is paused like a tab in the background. It is never reloaded for this. */
    Still,
}

internal fun holdFor(stop: CalmStop?): CalmHold =
    when (stop) {
        null -> CalmHold.None
        is CalmStop.Pause, is CalmStop.CaughtUp, is CalmStop.FeedEnd -> CalmHold.Quiet
        is CalmStop.Rest, is CalmStop.Night, is CalmStop.DailyLimit, is CalmStop.CheckIn -> CalmHold.Still
    }

/**
 * While a stop is up, the page's sound and video are off, and neither a screen reader nor a
 * hardware keyboard can wander into it. Pausing the page itself for [CalmHold.Still] stays with
 * WebSessionLifecycleSuspender, so that only one place ever pauses and resumes a page. Call this
 * after that one: on the way out the page is then let go of first and paused last.
 */
@Composable
internal fun CalmPageHold(
    webView: WebView?,
    hold: CalmHold,
) {
    if (webView == null || hold == CalmHold.None) return
    DisposableEffect(webView) {
        webView.holdStill()
        onDispose { webView.letGo() }
    }
    if (hold == CalmHold.Quiet) {
        LaunchedEffect(webView) {
            // A page still loading behind the pause may start a video later on.
            while (!canMutePages()) {
                delay(FREEZE_AGAIN_MS)
                runCatching { webView.evaluateJavascript(mediaFreezeScripts().first(), null) }
            }
        }
    }
}

/** How many screens hold each page: while one gives way to the other, a tab and a separate screen can both show it. */
private val holders = WeakHashMap<WebView, Int>()

private fun WebView.holdStill() {
    holders[this] = (holders[this] ?: 0) + 1
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    isFocusable = false
    runCatching {
        if (canMutePages()) WebViewCompat.setAudioMuted(this, true)
        evaluateJavascript(mediaFreezeScripts().first(), null)
    }
}

/** Back to what a WebView starts with, once the last screen that held the page lets go of it. */
private fun WebView.letGo() {
    val others = (holders[this] ?: 1) - 1
    if (others > 0) {
        holders[this] = others
        return
    }
    holders.remove(this)
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    // Makes it focusable as well, so a tap or the Tab key reaches it again.
    isFocusableInTouchMode = true
    runCatching {
        if (canMutePages()) WebViewCompat.setAudioMuted(this, false)
        evaluateJavascript(mediaFreezeScripts().last(), null)
    }
}

private fun canMutePages(): Boolean = runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO) }.getOrDefault(false)
