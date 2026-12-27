package org.crux.data.adblock

import java.util.concurrent.atomic.AtomicLong

/**
 * The engine at work. Several network threads ask it at once while a newer one takes its place, and
 * none of them waits for that: the library keeps an engine until the last question to it is answered,
 * and a question that comes a moment too late is put to the new one.
 */
internal class CurrentEngine(
    private val library: EngineLibrary,
    /** Called once for an engine that failed inside. It is no longer asked by then. */
    private val onBroken: () -> Unit = {},
) {
    private val number = AtomicLong(EngineLibrary.NONE)

    val present: Boolean get() = number.get() != EngineLibrary.NONE

    /** Puts [next] in place and lets the one before go. */
    fun replace(next: Long) {
        val before = number.getAndSet(next)
        if (before != EngineLibrary.NONE) library.drop(before)
    }

    /** Whether the lists stop [request], or null when there is no engine to ask. */
    fun blocks(request: PageRequest): Boolean? {
        repeat(ATTEMPTS) {
            val asked = number.get()
            if (asked == EngineLibrary.NONE) return null
            val answer = library.check(asked, request.engineAddress(), request.pageUrl, request.engineKinds(), request.engineMethod())
            // Replaced between the lines above: ask the new one.
            if (answer == EngineLibrary.GONE) return@repeat
            if (answer == EngineLibrary.BROKEN) giveUp(asked)
            // No answer is no reason to stop a request.
            return answer == EngineLibrary.BLOCK
        }
        return null
    }

    fun standIn(request: PageRequest): String? =
        ask { library.standIn(it, request.engineAddress(), request.pageUrl, request.engineKinds(), request.engineMethod()) }

    fun cosmetics(page: String): Array<String>? = ask { library.cosmetics(it, page) }

    fun moreCss(
        classes: Collection<String>,
        ids: Collection<String>,
        exceptions: Collection<String>,
    ): String? = ask { library.moreCss(it, classes.joinToString("\n"), ids.joinToString("\n"), exceptions.joinToString("\n")) }

    /** Puts [question] to the engine, and once more when that one was replaced meanwhile. */
    private fun <T : Any> ask(question: (Long) -> T?): T? {
        repeat(ATTEMPTS) {
            val asked = number.get()
            if (asked == EngineLibrary.NONE) return null
            question(asked)?.let { return it }
            if (number.get() == asked) return null
        }
        return null
    }

    /** Only the first of several threads that meet the same broken engine tells about it. */
    private fun giveUp(broken: Long) {
        if (!number.compareAndSet(broken, EngineLibrary.NONE)) return
        library.drop(broken)
        onBroken()
    }

    private companion object {
        /** Engines change every few days, so meeting a second change in one call means something is wrong. */
        const val ATTEMPTS = 3
    }
}

/** Far longer than any address a server accepts. */
private const val MAX_ADDRESS = 32_000

/**
 * As much of the address as the engine reads. It answers one request at a time and needs longer for
 * a longer address, so one of a million characters, which any page can make up, would hold up all
 * the others.
 */
private fun PageRequest.engineAddress(): String = url.take(MAX_ADDRESS)

/**
 * The likely kinds, one per line, as the engine reads them. A request can have two, since WebView
 * does not say what a request is for. The engine stops it when a rule fits either kind, unless an
 * exception fits either one too: exceptions are written after a page broke, and an advert that gets
 * through is a smaller fault than a broken page. (Rules marked `$important` still win.)
 */
internal fun PageRequest.engineKinds(): String = kinds.ifEmpty { listOf(RequestKind.Other) }.joinToString("\n") { it.engineName }

/** Beacons are always sent with POST. "" means unknown: then no rule for one method fits. */
internal fun PageRequest.engineMethod(): String = method.ifEmpty { if (RequestKind.Ping in kinds) "POST" else "" }
