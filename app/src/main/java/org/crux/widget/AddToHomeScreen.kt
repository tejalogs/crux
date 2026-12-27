package org.crux.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** True when the home screen takes widgets from apps and has none of [provider] yet. */
internal fun canAddWidget(
    context: Context,
    provider: Class<out AppWidgetProvider>,
): Boolean {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context) ?: return false
    return manager.isRequestPinAppWidgetSupported && placedWidgets(context, provider).isEmpty()
}

/**
 * Asks the home screen to add the widget of [provider]; the person confirms it there. Null when that cannot be done
 * or was done already. It is looked at again whenever the screen comes back, as it does after that question.
 */
@Composable
internal fun rememberAddWidget(provider: Class<out AppWidgetProvider>): (() -> Unit)? {
    val context = LocalContext.current
    var canAdd by remember(provider) { mutableStateOf(false) }
    LifecycleResumeEffect(provider) {
        canAdd = canAddWidget(context, provider)
        onPauseOrDispose {}
    }
    if (!canAdd) return null
    return { AppWidgetManager.getInstance(context)?.requestPinAppWidget(ComponentName(context, provider), null, null) }
}
