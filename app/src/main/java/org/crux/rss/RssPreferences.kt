package org.crux.rss

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val FEED_PREFS = "crux_feeds"
private const val KEY_HIDE_SPONSORED = "hide_sponsored"

/** Choices that hold for all feeds, kept on this phone. */
internal class RssPreferences internal constructor(
    private val prefs: SharedPreferences,
) {
    private val mutableHideSponsored = MutableStateFlow(prefs.getBoolean(KEY_HIDE_SPONSORED, true))

    /** Whether posts a feed itself marks as sponsored are left out; see [SponsoredItems]. */
    val hideSponsored: StateFlow<Boolean> = mutableHideSponsored.asStateFlow()

    fun setHideSponsored(hide: Boolean) {
        mutableHideSponsored.value = hide
        prefs.edit { putBoolean(KEY_HIDE_SPONSORED, hide) }
    }

    companion object {
        @Volatile
        private var instance: RssPreferences? = null

        fun get(context: Context): RssPreferences =
            instance ?: synchronized(this) {
                instance ?: RssPreferences(
                    context.applicationContext.getSharedPreferences(FEED_PREFS, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}
