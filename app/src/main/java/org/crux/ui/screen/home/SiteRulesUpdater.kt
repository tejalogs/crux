package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.ByteArrayOutputStream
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
import org.crux.BuildConfig
import org.crux.update.isClockMovedBack

private const val RULES_FILE_NAME = "site-rules.json"
private const val RULES_PREFS_NAME = "crux_site_rules"
private const val KEY_ENABLED = "enabled"

/** Whether "Get site fixes" is on for a person who never touched the switch. */
internal const val SITE_FIXES_DEFAULT_ON = true
private const val KEY_LAST_CHECKED_AT_MS = "last_checked_at_ms"
private const val KEY_APPLIED_VERSION = "applied_version"
private const val KEY_ETAG = "etag"
private const val KEY_LAST_ERROR = "last_error"

private const val LOG_TAG = "CruxRules"

/**
 * Notes that saved rules were thrown away. Release builds log only the exception class, since the
 * message could quote a line from a third-party list; debug builds log everything.
 */
internal fun logRecovery(
    what: String,
    error: Throwable,
) {
    if (BuildConfig.DEBUG) {
        android.util.Log.w(LOG_TAG, "Saved $what could not be applied; deleted them", error)
    } else {
        android.util.Log.w(LOG_TAG, "Saved $what could not be applied (${error.javaClass.simpleName}); deleted them")
    }
}

private fun rulesFile(context: Context): File = File(context.applicationContext.filesDir, RULES_FILE_NAME)

/** The overlay currently in force. Empty until [load] finds a valid file on disk. */
internal object SiteRulesStore {
    private val state = MutableStateFlow(SiteRulesOverlay.Empty)

    val overlay: StateFlow<SiteRulesOverlay> = state.asStateFlow()

    /**
     * Reads the saved file, if any. A missing, oversized or rejected file leaves the overlay as it is.
     * Never throws: if the saved rules cannot be applied, they are deleted and forgotten, so one bad
     * file can never crash the app on every launch.
     */
    fun load(
        context: Context,
        publishOverlay: (SiteRulesOverlay) -> Unit = ::publish,
    ) {
        // Turned off: nothing saved is used, even if a refresh wrote it just before the switch flipped.
        if (!SiteRulesPrefs.get(context).enabled.value) return
        val parsed =
            runCatching {
                val file = rulesFile(context)
                if (!file.isFile || file.length() > OVERLAY_MAX_CHARS * MAX_UTF8_BYTES_PER_CHAR) return
                parseSiteRulesOverlay(file.readText(Charsets.UTF_8), BuildConfig.VERSION_CODE)
            }.getOrNull()
        when (parsed) {
            is OverlayParseResult.Ok ->
                runCatching { publishOverlay(parsed.overlay) }
                    .onFailure { recoverFromBadFile(context, it) }
            // Saved for another app version (or damaged): forget its version and ETag, so the next
            // check downloads afresh instead of being told "not modified".
            is OverlayParseResult.Rejected -> SiteRulesPrefs.get(context).resetApplied()
            null -> Unit
        }
    }

    /** Drops a saved file that could not be applied, so the next scheduled check downloads it again. */
    private fun recoverFromBadFile(
        context: Context,
        error: Throwable,
    ) {
        logRecovery("site fixes", error)
        runCatching { rulesFile(context).delete() }
        SiteRulesPrefs.get(context).resetForRedownload()
        state.value = SiteRulesOverlay.Empty
        runCatching { CommunityRulesStore.setOwnLines(emptyList()) }
    }

    internal fun publish(overlay: SiteRulesOverlay) {
        state.value = overlay
        CommunityRulesStore.setOwnLines(overlay.listRules)
    }

    private const val MAX_UTF8_BYTES_PER_CHAR = 4
}

/**
 * The "Get site fixes" switch and bookkeeping for the rules updater. On by default since December
 * 2026, as in Brave and uBlock Origin; a person who turned it off keeps it off.
 */
internal class SiteRulesPrefs private constructor(
    private val prefs: SharedPreferences,
) {
    private val enabledMutable = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, SITE_FIXES_DEFAULT_ON))
    private val appliedMutable = MutableStateFlow(prefs.getString(KEY_APPLIED_VERSION, "").orEmpty())
    private val errorMutable = MutableStateFlow(prefs.getString(KEY_LAST_ERROR, null))

    val enabled: StateFlow<Boolean> = enabledMutable.asStateFlow()
    val appliedVersion: StateFlow<String> = appliedMutable.asStateFlow()
    val lastError: StateFlow<String?> = errorMutable.asStateFlow()
    val lastCheckedAtMs: Long get() = prefs.getLong(KEY_LAST_CHECKED_AT_MS, 0L)
    internal val etag: String? get() = prefs.getString(KEY_ETAG, null)

    fun setEnabled(value: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, value) }
        enabledMutable.value = value
    }

    internal fun recordChecked(nowMs: Long) {
        prefs.edit { putLong(KEY_LAST_CHECKED_AT_MS, nowMs) }
    }

    internal fun recordApplied(
        version: String,
        etag: String?,
    ) {
        prefs.edit {
            putString(KEY_APPLIED_VERSION, version)
            if (etag != null) putString(KEY_ETAG, etag) else remove(KEY_ETAG)
        }
        appliedMutable.value = version
    }

    internal fun recordError(message: String?) {
        prefs.edit { if (message != null) putString(KEY_LAST_ERROR, message) else remove(KEY_LAST_ERROR) }
        errorMutable.value = message
    }

    /** Forgets everything about the saved file, including when it was last checked, so a check is due. */
    internal fun resetForRedownload() {
        prefs.edit { remove(KEY_LAST_CHECKED_AT_MS) }
        resetApplied()
    }

    internal fun resetApplied() {
        prefs.edit {
            remove(KEY_APPLIED_VERSION)
            remove(KEY_ETAG)
            remove(KEY_LAST_ERROR)
        }
        appliedMutable.value = ""
        errorMutable.value = null
    }

    companion object {
        @Volatile
        private var instance: SiteRulesPrefs? = null

        fun get(context: Context): SiteRulesPrefs =
            instance ?: synchronized(this) {
                instance ?: SiteRulesPrefs(
                    context.applicationContext.getSharedPreferences(RULES_PREFS_NAME, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}

internal sealed interface RefreshResult {
    data class Updated(
        val version: String,
    ) : RefreshResult

    data object NotModified : RefreshResult

    data object Skipped : RefreshResult

    data class Failed(
        val reason: String,
    ) : RefreshResult
}

internal object SiteRulesUpdater {
    const val RULES_URL = "https://tejalogs.github.io/crux/rules/site-rules.json"
    const val CHECK_INTERVAL_MS: Long = 2L * 60L * 60L * 1000L

    private const val ALLOWED_HOST = "tejalogs.github.io"
    private const val TIMEOUT_MS = 10_000
    private const val USER_AGENT = "Crux-Android-App"
    private const val READ_BUFFER_BYTES = 8 * 1024
    private const val MAX_RESPONSE_BYTES = 64 * 1024
    private const val HTTP_REDIRECT_MIN = 300
    private const val HTTP_REDIRECT_MAX = 399

    /** One check at a time, so two never share the temp file. */
    private val refreshMutex = Mutex()

    /** Guards the switch test, the file and the published overlay against [clear]. */
    private val applyLock = Any()

    /** Force overrides the interval, never the "Get site fixes" switch. */
    internal fun shouldCheck(
        enabled: Boolean,
        lastCheckedAtMs: Long,
        nowMs: Long,
        force: Boolean,
    ): Boolean {
        if (!enabled) return false
        if (force) return true
        if (lastCheckedAtMs <= 0L) return true
        if (isClockMovedBack(lastCheckedAtMs, nowMs, CHECK_INTERVAL_MS)) return true
        if (nowMs < lastCheckedAtMs) return false
        return nowMs - lastCheckedAtMs >= CHECK_INTERVAL_MS
    }

    suspend fun refresh(
        context: Context,
        force: Boolean = false,
    ): RefreshResult =
        withContext(Dispatchers.IO) {
            val prefs = SiteRulesPrefs.get(context)
            val now = System.currentTimeMillis()
            if (!shouldCheck(prefs.enabled.value, prefs.lastCheckedAtMs, now, force)) {
                return@withContext RefreshResult.Skipped
            }
            val result =
                try {
                    refreshMutex.withLock {
                        // Another caller (the start, the app coming back) may have just checked.
                        if (!shouldCheck(prefs.enabled.value, prefs.lastCheckedAtMs, now, force)) {
                            return@withContext RefreshResult.Skipped
                        }
                        try {
                            fetchAndApply(context, prefs, publishNow = force)
                        } finally {
                            // Inside the lock, so a caller waiting on it sees this check.
                            prefs.recordChecked(now)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") e: Exception,
                ) {
                    RefreshResult.Failed(e.localizedMessage ?: "Network error")
                }
            when (result) {
                is RefreshResult.Failed -> prefs.recordError(result.reason)
                else -> prefs.recordError(null)
            }
            result
        }

    /** Turns the overlay off: removes the file and forgets the version and ETag. */
    fun clear(context: Context) {
        synchronized(applyLock) {
            runCatching { rulesFile(context).delete() }
            SiteRulesPrefs.get(context).resetApplied()
            SiteRulesStore.publish(SiteRulesOverlay.Empty)
        }
    }

    private fun fetchAndApply(
        context: Context,
        prefs: SiteRulesPrefs,
        publishNow: Boolean,
    ): RefreshResult {
        val file = rulesFile(context)
        // The ETag is sent only for a file that is actually in force; otherwise a "not modified"
        // would keep a file this app version rejected.
        val inForce = file.isFile && SiteRulesStore.overlay.value.version == prefs.appliedVersion.value
        val connection = openConnection(if (inForce) prefs.etag else null)
        try {
            val code = connection.responseCode
            if (connection.url.protocol != "https" || !connection.url.host.equals(ALLOWED_HOST, ignoreCase = true)) {
                return RefreshResult.Failed("Unexpected host")
            }
            return when {
                code == HttpURLConnection.HTTP_NOT_MODIFIED -> RefreshResult.NotModified
                code in HTTP_REDIRECT_MIN..HTTP_REDIRECT_MAX -> RefreshResult.Failed("Redirects are not followed")
                code != HttpURLConnection.HTTP_OK -> RefreshResult.Failed("Server returned code $code")
                else -> applyBody(readCapped(connection), connection.getHeaderField("ETag"), file, prefs, publishNow)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(etag: String?): HttpURLConnection =
        (URL(RULES_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            if (etag != null) setRequestProperty("If-None-Match", etag)
        }

    private fun readCapped(connection: HttpURLConnection): String {
        val out = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > MAX_RESPONSE_BYTES) error("Rules file is too large")
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun applyBody(
        body: String,
        etag: String?,
        file: File,
        prefs: SiteRulesPrefs,
        publishNow: Boolean,
    ): RefreshResult =
        when (val parsed = parseSiteRulesOverlay(body, BuildConfig.VERSION_CODE)) {
            is OverlayParseResult.Rejected -> RefreshResult.Failed(parsed.reason)
            is OverlayParseResult.Ok ->
                synchronized(applyLock) {
                    // The person may have turned fixes off while the download ran.
                    if (!prefs.enabled.value) {
                        RefreshResult.Skipped
                    } else {
                        writeAtomically(file, body)
                        prefs.recordApplied(parsed.overlay.version, etag)
                        // New rules rebuild open pages, so only the person turning fixes on applies them at
                        // once; a background check leaves them for the next start.
                        if (publishNow) SiteRulesStore.publish(parsed.overlay)
                        RefreshResult.Updated(parsed.overlay.version)
                    }
                }
        }

    private fun writeAtomically(
        file: File,
        body: String,
    ) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(body, Charsets.UTF_8)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
