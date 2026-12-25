package org.crux.ui.screen.home

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.crux.data.adblock.PageBlockers
import org.crux.ui.lock.AppLock

/**
 * Stops the live sites' JavaScript (timers, polling, Crux's own page scans) while Crux is in the
 * background: WebView.onPause alone does not. The pause is process-wide, so it lives here once
 * for the whole activity rather than in each tab. Timers come back when Crux is started again,
 * but never while App Lock is covering it; the unlock itself resumes them.
 */
@Composable
internal fun LiveWebTimersWhileBackgrounded(liveWebPages: LiveWebPages) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, liveWebPages) {
        val mainHandler = Handler(Looper.getMainLooper())
        val resumeIfAllowed =
            Runnable {
                if (liveWebTimersMayRun(AppLock.isUnlocked, lifecycle.currentState)) liveWebPages.resumeAllTimers()
            }
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        mainHandler.removeCallbacksAndMessages(null)
                        liveWebPages.pauseAllTimers()
                    }

                    // Posted so App Lock has decided whether to re-lock (it does so in onStart).
                    Lifecycle.Event.ON_START -> {
                        mainHandler.post(resumeIfAllowed)
                    }

                    else -> {}
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mainHandler.removeCallbacksAndMessages(null)
            // Never leave the process-wide pause behind for the next screen's WebViews.
            liveWebPages.resumeAllTimers()
        }
    }
    val unlocked = AppLock.isUnlocked
    LaunchedEffect(unlocked, liveWebPages) {
        when {
            liveWebTimersMayRun(unlocked, lifecycle.currentState) -> liveWebPages.resumeAllTimers()
            // Locking while started (the re-lock in onStart) pauses too, not only ON_STOP.
            !unlocked -> liveWebPages.pauseAllTimers()
        }
    }
}

/** Live pages' JavaScript timers run only while Crux is started and App Lock is not covering it. */
internal fun liveWebTimersMayRun(
    isUnlocked: Boolean,
    state: Lifecycle.State,
): Boolean = isUnlocked && state.isAtLeast(Lifecycle.State.STARTED)

/**
 * Somebody who opens links in Crux's own browser finds its blocker ready at the first tap. It reads
 * only what is saved on the phone, off the main thread, and fetches nothing.
 */
internal suspend fun warmUpLinkBlocker(context: Context) {
    if (!LiveWebPrivacyStore.get(context).settings.value.openLinksInCrux) return
    withContext(Dispatchers.IO) { PageBlockers.warmUp(context) }
}
