package org.crux.ui.screen.home.calm

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.crux.ui.screen.home.LiveWebSite
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicBoolean

private const val DAY_LOG_PREFS = "crux_day_log"
private const val KEY_DAYS = "days"

/** The numbers are written down at most this often, and whenever a screen of the app is left. */
private const val WRITE_EVERY_MS = 5_000L

/** Days kept on the phone. Older ones are dropped as new ones start. */
internal const val DAY_LOG_KEPT_DAYS = 35

/** A day runs from 4 in the morning, so an hour after midnight still counts as the evening before. */
internal const val DAY_STARTS_AT_HOUR = 4

/** One site on one day. Numbers only: nothing here says what was read or whose post it was. */
@Serializable
internal data class SiteDay(
    val seconds: Int = 0,
    val opens: Int = 0,
    val posts: Int = 0,
    /** Ads taken out of the data or hidden on the page. */
    val adsRemoved: Int = 0,
    /** Suggestions, prompts, trends and other extras hidden. */
    val hidden: Int = 0,
    val requestsStopped: Int = 0,
    val swipesStopped: Int = 0,
) {
    operator fun plus(other: SiteDay): SiteDay =
        SiteDay(
            seconds = seconds + other.seconds,
            opens = opens + other.opens,
            posts = posts + other.posts,
            adsRemoved = adsRemoved + other.adsRemoved,
            hidden = hidden + other.hidden,
            requestsStopped = requestsStopped + other.requestsStopped,
            swipesStopped = swipesStopped + other.swipesStopped,
        )
}

/** Day (as yyyy-mm-dd) to site to numbers. */
internal typealias DayTotals = Map<String, Map<LiveWebSite, SiteDay>>

/** The day [now] belongs to, with nights counted to the evening before. */
internal fun dayOf(now: LocalDateTime): LocalDate = now.minusHours(DAY_STARTS_AT_HOUR.toLong()).toLocalDate()

/** Every site's numbers for [day] added up. */
internal fun DayTotals.total(day: LocalDate): SiteDay = this[day.toString()].orEmpty().values.fold(SiteDay()) { sum, next -> sum + next }

/**
 * Time and counts per site and day, kept on this phone only: nothing is sent anywhere, and the
 * person can clear it. It feeds the daily limit, the site sheet and the numbers on the settings page.
 *
 * Counting is only a change in memory, because it also happens on the thread that answers a page's
 * requests, often many times a second. Writing it all down happens apart from that, see [write].
 */
internal class DayLog internal constructor(
    private val prefs: SharedPreferences,
    private val writeLater: (write: () -> Unit) -> Unit = ::afterAMoment,
    private val clock: () -> LocalDateTime = { LocalDateTime.now(Clock.systemDefaultZone()) },
) {
    private val mutable = MutableStateFlow(read())

    /** What the file holds; null when that is not known. */
    @Volatile
    private var written: DayTotals? = mutable.value
    private val isWriteWaiting = AtomicBoolean(false)

    val days: StateFlow<DayTotals> = mutable.asStateFlow()

    fun currentDay(): LocalDate = dayOf(clock())

    fun today(): Map<LiveWebSite, SiteDay> = mutable.value[currentDay().toString()].orEmpty()

    fun today(site: LiveWebSite): SiteDay = today()[site] ?: SiteDay()

    /**
     * Changes today's numbers for [site]. Safe to call from any thread, and never waits for another one;
     * [change] may run again when two threads count at the same moment.
     */
    fun add(
        site: LiveWebSite,
        change: (SiteDay) -> SiteDay,
    ) {
        val day = currentDay()
        val oldest = day.minusDays(DAY_LOG_KEPT_DAYS - 1L).toString()
        val now =
            mutable.updateAndGet { current ->
                val sites = current[day.toString()].orEmpty()
                val before = sites[site] ?: SiteDay()
                val after = change(before)
                if (after == before) return
                (current + (day.toString() to (sites + (site to after)))).filterKeys { it >= oldest }
            }
        if (now !== written && isWriteWaiting.compareAndSet(false, true)) writeLater(::write)
    }

    fun clear() {
        mutable.value = emptyMap()
        written = null
        write()
    }

    /**
     * Writes the numbers down if they changed. Two writers take turns, and each writes what is newest by
     * then, so an older state never replaces a newer one.
     */
    internal fun write() {
        // First: whatever is counted from here on asks for a write of its own.
        isWriteWaiting.set(false)
        synchronized(isWriteWaiting) {
            val now = mutable.value
            if (now === written) return
            val named = now.mapValues { (_, sites) -> sites.mapKeys { (site, _) -> site.name } }
            prefs.edit().putString(KEY_DAYS, Json.encodeToString(named)).apply()
            written = now
        }
    }

    /** A damaged file starts empty: these are counts, never worth a crash. */
    private fun read(): DayTotals =
        runCatching {
            val text = prefs.getString(KEY_DAYS, null) ?: return emptyMap()
            Json
                .decodeFromString<Map<String, Map<String, SiteDay>>>(text)
                .filterKeys { runCatching { LocalDate.parse(it) }.isSuccess }
                .mapValues { (_, sites) ->
                    sites.mapNotNull { (name, value) -> LiveWebSite.fromName(name)?.let { it to value } }.toMap()
                }
        }.getOrDefault(emptyMap())

    companion object {
        @Volatile
        private var instance: DayLog? = null

        fun get(context: Context): DayLog =
            instance ?: synchronized(this) {
                instance ?: DayLog(
                    context.applicationContext.getSharedPreferences(DAY_LOG_PREFS, Context.MODE_PRIVATE),
                ).also {
                    instance = it
                    (context.applicationContext as? Application)?.registerActivityLifecycleCallbacks(WriteOnLeaving(it))
                }
            }
    }
}

private val writers = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun afterAMoment(write: () -> Unit) {
    writers.launch {
        delay(WRITE_EVERY_MS)
        write()
    }
}

/**
 * Android may end an app once none of its screens shows, without another word. It waits for what was
 * handed to the settings file by the time a screen has stopped, so nothing counted until then is lost.
 */
private class WriteOnLeaving(
    private val log: DayLog,
) : Application.ActivityLifecycleCallbacks {
    override fun onActivityStopped(activity: Activity) = log.write()

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
