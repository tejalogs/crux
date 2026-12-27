package org.crux.data.adblock

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.crux.update.isClockMovedBack
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/** What a download costs the person right now. */
internal enum class NetworkCost {
    /** Nothing by the megabyte, as Wi-Fi mostly. */
    Free,

    /** Mobile data or a hotspot. */
    Metered,

    /** Mobile data with Android's Data Saver on: only what the person asks for. */
    Saving,
}

/** What the keeper has to know about the phone and the app. Made up in tests. */
internal class Surroundings(
    val appVersion: Int,
    /** Countries the phone seems to be in. */
    val regions: () -> Set<String>,
    val network: () -> NetworkCost,
    /** Whether the person lets Crux fetch public lists by itself ("Get site fixes"). */
    val mayFetch: () -> Boolean,
    /** uBlock Origin's scriptlets as `EngineScriptlets` writes them. */
    val scriptlets: () -> ByteArray,
    val titleOf: (BrowserList) -> String,
    val log: (String) -> Unit = {},
    val now: () -> Long = System::currentTimeMillis,
)

/**
 * Keeps an engine at work in Crux's own browser: puts the saved one in place, builds a new one when
 * the lists changed, and fetches the lists every few days while the browser is in use. One thing at
 * a time, always on a background thread. Whatever fails, the engine at work stays, and without one
 * the built-in host list does ([AdblockPageBlocker]).
 */
internal class EngineKeeper(
    private val library: EngineLibrary,
    private val store: ListStore,
    private val fetcher: ListFetcher,
    private val scope: CoroutineScope,
    private val around: Surroundings,
) {
    val engine = CurrentEngine(library, onBroken = ::startAgain)

    private val state = MutableStateFlow(BlockerStatus(BlockerKind.HostList))
    val status: StateFlow<BlockerStatus> = state.asStateFlow()

    /** Guards everything below: one load, build or fetch at a time. */
    private val work = Mutex()
    private var keyAtWork: String? = null
    private var listsAtWork: List<BrowserList> = emptyList()
    private var newStarts = 0

    private val lookedAtMs = AtomicLong(0L)

    /** Puts the saved engine in place, or builds one from the saved lists. Fetches nothing. */
    suspend fun prepare() = work.withLock { tellingAfterwards { putInPlace() } }

    /**
     * The browser is at work, said on every request: now and then this looks, on another thread,
     * whether the lists want refreshing. Nothing is ever fetched for someone who does not use the
     * browser.
     */
    fun used() {
        val now = around.now()
        val last = lookedAtMs.get()
        if (last != 0L && now - last in 0 until LOOK_EVERY_MS) return
        if (lookedAtMs.compareAndSet(last, now)) scope.launch { refresh(byHand = false) }
    }

    /**
     * Fetches the lists that are due and builds a new engine when any changed. By itself only while the
     * person lets it, and sparingly on mobile data; [byHand], when they ask, every list, on any network.
     * True when the engine is at work and the lists it cannot do without are current.
     */
    suspend fun refresh(byHand: Boolean): Boolean =
        work.withLock {
            // Without the library nothing could read the lists, so nothing is fetched either.
            if (!library.ready) {
                around.log("this build has no engine: ${library.failure}")
                state.value = withoutEngine()
                return@withLock false
            }
            val due = if (byHand) wanted() else dueByItself()
            tellingAfterwards {
                if (due.isNotEmpty()) {
                    tellUpdating()
                    fetchAll(due)
                }
                putInPlace(byHand)
            }
            engine.present && wanted().filter { it.needed }.all { store.failedAtMs(it) == 0L }
        }

    private fun wanted(): List<BrowserList> = BrowserList.forRegions(around.regions())

    /**
     * What Crux fetches without being asked. On mobile data that is a list the phone never had, because
     * without the lists there is no engine, and one that has grown old.
     */
    private fun dueByItself(): List<BrowserList> {
        if (!around.mayFetch()) return emptyList()
        val refreshAfterMs =
            when (around.network()) {
                NetworkCost.Free -> REFRESH_AFTER_MS
                NetworkCost.Metered -> REFRESH_ON_MOBILE_DATA_AFTER_MS
                NetworkCost.Saving -> return emptyList()
            }
        val now = around.now()
        return wanted().filter { isListDue(store.confirmedAtMs(it), store.failedAtMs(it), now, refreshAfterMs) }
    }

    /**
     * Fetches [lists] one after the other. A host that cannot be reached is not asked for its other
     * lists as well: on a network that swallows everything each of them would wait out the same
     * time-outs, and "updating" would stay on for many minutes.
     */
    private fun fetchAll(lists: List<BrowserList>) {
        val unreachable = HashSet<String>()
        for (list in lists) {
            val host = hostIn(list.url)
            if (host !in unreachable) {
                val problem = problemWith(list) ?: continue
                around.log("${list.id} was not fetched: $problem")
                if (problem is HostUnreachable) unreachable += host
            }
            // The last good copy stays in use, and only the lists that failed are tried again in a while.
            store.markFailed(list, around.now())
        }
    }

    /** Fetches [list]; what went wrong, or null. */
    private fun problemWith(list: BrowserList): Exception? =
        try {
            fetcher.fetch(list)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            e
        }

    private fun tellUpdating() = state.update { it.copy(updating = true) }

    /** Says in one go what is at work and that nothing is under way any more, however [work] ends. */
    private inline fun tellingAfterwards(work: () -> Unit) {
        try {
            work()
        } finally {
            state.value =
                if (engine.present) {
                    val oldest = listsAtWork.filter { it.needed }.minOfOrNull(store::confirmedAtMs)
                    BlockerStatus(BlockerKind.Brave, oldest, listsAtWork.map(around.titleOf))
                } else {
                    withoutEngine()
                }
        }
    }

    /** The library's failure is only known once somebody needed it, and asking for it here would load it. */
    private fun withoutEngine() = BlockerStatus(BlockerKind.HostList, engineMissing = library.failure != null)

    /** Makes sure the engine at work is the one for the lists as they are saved now. */
    private fun putInPlace(byHand: Boolean = false) {
        val lists = wanted().filter(store::has)
        if (!lists.containsAll(BrowserList.entries.filter { it.needed })) return
        // Asked last, so someone who never used the browser never has the library loaded.
        if (!library.ready) return around.log("this build has no engine: ${library.failure}")
        try {
            val key = engineKey(library.version().orEmpty(), around.appVersion, lists.map { it to store.file(it) })
            if (byHand || key != keyAtWork) newStarts = 0
            if (key != keyAtWork || (!engine.present && newStarts <= MAX_NEW_STARTS)) change(key, lists, byHand)
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            around.log("the engine was not changed: $e")
        }
    }

    private fun change(
        key: String,
        lists: List<BrowserList>,
        byHand: Boolean,
    ) {
        if (byHand) store.end()
        val unfinished = store.begin(key)
        if (unfinished >= MAX_UNFINISHED) {
            around.log("the engine for these lists took the app down $unfinished times and is left alone")
            return
        }
        try {
            val saved = store.savedEngine(key)
            // The first suspect after an unfinished start is the saved file, so then it is built anew.
            if (unfinished > 0) saved.delete()
            val number = loadSaved(saved) ?: build(lists, saved) ?: return
            engine.replace(number)
            keyAtWork = key
            listsAtWork = lists
            store.deleteEnginesBut(key)
        } finally {
            // Whatever went wrong up to here, the app is still there.
            store.end()
        }
    }

    private fun loadSaved(file: File): Long? {
        if (!file.isFile) return null
        val number = library.load(file.path, around.scriptlets())
        if (number != EngineLibrary.NONE) return number
        around.log("the saved engine was not read, so it is built anew: ${library.lastError()}")
        file.delete()
        return null
    }

    private fun build(
        lists: List<BrowserList>,
        saveTo: File,
    ): Long? {
        tellUpdating()
        val number =
            library.build(
                paths = lists.map { store.file(it).path }.toTypedArray(),
                trusted = lists.map { it.trusted }.toBooleanArray(),
                scriptlets = around.scriptlets(),
            )
        if (number == EngineLibrary.NONE) {
            around.log("the engine was not built: ${library.lastError()}")
            return null
        }
        // Without the saved copy the next start builds again, which is slower but works.
        if (!library.save(number, saveTo.path)) around.log("the engine was not saved: ${library.lastError()}")
        return number
    }

    /**
     * The engine failed inside and was let go; the host list is at work until a fresh one is there.
     * If that keeps happening something about these lists or pages does it, and the host list stays
     * until the lists change, the person asks or the app starts again. Called on a network thread.
     */
    private fun startAgain() {
        state.update { BlockerStatus(BlockerKind.HostList, updating = it.updating) }
        scope.launch {
            work.withLock {
                newStarts++
                around.log("the engine failed inside (time $newStarts)")
                tellingAfterwards { putInPlace() }
            }
        }
    }

    private companion object {
        const val LOOK_EVERY_MS = 30L * 60 * 1000
        const val MAX_NEW_STARTS = 3
        const val MAX_UNFINISHED = 3
    }
}

/**
 * Whether a list should be fetched: when the phone has none, or some days after it was last known to
 * be current. A try that failed changes nothing about that, except that the next one waits an hour. The publishers ask for at most every five to seven days for the large
 * lists; fixes for broken pages should not wait that long.
 */
internal fun isListDue(
    confirmedAtMs: Long,
    failedAtMs: Long,
    nowMs: Long,
    refreshAfterMs: Long = REFRESH_AFTER_MS,
): Boolean {
    if (failedAtMs > 0L && nowMs - failedAtMs in 0 until RETRY_AFTER_MS) return false
    if (confirmedAtMs <= 0L) return true
    return nowMs - confirmedAtMs >= refreshAfterMs || isClockMovedBack(confirmedAtMs, nowMs, refreshAfterMs)
}

private const val REFRESH_AFTER_MS = 3L * 24 * 60 * 60 * 1000
private const val REFRESH_ON_MOBILE_DATA_AFTER_MS = 14L * 24 * 60 * 60 * 1000
private const val RETRY_AFTER_MS = 60L * 60 * 1000
