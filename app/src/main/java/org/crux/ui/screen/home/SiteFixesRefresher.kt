package org.crux.ui.screen.home

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * When site fixes are looked for and when new ones take effect, after the check at app start.
 *
 * - Looked for: whenever the app comes to the front, and when a page reports a problem (an ad got
 *   past the data filter, or a switch was paused). Each updater keeps its own two-hour gate, so this
 *   is a few small requests a day to Crux's site and the list hosts, never to the five sites.
 * - Take effect: new rules rebuild open pages, so they apply only at the next start. Coming back to
 *   the app is no safe moment: the screen may only have been off, or a photo picker, call or
 *   browser tab in front, with a half-written post on the page.
 */
internal object SiteFixesRefresher {
    private const val PROBLEM_GAP_MS: Long = 30L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastProblemAtMs = 0L

    /** The app came to the front: look for fixes (each updater's own gate decides). */
    fun onAppStarted(context: Context) {
        check(context.applicationContext)
    }

    /**
     * A page saw something the rules missed. Looks for fixes now, at most once per half hour; they
     * still wait for the next start or return to apply.
     */
    fun onProblemSeen(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (!shouldCheckForProblem(lastProblemAtMs, nowMs)) return
        lastProblemAtMs = nowMs
        check(context.applicationContext)
    }

    internal fun shouldCheckForProblem(
        lastProblemAtMs: Long,
        nowMs: Long,
    ): Boolean = lastProblemAtMs <= 0L || nowMs < lastProblemAtMs || nowMs - lastProblemAtMs >= PROBLEM_GAP_MS

    private fun check(context: Context) {
        scope.launch {
            SiteRulesUpdater.refresh(context)
            CommunityListsUpdater.refresh(context)
        }
    }
}
