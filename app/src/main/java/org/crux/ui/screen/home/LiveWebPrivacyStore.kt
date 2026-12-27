package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val PREFS_NAME = "crux_web_privacy"
private const val KEY_CLEAN_LINKS = "clean_outgoing_links"
private const val KEY_OPEN_IN_READER = "open_links_in_reader_v2"
private const val KEY_OPEN_IN_CRUX = "open_links_in_crux"
private const val KEY_BLOCK_THIRD_PARTY_COOKIES = "block_third_party_cookies"
private const val KEY_REMEMBER_TAB_POSITION = "remember_tab_position"
private const val KEY_HIDE_ENGAGEMENT_COUNTS = "hide_engagement_counts"
private const val KEY_SECURE_WINDOW = "secure_window"
private const val KEY_GPC = "send_gpc"
private const val KEY_ALLOW_PINCH_ZOOM = "allow_pinch_zoom"
private const val KEY_NATIVE_BOOKMARK_MODE = "native_bookmark_mode"

/**
 * Version of what is stored here. Missing (0) means 1.0.12 or earlier. Stamped on every write so
 * later releases can tell which defaults the saved values were written under.
 */
internal const val KEY_WEB_PRIVACY_SCHEMA = "web_privacy_schema"

/**
 * 2 (1.0.13): Reddit NSFW unblur became opt-in and Reddit/LinkedIn became tap-to-play.
 * 3 (1.0.16): X became tap-to-play so video-heavy timelines stay smooth while scrolling.
 * 4 (2.2.0): "Remove ads from X's data" became on by default, as in Brave.
 * 5 (2.4.0): Instagram's two ad-data switches start off for someone who had turned off its ad hiding.
 * 6 (2.5.0): the calm defaults. Suggested posts on Instagram and LinkedIn and X's For you tab are
 *   hidden, and videos wait for a tap on Instagram and Mastodon too (docs/CALM_RULES.md).
 */
internal const val WEB_PRIVACY_SCHEMA_VERSION = 6

/**
 * What Crux does when the person taps a site's own bookmark or save button (X, Reddit). Crux only
 * listens to the tap; it never presses anything on the site.
 */
internal enum class NativeBookmarkMode {
    /** A snackbar offers to also save the post to Crux. */
    Ask,

    /** The post is saved to the Crux reading list at once, with a short confirmation. */
    Always,

    /** Nothing happens in Crux. */
    Off,
    ;

    companion object {
        val Default: NativeBookmarkMode = Ask

        fun fromName(name: String?): NativeBookmarkMode = entries.firstOrNull { it.name == name } ?: Default
    }
}

/** What the live tab does for one native bookmark tap under a given [NativeBookmarkMode]. */
internal enum class NativeBookmarkReaction { Ignore, OfferSnackbar, SaveSilently }

/**
 * The Ask / Always / Off setting covers only X and Reddit (what the setting says). On other sites a
 * native save tap keeps the old behaviour: null, meaning open the save sheet for the person to decide.
 */
internal fun nativeBookmarkReactionFor(
    site: LiveWebSite,
    mode: NativeBookmarkMode,
): NativeBookmarkReaction? = if (site == LiveWebSite.X || site == LiveWebSite.Reddit) mode.reaction() else null

internal fun NativeBookmarkMode.reaction(): NativeBookmarkReaction =
    when (this) {
        NativeBookmarkMode.Ask -> NativeBookmarkReaction.OfferSnackbar
        NativeBookmarkMode.Always -> NativeBookmarkReaction.SaveSilently
        NativeBookmarkMode.Off -> NativeBookmarkReaction.Ignore
    }

private fun protectionKey(site: LiveWebSite) = "protection.${site.name}"

private fun autoplayKey(site: LiveWebSite) = "block_autoplay_v2.${site.name}"

private fun tweakKey(tweak: SiteTweak) = "tweak_v2.${tweak.name}"

private fun hidingKey(site: LiveWebSite) = "hiding.${site.name}"

/**
 * A switch added later that starts off where the switch it extends had been turned off, with the
 * schema that added it.
 */
internal data class FollowsEarlierOff(
    val tweak: SiteTweak,
    val earlier: SiteTweak,
    val schema: Int,
)

/**
 * Instagram's ad-data switches (2.4.0) are on by default, but someone who had turned off Instagram's
 * "Hide ads and sponsored posts" did not choose to have Crux handle Instagram's ads, so for them they
 * start off. Used by the settings migration and by backup imports.
 */
internal val TWEAKS_FOLLOWING_AN_EARLIER_OFF =
    listOf(
        FollowsEarlierOff(SiteTweak.InstagramStoryReelAdData, earlier = SiteTweak.InstagramAds, schema = 5),
        FollowsEarlierOff(SiteTweak.InstagramFeedAdData, earlier = SiteTweak.InstagramAds, schema = 5),
    )

/** Sites whose saved autoplay value is reset once by the schema 2 migration. */
private val SCHEMA_2_AUTOPLAY_RESET = listOf(LiveWebSite.Reddit, LiveWebSite.LinkedIn)

/** What the schema 6 migration puts back on its new default, once. */
private val SCHEMA_6_TWEAK_RESET = listOf(SiteTweak.InstagramSuggested, SiteTweak.LinkedInSuggested, SiteTweak.XHideForYou)
private val SCHEMA_6_AUTOPLAY_RESET = listOf(LiveWebSite.Instagram, LiveWebSite.Mastodon)

/**
 * Sites whose every switch was saved as off: the person wanted the site as it is, public lists
 * included. A new default, or a new switch, must not start hiding things there again.
 */
private fun sitesLeftAsTheyAre(prefs: SharedPreferences): List<LiveWebSite> =
    LiveWebSite.entries.filter { site ->
        val saved = SiteTweak.forSite(site).map(::tweakKey).filter(prefs::contains)
        saved.isNotEmpty() && saved.none { prefs.getBoolean(it, true) }
    }

/**
 * Moves values saved under an older schema onto this release's defaults, once.
 *
 * Because any edit writes every key with the defaults of the time, a saved value under an older
 * schema does not show what the person chose. Each schema step therefore removes only the keys
 * whose default changed in that release, letting the new defaults apply once while keeping every
 * choice made afterward.
 */
internal fun migrateWebPrivacyPrefs(prefs: SharedPreferences) {
    val stored = prefs.getInt(KEY_WEB_PRIVACY_SCHEMA, 0)
    if (stored >= WEB_PRIVACY_SCHEMA_VERSION) return
    prefs.edit(commit = true) {
        if (stored < 2) {
            remove(tweakKey(SiteTweak.RedditUnblurNsfw))
            SCHEMA_2_AUTOPLAY_RESET.forEach { remove(autoplayKey(it)) }
        }
        if (stored < 3) {
            remove(autoplayKey(LiveWebSite.X))
        }
        if (stored < 4) {
            // "Remove ads from X's data" became on by default (December 2026, as in Brave).
            remove(tweakKey(SiteTweak.XFilterAdData))
        }
        // Reads here see the saved state: edits apply only on commit.
        TWEAKS_FOLLOWING_AN_EARLIER_OFF
            .filter { stored < it.schema && !prefs.getBoolean(tweakKey(it.earlier), true) }
            .forEach { putBoolean(tweakKey(it.tweak), false) }
        if (stored < 6) {
            SCHEMA_6_TWEAK_RESET.forEach { remove(tweakKey(it)) }
            SCHEMA_6_AUTOPLAY_RESET.forEach { remove(autoplayKey(it)) }
            sitesLeftAsTheyAre(prefs).flatMap { SiteTweak.forSite(it) }.forEach { putBoolean(tweakKey(it), false) }
        }
        putInt(KEY_WEB_PRIVACY_SCHEMA, WEB_PRIVACY_SCHEMA_VERSION)
    }
}

/**
 * Persists [WebPrivacySettings] in SharedPreferences. Any change writes the full state, so a key
 * that is missing means "use the current default"; a default changed later reaches saved installs
 * only through [migrateWebPrivacyPrefs]. Reads are synchronous because a WebView's scripts and
 * blocking are fixed when it is created.
 */
internal class LiveWebPrivacyStore internal constructor(
    private val prefs: SharedPreferences,
    /** Whether Crux has stepped back from Instagram, asked again for every page. */
    private val care: () -> InstagramCare? = { null },
) {
    private val mutable = MutableStateFlow(migrateThenRead())
    val settings: StateFlow<WebPrivacySettings> = mutable.asStateFlow()

    fun update(transform: (WebPrivacySettings) -> WebPrivacySettings) {
        val next = transform(mutable.value)
        if (next == mutable.value) return
        write(next)
        mutable.update { next }
    }

    fun configFor(site: LiveWebSite): LiveWebConfig = mutable.value.configFor(site, care = care())

    private fun migrateThenRead(): WebPrivacySettings {
        runCatching { migrateWebPrivacyPrefs(prefs) }
            .onFailure { Log.w(TAG, "Web privacy migration failed; reading saved values", it) }
        return read()
    }

    private fun read(): WebPrivacySettings {
        val sites =
            LiveWebSite.entries.associateWith { site ->
                val defaults = SiteWebSettings.defaultsFor(site)
                SiteWebSettings(
                    protection =
                        prefs
                            .getString(protectionKey(site), null)
                            ?.let { name -> ProtectionLevel.entries.firstOrNull { it.name == name } }
                            ?: defaults.protection,
                    tweaks =
                        SiteTweak
                            .forSite(site)
                            .filter { prefs.getBoolean(tweakKey(it), it.defaultOn) }
                            .toSet(),
                    blockAutoplay = prefs.getBoolean(autoplayKey(site), defaults.blockAutoplay),
                    hiding = prefs.getBoolean(hidingKey(site), defaults.hiding),
                )
            }
        val defaults = WebPrivacySettings.Default
        return WebPrivacySettings(
            sites = sites,
            cleanOutgoingLinks = prefs.getBoolean(KEY_CLEAN_LINKS, defaults.cleanOutgoingLinks),
            openLinksInReader = prefs.getBoolean(KEY_OPEN_IN_READER, defaults.openLinksInReader),
            openLinksInCrux = prefs.getBoolean(KEY_OPEN_IN_CRUX, defaults.openLinksInCrux),
            blockThirdPartyCookies = prefs.getBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, defaults.blockThirdPartyCookies),
            rememberTabPosition = prefs.getBoolean(KEY_REMEMBER_TAB_POSITION, defaults.rememberTabPosition),
            hideEngagementCounts = prefs.getBoolean(KEY_HIDE_ENGAGEMENT_COUNTS, defaults.hideEngagementCounts),
            secureWindow = prefs.getBoolean(KEY_SECURE_WINDOW, defaults.secureWindow),
            sendGlobalPrivacyControl = prefs.getBoolean(KEY_GPC, defaults.sendGlobalPrivacyControl),
            allowPinchZoom = prefs.getBoolean(KEY_ALLOW_PINCH_ZOOM, defaults.allowPinchZoom),
            nativeBookmarkMode = NativeBookmarkMode.fromName(prefs.getString(KEY_NATIVE_BOOKMARK_MODE, null)),
        )
    }

    private fun write(settings: WebPrivacySettings) {
        prefs.edit {
            LiveWebSite.entries.forEach { site ->
                val value = settings.site(site)
                putString(protectionKey(site), value.protection.name)
                putBoolean(autoplayKey(site), value.blockAutoplay)
                putBoolean(hidingKey(site), value.hiding)
                SiteTweak.forSite(site).forEach { putBoolean(tweakKey(it), value.isOn(it)) }
            }
            putBoolean(KEY_CLEAN_LINKS, settings.cleanOutgoingLinks)
            putBoolean(KEY_OPEN_IN_READER, settings.openLinksInReader)
            putBoolean(KEY_OPEN_IN_CRUX, settings.openLinksInCrux)
            putBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, settings.blockThirdPartyCookies)
            putBoolean(KEY_REMEMBER_TAB_POSITION, settings.rememberTabPosition)
            putBoolean(KEY_HIDE_ENGAGEMENT_COUNTS, settings.hideEngagementCounts)
            putBoolean(KEY_SECURE_WINDOW, settings.secureWindow)
            putBoolean(KEY_GPC, settings.sendGlobalPrivacyControl)
            putBoolean(KEY_ALLOW_PINCH_ZOOM, settings.allowPinchZoom)
            putString(KEY_NATIVE_BOOKMARK_MODE, settings.nativeBookmarkMode.name)
            putInt(KEY_WEB_PRIVACY_SCHEMA, WEB_PRIVACY_SCHEMA_VERSION)
        }
    }

    fun resetToDefaults() {
        update { WebPrivacySettings.Default }
    }

    companion object {
        private const val TAG = "LiveWebPrivacyStore"

        @Volatile
        private var instance: LiveWebPrivacyStore? = null

        fun get(context: Context): LiveWebPrivacyStore =
            instance ?: synchronized(this) {
                val app = context.applicationContext
                instance ?: LiveWebPrivacyStore(
                    prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                    care = { InstagramCareStore.get(app).state.value },
                ).also { instance = it }
            }
    }
}
