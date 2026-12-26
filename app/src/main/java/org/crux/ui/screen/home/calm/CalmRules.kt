package org.crux.ui.screen.home.calm

import kotlinx.serialization.Serializable
import org.crux.ui.screen.home.LiveWebSite

internal const val SECOND_MS = 1_000L
internal const val MINUTE_MS = 60 * SECOND_MS

/** Away from a site for this long, and the next feed starts with the pause again. Our own choice. */
internal const val AWAY_MINUTES = 15

/** Without feeds or video for this long, and the check while scrolling starts from zero. Our own choice. */
internal const val BREAK_MINUTES = 10

/** What "15 more minutes" gives after a daily limit or in the night. */
internal const val EXTRA_MINUTES = 15

/** After an answer the next question on time stays away this long; a check this near replaces a feed's end. */
internal const val QUIET_MINUTES = 2

/** The phone's clock corrects itself by seconds; more than this backwards is a clock somebody set. */
private const val CLOCK_TOLERANCE_MS = MINUTE_MS

/** One site since the person came to it. */
@Serializable
internal data class SiteVisit(
    /** They went in: no question at the door until they have been away. */
    val admitted: Boolean = false,
    /** They said "Not now" or "Stop here". */
    val resting: Boolean = false,
    /** They did so with every rule off already, so the site stays closed without one. */
    val restsWithoutRules: Boolean = false,
    /** How long the pause before it has been on the screen. */
    val pausedMs: Long = 0,
    val lastSeenMs: Long = 0,
    /** Posts seen in feeds since the last stop. */
    val posts: Int = 0,
    /** The person answered the card where only hidden posts are left, and the page still says that it ends there. */
    val caughtUpAnswered: Boolean = false,
)

/** Feeds and video on any site without a break. */
@Serializable
internal data class FeedRun(
    val msBySite: Map<LiveWebSite, Long> = emptyMap(),
    val lastMs: Long = 0,
) {
    val ms: Long get() = msBySite.values.sum()
}

/** The daily limit asks again once [atSeconds] of [day] are used. */
@Serializable
internal data class LimitAsk(
    val day: String,
    val atSeconds: Int,
)

/** All the calm rules remember. Kept on the phone, so a stop is still there after the app was closed. */
@Serializable
internal data class CalmCounts(
    val visits: Map<LiveWebSite, SiteVisit> = emptyMap(),
    val run: FeedRun = FeedRun(),
    val limitAsk: LimitAsk? = null,
    val nightOpenUntilMs: Long = 0,
    val quietUntilMs: Long = 0,
) {
    fun visit(site: LiveWebSite): SiteVisit = visits[site] ?: SiteVisit()

    fun with(
        site: LiveWebSite,
        visit: SiteVisit,
    ): CalmCounts = copy(visits = visits + (site to visit))
}

/** The time a decision is made at. */
internal data class CalmMoment(
    val nowMs: Long,
    val minuteOfDay: Int,
    /** The day the day log counts in, which starts at 4 in the morning. */
    val day: String,
    /** Time on all five sites today. */
    val secondsToday: Int,
)

/**
 * The calm rules as plain functions of what was counted, the person's settings and the time. They
 * change nothing; [CalmSession] keeps the result. docs/CALM_RULES.md says why each rule is there.
 */
internal class CalmRules(
    private val settings: CalmSettings,
    private val moment: CalmMoment,
) {
    /** The site is on the screen: a new visit after a long absence, a new stretch after a break. */
    fun arrived(
        counts: CalmCounts,
        site: LiveWebSite,
    ): CalmCounts {
        val before = counts.visit(site)
        // The pause keeps a closed site closed on a new visit. Without it, the closed page has to stay.
        val staysClosed = before.resting && settings.pauseSeconds == 0
        val fresh = SiteVisit(resting = staysClosed, restsWithoutRules = staysClosed && before.restsWithoutRules)
        val visit = if (isWithin(before.lastSeenMs, AWAY_MINUTES)) before else fresh
        val run = if (isWithin(counts.run.lastMs, BREAK_MINUTES)) counts.run else FeedRun(lastMs = moment.nowMs)
        return counts.with(site, visit.copy(lastSeenMs = moment.nowMs)).copy(run = run)
    }

    /**
     * The page tells whether only hidden posts are left. Once it says no, the answer to that is used
     * up: a new page, the feed at another address, or its next end needs its own way on.
     */
    fun toldByPage(
        counts: CalmCounts,
        scene: CalmScene,
    ): CalmCounts {
        val visit = counts.visit(scene.site)
        return if (scene.caughtUp || !visit.caughtUpAnswered) counts else counts.with(scene.site, visit.copy(caughtUpAnswered = false))
    }

    /** The first stop due on this page, or null. */
    fun stopFor(
        counts: CalmCounts,
        scene: CalmScene,
    ): CalmStop? {
        if (!scene.kind.isFeedLike) return null
        val visit = counts.visit(scene.site)
        return when {
            scene.fromLink -> checkWhenDue(counts) ?: endOfFeed(counts, scene)
            isClosed(visit) -> CalmStop.Rest
            !visit.admitted -> night(counts) ?: dailyLimit(counts) ?: pause()
            else -> limitsWhileOpen(counts) ?: endOfFeed(counts, scene)
        }
    }

    /**
     * [stop] if it still applies. A stop on the screen is never swapped for another one under a
     * finger, but it goes when its rule was turned off, its break was taken or the night is over.
     */
    fun keep(
        counts: CalmCounts,
        scene: CalmScene,
        stop: CalmStop,
    ): CalmStop? {
        if (!scene.kind.isFeedLike) return null
        val visit = counts.visit(scene.site)
        val atDoor = isAtDoor(counts, scene)
        return when (stop) {
            is CalmStop.Pause -> pause().takeIf { atDoor && !visit.resting }
            is CalmStop.Rest -> stop.takeIf { atDoor && isClosed(visit) }
            is CalmStop.Night -> stop.takeIf { night(counts) != null }
            is CalmStop.DailyLimit -> stop.takeIf { dailyLimit(counts) != null }
            is CalmStop.CheckIn -> stop.takeIf { isCheckNear(counts) }
            // The page may bring more posts by itself, and then this is not its end any more.
            is CalmStop.CaughtUp -> stop.takeIf { scene.caughtUp && !visit.caughtUpAnswered && !atDoor }
            is CalmStop.FeedEnd -> stop.takeIf { isFeedOver(counts, scene) }
        }
    }

    /** The person stands before the site's feeds and has not gone in yet. */
    fun isAtDoor(
        counts: CalmCounts,
        scene: CalmScene,
    ): Boolean = scene.kind.isFeedLike && !scene.fromLink && !counts.visit(scene.site).admitted

    /** True when the person comes to a feed and no rule has anything to ask at the door. */
    fun goesInUnasked(
        counts: CalmCounts,
        scene: CalmScene,
    ): Boolean = isAtDoor(counts, scene) && stopFor(counts, scene) == null

    fun wentIn(
        counts: CalmCounts,
        site: LiveWebSite,
    ): CalmCounts = counts.with(site, counts.visit(site).copy(admitted = true, resting = false, pausedMs = 0))

    /** The person chose to go on past [stop]. */
    fun wentOn(
        counts: CalmCounts,
        site: LiveWebSite,
        stop: CalmStop,
    ): CalmCounts {
        val quiet = counts.copy(quietUntilMs = moment.nowMs + QUIET_MINUTES * MINUTE_MS)
        return when (stop) {
            // Waiting at the door is not a break from the feeds before it, so the check counts on.
            is CalmStop.Pause, is CalmStop.Rest -> quiet
            is CalmStop.Night, is CalmStop.DailyLimit -> quiet.withExtraTime().startedOver()
            is CalmStop.CheckIn, is CalmStop.FeedEnd -> quiet.startedOver()
            is CalmStop.CaughtUp -> quiet.startedOver().let { it.with(site, it.visit(site).copy(caughtUpAnswered = true)) }
        }
    }

    /** The person stops here: the site rests. */
    fun left(
        counts: CalmCounts,
        site: LiveWebSite,
        stop: CalmStop?,
    ): CalmCounts {
        val after = if (stop == null || stop is CalmStop.Pause) counts else counts.startedOver()
        val visit = after.visit(site)
        return after.with(
            site,
            visit.copy(
                admitted = false,
                resting = true,
                restsWithoutRules = settings.allOff,
                pausedMs = 0,
            ),
        )
    }

    /** [ms] more of a page of [kind]. Reading a single post is time on the site, but not scrolling. */
    fun counted(
        counts: CalmCounts,
        site: LiveWebSite,
        kind: PageKind,
        ms: Long,
    ): CalmCounts {
        if (!kind.isFeedLike) return counts
        val before = counts.run.msBySite
        val run = FeedRun(msBySite = before + (site to (before[site] ?: 0L) + ms), lastMs = moment.nowMs)
        return counts.copy(run = run)
    }

    /** [ms] more of the pause before [site] were on the screen. */
    fun waited(
        counts: CalmCounts,
        site: LiveWebSite,
        ms: Long,
    ): CalmCounts = counts.visit(site).let { counts.with(site, it.copy(pausedMs = it.pausedMs + ms)) }

    /** A check on the screen is not a break, however long nobody answers it. */
    fun stillAsking(counts: CalmCounts): CalmCounts = counts.copy(run = counts.run.copy(lastMs = moment.nowMs))

    /** Turning every rule off opens a site that one of them closed. */
    private fun isClosed(visit: SiteVisit): Boolean = visit.resting && (!settings.allOff || visit.restsWithoutRules)

    private fun pause(): CalmStop.Pause? = settings.pauseSeconds.takeIf { it > 0 }?.let { CalmStop.Pause(it) }

    private fun limitsWhileOpen(counts: CalmCounts): CalmStop? =
        if (isQuiet(counts)) null else night(counts) ?: dailyLimit(counts) ?: checkWhenDue(counts)

    private fun night(counts: CalmCounts): CalmStop.Night? {
        // The upper bound keeps a clock set back from turning fifteen minutes into hours.
        val isOpen = counts.nightOpenUntilMs - moment.nowMs in 1..EXTRA_MINUTES * MINUTE_MS
        return CalmStop.Night(settings.nightEndMinute).takeIf { settings.isNight(moment.minuteOfDay) && !isOpen }
    }

    private fun dailyLimit(counts: CalmCounts): CalmStop.DailyLimit? {
        if (settings.dailyMinutes <= 0) return null
        val extended = counts.limitAsk?.takeIf { it.day == moment.day }?.atSeconds ?: 0
        if (moment.secondsToday < maxOf(settings.dailyMinutes * 60, extended)) return null
        return CalmStop.DailyLimit(minutesToday = moment.secondsToday / 60, limitMinutes = settings.dailyMinutes)
    }

    private fun checkWhenDue(counts: CalmCounts): CalmStop.CheckIn? =
        check(counts).takeIf { !isQuiet(counts) && settings.checkInMinutes > 0 && counts.run.ms >= settings.checkInMinutes * MINUTE_MS }

    private fun isCheckNear(counts: CalmCounts): Boolean =
        settings.checkInMinutes > 0 && counts.run.ms >= (settings.checkInMinutes - QUIET_MINUTES) * MINUTE_MS

    /** Only sites the person was on for a minute or more are named, and always the longest one. */
    private fun check(counts: CalmCounts): CalmStop.CheckIn {
        val byTime = counts.run.msBySite.entries.sortedByDescending { it.value }
        val named = byTime.filterIndexed { index, entry -> index == 0 || entry.value >= MINUTE_MS }
        return CalmStop.CheckIn(minutes = (counts.run.ms / MINUTE_MS).toInt(), sites = named.map { it.key })
    }

    /**
     * Where only hidden posts are left, Crux itself ended the feed. So the way on from there comes with
     * every rule off too: without it the page would just stop, or be empty for someone who follows nobody.
     */
    private fun endOfFeed(
        counts: CalmCounts,
        scene: CalmScene,
    ): CalmStop? {
        val hasOnlyHiddenLeft = scene.caughtUp && scene.kind == PageKind.Feed && !counts.visit(scene.site).caughtUpAnswered
        return when {
            hasOnlyHiddenLeft -> CalmStop.CaughtUp
            !isFeedOver(counts, scene) -> null
            isCheckNear(counts) && !isQuiet(counts) -> check(counts)
            else -> CalmStop.FeedEnd(counts.visit(scene.site).posts)
        }
    }

    private fun isFeedOver(
        counts: CalmCounts,
        scene: CalmScene,
    ): Boolean =
        settings.feedEndPosts > 0 &&
            scene.kind == PageKind.Feed &&
            counts.visit(scene.site).posts >= settings.feedEndPosts

    private fun isQuiet(counts: CalmCounts): Boolean = counts.quietUntilMs - moment.nowMs in 1..QUIET_MINUTES * MINUTE_MS

    /** Night and limit give the same fifteen minutes, so one answer covers whichever of them is due. */
    private fun CalmCounts.withExtraTime(): CalmCounts =
        copy(
            nightOpenUntilMs = if (night(this) != null) moment.nowMs + EXTRA_MINUTES * MINUTE_MS else nightOpenUntilMs,
            limitAsk =
                if (dailyLimit(this) != null) {
                    LimitAsk(day = moment.day, atSeconds = moment.secondsToday + EXTRA_MINUTES * 60)
                } else {
                    limitAsk
                },
        )

    /** The check and the feed's end both count from zero again. */
    private fun CalmCounts.startedOver(): CalmCounts =
        copy(run = FeedRun(lastMs = moment.nowMs), visits = visits.mapValues { (_, visit) -> visit.copy(posts = 0) })

    private fun isWithin(
        sinceMs: Long,
        minutes: Int,
    ): Boolean = moment.nowMs - sinceMs in -CLOCK_TOLERANCE_MS until minutes * MINUTE_MS
}
