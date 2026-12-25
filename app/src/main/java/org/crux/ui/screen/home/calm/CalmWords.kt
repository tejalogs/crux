package org.crux.ui.screen.home.calm

import android.content.res.Resources
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.label
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MINUTES_PER_HOUR = 60

/** Up to here minutes are easier to compare with a limit than "1 hour 15 minutes". */
private const val PLAIN_MINUTES = 90

/** What a stop says. */
internal data class CalmWords(
    val title: String,
    val detail: String?,
    /** The button that stops, or null where there is only a way on. */
    val stop: String?,
    val goOn: String,
    /** What a screen reader says when the stop comes up. It never changes while the stop is there. */
    val spoken: String = title,
)

/** The time now, and how this phone writes times. */
internal data class CalmTimeFormat(
    val now: LocalTime,
    val is24Hour: Boolean,
    val locale: Locale,
) {
    fun text(time: LocalTime): String = DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale).format(time)
}

/**
 * Short facts for [stop] over [site]. Every number is what was counted, and [today] is only used
 * for the pause.
 */
internal fun calmWords(
    resources: Resources,
    stop: CalmStop,
    site: LiveWebSite,
    today: SiteDay,
    clock: CalmTimeFormat,
    hasSuggestions: Boolean,
): CalmWords {
    val openSite = resources.getString(R.string.calm_open_site, site.label)
    val notNow = resources.getString(R.string.calm_not_now)
    val stopHere = resources.getString(R.string.calm_stop_here)
    return when (stop) {
        is CalmStop.Pause -> {
            CalmWords(
                title = site.label,
                detail = resources.todayText(today),
                stop = notNow,
                goOn = openSite,
                spoken = resources.getString(R.string.calm_pause_pane, site.label),
            )
        }

        is CalmStop.Rest -> {
            CalmWords(
                title = resources.getString(R.string.calm_resting, site.label),
                detail = resources.getString(R.string.calm_resting_detail),
                stop = null,
                goOn = openSite,
            )
        }

        is CalmStop.Night -> {
            val end = LocalTime.of(stop.untilMinute / MINUTES_PER_HOUR, stop.untilMinute % MINUTES_PER_HOUR)
            val asked = resources.getString(R.string.calm_night_detail, clock.text(end))
            CalmWords(
                title = resources.getString(R.string.calm_night, clock.text(clock.now)),
                detail = asked,
                stop = notNow,
                goOn = resources.getString(R.string.calm_open_for_minutes, EXTRA_MINUTES),
                // The title changes with every minute and must not be read out each time.
                spoken = asked,
            )
        }

        is CalmStop.DailyLimit -> {
            CalmWords(
                title = resources.limitText(stop),
                detail = resources.getString(R.string.calm_limit_detail),
                stop = resources.getString(R.string.calm_done_for_today),
                goOn = resources.getString(R.string.calm_more_minutes, EXTRA_MINUTES),
            )
        }

        is CalmStop.CheckIn -> {
            CalmWords(
                title = resources.getString(R.string.calm_check_in, resources.duration(stop.minutes), resources.names(stop.sites)),
                detail = null,
                stop = stopHere,
                goOn = resources.getString(R.string.calm_keep_going),
            )
        }

        is CalmStop.CaughtUp -> {
            // Instagram's end is told by what Crux hides after it, so nobody knows whether every post was seen.
            val isOnlyThatSure = hasSuggestions || site == LiveWebSite.Instagram
            val title = if (isOnlyThatSure) R.string.ux_instagram_only_suggested_left else R.string.calm_caught_up
            val goOn = if (hasSuggestions) R.string.calm_show_suggested else R.string.calm_back_to_posts
            CalmWords(
                title = resources.getString(title),
                detail = null,
                stop = stopHere,
                goOn = resources.getString(goOn),
            )
        }

        is CalmStop.FeedEnd -> {
            CalmWords(
                title = resources.getQuantityString(R.plurals.calm_feed_end, stop.posts, stop.posts),
                detail = null,
                stop = stopHere,
                goOn = resources.getString(R.string.calm_show_more),
            )
        }
    }
}

/** "Opened twice today, 18 minutes.", or null when there is nothing to say yet. */
private fun Resources.todayText(today: SiteDay): String? {
    val minutes = today.seconds / 60
    val opened =
        when (today.opens) {
            0 -> null
            1 -> getString(R.string.calm_opened_once)
            2 -> getString(R.string.calm_opened_twice)
            else -> getQuantityString(R.plurals.calm_opened_times, today.opens, today.opens)
        }
    return when {
        opened == null && minutes == 0 -> null
        opened == null -> getString(R.string.calm_today_time, duration(minutes))
        minutes == 0 -> getString(R.string.calm_today_opened, opened)
        else -> getString(R.string.calm_today_opened_time, opened, duration(minutes))
    }
}

private fun Resources.limitText(stop: CalmStop.DailyLimit): String =
    if (stop.minutesToday == stop.limitMinutes) {
        getString(R.string.calm_limit_reached, duration(stop.minutesToday))
    } else {
        getString(R.string.calm_limit_passed, duration(stop.minutesToday), duration(stop.limitMinutes))
    }

private fun Resources.duration(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        minutes <= PLAIN_MINUTES -> getQuantityString(R.plurals.calm_minutes, minutes, minutes)
        rest == 0 -> getQuantityString(R.plurals.calm_hours, hours, hours)
        else ->
            getString(
                R.string.calm_hours_minutes,
                getQuantityString(R.plurals.calm_hours, hours, hours),
                getQuantityString(R.plurals.calm_minutes, rest, rest),
            )
    }
}

/** Up to three sites by name, more as a number. */
private fun Resources.names(sites: List<LiveWebSite>): String =
    when (sites.size) {
        1 -> sites[0].label
        2 -> getString(R.string.calm_sites_two, sites[0].label, sites[1].label)
        3 -> getString(R.string.calm_sites_three, sites[0].label, sites[1].label, sites[2].label)
        else -> getQuantityString(R.plurals.calm_sites_many, sites.size, sites.size)
    }
