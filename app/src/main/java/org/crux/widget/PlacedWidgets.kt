package org.crux.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The widgets of [provider] on the home screen. None on the few devices that have no widgets at all. */
internal fun placedWidgets(
    context: Context,
    provider: Class<out AppWidgetProvider>,
): List<Int> {
    val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)
    return manager?.getAppWidgetIds(ComponentName(context, provider))?.toList().orEmpty()
}

/** Dark mode, text size and language, as far as the app is told of them while it runs. */
internal fun changesOfLooks(context: Context): Flow<Unit> =
    callbackFlow {
        val callbacks =
            object : ComponentCallbacks {
                override fun onConfigurationChanged(newConfig: Configuration) {
                    trySend(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = Unit
            }
        context.registerComponentCallbacks(callbacks)
        awaitClose { context.unregisterComponentCallbacks(callbacks) }
    }
