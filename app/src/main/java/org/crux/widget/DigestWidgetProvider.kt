package org.crux.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.crux.common.SafeLog

/** Told by the system when a "Today's digest" widget is placed, resized or taken away, and after a restart. */
class DigestWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) = inBackground {
        DigestWidget.get(context).run {
            watch()
            draw()
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) = inBackground { DigestWidget.get(context).draw() }

    override fun onDisabled(context: Context) = DigestWidget.get(context).stop()
}

/** Only switched on while a widget is placed, see [DigestWidget.watch]. */
class WidgetClockReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action in CHANGES) inBackground { DigestWidget.get(context).startOver() }
    }

    private companion object {
        val CHANGES = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }
}

/** Reading storage takes longer than a receiver may hold up the main thread. */
internal fun BroadcastReceiver.inBackground(work: suspend () -> Unit) {
    // Null when the receiver was called by hand and not by the system.
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            work()
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            Log.w("WidgetReceiver", "A widget was not drawn: ${SafeLog.describe(e)}")
        } finally {
            pending?.finish()
        }
    }
}
