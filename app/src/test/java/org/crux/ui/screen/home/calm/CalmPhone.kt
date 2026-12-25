package org.crux.ui.screen.home.calm

import org.crux.ui.screen.home.LiveWebSite
import java.time.LocalDateTime
import java.time.ZoneOffset

/** A pretend phone for the calm tests: a clock to turn, a day log in memory and a session that can be restarted. */
internal class CalmPhone(
    var settings: CalmSettings = CalmSettings(),
) {
    var now: LocalDateTime = LocalDateTime.of(2026, 12, 24, 15, 0)
    var caughtUp = false
    val days = FakeDays()

    /** What would still be there after the app was closed. */
    var saved: CalmCounts = CalmCounts()
        private set

    private val clock =
        CalmClock(
            epochMs = { now.toInstant(ZoneOffset.UTC).toEpochMilli() },
            elapsedMs = { now.toInstant(ZoneOffset.UTC).toEpochMilli() },
            local = { now },
        )

    private val memory =
        object : CalmMemory {
            override fun read(): CalmCounts = saved

            override fun write(counts: CalmCounts) {
                saved = counts
            }
        }

    var session = newSession()
        private set

    private fun newSession() = CalmSession(settings = { settings }, days = days, memory = memory, clock = clock)

    /** The app is closed and started again: only what was saved is left. */
    fun restart() {
        session = newSession()
    }

    /** One look at the screen; what shows over the page after it. */
    fun show(
        site: LiveWebSite,
        kind: PageKind = PageKind.Feed,
        fromLink: Boolean = false,
        waiting: Boolean = false,
        touching: Boolean = false,
        typing: Boolean = false,
    ): CalmStop? {
        val scene =
            CalmScene(
                site = site,
                kind = kind,
                fromLink = fromLink,
                caughtUp = caughtUp,
                waiting = waiting,
                touching = touching,
                typing = typing,
            )
        session.look(scene)
        val shown = session.showing.value?.takeIf { it.site == site }?.stop
        check(session.stopFor(scene) == shown) { "the gate would draw ${session.stopFor(scene)}, the session shows $shown" }
        return shown
    }

    fun letPass(seconds: Long) {
        now = now.plusSeconds(seconds)
    }

    /** The screen stays on, with a look every second. */
    fun look(
        site: LiveWebSite,
        times: Int,
        kind: PageKind = PageKind.Feed,
        typing: Boolean = false,
    ): CalmStop? {
        repeat(times) {
            letPass(seconds = 1)
            show(site, kind, typing = typing)
        }
        return show(site, kind, typing = typing)
    }

    /** Reading a page of [kind] for a while. */
    fun scroll(
        site: LiveWebSite,
        minutes: Int = 0,
        seconds: Int = 0,
        kind: PageKind = PageKind.Feed,
        typing: Boolean = false,
    ) {
        show(site, kind, typing = typing)
        look(site, times = minutes * 60 + seconds, kind = kind, typing = typing)
    }

    /** Through the pause and into the feed. */
    fun goIn(site: LiveWebSite) {
        if (show(site) != null) session.goOn(site)
        check(show(site) == null) { "still stopped at ${session.showing.value}" }
    }

    fun leaveScreen(
        site: LiveWebSite,
        minutes: Long,
    ) {
        session.away(site)
        now = now.plusMinutes(minutes)
    }

    fun seePosts(
        site: LiveWebSite,
        count: Int,
    ) = session.postsSeen(site, fresh = count, reloaded = false)
}

/** Drives the rules directly with every one of them due, and settles them one after the other. */
internal class EverythingDue(
    private val settings: CalmSettings,
    private val site: LiveWebSite,
) {
    private var night = true
    private var secondsToday = settings.dailyMinutes * 60
    private var counts =
        CalmCounts(
            visits = mapOf(site to SiteVisit(admitted = true, lastSeenMs = NOW, posts = 99)),
            run = FeedRun(msBySite = mapOf(site to 3_600_000L), lastMs = NOW),
        )

    fun stop(): CalmStop? = rules().stopFor(counts, CalmScene(site, PageKind.Feed, caughtUp = true))

    /** As if this one had been answered long ago, with the others still open. */
    fun settle(stop: CalmStop?) {
        val visit = counts.visits.getValue(site)
        when (stop) {
            is CalmStop.Night -> night = false
            is CalmStop.DailyLimit -> secondsToday = 0
            is CalmStop.CheckIn -> counts = counts.copy(run = FeedRun(lastMs = NOW))
            is CalmStop.CaughtUp -> counts = counts.copy(visits = mapOf(site to visit.copy(caughtUpAnswered = true)))
            is CalmStop.FeedEnd -> counts = counts.copy(visits = mapOf(site to visit.copy(posts = 0, caughtUpAnswered = true)))
            else -> Unit
        }
    }

    private fun rules() =
        CalmRules(
            settings = settings,
            moment =
                CalmMoment(
                    nowMs = NOW,
                    minuteOfDay = if (night) 40 else 12 * 60,
                    day = "2026-12-24",
                    secondsToday = secondsToday,
                ),
        )

    private companion object {
        const val NOW = 1_798_160_400_000L
    }
}

/** The day log as plain numbers. */
internal class FakeDays : CalmDays {
    private val seconds = mutableMapOf<LiveWebSite, Int>()
    private val opens = mutableMapOf<LiveWebSite, Int>()
    private var before = 0

    fun seconds(site: LiveWebSite): Int = seconds[site] ?: 0

    fun opens(site: LiveWebSite): Int = opens[site] ?: 0

    fun add(
        site: LiveWebSite,
        seconds: Int,
    ) = addSeconds(site, seconds)

    fun newDay() {
        before = seconds.values.sum()
    }

    override fun secondsToday(): Int = seconds.values.sum() - before

    override fun today(site: LiveWebSite): SiteDay = SiteDay(seconds = seconds(site), opens = opens(site))

    override fun addSeconds(
        site: LiveWebSite,
        seconds: Int,
    ) {
        this.seconds[site] = seconds(site) + seconds
    }

    override fun addOpening(site: LiveWebSite) {
        opens[site] = opens(site) + 1
    }

    override fun clear() {
        seconds.clear()
        opens.clear()
        before = 0
    }
}
