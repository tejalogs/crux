package org.crux.data.privacy

import android.content.Context
import org.crux.ui.screen.home.GLOBAL_TRACKER_HOSTS
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

/**
 * Lightweight, zero-regex, domain-only ad & tracker blocker ("uBlock-lite") for Crux's Hardened
 * Browser. Backed by Peter Lowe's ~3,500-host ad/tracker list bundled in `assets/ublock_lite_hosts.txt`
 * plus [GLOBAL_TRACKER_HOSTS].
 *
 * Uses O(labels) suffix lookup (typically 2-4 HashSet probes per request, <0.001ms) and never
 * touches the 4 signed-in social WebView profiles.
 */
internal class UBlockLiteFilter private constructor(
    private val blockedHosts: Set<String>,
) {
    val hostCount: Int get() = blockedHosts.size

    fun shouldBlock(host: String?): Boolean = isHostBlocked(host, blockedHosts)

    companion object {
        internal const val ASSET_NAME = "ublock_lite_hosts.txt"

        /**
         * Minimal generic cosmetic CSS injected at document start in the Hardened Browser only,
         * collapsing standard ad containers (`adsbygoogle`, Google Ad iframes, Taboola, Outbrain).
         */
        internal val COSMETIC_SCRIPT: String =
            """
            (function(){
              var css='ins.adsbygoogle,[id^="google_ads_iframe"],[id^="div-gpt-ad-"],[data-ad-slot],' +
                '.taboola-container,#taboola-below-article-thumbnails,.trc_rbox_container,.OUTBRAIN,' +
                '[data-widget-id*="outbrain"],[aria-label="Advertisement"],[data-testid="ad-slot"]' +
                '{display:none!important}';
              var add=function(){
                try{
                  var s=document.createElement('style');
                  s.textContent=css;
                  (document.head||document.documentElement).appendChild(s);
                }catch(e){}
              };
              if(document.head||document.documentElement)add();
              else document.addEventListener('DOMContentLoaded',add,{once:true});
            })();
            """.trimIndent()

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
