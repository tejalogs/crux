package org.crux.ui.screen.browser

import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.crux.data.adblock.PageBlocker
import org.crux.data.adblock.PageCosmetics

/** A web page as far as the style code needs one. Main thread only. */
internal interface ScriptablePage {
    /** Runs [script] in the page that is showing; [onResult] gets what it returned, as JSON. */
    fun run(
        script: String,
        onResult: (String?) -> Unit = {},
    )

    /** Runs [script] before the page's own in every page from [origin]. Returns what undoes that, or null if it cannot. */
    fun runAtStart(
        origin: String,
        script: String,
    ): (() -> Unit)?
}

/**
 * Hides what the lists name on the pages of one browser page: from the start where that can be
 * arranged, otherwise as soon as the page has begun, and a few times later for what the page adds.
 * It looks only a limited number of times, less and less often, and stops with its [scope].
 * Whatever fails, the page simply shows.
 */
internal class PageStyler(
    private val page: ScriptablePage,
    private val blocker: PageBlocker,
    /** Whether ads are to be hidden on an address at all. */
    private val hidesOn: (String) -> Boolean,
    /** Stopped frames and pictures, whose empty places are folded up. */
    private val empties: () -> Collection<String>,
    private val onPasswordField: (Boolean) -> Unit,
    /** Runs on the main thread and ends with the browser page. */
    private val scope: CoroutineScope,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    private class AtStart(
        val origin: String,
        val rules: PageCosmetics,
        val undo: List<() -> Unit>,
    )

    /** What is arranged for the start of a page, for the last few sites, so going back finds it too. */
    private var arranged: List<AtStart> = emptyList()
    private var watching: Job? = null
    private val nudges = Channel<Unit>(Channel.CONFLATED)

    /** Has the lists' rules for [url] in place before its page starts, if there is time. Any thread. */
    fun prepare(url: String): Job = scope.launch { arrange(url, rulesFor(url)) }

    /**
     * [prepare] for a page that is about to be asked for, on the main thread: once that has begun,
     * a new page may not see rules added to it. The lists answer in a few milliseconds; if they are
     * slow for once, the page is not kept waiting and gets its rules a little later.
     */
    fun prepareAtOnce(url: String) {
        // Asked in a job of its own, because a wait around the question itself would not end before the answer.
        val answer = scope.async(background) { rulesFor(url) }
        val rules = runBlocking { withTimeoutOrNull(MAIN_WAIT_MS) { answer.await() } }
        if (rules == null) scope.launch { arrange(url, answer.await()) } else arrange(url, rules)
    }

    /**
     * [prepare], and waits a moment for it. For the request that fetches a page: that takes longer
     * than this in any case, and rules that come late would let an ad flash up. Never on the main thread.
     */
    fun prepareAndWait(url: String) {
        val prepared = prepare(url)
        runBlocking { withTimeoutOrNull(NETWORK_WAIT_MS) { prepared.join() } }
    }

    /** The page at [url] has begun. */
    fun pageStarted(url: String) {
        watching?.cancel()
        onPasswordField(false)
        if (!hidesOn(url)) return
        watching =
            scope.launch {
                val rules = rulesFor(url)
                // For a page that was quicker than its rules. When they were in time this changes nothing.
                if (rules.css.isNotEmpty()) page.run(PageStyleScripts.addStyle(rules.css))
                if (rules.script.isNotEmpty()) page.run(PageStyleScripts.runOnce(rules.script))
                Watch(rules).run()
            }
    }

    /** The page was shown, finished loading, or was scrolled or touched: worth a look once it is quiet. */
    fun nudge() {
        nudges.trySend(Unit)
    }

    private suspend fun rulesFor(url: String): PageCosmetics =
        if (hidesOn(url)) withContext(background) { blocker.cosmetics(url) } else PageCosmetics.None

    private fun arrange(
        url: String,
        rules: PageCosmetics,
    ) {
        val origin = originOf(url) ?: return
        val old = arranged.firstOrNull { it.origin == origin }
        if (old?.rules == rules) return
        val undo =
            listOfNotNull(
                rules.css.takeIf { it.isNotEmpty() }?.let { page.runAtStart(origin, PageStyleScripts.addStyle(it)) },
                rules.script.takeIf { it.isNotEmpty() }?.let { page.runAtStart(origin, PageStyleScripts.runOnce(it)) },
            )
        val next = arranged - setOfNotNull(old) + AtStart(origin, rules, undo)
        val dropped = listOfNotNull(old) + next.dropLast(MAX_ARRANGED)
        arranged = next.takeLast(MAX_ARRANGED)
        dropped.forEach { gone -> gone.undo.forEach { it() } }
    }

    /** Looks at one page now and then, and asks the lists' general rules about names it has not seen yet. */
    private inner class Watch(
        private val rules: PageCosmetics,
    ) {
        private var elements = 0
        private var knownClasses: Set<String> = emptySet()
        private var knownIds: Set<String> = emptySet()

        suspend fun run() {
            repeat(MAX_LOOKS) { turn ->
                waitForTurn(turn)
                look()
            }
        }

        private suspend fun waitForTurn(turn: Int) {
            val pause = QUIET_LOOKS_MS.getOrNull(turn)
            if (pause == null) nudges.receive() else withTimeoutOrNull(pause) { nudges.receive() } ?: return
            // Something is moving. Look once it has settled.
            while (withTimeoutOrNull(SETTLE_MS) { nudges.receive() } != null) Unit
        }

        private suspend fun look() {
            val stopped = empties().toList().takeLast(MAX_EMPTIES)
            val look = PageStyleScripts.parseLook(ask(PageStyleScripts.look(elements, stopped))) ?: return
            elements = look.elements
            onPasswordField(look.asksForPassword)
            if (rules.skipGeneral || knownClasses.size + knownIds.size > MAX_KNOWN) return
            val classes = look.classes.filterNot(knownClasses::contains)
            val ids = look.ids.filterNot(knownIds::contains)
            if (classes.isEmpty() && ids.isEmpty()) return
            knownClasses = knownClasses + classes
            knownIds = knownIds + ids
            val css = withContext(background) { blocker.moreCss(classes, ids, rules.exceptions) }
            if (css.isNotBlank()) page.run(PageStyleScripts.addStyle(css))
        }

        /** A page that is paused or stuck never answers, so this waits only so long. */
        private suspend fun ask(script: String): String? =
            withTimeoutOrNull(ANSWER_MS) {
                suspendCancellableCoroutine { waiting -> page.run(script) { if (waiting.isActive) waiting.resume(it) } }
            }
    }

    private companion object {
        const val MAIN_WAIT_MS = 40L
        const val NETWORK_WAIT_MS = 200L
        const val SETTLE_MS = 400L
        const val ANSWER_MS = 5_000L

        /** Pauses before the looks a page gets without being touched. After these only a [nudge] brings one. */
        val QUIET_LOOKS_MS = listOf(1_000L, 1_200L, 3_000L, 6_000L, 12_000L, 24_000L)
        const val MAX_LOOKS = 60
        const val MAX_KNOWN = 20_000
        const val MAX_EMPTIES = 200
        const val MAX_ARRANGED = 8
    }
}
