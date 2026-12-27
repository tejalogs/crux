package org.crux.ui.screen.home

import android.os.SystemClock

/** What the app does when Instagram opens its page of nothing but Reels while Reels are off. */
internal enum class ReelsStep {
    /** Nothing: another page, Reels are on, or Crux has just turned back often enough. */
    Continue,

    /** Refuse the load. The person stays on the page they were on and nothing is loaded. */
    Stay,

    /** Go one step back in the page's own history. Nothing is loaded again. */
    GoBack,

    /** Open the feed, because there is no page to go back to. */
    OpenFeed,
    ;

    /** Whether to say "Reels are off." with the button that shows them for ten minutes. */
    val showsNote: Boolean
        get() = this != Continue
}

private const val MAX_TURNS = 2
private const val TURNS_WINDOW_MS = 10_000L

/** One page can report itself twice while the step back is still under way. */
private const val TURN_UNDER_WAY_MS = 1_000L

/**
 * Decides, for one page, whether to turn back from Instagram's bare Reels page. It never turns back
 * more than twice in ten seconds: if Instagram, or the person, insists, the page stays (and the
 * lock in the page script still holds it on one Reel), so there is never a loop of loads.
 */
internal class InstagramReelsGate(
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private var turns: List<Long> = emptyList()
    private var underWaySince: Long? = null

    /** For `shouldOverrideUrlLoading`: [url] is about to replace the page. [hasPage] is false on the first load. */
    fun onLoad(
        url: String?,
        tweaks: Set<SiteTweak>,
        hasPage: Boolean,
    ): ReelsStep = if (turnsBackFrom(url, tweaks)) turn(if (hasPage) ReelsStep.Stay else ReelsStep.OpenFeed) else ReelsStep.Continue

    /** For `doUpdateVisitedHistory`: the page now has the address [url], often without having loaded anything. */
    fun onVisited(
        url: String?,
        tweaks: Set<SiteTweak>,
        canGoBack: Boolean,
    ): ReelsStep {
        if (!turnsBackFrom(url, tweaks)) {
            underWaySince = null
            return ReelsStep.Continue
        }
        val now = nowMs()
        if (underWaySince?.let { now - it < TURN_UNDER_WAY_MS } == true) return ReelsStep.Continue
        val step = turn(if (canGoBack) ReelsStep.GoBack else ReelsStep.OpenFeed)
        underWaySince = now.takeIf { step != ReelsStep.Continue }
        return step
    }

    private fun turnsBackFrom(
        url: String?,
        tweaks: Set<SiteTweak>,
    ): Boolean = SiteTweak.InstagramReels in tweaks && isInstagramReelsPage(url)

    private fun turn(step: ReelsStep): ReelsStep {
        val now = nowMs()
        val recent = turns.filter { now - it < TURNS_WINDOW_MS }
        if (recent.size >= MAX_TURNS) {
            turns = recent
            return ReelsStep.Continue
        }
        turns = recent + now
        return step
    }
}
