package org.crux.ui.screen.home.calm

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

private const val CALM_PREFS = "crux_calm"
private const val KEY_PAUSE = "pause_seconds"
private const val KEY_CHECK_IN = "check_in_minutes"
private const val KEY_FEED_END = "feed_end_posts"
private const val KEY_DAILY = "daily_minutes"
private const val KEY_NIGHT = "night_pause"
private const val KEY_NIGHT_START = "night_start_minute"
private const val KEY_NIGHT_END = "night_end_minute"
private const val KEY_INTRO = "intro_seen"

private const val MINUTES_PER_DAY = 24 * 60

/** The intro of the calm defaults this release shows once; a later one with news raises it. */
internal const val CALM_INTRO_VERSION = 1

/**
 * The person's own limits on the five sites. The defaults follow docs/CALM_RULES.md, which says
 * where each number comes from and how sure it is; CalmDefaultsTest fails when one is loosened.
 * 0 means off everywhere. Nothing here ever locks a site: every stop has a way on.
 */
@Serializable
internal data class CalmSettings(
    /** Seconds to wait before a feed opens. "Not now" works from the first moment. */
    val pauseSeconds: Int = 6,
    /** Minutes of scrolling before Crux asks whether to go on. */
    val checkInMinutes: Int = 15,
    /** Posts after which a feed ends with "Show more". */
    val feedEndPosts: Int = 30,
    /** Minutes a day for all five sites together. */
    val dailyMinutes: Int = 0,
    val nightPause: Boolean = false,
    /** Start and end of the night, in minutes after midnight. */
    val nightStartMinute: Int = 0,
    val nightEndMinute: Int = 6 * 60,
    /** The newest [CALM_INTRO_VERSION] this install has shown. */
    val introSeen: Int = 0,
) {
    /** True while nothing stops or asks: every rule on this page is off. */
    val allOff: Boolean
        get() = pauseSeconds == 0 && checkInMinutes == 0 && feedEndPosts == 0 && dailyMinutes == 0 && !nightPause

    /** Values from a file or an older version, moved to choices this version has. */
    fun coerced(): CalmSettings =
        copy(
            pauseSeconds = pauseSeconds.nearest(PAUSE_CHOICES),
            checkInMinutes = checkInMinutes.nearest(CHECK_IN_CHOICES),
            feedEndPosts = feedEndPosts.nearest(FEED_END_CHOICES),
            dailyMinutes = dailyMinutes.nearest(DAILY_CHOICES),
            nightStartMinute = nightStartMinute.coerceIn(0, MINUTES_PER_DAY - 1),
            nightEndMinute = nightEndMinute.coerceIn(0, MINUTES_PER_DAY - 1),
            introSeen = introSeen.coerceAtLeast(0),
        )

    /** Whether [minuteOfDay] is inside the night the person chose; a night may run past midnight. */
    fun isNight(minuteOfDay: Int): Boolean =
        when {
            !nightPause || nightStartMinute == nightEndMinute -> false
            nightStartMinute < nightEndMinute -> minuteOfDay in nightStartMinute until nightEndMinute
            else -> minuteOfDay >= nightStartMinute || minuteOfDay < nightEndMinute
        }

    /** The recommended values, with what the person has already been told left as it is. */
    fun recommended(): CalmSettings = CalmSettings(introSeen = introSeen)

    /** Every rule off, for people who want none of it. */
    fun off(): CalmSettings =
        copy(pauseSeconds = 0, checkInMinutes = 0, feedEndPosts = 0, dailyMinutes = 0, nightPause = false)

    companion object {
        val PAUSE_CHOICES: List<Int> = listOf(0, 3, 6, 10)
        val CHECK_IN_CHOICES: List<Int> = listOf(0, 10, 15, 30)
        val FEED_END_CHOICES: List<Int> = listOf(0, 30, 60)
        val DAILY_CHOICES: List<Int> = listOf(0, 30, 60, 120)

        /** What the daily limit is set to when someone turns it on without choosing. */
        const val DAILY_SUGGESTION: Int = 60
    }
}

private fun Int.nearest(choices: List<Int>): Int = choices.minByOrNull { kotlin.math.abs(it - this) } ?: this

/** Loads and saves [CalmSettings], and shares it with the site tabs and the settings pages. */
internal class CalmSettingsStore internal constructor(
    private val prefs: SharedPreferences,
) {
    private val mutable = MutableStateFlow(read())

    val settings: StateFlow<CalmSettings> = mutable.asStateFlow()

    fun update(transform: (CalmSettings) -> CalmSettings) {
        mutable.update { transform(it).coerced() }
        save(mutable.value)
    }

    private fun read(): CalmSettings {
        val defaults = CalmSettings()
        return CalmSettings(
            pauseSeconds = prefs.getInt(KEY_PAUSE, defaults.pauseSeconds),
            checkInMinutes = prefs.getInt(KEY_CHECK_IN, defaults.checkInMinutes),
            feedEndPosts = prefs.getInt(KEY_FEED_END, defaults.feedEndPosts),
            dailyMinutes = prefs.getInt(KEY_DAILY, defaults.dailyMinutes),
            nightPause = prefs.getBoolean(KEY_NIGHT, defaults.nightPause),
            nightStartMinute = prefs.getInt(KEY_NIGHT_START, defaults.nightStartMinute),
            nightEndMinute = prefs.getInt(KEY_NIGHT_END, defaults.nightEndMinute),
            introSeen = prefs.getInt(KEY_INTRO, defaults.introSeen),
        ).coerced()
    }

    private fun save(settings: CalmSettings) {
        prefs.edit {
            putInt(KEY_PAUSE, settings.pauseSeconds)
            putInt(KEY_CHECK_IN, settings.checkInMinutes)
            putInt(KEY_FEED_END, settings.feedEndPosts)
            putInt(KEY_DAILY, settings.dailyMinutes)
            putBoolean(KEY_NIGHT, settings.nightPause)
            putInt(KEY_NIGHT_START, settings.nightStartMinute)
            putInt(KEY_NIGHT_END, settings.nightEndMinute)
            putInt(KEY_INTRO, settings.introSeen)
        }
    }

    companion object {
        @Volatile
        private var instance: CalmSettingsStore? = null

        fun get(context: Context): CalmSettingsStore =
            instance ?: synchronized(this) {
                instance ?: CalmSettingsStore(
                    context.applicationContext.getSharedPreferences(CALM_PREFS, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}
