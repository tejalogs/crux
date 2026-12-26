package org.crux.ui.screen.home.calm

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.crux.ui.screen.home.LiveWebSite
import java.time.LocalDateTime
import java.time.LocalTime

/** Time goes to the day log in steps of this size, so a crash loses seconds and not an evening. */
private const val STEP_MS = 15 * SECOND_MS

/** Looks come every second. A longer gap means the phone slept, and sleeping is not reading. */
internal const val LONGEST_LOOK_MS = 3 * SECOND_MS

/** The clocks a session reads, in one place so that a test can turn them. */
internal class CalmClock(
    /** Real time, for what has to survive a restart. */
    val epochMs: () -> Long = { System.currentTimeMillis() },
    /** Never jumps, for how long a page was on the screen. */
    val elapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
    /** The clock on the wall, for the night and the day. */
    val local: () -> LocalDateTime = { LocalDateTime.now() },
)

/** What a session needs of the day log. */
internal interface CalmDays {
    /** Time on all five sites today. */
    fun secondsToday(): Int

    fun today(site: LiveWebSite): SiteDay

    fun addSeconds(
        site: LiveWebSite,
        seconds: Int,
    )

    fun addOpening(site: LiveWebSite)

    fun clear()
}

/**
 * Keeps the count for the calm rules, one for the whole app, because a tab and a separate screen
 * can show the same site and the daily limit is for all of them. The page on the screen is passed
 * to [look] every second and whenever something about it changes; [showing] says what to draw over
 * it. Main thread only.
 */
internal class CalmSession internal constructor(
    private val settings: () -> CalmSettings,
    private val days: CalmDays,
    private val memory: CalmMemory,
    private val clock: CalmClock = CalmClock(),
) {
    /** What the time in front of a page is: time on the site, a pause that runs, or neither. */
    private enum class Spent { Reading, Pausing, Nothing }

    /** The page on the screen since [sinceMs]. */
    private data class Look(
        val scene: CalmScene,
        val sinceMs: Long,
        val spent: Spent,
    )

    private var counts = memory.read()
    private var last: Look? = null
    private var notLogged: Map<LiveWebSite, Long> = emptyMap()
    private val mutableShowing = MutableStateFlow<CalmShowing?>(null)

    val showing: StateFlow<CalmShowing?> = mutableShowing.asStateFlow()

    fun today(site: LiveWebSite): SiteDay = days.today(site)

    fun localTime(): LocalTime = clock.local().toLocalTime()

    /** How long the pause before [site] has been on the screen, so it goes on there after a look at another tab. */
    fun pausedMs(site: LiveWebSite): Long = rules().arrived(counts, site).visit(site).pausedMs

    /** What to draw over [scene]. Changes nothing, so a screen may ask before its first [look]. */
    fun stopFor(scene: CalmScene): CalmStop? {
        val rules = rules()
        return decide(rules, rules.arrived(counts, scene.site), scene)
    }

    /** [scene] is on the screen now. */
    fun look(scene: CalmScene) {
        countSinceLastLook()
        val rules = rules()
        counts = rules.toldByPage(rules.arrived(counts, scene.site), scene)
        if (rules.goesInUnasked(counts, scene)) goIn(rules, scene.site)
        val stop = decide(rules, counts, scene)
        if (stop is CalmStop.CheckIn) counts = rules.stillAsking(counts)
        show(stop?.let { CalmShowing(scene.site, it) })
        val spent =
            when {
                stop is CalmStop.Pause -> Spent.Pausing
                stop == null && !scene.typing && scene.kind.countsAsTime -> Spent.Reading
                else -> Spent.Nothing
            }
        last = Look(scene = scene, sinceMs = clock.elapsedMs(), spent = spent)
    }

    /** The page of [site] left the screen, or the app did. Everything counted so far is kept. */
    fun away(site: LiveWebSite) {
        if (last?.scene?.site == site) {
            countSinceLastLook()
            last = null
        }
        keep()
    }

    /** The button that goes on. */
    fun goOn(site: LiveWebSite) {
        val stop = showing.value?.takeIf { it.site == site }?.stop ?: return
        if (stop is CalmStop.Rest) return openAgain(site)
        val rules = rules()
        val cameByLink = last?.scene?.takeIf { it.site == site }?.fromLink == true
        val isOpening = !counts.visit(site).admitted && !cameByLink
        counts = rules.wentOn(counts, site, stop)
        if (isOpening) goIn(rules, site)
        answered(site)
    }

    /** The button that stops: the site stays closed until the person opens it. */
    fun leave(site: LiveWebSite) {
        val stop = showing.value?.takeIf { it.site == site }?.stop
        if (stop is CalmStop.Rest) return
        countSinceLastLook()
        counts = rules().left(counts, site, stop)
        answered(site)
    }

    /** The one button of a resting site. What is asked at the door comes next, if anything is. */
    fun openAgain(site: LiveWebSite) {
        counts = counts.with(site, counts.visit(site).copy(resting = false))
        answered(site)
    }

    /** [fresh] more posts were seen in a feed of [site]; [reloaded] when the page started over. */
    fun postsSeen(
        site: LiveWebSite,
        fresh: Int,
        reloaded: Boolean,
    ) {
        val visit = counts.visit(site)
        counts =
            counts.with(
                site,
                visit.copy(
                    posts = visit.posts + fresh.coerceAtLeast(0),
                    caughtUpAnswered = visit.caughtUpAnswered && !reloaded,
                ),
            )
        val shown = showing.value
        if (reloaded && shown?.site == site && shown.stop is CalmStop.CaughtUp) mutableShowing.value = null
    }

    /** "Clear the counts" in Settings > Calm: the day log and all that the rules remember, as on the first day. */
    fun clearCounts() {
        days.clear()
        counts = CalmCounts()
        notLogged = emptyMap()
        last = last?.copy(sinceMs = clock.elapsedMs())
        mutableShowing.value = null
        memory.write(counts)
    }

    private fun decide(
        rules: CalmRules,
        counts: CalmCounts,
        scene: CalmScene,
    ): CalmStop? {
        val held = showing.value?.takeIf { it.site == scene.site }?.let { rules.keep(counts, scene, it.stop) }
        val isBusy = scene.waiting || scene.typing || (scene.touching && !rules.isAtDoor(counts, scene))
        return held ?: rules.stopFor(counts, scene).takeUnless { isBusy }
    }

    private fun goIn(
        rules: CalmRules,
        site: LiveWebSite,
    ) {
        counts = rules.wentIn(counts, site)
        days.addOpening(site)
    }

    /** Looks again at once, so a button acts when it is pressed and not a second later. */
    private fun answered(site: LiveWebSite) {
        mutableShowing.value = null
        last?.scene?.takeIf { it.site == site }?.let(::look)
        keep()
    }

    private fun show(next: CalmShowing?) {
        if (mutableShowing.value == next) return
        mutableShowing.value = next
        keep()
    }

    private fun countSinceLastLook() {
        val look = last ?: return
        val nowMs = clock.elapsedMs()
        last = look.copy(sinceMs = nowMs)
        val ms = (nowMs - look.sinceMs).coerceIn(0, LONGEST_LOOK_MS)
        if (ms == 0L) return
        when (look.spent) {
            Spent.Reading -> countReading(look.scene, ms)
            Spent.Pausing -> counts = rules().waited(counts, look.scene.site, ms)
            Spent.Nothing -> Unit
        }
    }

    private fun countReading(
        scene: CalmScene,
        ms: Long,
    ) {
        notLogged = notLogged + (scene.site to (notLogged[scene.site] ?: 0L) + ms)
        counts = rules().counted(counts, scene.site, scene.kind, ms)
        if (notLogged.values.sum() >= STEP_MS) keep()
    }

    /** Whole seconds go to the day log, the rest waits for the next step; the counts are saved. */
    private fun keep() {
        val waiting = notLogged
        notLogged = waiting.mapValues { (_, ms) -> ms % SECOND_MS }
        waiting.forEach { (site, ms) -> if (ms >= SECOND_MS) days.addSeconds(site, (ms / SECOND_MS).toInt()) }
        memory.write(counts)
    }

    private fun rules(): CalmRules {
        val local = clock.local()
        return CalmRules(
            settings = settings(),
            moment =
                CalmMoment(
                    nowMs = clock.epochMs(),
                    minuteOfDay = local.hour * 60 + local.minute,
                    day = dayOf(local).toString(),
                    secondsToday = days.secondsToday() + (notLogged.values.sum() / SECOND_MS).toInt(),
                ),
        )
    }

    companion object {
        @Volatile
        private var instance: CalmSession? = null

        fun get(context: Context): CalmSession =
            instance ?: synchronized(this) {
                instance ?: create(context.applicationContext).also { instance = it }
            }

        private fun create(context: Context): CalmSession {
            val store = CalmSettingsStore.get(context)
            return CalmSession(
                settings = { store.settings.value },
                days = DayLogDays(DayLog.get(context)),
                memory = SavedCalmMemory.of(context),
            )
        }
    }
}

/** The day log as the session sees it. */
private class DayLogDays(
    private val log: DayLog,
) : CalmDays {
    override fun secondsToday(): Int = log.days.value.total(log.currentDay()).seconds

    override fun today(site: LiveWebSite): SiteDay = log.today(site)

    override fun addSeconds(
        site: LiveWebSite,
        seconds: Int,
    ) = log.add(site) { it.copy(seconds = it.seconds + seconds) }

    override fun addOpening(site: LiveWebSite) = log.add(site) { it.copy(opens = it.opens + 1) }

    override fun clear() = log.clear()
}
