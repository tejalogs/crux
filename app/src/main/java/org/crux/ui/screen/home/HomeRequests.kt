package org.crux.ui.screen.home

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import org.crux.ui.common.InternalDeeplinkToken
import org.crux.ui.common.OnNewIntent
import org.crux.ui.common.isLoginCallbackDeepLink
import org.crux.ui.lock.AppLock
import org.crux.ui.lock.DeferredWhileLocked
import org.crux.widget.WidgetTap
import org.crux.widget.widgetTapFrom

/** What an intent asks Home to open. */
internal sealed interface HomeRequest {
    /** From the share sheet, the quick-settings tile, the app shortcut or a `crux://` link. */
    data class Link(
        val url: String,
    ) : HomeRequest

    data class Tap(
        val tap: WidgetTap,
    ) : HomeRequest
}

/** Null when [intent] asks for nothing, or for something that another app may not ask for. */
internal fun homeRequestFrom(intent: Intent): HomeRequest? =
    widgetTapFrom(intent)?.let(HomeRequest::Tap)
        ?: intent.dataString
            ?.takeUnless { url -> url.isLoginCallbackDeepLink() }
            ?.takeIf { url -> InternalDeeplinkToken.isAllowedForIntent(url, intent) }
            ?.let(HomeRequest::Link)

/**
 * Hands each request to [open] once.
 *
 * While App Lock is covering the app, the newest one (share, tile, shortcut, crux://, widget) is held and opened only
 * after unlock, so nothing opens under or over the cover. The relock decision is made in onStart, and on API 26-27 a
 * stopped activity gets onNewIntent before onStart, so a request only counts as unlocked once the activity is started
 * again.
 *
 * @param onNothingAsked an intent came that asks for nothing, such as a tap on the app's icon, and no request waits
 */
@Composable
internal fun OpenHomeRequests(
    onNothingAsked: () -> Unit,
    open: (HomeRequest) -> Unit,
) {
    val latestOpen by rememberUpdatedState(open)
    val latestOnNothingAsked by rememberUpdatedState(onNothingAsked)
    val deferred = remember { DeferredWhileLocked<HomeRequest>() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val canOpen = AppLock.isUnlocked && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    OnNewIntent(withOnCreateIntent = true) { intent ->
        val canOpenNow = AppLock.isUnlocked && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val request = homeRequestFrom(intent)
        if (request != null) {
            deferred.offer(request, unlocked = canOpenNow)?.let { latestOpen(it) }
        } else if (!deferred.isWaiting) {
            latestOnNothingAsked()
        }
    }
    LaunchedEffect(canOpen) { deferred.release(unlocked = canOpen)?.let { latestOpen(it) } }
}
