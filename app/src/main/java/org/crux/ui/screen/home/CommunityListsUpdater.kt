package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import androidx.core.content.edit
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.crux.update.isClockMovedBack

/**
 * The public lists read for the five sites: four that Brave turns on by default (uBlock Origin's
 * filters and quick fixes, EasyList, Brave's own list; uBlock Origin turns on the first three too),
 * tested on these sites every day. Taken whole, annoyance and AdGuard lists did harm on signed-in
 * accounts: they lifted Reddit's 18+ gate, collapsed X's timeline cells, hid an Instagram style class and
 * wrote site storage (December 2026 review). Three small AdGuard ones now come through Crux's mirror,
 * line by line under the person's own switches (see [SwitchedList]). Social-widget lists are left out on
 * purpose: on a social site they hide the site's own Share button. Privacy lists are left out too: X
 * held back the For you feed when one of them blocked a message to it. The lists are fetched from their
 * publishers and never shipped inside the app.
 *
 * [trusted] is uBlock Origin's own rule: only its own lists may use the scriptlets it keeps for
 * trusted sources. A list is fetched again only after [everyHours]. The large ones ([wifiOnly],
 * 0.5 to 0.8 MB compressed) wait for a network that is not metered; uBlock Origin's quick fixes, where
 * urgent site fixes land first, and Brave's list are small enough for mobile data.
 */
internal enum class CommunityList(
    val id: String,
    val url: String,
    val trusted: Boolean,
    val everyHours: Int,
    val wifiOnly: Boolean,
    /** Fewer lines than this is an error page or a truncated file, not this list. */
    val minLines: Int = 500,
) {
    UboQuickFixes(
        "ubo-quick-fixes",
        "https://ublockorigin.github.io/uAssetsCDN/filters/quick-fixes.min.txt",
        trusted = true,
        everyHours = 12,
        wifiOnly = false,
        minLines = 50,
    ),
    UboFilters(
        "ubo-filters",
        "https://ublockorigin.github.io/uAssetsCDN/filters/filters.min.txt",
        trusted = true,
        everyHours = 24,
        wifiOnly = true,
    ),
    BraveFirstParty(
        "brave-firstparty",
        "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-firstparty.txt",
        trusted = false,
        everyHours = 24,
        wifiOnly = false,
    ),
    EasyList(
        "easylist",
        "https://ublockorigin.github.io/uAssetsCDN/thirdparties/easylist.txt",
        trusted = false,
        everyHours = 72,
        wifiOnly = true,
    ),
}

/** Ids of lists an older Crux fetched (uBlock annoyances, AdGuard Base and Annoyances); their files are deleted. */
private val RETIRED_LIST_IDS = listOf("ubo-annoyances", "adguard-base", "adguard-annoyances")

/**
 * True when [list] should be fetched now. Turning the switch on ([force]) fetches every list once,
 * whatever the network; after that each waits its own interval, and a large one an unmetered network.
 */
internal fun isListDue(
    list: CommunityList,
    fetchedAtMs: Long,
    nowMs: Long,
    metered: Boolean,
    force: Boolean,
    mirrorFresh: Boolean = false,
): Boolean {
    if (force) return true
    if (list.wifiOnly && metered) return false
    if (fetchedAtMs <= 0L || fetchedAtMs > nowMs) return true
    // While Crux's mirror is current it carries these lists' lines, so the full files are only a
    // weekly backstop.
    val hours = if (mirrorFresh) maxOf(list.everyHours, BACKSTOP_HOURS) else list.everyHours
    return nowMs - fetchedAtMs >= hours * 60L * 60L * 1000L
}

/** How often a list is fetched whole while [ListMirror] is current. */
private const val BACKSTOP_HOURS = 7 * 24

/** Whether a large list is due but was left for an unmetered network. */
internal fun listsWaitingForWifi(
    metered: Boolean,
    nowMs: Long,
    mirrorFresh: Boolean = false,
    fetchedAtMs: (CommunityList) -> Long,
): Boolean =
    metered &&
        CommunityList.entries.any {
            it.wifiOnly && isListDue(it, fetchedAtMs(it), nowMs, metered = false, force = false, mirrorFresh = mirrorFresh)
        }

/**
 * Crux's mirror of the four lists, and the only way the three of [SwitchedList] come: only their lines
 * for the five sites, rebuilt by Crux's website build several times a day (tools/list-mirror). A few
 * kilobytes instead of about 1.4 MB, so it is
 * checked on any network, and a fix uBlock Origin, Brave or EasyList publish reaches the app within
 * hours. Its lines are read like Crux's own file: they may hide things and run only
 * [OWN_FILE_SCRIPTLETS]. When it is missing or stale, the lists are read directly as before.
 */
internal object ListMirror {
    const val URL = "https://tejalogs.github.io/crux/rules/list-lines.txt"
    const val ID = "crux-mirror"
    private const val GENERATED_PREFIX = "! Generated-At:"
    private const val FRESH_FOR_MS = 48L * 60L * 60L * 1000L
    private const val CLOCK_SLACK_MS = 60L * 60L * 1000L
    const val MIN_LINES = 20

    /** When the mirror was built, from its header, in milliseconds; 0 when it has no valid stamp. */
    fun generatedAtMs(lines: List<String>): Long =
        lines
            .asSequence()
            .take(HEADER_LINES)
            .firstOrNull { it.startsWith(GENERATED_PREFIX) }
            ?.removePrefix(GENERATED_PREFIX)
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { it in 1..MAX_EPOCH_SECONDS }
            ?.times(1000L) ?: 0L

    /** Built within the last two days (a clock a little behind the server's is allowed). */
    fun isFresh(
        generatedAtMs: Long,
        nowMs: Long,
    ): Boolean = generatedAtMs > 0L && generatedAtMs <= nowMs + CLOCK_SLACK_MS && nowMs - generatedAtMs <= FRESH_FOR_MS

    private const val HEADER_LINES = 20
    private const val MAX_EPOCH_SECONDS = 99_999_999_999L
}

private const val PREFS_NAME = "crux_community_lists"
private const val KEY_LAST_CHECKED_AT_MS = "last_checked_at_ms"
private const val KEY_ETAG_PREFIX = "etag_"
private const val KEY_FETCHED_AT_PREFIX = "fetched_at_"
private const val DIRECTORY = "community_lists"

private fun listsDirectory(context: Context): File = File(context.applicationContext.filesDir, DIRECTORY)

private fun listFile(
    context: Context,
    list: CommunityList,
): File = File(listsDirectory(context), "${list.id}.txt")

private fun mirrorFile(context: Context): File = File(listsDirectory(context), "${ListMirror.ID}.txt")

/** The saved mirror's lines when it is current, else null. */
private fun freshMirrorLines(
    context: Context,
    nowMs: Long,
): List<String>? {
    val lines = runCatching { mirrorFile(context).takeIf { it.isFile }?.readLines() }.getOrNull() ?: return null
    return lines.takeIf { ListMirror.isFresh(ListMirror.generatedAtMs(it), nowMs) }
}

private fun preferences(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

/**
 * The list rules in force, by site: the public lists' and Crux's own published lines
 * ([SiteRulesOverlay.listRules]), read together so an exception in either applies to both.
 * Empty while "Get site fixes" is off.
 */
internal object CommunityRulesStore {
    private val state = MutableStateFlow<Map<LiveWebSite, CommunityRules>>(emptyMap())

    val rules: StateFlow<Map<LiveWebSite, CommunityRules>> = state.asStateFlow()

    private var listSources: List<ListLines> = emptyList()
    private var ownLines: List<String> = emptyList()

    /**
     * Reads the saved lines, if any. Only this app's own filtered copies, so it is quick. Never
     * throws: if the saved lines cannot be turned into rules, they are deleted and forgotten, so a
     * bad line can never crash the app on every launch.
     */
    fun load(
        context: Context,
        build: (List<ListLines>, ScriptletCatalog?) -> Map<LiveWebSite, CommunityRules> = ::rulesBySite,
    ) {
        if (!SiteRulesPrefs.get(context).enabled.value) return
        runCatching { loadSaved(context, build) }.onFailure { recoverFromBadLists(context, it) }
    }

    private fun loadSaved(
        context: Context,
        build: (List<ListLines>, ScriptletCatalog?) -> Map<LiveWebSite, CommunityRules>,
    ) {
        val mirror = freshMirrorLines(context, System.currentTimeMillis())
        val sources =
            if (mirror != null) {
                listOf(ListLines(mirror, trusted = false, ownFile = true))
            } else {
                CommunityList.entries.map { list ->
                    val lines = runCatching { listFile(context, list).takeIf { it.isFile }?.readLines() }.getOrNull().orEmpty()
                    ListLines(lines, list.trusted)
                }
            }
        synchronized(this) {
            listSources = sources
            rebuild(build)
        }
    }

    /** Deletes the saved lists and their stamps, so the next scheduled refresh downloads them again. */
    private fun recoverFromBadLists(
        context: Context,
        error: Throwable,
    ) {
        logRecovery("block lists", error)
        synchronized(this) {
            listSources = emptyList()
            state.value = emptyMap()
        }
        runCatching { listsDirectory(context).listFiles()?.forEach { it.delete() } }
        preferences(context).edit { clear() }
    }

    /** Crux's own published lines changed; they never count as a trusted list. */
    fun setOwnLines(lines: List<String>) {
        synchronized(this) {
            if (lines == ownLines) return
            ownLines = lines
            rebuild()
        }
    }

    /** Forgets the public lists' lines, as when the person turns the lists off. */
    fun clearLists() {
        synchronized(this) {
            listSources = emptyList()
            rebuild()
        }
    }

    private fun rebuild(
        build: (List<ListLines>, ScriptletCatalog?) -> Map<LiveWebSite, CommunityRules> = ::rulesBySite,
    ) {
        // Crux's own lines go first, so the per-site cap can never push a published fix out.
        val sources = (listOf(ListLines(ownLines, trusted = false, ownFile = true)) + listSources).filter { it.lines.isNotEmpty() }
        // Reads the catalog if it is not read yet (App starts that in the background first), so the
        // rules a page starts with already hold their scriptlets and never change under it.
        state.value = if (sources.isEmpty()) emptyMap() else build(sources, ScriptletCatalogStore.catalog)
    }

    internal fun publish(rules: Map<LiveWebSite, CommunityRules>) {
        state.value = rules
    }
}

internal fun rulesBySite(lines: List<String>): Map<LiveWebSite, CommunityRules> =
    rulesBySite(listOf(ListLines(lines, trusted = false)), catalog = null)

/** Hide rules from every list, and scriptlet rules when the scriptlet catalog is loaded. */
internal fun rulesBySite(
    sources: List<ListLines>,
    catalog: ScriptletCatalog?,
): Map<LiveWebSite, CommunityRules> =
    LiveWebSite.entries
        .associateWith { site ->
            val hide = parseCommunityRules(sources.asSequence().flatMap { it.lines.asSequence() }, site)
            val scriptlets = catalog?.let { parseListScriptlets(sources, site, it) }.orEmpty()
            hide.copy(scriptlets = scriptlets)
        }.filterValues { !it.isEmpty }

internal object CommunityListsUpdater {
    /**
     * How often the mirror is looked at, at a start or when the app comes back; each full list then
     * waits its own [CommunityList.everyHours].
     */
    const val CHECK_INTERVAL_MS: Long = 2L * 60L * 60L * 1000L

    private const val RETRY_INTERVAL_MS: Long = 1L * 60L * 60L * 1000L

    private val ALLOWED_HOSTS = setOf("ublockorigin.github.io", "raw.githubusercontent.com", "tejalogs.github.io")
    private const val MAX_MIRROR_CHARS = 512 * 1024
    private const val TIMEOUT_MS = 20_000
    private const val USER_AGENT = "Crux-Android-App"
    private const val MAX_LIST_CHARS = 12 * 1024 * 1024
    private const val MAX_LINE_CHARS = 4_000

    private val refreshMutex = Mutex()
    private val applyLock = Any()

    internal fun shouldCheck(
        enabled: Boolean,
        lastCheckedAtMs: Long,
        nowMs: Long,
        force: Boolean,
    ): Boolean {
        if (!enabled) return false
        if (force || lastCheckedAtMs <= 0L) return true
        if (isClockMovedBack(lastCheckedAtMs, nowMs, CHECK_INTERVAL_MS)) return true
        if (nowMs < lastCheckedAtMs) return false
        return nowMs - lastCheckedAtMs >= CHECK_INTERVAL_MS
    }

    /**
     * Downloads the lists that changed and keeps only the lines for the five sites. A list that fails
     * keeps its last good copy.
     */
    suspend fun refresh(
        context: Context,
        force: Boolean = false,
    ): RefreshResult =
        withContext(Dispatchers.IO) {
            val prefs = preferences(context)
            val switch = SiteRulesPrefs.get(context).enabled
            val now = System.currentTimeMillis()
            if (!shouldCheck(switch.value, prefs.getLong(KEY_LAST_CHECKED_AT_MS, 0L), now, force)) {
                return@withContext RefreshResult.Skipped
            }
            refreshMutex.withLock {
                // Another caller (the start, the app coming back) may have just checked.
                if (!shouldCheck(switch.value, prefs.getLong(KEY_LAST_CHECKED_AT_MS, 0L), now, force)) {
                    return@withLock RefreshResult.Skipped
                }
                RETIRED_LIST_IDS.forEach { id -> runCatching { File(listsDirectory(context), "$id.txt").delete() } }
                val metered = isMetered(context)
                val mirrorFailure =
                    try {
                        fetchMirror(context, prefs)
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught") e: Exception,
                    ) {
                        "${ListMirror.ID}: ${e.localizedMessage ?: "Network error"}"
                    }
                val mirrorFresh = freshMirrorLines(context, now) != null
                val failures =
                    listOfNotNull(mirrorFailure) +
                    CommunityList.entries.mapNotNull { list ->
                        if (!switch.value) return@mapNotNull null
                        val fetchedAt = prefs.getLong(KEY_FETCHED_AT_PREFIX + list.id, 0L)
                        if (!isListDue(list, fetchedAt, now, metered, force, mirrorFresh)) return@mapNotNull null
                        try {
                            fetch(context, list, prefs)
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (
                            @Suppress("TooGenericExceptionCaught") e: Exception,
                        ) {
                            "${list.id}: ${e.localizedMessage ?: "Network error"}"
                        }
                    }
                // A failed check, or a large list still waiting for Wi-Fi, comes round again in a few
                // hours, so someone who mostly starts the app on mobile data still gets it.
                val waiting =
                    switch.value && !force &&
                        listsWaitingForWifi(metered, now, mirrorFresh) { prefs.getLong(KEY_FETCHED_AT_PREFIX + it.id, 0L) }
                val checkedAt = if (failures.isEmpty() && !waiting) now else now - CHECK_INTERVAL_MS + RETRY_INTERVAL_MS
                synchronized(applyLock) {
                    if (!switch.value) return@withLock RefreshResult.Skipped
                    // New rules rebuild open pages, so a background check waits for the next start;
                    // only turning the switch on applies them at once.
                    if (force) CommunityRulesStore.load(context)
                    prefs.edit { putLong(KEY_LAST_CHECKED_AT_MS, checkedAt) }
                }
                if (failures.isEmpty()) {
                    RefreshResult.Updated(CommunityList.entries.size.toString())
                } else {
                    RefreshResult.Failed(failures.joinToString("; "))
                }
            }
        }

    /** Metered (mobile data, a hotspot) or unknown counts as metered. */
    private fun isMetered(context: Context): Boolean =
        runCatching {
            val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
            manager?.isActiveNetworkMetered ?: true
        }.getOrDefault(true)

    /** Turns the lists off: removes the saved copies and forgets their ETags. */
    fun clear(context: Context) {
        synchronized(applyLock) {
            runCatching { listsDirectory(context).deleteRecursively() }
            preferences(context).edit { clear() }
            CommunityRulesStore.clearLists()
        }
    }

    /** Fetches Crux's mirror when it changed; a mirror that fails a check keeps the last good copy. */
    private fun fetchMirror(
        context: Context,
        prefs: SharedPreferences,
    ) {
        val file = mirrorFile(context)
        val connection = URL(ListMirror.URL).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val etag = prefs.getString(KEY_ETAG_PREFIX + ListMirror.ID, null)
            if (etag != null && file.isFile) connection.setRequestProperty("If-None-Match", etag)
            val code = connection.responseCode
            check(connection.url.protocol == "https" && connection.url.host.lowercase() == "tejalogs.github.io") { "Unexpected host" }
            // Not published (yet): the lists are read directly, which is no error.
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED || code == HttpURLConnection.HTTP_NOT_FOUND) return
            check(code == HttpURLConnection.HTTP_OK) { "Server returned code $code" }
            val lines = connection.inputStream.bufferedReader().use { mirrorLines(it.lineSequence()) }
            val newTag = connection.getHeaderField("ETag")
            synchronized(applyLock) {
                if (!SiteRulesPrefs.get(context).enabled.value) return
                writeAtomically(file, lines)
                prefs.edit {
                    if (newTag != null) putString(KEY_ETAG_PREFIX + ListMirror.ID, newTag) else remove(KEY_ETAG_PREFIX + ListMirror.ID)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * The mirror's lines: its header, then only lines for the five sites. It must carry a build
     * stamp and enough rules of the four main lists, or it is a broken build and the last good copy stays.
     */
    internal fun mirrorLines(lines: Sequence<String>): List<String> {
        var chars = 0L
        val kept = ArrayList<String>()
        var rules = 0
        lines.forEach { line ->
            chars += line.length
            require(chars <= MAX_MIRROR_CHARS) { "Mirror is too large" }
            when {
                // AdGuard's lines, marked as comments so that an older Crux leaves them alone.
                line.length <= MAX_LINE_CHARS && readSwitchedLine(line)?.let { isForOurSites(it.line) } == true -> kept.add(line)
                line.startsWith("!") && kept.size < HEADER_KEEP -> kept.add(line)
                line.length <= MAX_LINE_CHARS && isForOurSites(line) -> {
                    kept.add(line)
                    rules++
                }
            }
        }
        require(ListMirror.generatedAtMs(kept) > 0L) { "Mirror has no build stamp" }
        require(rules >= ListMirror.MIN_LINES) { "Mirror is too short" }
        return kept
    }

    private const val HEADER_KEEP = 20

    private fun fetch(
        context: Context,
        list: CommunityList,
        prefs: SharedPreferences,
    ) {
        val file = listFile(context, list)
        val connection = URL(list.url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val etag = prefs.getString(KEY_ETAG_PREFIX + list.id, null)
            if (etag != null && file.isFile) connection.setRequestProperty("If-None-Match", etag)
            val code = connection.responseCode
            check(connection.url.protocol == "https" && connection.url.host.lowercase() in ALLOWED_HOSTS) { "Unexpected host" }
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                synchronized(applyLock) {
                    // Lists turned off meanwhile: do not mark a deleted copy as fresh.
                    if (SiteRulesPrefs.get(context).enabled.value && file.isFile) {
                        prefs.edit { putLong(KEY_FETCHED_AT_PREFIX + list.id, System.currentTimeMillis()) }
                    }
                }
                return
            }
            check(code == HttpURLConnection.HTTP_OK) { "Server returned code $code" }
            val kept = connection.inputStream.bufferedReader().use { keptLines(it.lineSequence(), list.minLines) }
            val newTag = connection.getHeaderField("ETag")
            synchronized(applyLock) {
                // The person may have turned the lists off while this one downloaded.
                if (!SiteRulesPrefs.get(context).enabled.value) return
                writeAtomically(file, kept)
                prefs.edit {
                    if (newTag != null) putString(KEY_ETAG_PREFIX + list.id, newTag) else remove(KEY_ETAG_PREFIX + list.id)
                    putLong(KEY_FETCHED_AT_PREFIX + list.id, System.currentTimeMillis())
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** The lines for the five sites, read as a stream so a large list never sits in memory whole. */
    internal fun keptLines(
        lines: Sequence<String>,
        minLines: Int = 500,
    ): List<String> {
        var count = 0
        var chars = 0L
        val kept = ArrayList<String>()
        lines.forEach { line ->
            count++
            chars += line.length
            require(chars <= MAX_LIST_CHARS) { "List is too large" }
            if (line.length <= MAX_LINE_CHARS && isForOurSites(line)) kept.add(line)
        }
        require(count >= minLines) { "Not a filter list" }
        return kept
    }

    private fun writeAtomically(
        file: File,
        lines: List<String>,
    ) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(lines.joinToString("\n"), Charsets.UTF_8)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
