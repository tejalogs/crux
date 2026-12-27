package org.crux.ui.screen.home.calm

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.json.Json

private const val MEMORY_PREFS = "crux_calm_session"
private const val KEY_COUNTS = "counts"

/** Where the calm counts wait while the app is closed. */
internal interface CalmMemory {
    fun read(): CalmCounts

    fun write(counts: CalmCounts)
}

/**
 * [CalmMemory] in the app's own preferences. Numbers and times only: no address, no name and
 * nothing about what was read. A damaged file starts empty, because these are counts and never
 * worth a crash.
 */
internal class SavedCalmMemory(
    private val prefs: SharedPreferences,
) : CalmMemory {
    private var written: CalmCounts? = null

    override fun read(): CalmCounts =
        runCatching { prefs.getString(KEY_COUNTS, null)?.let { FORMAT.decodeFromString<CalmCounts>(it) } }
            .getOrNull()
            ?: CalmCounts()

    override fun write(counts: CalmCounts) {
        if (counts == written) return
        written = counts
        prefs.edit { putString(KEY_COUNTS, FORMAT.encodeToString(counts)) }
    }

    companion object {
        /** A field an older version does not know is skipped, not a reason to start over. */
        private val FORMAT = Json { ignoreUnknownKeys = true }

        fun of(context: Context): SavedCalmMemory =
            SavedCalmMemory(context.applicationContext.getSharedPreferences(MEMORY_PREFS, Context.MODE_PRIVATE))
    }
}
