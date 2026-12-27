package org.crux.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.util.Consumer

private fun Context.getActivity(): Activity {
    if (this is Activity) return this
    return if (this is ContextWrapper) baseContext.getActivity() else getActivity()
}

@Composable
fun OnNewIntent(
    withOnCreateIntent: Boolean = false,
    onNewIntent: (Intent) -> Unit,
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = (context.getActivity() as ComponentActivity)
        // Each intent is handled once. Without the mark, re-entering composition would replay the
        // activity's last intent (for example reopening a compose sheet another app prefilled).
        val handleOnce: (Intent) -> Unit = { intent ->
            if (!intent.isAnswered) {
                intent.markAnswered()
                onNewIntent(intent)
            }
        }
        val listener = Consumer<Intent> { handleOnce(it) }
        activity.addOnNewIntentListener(listener)
        if (withOnCreateIntent) {
            activity.intent?.let(handleOnce)
        }
        onDispose { activity.removeOnNewIntentListener(listener) }
    }
}

private const val EXTRA_INTENT_HANDLED = "org.crux.extra.INTENT_HANDLED"

internal val Intent.isAnswered: Boolean get() = getBooleanExtra(EXTRA_INTENT_HANDLED, false)

private fun Intent.markAnswered() {
    putExtra(EXTRA_INTENT_HANDLED, true)
}

/** For an activity's saved state: Android keeps that when it ends the process, but not the mark on the intent. */
internal fun Intent?.saveAnswered(outState: Bundle) = outState.putBoolean(EXTRA_INTENT_HANDLED, this?.isAnswered == true)

/**
 * Call when an activity is created. An activity that comes back after its process ended, or that is opened again from
 * the list of recent apps, gets the intent that once started it, and that must not open anything a second time.
 */
internal fun Intent.markIfAnsweredBefore(savedInstanceState: Bundle?) {
    val isFromRecents = flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    if (isFromRecents || savedInstanceState?.getBoolean(EXTRA_INTENT_HANDLED) == true) markAnswered()
}
