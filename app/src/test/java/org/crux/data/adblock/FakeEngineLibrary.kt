package org.crux.data.adblock

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Stands in for the native library where a test is about our own code around it: an "engine" blocks
 * every address that holds one of its words, and a list file is a file of words. What was asked of
 * it is written down.
 */
internal class FakeEngineLibrary(
    override var ready: Boolean = true,
) : EngineLibrary {
    override val failure: String? get() = if (ready) null else "left out"

    private class Engine(
        val words: Set<String>,
        val broken: Boolean,
    )

    private val engines = ConcurrentHashMap<Long, Engine>()
    private val numbers = AtomicLong()

    val built = mutableListOf<List<Pair<String, Boolean>>>()
    val loaded = mutableListOf<String>()
    var refuseToBuild = false
    var refuseToSave = false
    var brokenFromNowOn = false
    var beforeCheck: () -> Unit = {}
    var beforeWork: () -> Unit = {}

    val living: Int get() = engines.size

    /** The length of the longest address it was asked about. */
    @Volatile
    var longestAddress = 0
        private set

    fun add(
        blocks: String,
        broken: Boolean = false,
    ): Long = numbers.incrementAndGet().also { engines[it] = Engine(setOf(blocks), broken) }

    override fun version() = "fake-1"

    override fun lastError() = "a made-up reason"

    override fun build(
        paths: Array<String>,
        trusted: BooleanArray,
        scriptlets: ByteArray,
    ): Long {
        built += paths.map { File(it).name }.zip(trusted.toList())
        beforeWork()
        if (refuseToBuild) return EngineLibrary.NONE
        val words = paths.flatMap { File(it).readLines() }.filterNot { it.startsWith("!") || it.isBlank() }.toSet()
        return numbers.incrementAndGet().also { engines[it] = Engine(words, brokenFromNowOn) }
    }

    override fun load(
        path: String,
        scriptlets: ByteArray,
    ): Long {
        loaded += File(path).name
        beforeWork()
        val lines = File(path).readLines()
        if (lines.firstOrNull() != HEADER) return EngineLibrary.NONE
        return numbers.incrementAndGet().also { engines[it] = Engine(lines.drop(1).toSet(), brokenFromNowOn) }
    }

    override fun save(
        number: Long,
        path: String,
    ): Boolean {
        if (refuseToSave) return false
        File(path).writeText((listOf(HEADER) + engines.getValue(number).words).joinToString("\n"))
        return true
    }

    override fun drop(number: Long) {
        engines.remove(number)
    }

    override fun check(
        number: Long,
        url: String,
        page: String,
        kinds: String,
        method: String,
    ): Int {
        beforeCheck()
        longestAddress = maxOf(longestAddress, url.length)
        val engine = engines[number] ?: return EngineLibrary.GONE
        if (engine.broken) return EngineLibrary.BROKEN
        return if (engine.words.any { it in url }) EngineLibrary.BLOCK else EngineLibrary.LET_THROUGH
    }

    override fun standIn(
        number: Long,
        url: String,
        page: String,
        kinds: String,
        method: String,
    ): String? {
        longestAddress = maxOf(longestAddress, url.length)
        return null
    }

    override fun cosmetics(
        number: Long,
        page: String,
    ): Array<String>? = engines[number]?.let { arrayOf(".fake{display:none!important}", "", ".kept\n.also", "") }

    override fun moreCss(
        number: Long,
        classes: String,
        ids: String,
        exceptions: String,
    ): String? = engines[number]?.let { "$classes|$ids|$exceptions" }

    private companion object {
        const val HEADER = "saved by the fake"
    }
}
