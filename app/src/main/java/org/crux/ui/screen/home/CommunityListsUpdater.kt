package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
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

/**
 * The public lists read for the five sites. They are fetched from their publishers and never shipped
 * inside the app. Social-widget lists are left out on purpose: on a social site they hide the
 * site's own Share button.
 */
internal enum class CommunityList(
    val id: String,
    val url: String,
) {
    UboFilters("ubo-filters", "https://ublockorigin.github.io/uAssetsCDN/filters/filters.min.txt"),
    EasyList("easylist", "https://ublockorigin.github.io/uAssetsCDN/thirdparties/easylist.txt"),
    UboAnnoyances("ubo-annoyances", "https://ublockorigin.github.io/uAssetsCDN/filters/annoyances-others.txt"),
    AdGuardAnnoyances("adguard-annoyances", "https://filters.adtidy.org/extension/ublock/filters/14.txt"),
}

private const val PREFS_NAME = "crux_community_lists"
private const val KEY_LAST_CHECKED_AT_MS = "last_checked_at_ms"
private const val KEY_ETAG_PREFIX = "etag_"
private const val DIRECTORY = "community_lists"

private fun listsDirectory(context: Context): File = File(context.applicationContext.filesDir, DIRECTORY)

private fun listFile(
    context: Context,
    list: CommunityList,
): File = File(listsDirectory(context), "${list.id}.txt")

private fun preferences(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

/** The community rules in force, by site. Empty unless the person turned "Get site fixes" on. */
internal object CommunityRulesStore {
    private val state = MutableStateFlow<Map<LiveWebSite, CommunityRules>>(emptyMap())

    val rules: StateFlow<Map<LiveWebSite, CommunityRules>> = state.asStateFlow()

    /** Reads the saved lines, if any. Only this app's own filtered copies, so it is quick. */
    fun load(context: Context) {
        if (!SiteRulesPrefs.get(context).enabled.value) return
        val lines =
            CommunityList.entries.flatMap { list ->
                runCatching { listFile(context, list).takeIf { it.isFile }?.readLines() }.getOrNull().orEmpty()
            }
        publish(rulesBySite(lines))
    }

    internal fun publish(rules: Map<LiveWebSite, CommunityRules>) {
        state.value = rules
    }
}

internal fun rulesBySite(lines: List<String>): Map<LiveWebSite, CommunityRules> =
    LiveWebSite.entries
        .associateWith { parseCommunityRules(lines.asSequence(), it) }
        .filterValues { !it.isEmpty }

internal object CommunityListsUpdater {
    const val CHECK_INTERVAL_MS: Long = 7L * 24L * 60L * 60L * 1000L

    private const val RETRY_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    private val ALLOWED_HOSTS = setOf("ublockorigin.github.io", "filters.adtidy.org")
    private const val TIMEOUT_MS = 20_000
    private const val USER_AGENT = "Crux-Android-App"
    private const val MAX_LIST_CHARS = 12 * 1024 * 1024
    private const val MAX_LINE_CHARS = 4_000

    /** Fewer lines than this is an error page or a truncated file, not a filter list. */
    private const val MIN_LIST_LINES = 500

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
                val failures =
                    CommunityList.entries.mapNotNull { list ->
                        if (!switch.value) return@mapNotNull null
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
                // A failed check comes round again in a day rather than a week.
                val checkedAt = if (failures.isEmpty()) now else now - CHECK_INTERVAL_MS + RETRY_INTERVAL_MS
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

    /** Turns the lists off: removes the saved copies and forgets their ETags. */
    fun clear(context: Context) {
        synchronized(applyLock) {
            runCatching { listsDirectory(context).deleteRecursively() }
            preferences(context).edit { clear() }
            CommunityRulesStore.publish(emptyMap())
        }
    }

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
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return
            check(code == HttpURLConnection.HTTP_OK) { "Server returned code $code" }
            val kept = connection.inputStream.bufferedReader().use { keptLines(it.lineSequence()) }
            val newTag = connection.getHeaderField("ETag")
            synchronized(applyLock) {
                // The person may have turned the lists off while this one downloaded.
                if (!SiteRulesPrefs.get(context).enabled.value) return
                writeAtomically(file, kept)
                prefs.edit {
                    if (newTag != null) putString(KEY_ETAG_PREFIX + list.id, newTag) else remove(KEY_ETAG_PREFIX + list.id)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** The lines for the five sites, read as a stream so a large list never sits in memory whole. */
    internal fun keptLines(lines: Sequence<String>): List<String> {
        var count = 0
        var chars = 0L
        val kept = ArrayList<String>()
        lines.forEach { line ->
            count++
            chars += line.length
            require(chars <= MAX_LIST_CHARS) { "List is too large" }
            if (line.length <= MAX_LINE_CHARS && isForOurSites(line)) kept.add(line)
        }
        require(count >= MIN_LIST_LINES) { "Not a filter list" }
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
