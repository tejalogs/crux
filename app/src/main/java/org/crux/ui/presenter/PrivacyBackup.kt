package org.crux.ui.presenter

import kotlinx.serialization.Serializable
import org.crux.data.privacy.PrivacySettings
import org.crux.data.privacy.normaliseBlockedHost
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.NativeBookmarkMode
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.TWEAKS_FOLLOWING_AN_EARLIER_OFF
import org.crux.ui.screen.home.WEB_PRIVACY_SCHEMA_VERSION
import org.crux.ui.screen.home.WebPrivacySettings

/** Most blocked hosts a backup may add, so a hostile file cannot bloat the policy. */
internal const val MAX_IMPORTED_BLOCKED_HOSTS: Int = 2000

/** Backup form of [PrivacySettings]. Retired flags are left out. */
@Serializable
internal data class PrivacyBackup(
    val loggingEnabled: Boolean = true,
    val scrubTrackingParameters: Boolean = true,
    val blockedHosts: List<String> = emptyList(),
    val requireAppLock: Boolean = false,
)

/** Backup form of one site's live-web settings, with enums stored by name. */
@Serializable
internal data class SiteWebBackup(
    val protection: String = ProtectionLevel.Standard.name,
    /** Tweaks that were on. */
    val tweaks: List<String> = emptyList(),
    /** Tweaks that were known and off, so "off" can be told apart from "did not exist yet". */
    val offTweaks: List<String> = emptyList(),
    /** Null when the file does not say, so the local value is kept. */
    val blockAutoplay: Boolean? = null,
    /** The site's one big switch; null in backups from before 2.5, so the local value is kept. */
    val hiding: Boolean? = null,
)

/** Backup form of [WebPrivacySettings]. */
@Serializable
internal data class WebPrivacyBackup(
    val sites: Map<String, SiteWebBackup> = emptyMap(),
    val cleanOutgoingLinks: Boolean = WebPrivacySettings.Default.cleanOutgoingLinks,
    val openLinksInReader: Boolean? = null,
    val openLinksInCrux: Boolean? = null,
    val blockThirdPartyCookies: Boolean = WebPrivacySettings.Default.blockThirdPartyCookies,
    val rememberTabPosition: Boolean? = null,
    val hideEngagementCounts: Boolean? = null,
    val secureWindow: Boolean = WebPrivacySettings.Default.secureWindow,
    val sendGlobalPrivacyControl: Boolean = WebPrivacySettings.Default.sendGlobalPrivacyControl,
    /** Null in older backups, so the local value is kept. */
    val allowPinchZoom: Boolean? = null,
    /** Null when the file does not say (older backups), so the local value is kept. */
    val nativeBookmarkMode: String? = null,
    /**
     * The settings schema the file was written under ([WEB_PRIVACY_SCHEMA_VERSION]); null in backups
     * from before 2.2. Lets an import drop "off" values that were only the default of their time,
     * as the settings migration does.
     */
    val schema: Int? = null,
)

/** The schema that brought the calm defaults (2.5.0). */
private const val CALM_DEFAULTS_SCHEMA = 6

/** Switches whose default became "on", with the schema that changed it: an older "off" was only the default. */
private val TWEAKS_TURNED_ON_BY_SCHEMA =
    mapOf(
        SiteTweak.XFilterAdData to 4,
        SiteTweak.InstagramSuggested to CALM_DEFAULTS_SCHEMA,
        SiteTweak.LinkedInSuggested to CALM_DEFAULTS_SCHEMA,
        SiteTweak.XHideForYou to CALM_DEFAULTS_SCHEMA,
    )

/** The same for "videos wait for a tap", per site. */
private val TAP_TO_PLAY_BY_SCHEMA = mapOf(LiveWebSite.Instagram to CALM_DEFAULTS_SCHEMA, LiveWebSite.Mastodon to CALM_DEFAULTS_SCHEMA)

internal fun PrivacySettings.toBackup(): PrivacyBackup =
    PrivacyBackup(
        loggingEnabled = loggingEnabled,
        scrubTrackingParameters = scrubTrackingParameters,
        blockedHosts = blockedHosts.sorted(),
        requireAppLock = requireAppLock,
    )

/**
 * Applies an untrusted backup onto this device's policy without ever weakening it: App Lock and
 * scrubbing stay on if either side has them on, and blocked hosts are added to, never replaced.
 */
internal fun PrivacySettings.mergedWith(backup: PrivacyBackup): PrivacySettings {
    val imported =
        backup.blockedHosts
            .asSequence()
            .map { normaliseBlockedHost(it) }
            .filter { it.isNotBlank() }
            .take(MAX_IMPORTED_BLOCKED_HOSTS)
            .toSet()
    return copy(
        requireAppLock = requireAppLock || backup.requireAppLock,
        scrubTrackingParameters = scrubTrackingParameters || backup.scrubTrackingParameters,
        blockedHosts = blockedHosts + imported,
    )
}

internal fun WebPrivacySettings.toBackup(): WebPrivacyBackup =
    WebPrivacyBackup(
        sites =
            LiveWebSite.entries.associate { site ->
                val value = site(site)
                site.name to
                    SiteWebBackup(
                        protection = value.protection.name,
                        tweaks = value.tweaks.map { it.name }.sorted(),
                        offTweaks = SiteTweak.forSite(site).filter { it !in value.tweaks }.map { it.name }.sorted(),
                        blockAutoplay = value.blockAutoplay,
                        hiding = value.hiding,
                    )
            },
        cleanOutgoingLinks = cleanOutgoingLinks,
        openLinksInReader = openLinksInReader,
        openLinksInCrux = openLinksInCrux,
        blockThirdPartyCookies = blockThirdPartyCookies,
        rememberTabPosition = rememberTabPosition,
        hideEngagementCounts = hideEngagementCounts,
        secureWindow = secureWindow,
        sendGlobalPrivacyControl = sendGlobalPrivacyControl,
        allowPinchZoom = allowPinchZoom,
        nativeBookmarkMode = nativeBookmarkMode.name,
        schema = WEB_PRIVACY_SCHEMA_VERSION,
    )

/**
 * Applies an untrusted backup onto this device's live-web settings. Protective switches take the
 * stronger value, Strict protection wins per site, and unknown site, level or tweak names are
 * skipped so a newer or damaged file cannot break the load.
 */
internal fun WebPrivacySettings.mergedWith(backup: WebPrivacyBackup): WebPrivacySettings {
    var next = this
    backup.sites.forEach { (siteName, saved) ->
        val site = LiveWebSite.fromName(siteName) ?: return@forEach
        val level = ProtectionLevel.entries.firstOrNull { it.name == saved.protection }
        val allowed = SiteTweak.forSite(site).associateBy { it.name }
        val on = saved.tweaks.mapNotNull { allowed[it] }.toSet()
        val schema = backup.schema ?: 0
        val oldDefaults = TWEAKS_TURNED_ON_BY_SCHEMA.filterValues { schema < it }.keys
        val followingOff =
            TWEAKS_FOLLOWING_AN_EARLIER_OFF
                .filter { schema < it.schema && it.earlier.name in saved.offTweaks && it.earlier.name !in saved.tweaks }
                .mapNotNull { allowed[it.tweak.name] }
        // Every switch off meant "leave this site as it is", so switches added since stay off there too.
        val leftAsItIs = schema < CALM_DEFAULTS_SCHEMA && saved.tweaks.isEmpty() && saved.offTweaks.isNotEmpty()
        val off =
            if (leftAsItIs) {
                allowed.values.toSet()
            } else {
                (saved.offTweaks.mapNotNull { allowed[it] } + followingOff).toSet() - on - oldDefaults
            }
        // An older "videos may play by themselves" was only the default of its time.
        val oldAutoplay = saved.blockAutoplay == false && schema < (TAP_TO_PLAY_BY_SCHEMA[site] ?: 0)
        next =
            next.updateSite(site) { local: SiteWebSettings ->
                local.copy(
                    protection = if (level == ProtectionLevel.Strict) ProtectionLevel.Strict else local.protection,
                    tweaks = mergeTweaks(local.tweaks, on, off, allowed.values, knowsOff = saved.offTweaks.isNotEmpty()),
                    blockAutoplay = saved.blockAutoplay?.takeUnless { oldAutoplay } ?: local.blockAutoplay,
                    hiding = saved.hiding ?: local.hiding,
                )
            }
    }
    return next.copy(
        cleanOutgoingLinks = next.cleanOutgoingLinks || backup.cleanOutgoingLinks,
        openLinksInReader = backup.openLinksInReader ?: next.openLinksInReader,
        openLinksInCrux = backup.openLinksInCrux ?: next.openLinksInCrux,
        blockThirdPartyCookies = next.blockThirdPartyCookies || backup.blockThirdPartyCookies,
        rememberTabPosition = backup.rememberTabPosition ?: next.rememberTabPosition,
        hideEngagementCounts = backup.hideEngagementCounts ?: next.hideEngagementCounts,
        secureWindow = next.secureWindow || backup.secureWindow,
        sendGlobalPrivacyControl = next.sendGlobalPrivacyControl || backup.sendGlobalPrivacyControl,
        // A comfort setting, not a protection, so the backup value wins.
        allowPinchZoom = backup.allowPinchZoom ?: next.allowPinchZoom,
        nativeBookmarkMode =
            backup.nativeBookmarkMode?.let { name -> NativeBookmarkMode.entries.firstOrNull { it.name == name } }
                ?: next.nativeBookmarkMode,
    )
}

/**
 * Tweaks the backup names as on or off take that value. A tweak it does not mention did not exist
 * when the backup was made and keeps its local value. Legacy entries with no off list cannot say
 * which tweaks were known, so only default-on ones keep their local value there.
 */
private fun mergeTweaks(
    local: Set<SiteTweak>,
    on: Set<SiteTweak>,
    off: Set<SiteTweak>,
    all: Collection<SiteTweak>,
    knowsOff: Boolean,
): Set<SiteTweak> =
    all.filterTo(mutableSetOf()) { tweak ->
        when (tweak) {
            in on -> true
            in off -> false
            else -> (knowsOff || tweak.defaultOn) && tweak in local
        }
    }
