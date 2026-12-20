package org.crux.ui.screen.home

/** What a tab does after its WebView renderer process is gone. */
internal enum class RendererRecoveryAction {
    /** Build the page again at once; the person keeps their place. */
    Rebuild,

    /** Stop and show a reload button: the page loads again only when the person taps it. */
    NeedsTap,
}

/**
 * Decides whether a dead renderer is rebuilt on its own or waits for a tap. One rebuild is fine
 * (usually Android reclaiming memory while Crux was in the background), but a page that keeps
 * killing the renderer must not reload itself over and over: on Instagram that looks like
 * automation, and no request to a site should leave without a tap. So a site gets at most one
 * automatic rebuild in [WINDOW_MS], whether the page crashed or the system reclaimed it, and the
 * person's Reload tap starts a fresh count (see [LiveWebPages.forgetRendererLoss]).
 */
internal object RendererRecovery {
    /**
     * Events older than this no longer count. Long on purpose: a page whose renderer runs out of
     * memory a minute or two after each load would otherwise reload itself all day.
     */
    const val WINDOW_MS = 30 * 60_000L

    /** This many losses inside [WINDOW_MS] need a tap; the first one rebuilds. */
    const val LOSS_LIMIT = 2

    /** [previousMs] with [nowMs] added and anything older than the window dropped; the input is left alone. */
    fun record(
        previousMs: List<Long>,
        nowMs: Long,
    ): List<Long> = (previousMs + nowMs).filter { nowMs - it in 0 until WINDOW_MS }

    /** [eventTimesMs] holds every recent event for the site, including the one at [nowMs]. */
    fun decide(
        eventTimesMs: List<Long>,
        nowMs: Long,
    ): RendererRecoveryAction {
        val recent = eventTimesMs.count { nowMs - it in 0 until WINDOW_MS }
        return if (recent >= LOSS_LIMIT) RendererRecoveryAction.NeedsTap else RendererRecoveryAction.Rebuild
    }
}
