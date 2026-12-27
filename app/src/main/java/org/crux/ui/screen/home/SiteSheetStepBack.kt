package org.crux.ui.screen.home

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/*
 * After Instagram showed a notice about the account, Crux leaves its pages alone for a while
 * (InstagramCareStore). The sheet and the shield must say so: "ads are hidden" would be untrue then.
 */

/** Whether, and until when, Crux has stepped back from [site]. Only Instagram ever has that. */
internal fun steppedBackFrom(
    site: LiveWebSite,
    care: InstagramCare?,
    nowMs: Long,
): SiteHiding.SteppedBack? =
    care
        ?.takeIf { site == LiveWebSite.Instagram }
        ?.let { running -> SiteHiding.SteppedBack(running.untilMs.takeIf { it > nowMs }) }

@Composable
internal fun rememberSteppedBack(site: LiveWebSite): SiteHiding.SteppedBack? {
    val context = LocalContext.current
    val care by remember(context) { InstagramCareStore.get(context) }.state.collectAsState()
    return steppedBackFrom(site, care, System.currentTimeMillis())
}

/**
 * The person wants things hidden on [site] again, so what kept Crux from it ends. The rest after a
 * notice about the account ends only when the sheet was telling of it ([hiding]). Whoever turned the
 * site off before that reads of the notice first, and decides with a second tap.
 */
internal fun hideAgain(
    context: Context,
    site: LiveWebSite,
    hiding: SiteHiding,
) {
    ShowForNow.end(site)
    if (hiding is SiteHiding.SteppedBack) InstagramCareStore.get(context).endNow()
}

/** "Saturday, 2:00 PM", the way the phone writes it. Crux never steps back for longer than three days, so the weekday is enough. */
internal fun Context.weekdayAndTime(atMs: Long): String =
    DateUtils.formatDateTime(this, atMs, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_TIME)
