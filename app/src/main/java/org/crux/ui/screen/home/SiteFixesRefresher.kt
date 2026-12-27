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
 * - Not before onboarding is done: a fresh install contacts no fix or list host until the tour
 *   (which shows the Get site fixes switch) is finished. MainActivity reports that via [setAllowed].
 */
internal object SiteFixesRefresher {
    private const val PROBLEM_GAP_MS: Long = 30L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastProblemAtMs = 0L

    @Volatile private var allowed = false

    /** False until setup is done: nothing may be fetched for the rules or lists before that. */
    val isAllowed: Boolean get() = allowed

    /**
     * Onboarding finished, or this person finished it before (a replayed tour clears only
     * onboardingCompleted; liveWebTabsMigrated is set only once onboarding was completed).
     */
    internal fun mayStart(
        onboardingCompleted: Boolean,
        liveWebTabsMigrated: Boolean,
    ): Boolean = onboardingCompleted || liveWebTabsMigrated

    /** Whether looking for fixes may start yet; false until onboarding is done. */
    fun setAllowed(value: Boolean) {
        allowed = value
    }

    /** The app came to the front: look for fixes (each updater's own gate decides). */
    fun onAppStarted(context: Context) {
        if (!allowed) return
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
        if (!allowed) return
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
