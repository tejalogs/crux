package org.crux.data.adblock

import androidx.annotation.StringRes
import org.crux.R
import java.net.URL

private const val UBO_CDN = "https://ublockorigin.github.io/uAssetsCDN"

/**
 * The public lists Crux's own browser blocks by: the ones Brave and uBlock Origin start with, and the
 * two for cookie notices, which are only hidden and never answered. They come straight from their
 * publishers and are never shipped inside the app. (The five signed-in sites have their own, much
 * smaller set: `CommunityList`.)
 *
 * To add a list for another country, add an entry with [regions].
 */
internal enum class BrowserList(
    /** Names the saved file, so it never changes. */
    val id: String,
    @param:StringRes val title: Int,
    val url: String,
    /** uBlock Origin's own rule: only its own lists may use the scriptlets it keeps for trusted sources. */
    val trusted: Boolean = false,
    /** Fewer lines than this is an error page or a cut-off file, not this list. */
    val minLines: Int = 500,
    /** The engine waits for these; it does without any other that could not be fetched. */
    val needed: Boolean = false,
    /** Countries the list is for. Empty means everywhere. */
    val regions: Set<String> = emptySet(),
) {
    EasyList("easylist", R.string.ux_engine_list_easylist, "$UBO_CDN/thirdparties/easylist.txt", needed = true, minLines = 20_000),
    EasyPrivacy("easyprivacy", R.string.ux_engine_list_easyprivacy, "$UBO_CDN/thirdparties/easyprivacy.txt", minLines = 10_000),
    UboFilters(
        "ubo-filters",
        R.string.ux_engine_list_ubo_filters,
        "$UBO_CDN/filters/filters.min.txt",
        trusted = true,
        needed = true,
        minLines = 3_000,
    ),
    UboBadware("ubo-badware", R.string.ux_engine_list_ubo_badware, "$UBO_CDN/filters/badware.min.txt", trusted = true),
    UboPrivacy("ubo-privacy", R.string.ux_engine_list_ubo_privacy, "$UBO_CDN/filters/privacy.min.txt", trusted = true),

    /** Takes back what breaks pages, so there is no blocking without it. */
    UboUnbreak(
        "ubo-unbreak",
        R.string.ux_engine_list_ubo_unbreak,
        "$UBO_CDN/filters/unbreak.min.txt",
        trusted = true,
        needed = true,
    ),
    UboQuickFixes(
        "ubo-quick-fixes",
        R.string.ux_engine_list_ubo_quick_fixes,
        "$UBO_CDN/filters/quick-fixes.min.txt",
        trusted = true,
        minLines = 50,
    ),
    BraveUnbreak(
        "brave-unbreak",
        R.string.ux_engine_list_brave_unbreak,
        "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-unbreak.txt",
        minLines = 100,
    ),
    EasyListCookies(
        "easylist-cookies",
        R.string.ux_engine_list_easylist_cookies,
        "$UBO_CDN/thirdparties/easylist-cookies.txt",
        minLines = 1_000,
    ),
    UboCookies(
        "ubo-cookies",
        R.string.ux_engine_list_ubo_cookies,
        "$UBO_CDN/filters/annoyances-cookies.txt",
        trusted = true,
    ),

    /** For adverts on Indian, Sri Lankan and Nepali sites, which EasyList leaves to it. */
    IndianList(
        "indianlist",
        R.string.ux_engine_list_indianlist,
        "https://easylist-downloads.adblockplus.org/indianlist.txt",
        regions = setOf("IN", "LK", "NP"),
    ),
    ;

    companion object {
        /** The lists for a phone that seems to be in [regions]. */
        fun forRegions(regions: Set<String>): List<BrowserList> =
            entries.filter { it.regions.isEmpty() || it.regions.any(regions::contains) }
    }
}

private val LIST_HOSTS = setOf("ublockorigin.github.io", "raw.githubusercontent.com", "easylist-downloads.adblockplus.org")

/** Lists are read from their publishers' own hosts, encrypted, and from nowhere else. */
internal fun isListAddress(url: URL): Boolean = url.protocol == "https" && url.host.lowercase() in LIST_HOSTS && url.port == -1
