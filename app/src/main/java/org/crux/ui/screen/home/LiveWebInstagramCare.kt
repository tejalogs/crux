package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val CARE_PREFS = "crux_instagram_care"
private const val KEY_NOTICE = "notice"
private const val KEY_UNTIL = "until"

private const val HOUR_MS = 60 * 60 * 1000L

/**
 * How long Crux steps back. Three days after a warning about automation: in the one case we know of,
 * the account was suspended two days after its warning, while the automated use went on. One day after
 * a check, which Instagram also asks for when nothing is wrong.
 */
private const val REST_AFTER_WARNING_MS = 72 * HOUR_MS
private const val REST_AFTER_CHECK_MS = 24 * HOUR_MS

private val InstagramNotice.restMs: Long
    get() = if (this == InstagramNotice.Check) REST_AFTER_CHECK_MS else REST_AFTER_WARNING_MS

/**
 * After a warning, the two switches that edit Instagram's data stay off until the person turns them
 * on again. They are the only rules that change what Instagram's own code receives.
 */
internal val InstagramNotice.turnsDataFiltersOff: Boolean
    get() = this != InstagramNotice.Check

private val DATA_FILTERS = listOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData)

/** Crux leaves Instagram's pages exactly as they are until [untilMs] (the phone's clock). */
internal data class InstagramCare(
    val notice: InstagramNotice,
    val untilMs: Long,
)

/**
 * Remembers that Instagram showed a notice about the account, so Crux steps back for a while: no
 * page scripts, no hiding, no data filters. It starts when the notice appears, survives a restart,
 * and ends when the time is over or the person says so. The notice itself, with all its buttons, is
 * Instagram's and the person's.
 */
internal class InstagramCareStore internal constructor(
    private val prefs: SharedPreferences,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val mutable = MutableStateFlow(read())

    /** Null while everything is as the person set it. */
    val state: StateFlow<InstagramCare?> = mutable.asStateFlow()

    /** The notice the page shows right now, so one that stays open, or reloads, counts once. */
    private var onScreen: InstagramNotice? = null

    /**
     * Call with every address the Instagram page gets. True when Crux has just begun to step back,
     * so the app can say it once. A check while signing in ([signedIn] false) does not count: a new
     * phone is often asked who it is.
     */
    fun onPage(
        url: String?,
        signedIn: Boolean,
    ): Boolean {
        val notice = instagramAccountNotice(url)?.takeIf { signedIn || it != InstagramNotice.Check }
        val isNew = notice != null && notice != onScreen
        onScreen = notice
        if (notice == null || !isNew) return false
        val until = nowMs() + notice.restMs
        val running = mutable.value
        if (running != null && running.untilMs >= until) return false
        save(InstagramCare(notice, until))
        return true
    }

    /** "Turn back on now". */
    fun endNow() = save(null)

    /**
     * Ends it when the time is over, and keeps no record of it, also when it ran out while the app was
     * closed. Call when the tab is opened or left, never while someone reads.
     */
    fun endIfDue(): Boolean {
        val running = mutable.value
        if (running == null) {
            if (prefs.contains(KEY_NOTICE)) save(null)
            return false
        }
        if (nowMs() < running.untilMs) return false
        save(null)
        return true
    }

    private fun read(): InstagramCare? {
        val name = prefs.getString(KEY_NOTICE, null) ?: return null
        val notice = InstagramNotice.entries.firstOrNull { it.name == name } ?: return null
        val now = nowMs()
        // A clock that was set back must not make the rest longer than it ever was.
        val until = prefs.getLong(KEY_UNTIL, 0L).coerceAtMost(now + notice.restMs)
        return InstagramCare(notice, until).takeIf { it.untilMs > now }
    }

    private fun save(care: InstagramCare?) {
        prefs.edit {
            if (care == null) {
                remove(KEY_NOTICE)
                remove(KEY_UNTIL)
            } else {
                putString(KEY_NOTICE, care.notice.name)
                putLong(KEY_UNTIL, care.untilMs)
            }
        }
        mutable.value = care
    }

    companion object {
        @Volatile
        private var instance: InstagramCareStore? = null

        fun get(context: Context): InstagramCareStore =
            instance ?: synchronized(this) {
                instance ?: InstagramCareStore(
                    context.applicationContext.getSharedPreferences(CARE_PREFS, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}

/**
 * For every address the Instagram page gets. Steps back when it is a notice about the account, and
 * turns the data filters off after a warning. True when that happened just now.
 */
internal fun noteInstagramPage(
    context: Context,
    url: String?,
    signedIn: Boolean,
): Boolean {
    val store = InstagramCareStore.get(context)
    if (!store.onPage(url, signedIn)) return false
    if (store.state.value?.notice?.turnsDataFiltersOff == true) {
        LiveWebPrivacyStore.get(context).update { it.withoutInstagramDataFilters() }
    }
    return true
}

internal fun WebPrivacySettings.withoutInstagramDataFilters(): WebPrivacySettings =
    updateSite(LiveWebSite.Instagram) { settings ->
        DATA_FILTERS.fold(settings) { changed, tweak -> changed.withTweak(tweak, on = false) }
    }

/**
 * The config while Crux steps back: Instagram's page as Instagram sends it, with no rule, list or
 * refused request. Everything the person chose stays saved and comes back afterwards.
 */
internal fun LiveWebConfig.steppedBack(): LiveWebConfig =
    copy(
        protection = ProtectionLevel.Standard,
        tweaks = emptySet(),
        communityRules = CommunityRules.Empty,
        hideEngagementCounts = false,
        sendGpc = false,
        allowPinchZoom = false,
        leavesPageAlone = true,
    )
