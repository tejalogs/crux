package org.crux.data.adblock

/**
 * What the library built from `native/adblock` can do: Brave's ad-block engine, compiled from its
 * published source. An engine lives inside the library and is known here by its number. When a call
 * goes wrong in there it gives nothing (0, false, null) and never throws. An interface so that tests
 * can stand in for it.
 */
internal interface EngineLibrary {
    /** Whether the library is there. Loads it the first time, so ask on a background thread. */
    val ready: Boolean

    /** Why it is not there; null when it is, or was not needed yet. */
    val failure: String?

    /** The versions of the engine and of our own code around it. */
    fun version(): String?

    /** Why the last call on this thread gave nothing. Can be read once. */
    fun lastError(): String?

    /** Builds an engine from the list files; [trusted] marks uBlock Origin's own. */
    fun build(
        paths: Array<String>,
        trusted: BooleanArray,
        scriptlets: ByteArray,
    ): Long

    /** Reads an engine written by [save]. */
    fun load(
        path: String,
        scriptlets: ByteArray,
    ): Long

    fun save(
        number: Long,
        path: String,
    ): Boolean

    /** Lets an engine go, once the last question to it is answered. */
    fun drop(number: Long)

    /** One of [LET_THROUGH], [BLOCK], [GONE] and [BROKEN]. [kinds] holds one name per line. */
    fun check(
        number: Long,
        url: String,
        page: String,
        kinds: String,
        method: String,
    ): Int

    /** What the lists would answer a stopped request with, as a `data:` address, or null. */
    fun standIn(
        number: Long,
        url: String,
        page: String,
        kinds: String,
        method: String,
    ): String?

    /** CSS, script, exceptions (one per line), and "1" when general hiding is off for this page. */
    fun cosmetics(
        number: Long,
        page: String,
    ): Array<String>?

    /** CSS for names seen on the page. Every text holds one name per line. */
    fun moreCss(
        number: Long,
        classes: String,
        ids: String,
        exceptions: String,
    ): String?

    companion object {
        /** The number that is never an engine. */
        const val NONE = 0L

        // Answers of check, the same as in native/adblock/src/lib.rs.
        const val LET_THROUGH = 0
        const val BLOCK = 1

        /** There is no engine with this number any more: it was replaced a moment ago. */
        const val GONE = 2

        /** The engine failed inside and must not be asked again. */
        const val BROKEN = 3
    }
}

/**
 * The real library. Its functions are found by name (`Java_org_crux_data_adblock_AdblockNative_...`),
 * so neither this object nor they may be renamed, moved or made `internal`; `proguard-rules.pro`
 * keeps the shrinker from doing it.
 */
internal object AdblockNative : EngineLibrary {
    private const val LIBRARY = "cruxadblock"

    @Volatile
    private var loaded: Boolean? = null

    @Volatile
    override var failure: String? = null
        private set

    override val ready: Boolean
        get() = loaded ?: open { System.loadLibrary(LIBRARY) }

    /**
     * Loads the library with [load] unless it is there already. A build without it stays without:
     * that is a normal state (a developer's own build has no Android compiler for it), so it is
     * remembered instead of tried on every page. Tests load the one built for this computer.
     */
    fun open(load: () -> Unit): Boolean =
        synchronized(this) {
            if (loaded == true) return true
            val problem =
                runCatching {
                    load()
                    checkNotNull(version()) { "the library does not answer" }
                }.exceptionOrNull()
            failure = problem?.toString()
            loaded = problem == null
            problem == null
        }

    external override fun version(): String?

    external override fun lastError(): String?

    external override fun build(
        paths: Array<String>,
        trusted: BooleanArray,
        scriptlets: ByteArray,
    ): Long

    external override fun load(
        path: String,
        scriptlets: ByteArray,
    ): Long

    external override fun save(
        number: Long,
        path: String,
    ): Boolean

    external override fun drop(number: Long)

    external override fun check(
        number: Long,
        url: String,
        page: String,
        kinds: String,
        method: String,
    ): Int

    external override fun standIn(
        number: Long,
        url: String,
        page: String,
        kinds: String,
        method: String,
    ): String?

    external override fun cosmetics(
        number: Long,
        page: String,
    ): Array<String>?

    external override fun moreCss(
        number: Long,
        classes: String,
        ids: String,
        exceptions: String,
    ): String?
}
