package org.crux.ui.screen.home

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** How long "Show everything" and "Show Reels" last. */
internal const val SHOW_FOR_NOW_MINUTES = 10

/** What the person asked to see on one site for a few minutes. */
internal data class ShownForNow(
    /** When the time is up, on the clock that keeps counting while the phone sleeps. */
    val untilMs: Long,
    /** Only these switches rest; null shows the whole site as it is, ads included. */
    val tweaks: Set<SiteTweak>? = null,
    /**
     * Asked for, but the page still hides: it could not be built anew yet, see [LetChangesIn]. The
     * minutes start when it is.
     */
    val waits: Boolean = false,
)

/** Whether a page built with this shows what [shown] says. */
internal fun LiveWebConfig.shows(shown: ShownForNow): Boolean = if (shown.tweaks == null) tweaks.isEmpty() else tweaks.none { it in shown.tweaks }

/**
 * "Show everything for 10 minutes", and the same for one switch such as Reels. In memory only, so a
 * new start of the app always hides again. When the time is up nothing happens under the person's
 * finger: the site's tab calls [endIfDue] the next time it is left or opened, never in the middle of
 * reading.
 */
internal object ShowForNow {
    private val shown = MutableStateFlow<Map<LiveWebSite, ShownForNow>>(emptyMap())

    val state: StateFlow<Map<LiveWebSite, ShownForNow>> = shown.asStateFlow()

    fun on(site: LiveWebSite): ShownForNow? = shown.value[site]

    /**
     * Starts the minutes for [site]. With [waits] the person asked for it on a page that has to be
     * built anew first: the minutes start again with [begin], and if that never comes, the wish ends
     * with them. [nowMs] is SystemClock.elapsedRealtime().
     */
    fun start(
        site: LiveWebSite,
        nowMs: Long,
        tweaks: Set<SiteTweak>? = null,
        minutes: Int = SHOW_FOR_NOW_MINUTES,
        waits: Boolean = false,
    ) {
        shown.update { all ->
            val running = all[site]?.takeIf { nowMs < it.untilMs }
            // What is already shown stays shown: asking for suggestions must not hide Reels again.
            val together = if (running == null || tweaks == null) tweaks else running.tweaks?.plus(tweaks)
            all + (site to ShownForNow(nowMs + minutes * 60_000L, together, waits))
        }
    }

    /** The page in front shows now what was asked for, so its minutes start. */
    fun begin(
        site: LiveWebSite,
        nowMs: Long,
    ) {
        shown.update { all ->
            val asked = all[site]?.takeIf { it.waits } ?: return@update all
            all + (site to asked.copy(untilMs = nowMs + SHOW_FOR_NOW_MINUTES * 60_000L, waits = false))
        }
    }

    fun end(site: LiveWebSite) {
        shown.update { it - site }
    }

    /** Hides again when the minutes are over. True when something changed. */
    fun endIfDue(
        site: LiveWebSite,
        nowMs: Long,
    ): Boolean {
        val current = shown.value[site] ?: return false
        if (nowMs < current.untilMs) return false
        end(site)
        return true
    }

    internal fun reset() {
        shown.value = emptyMap()
    }
}
