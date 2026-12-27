package org.crux.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** Both widgets hold finished words, so another language of the phone has to be written into them. */
class WidgetLanguageReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_LOCALE_CHANGED) return
        inBackground {
            try {
                DigestWidget.get(context).draw()
            } finally {
                SiteWidget.get(context).draw()
            }
        }
    }
}

/** On while any widget is placed. Call when one was placed and when the last of a kind was taken away. */
internal fun listenToTheLanguage(context: Context) {
    val kinds = listOf(DigestWidgetProvider::class.java, SiteWidgetProvider::class.java)
    context.switchReceiver(WidgetLanguageReceiver::class.java, isOn = kinds.any { placedWidgets(context, it).isNotEmpty() })
}

/** These receivers are off in the manifest, so without a widget a change of the phone's settings does not even start Crux. */
internal fun Context.switchReceiver(
    type: Class<out BroadcastReceiver>,
    isOn: Boolean,
) {
    val receiver = ComponentName(this, type)
    val wanted = if (isOn) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    // Each change makes the system draw all widgets of the app again, so it is only told of real ones.
    if (packageManager.getComponentEnabledSetting(receiver) == wanted) return
    packageManager.setComponentEnabledSetting(receiver, wanted, PackageManager.DONT_KILL_APP)
}
