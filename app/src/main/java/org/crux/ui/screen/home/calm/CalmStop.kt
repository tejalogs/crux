package org.crux.ui.screen.home.calm

import org.crux.ui.screen.home.LiveWebSite

/**
 * What Crux puts between a person and a feed, at most one at a time. Each has a way on that is as
 * big as the way out, and none of them opens or closes anything by itself.
 */
internal sealed interface CalmStop {
    /** A short wait before a feed opens. */
    data class Pause(
        val seconds: Int,
    ) : CalmStop

    /** The site stays closed after "Not now" or "Stop here", until the person opens it. */
    data object Rest : CalmStop

    /** Inside the hours the person asked to keep quiet. */
    data class Night(
        val untilMinute: Int,
    ) : CalmStop

    data class DailyLimit(
        val minutesToday: Int,
        val limitMinutes: Int,
    ) : CalmStop

    /** A stretch of feeds and video, on [sites], longest first. */
    data class CheckIn(
        val minutes: Int,
        val sites: List<LiveWebSite>,
    ) : CalmStop

    /** Only posts Crux hides are left in the feed. The way on to them, and no limit: it comes with every rule off too. */
    data object CaughtUp : CalmStop

    data class FeedEnd(
        val posts: Int,
    ) : CalmStop
}

/** False for the two cards at the end of a feed, which leave the last posts readable. */
internal val CalmStop.coversPage: Boolean
    get() =
        when (this) {
            is CalmStop.CaughtUp, is CalmStop.FeedEnd -> false
            is CalmStop.Pause, is CalmStop.Rest, is CalmStop.Night, is CalmStop.DailyLimit, is CalmStop.CheckIn -> true
        }

/** One look at the screen: which page is on it and what the person is doing there. */
internal data class CalmScene(
    val site: LiveWebSite,
    val kind: PageKind,
    /** This very page was opened from a link or a conversation, so it opens without a question at the door. */
    val fromLink: Boolean = false,
    /** The page says that only posts Crux hides are left. */
    val caughtUp: Boolean = false,
    /** In the middle of a story, or with a full-screen video or a sheet up. A new stop waits for its end. */
    val waiting: Boolean = false,
    /** A finger is on the page or has just left it. A stop in a feed waits for that; what stands before a feed does not. */
    val touching: Boolean = false,
    /** A keyboard is open. Writing is not scrolling: no stop comes and no time counts. */
    val typing: Boolean = false,
)

/** What is on the screen now, and over which site. */
internal data class CalmShowing(
    val site: LiveWebSite,
    val stop: CalmStop,
)
