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
 * automation, and no request to a site should leave without a tap.
 */
internal object RendererRecovery {
    /** Events older than this no longer count toward a loop. */
    const val WINDOW_MS = 60_000L

    /** A real crash this many times inside [WINDOW_MS] needs a tap. */
    const val CRASH_LIMIT = 2

    /** The system reclaiming memory is not the page's fault, so it gets one more try. */
    const val SYSTEM_KILL_LIMIT = 3

    /** [previousMs] with [nowMs] added and anything older than the window dropped; the input is left alone. */
    fun record(
        previousMs: List<Long>,
        nowMs: Long,
    ): List<Long> = (previousMs + nowMs).filter { nowMs - it in 0 until WINDOW_MS }

    /**
     * [eventTimesMs] holds every recent event for the site, including the one at [nowMs].
     * [didCrash] is false when the system killed the renderer.
     */
    fun decide(
        eventTimesMs: List<Long>,
        nowMs: Long,
        didCrash: Boolean,
    ): RendererRecoveryAction {
        val recent = eventTimesMs.count { nowMs - it in 0 until WINDOW_MS }
        val limit = if (didCrash) CRASH_LIMIT else SYSTEM_KILL_LIMIT
        return if (recent >= limit) RendererRecoveryAction.NeedsTap else RendererRecoveryAction.Rebuild
    }
}
