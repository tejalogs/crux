package org.crux.ui.screen.home

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Switches the page engine paused in this app session because the site changed under them (their
 * script kept failing, or their selectors began hiding the page or most of the feed). Kept in
 * memory only: a new launch tries every switch again.
 */
internal object SiteRuleHealth {
    private val state = MutableStateFlow<Map<LiveWebSite, Set<SiteTweak>>>(emptyMap())

    val paused: StateFlow<Map<LiveWebSite, Set<SiteTweak>>> = state.asStateFlow()

    fun reportPaused(tweak: SiteTweak) {
        state.update { current -> current + (tweak.site to (current[tweak.site].orEmpty() + tweak)) }
    }

    private val leakState = MutableStateFlow<Map<LiveWebSite, Int>>(emptyMap())

    /**
     * Ads per site that got past the site's data filter this session and were seen on the page,
     * where the page check hid them. A sign the site changed its data. Memory only, like [paused].
     */
    val leaks: StateFlow<Map<LiveWebSite, Int>> = leakState.asStateFlow()

    fun reportLeaks(
        site: LiveWebSite,
        count: Int,
    ) {
        if (count <= 0) return
        leakState.update { current -> current + (site to ((current[site] ?: 0) + count).coerceAtMost(MAX_LEAKS)) }
    }

    internal fun reset() {
        state.value = emptyMap()
        leakState.value = emptyMap()
    }

    private const val MAX_LEAKS = 9_999
}
