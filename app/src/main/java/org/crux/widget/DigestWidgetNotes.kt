package org.crux.widget

import android.content.Context
import androidx.core.content.edit
import org.crux.rss.OfferedStories

private const val PREFERENCES = "digest_widget"
private const val KEY_SHOWN_DAY = "shown_day"
private const val KEY_SHOWN_IDS = "shown_ids"
private const val KEY_FETCHED_DAY = "fetched_day"

/** The few things the widget has to remember. A day is year, month and day as one number. */
internal class DigestWidgetNotes(
    private val context: Context,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** The day of the last quiet update. Without it a day for which nothing could be picked would ask again and again. */
    var fetchedDay: Long
        get() = preferences.getLong(KEY_FETCHED_DAY, 0)
        set(day) = preferences.edit { putLong(KEY_FETCHED_DAY, day) }

    /** Notes that the stories [ids], and no others, stand on the widget on [day]. */
    fun standing(
        ids: Set<String>,
        day: Long,
    ) {
        if (preferences.getLong(KEY_SHOWN_DAY, 0) == day && preferences.getStringSet(KEY_SHOWN_IDS, null) == ids) return
        preferences.edit {
            putLong(KEY_SHOWN_DAY, day)
            putStringSet(KEY_SHOWN_IDS, ids)
        }
    }

    /**
     * Once a day is over, the stories that stood on the widget at its end count as shown on it, one time, like those
     * the list showed. So one that nobody wanted steps back here too.
     */
    fun settle(today: Long) {
        val day = preferences.getLong(KEY_SHOWN_DAY, 0)
        if (day == 0L || day == today) return
        val ids = preferences.getStringSet(KEY_SHOWN_IDS, null).orEmpty().toSet()
        if (ids.isNotEmpty()) OfferedStories(context).remember(ids, day)
        preferences.edit {
            remove(KEY_SHOWN_DAY)
            remove(KEY_SHOWN_IDS)
        }
    }

    /** For a widget that was taken off the home screen. */
    fun forget() = preferences.edit { clear() }
}
