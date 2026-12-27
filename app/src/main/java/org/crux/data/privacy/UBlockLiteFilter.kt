package org.crux.data.privacy

import android.content.Context
import org.crux.ui.screen.home.GLOBAL_TRACKER_HOSTS
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

/**
 * Blocks ads and trackers in Crux's own browser by host alone, while Brave's engine is not there:
 * before its lists are fetched, or when something is wrong with it. Peter Lowe's list of about 3,500
 * hosts, bundled in `assets/ublock_lite_hosts.txt`, plus [GLOBAL_TRACKER_HOSTS]. Never used in the
 * tabs of the five sites.
 */
internal class UBlockLiteFilter private constructor(
    private val blockedHosts: Set<String>,
) {
    val hostCount: Int get() = blockedHosts.size

    fun shouldBlock(host: String?): Boolean = isHostBlocked(host, blockedHosts)

    companion object {
        internal const val ASSET_NAME = "ublock_lite_hosts.txt"

        @Volatile
        private var instance: UBlockLiteFilter? = null

        fun get(context: Context): UBlockLiteFilter =
            instance ?: synchronized(this) {
                instance ?: loadFromAssets(context.applicationContext).also { instance = it }
            }

        private fun loadFromAssets(context: Context): UBlockLiteFilter {
            val loaded =
                runCatching {
                    context.assets.open(ASSET_NAME).use { stream ->
                        parseHostList(BufferedReader(InputStreamReader(stream)).lineSequence())
                    }
                }.getOrDefault(emptySet())
            val merged = HashSet<String>(loaded.size + GLOBAL_TRACKER_HOSTS.size)
            merged.addAll(loaded)
            merged.addAll(GLOBAL_TRACKER_HOSTS)
            return UBlockLiteFilter(merged)
        }

        internal fun parseHostList(lines: Sequence<String>): Set<String> {
            val out = HashSet<String>()
            for (raw in lines) {
                val line = raw.substringBefore('#').trim().lowercase(Locale.ROOT).trimEnd('.')
                if (line.isEmpty() || line.contains(' ') || !line.contains('.')) continue
                out.add(line)
            }
            return out
        }

        internal fun isHostBlocked(
            host: String?,
            blockedHosts: Set<String>,
        ): Boolean {
            if (host.isNullOrBlank() || blockedHosts.isEmpty()) return false
            var current = host.trim().lowercase(Locale.ROOT).trimEnd('.')
            while (current.isNotEmpty()) {
                if (current in blockedHosts) return true
                val dot = current.indexOf('.')
                if (dot < 0 || dot == current.lastIndex) return false
                current = current.substring(dot + 1)
            }
            return false
        }
    }
}
