package org.crux.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ChevronRight
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.net.toUri
import org.crux.BuildConfig
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.FAIcon
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge
import org.crux.ui.screen.home.LiveWebPrivacyCounters
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SiteReportInfo
import org.crux.ui.screen.home.SiteRuleHealth
import org.crux.ui.screen.home.SiteRulesPrefs
import org.crux.ui.screen.home.SiteRulesStore
import org.crux.ui.screen.home.siteReportUrl
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.theme.screenHorizontalPadding

@StringRes
private fun SiteTweak.labelRes(): Int =
    when (this) {
        SiteTweak.InstagramAds -> R.string.web_tweak_instagram_ads
        SiteTweak.InstagramSuggested -> R.string.web_tweak_instagram_suggested
        SiteTweak.InstagramAppPrompts -> R.string.web_tweak_instagram_app_prompts
        SiteTweak.InstagramReels -> R.string.web_tweak_instagram_reels
        SiteTweak.InstagramExplore -> R.string.web_tweak_instagram_explore
        SiteTweak.InstagramAi -> R.string.web_tweak_instagram_ai
        SiteTweak.InstagramStories -> R.string.web_tweak_instagram_stories
        SiteTweak.XPromoted -> R.string.web_tweak_x_promoted
        SiteTweak.XWhoToFollow -> R.string.web_tweak_x_who_to_follow
        SiteTweak.XTrends -> R.string.web_tweak_x_trends
        SiteTweak.XPremiumGrok -> R.string.web_tweak_x_premium_grok
        SiteTweak.XSpaces -> R.string.web_tweak_x_spaces
        SiteTweak.XAppPrompts -> R.string.web_tweak_x_app_prompts
        SiteTweak.XHideForYou -> R.string.web_tweak_x_hide_for_you
        SiteTweak.LinkedInPromoted -> R.string.web_tweak_linkedin_promoted
        SiteTweak.LinkedInSuggested -> R.string.web_tweak_linkedin_suggested
        SiteTweak.LinkedInPremium -> R.string.web_tweak_linkedin_premium
        SiteTweak.LinkedInAppPrompts -> R.string.web_tweak_linkedin_app_prompts
        SiteTweak.LinkedInNews -> R.string.web_tweak_linkedin_news
        SiteTweak.LinkedInAi -> R.string.web_tweak_linkedin_ai
        SiteTweak.LinkedInJobsAndGames -> R.string.web_tweak_linkedin_games
        SiteTweak.RedditPromoted -> R.string.web_tweak_reddit_promoted
        SiteTweak.RedditNags -> R.string.web_tweak_reddit_nags
        SiteTweak.RedditRecommended -> R.string.web_tweak_reddit_recommended
        SiteTweak.RedditAi -> R.string.web_tweak_reddit_ai
        SiteTweak.RedditTrending -> R.string.web_tweak_reddit_trending
        SiteTweak.RedditUnblurNsfw -> R.string.web_tweak_reddit_unblur_nsfw
        SiteTweak.MastodonTrending -> R.string.web_tweak_mastodon_trending
        SiteTweak.XDiscoverMore -> R.string.web_tweak_x_discover_more
        SiteTweak.XHideVideos -> R.string.web_tweak_x_hide_videos
        SiteTweak.InstagramHideVideos -> R.string.web_tweak_instagram_hide_videos
        SiteTweak.XFilterAdData -> R.string.web_tweak_x_filter_ad_data
        SiteTweak.InstagramStoryReelAdData -> R.string.web_tweak_instagram_story_reel_ad_data
        SiteTweak.InstagramFeedAdData -> R.string.web_tweak_instagram_feed_ad_data
        SiteTweak.XPromoReplies -> R.string.web_tweak_x_promo_replies
    }

@StringRes
private fun SiteTweak.descriptionRes(): Int? =
    when (this) {
        SiteTweak.InstagramSuggested -> R.string.web_tweak_instagram_suggested_description
        SiteTweak.XHideForYou -> R.string.web_tweak_x_hide_for_you_description
        SiteTweak.XDiscoverMore -> R.string.web_tweak_x_discover_more_description
        SiteTweak.XHideVideos -> R.string.web_tweak_x_hide_videos_description
        SiteTweak.InstagramHideVideos -> R.string.web_tweak_instagram_hide_videos_description
        SiteTweak.XFilterAdData -> R.string.web_tweak_x_filter_ad_data_description
        SiteTweak.InstagramStoryReelAdData -> R.string.web_tweak_instagram_story_reel_ad_data_description
        SiteTweak.InstagramFeedAdData -> R.string.web_tweak_instagram_feed_ad_data_description
        SiteTweak.XPromoReplies -> R.string.web_tweak_x_promo_replies_description
        SiteTweak.RedditUnblurNsfw -> R.string.web_tweak_reddit_unblur_nsfw_description
        else -> null
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacyTweaksScreen(
    onBack: () -> Unit,
    onOpenSiteUrl: (LiveWebSite, String) -> Unit = { _, _ -> },
    onOpenRoute: (Route) -> Unit = {},
) {
    val context = LocalContext.current
    val store = remember(context) { LiveWebPrivacyStore.get(context) }
    val settings by store.settings.collectAsState()
    val counters = remember(context) { LiveWebPrivacyCounters.get(context) }
    val blockedBySite by counters.blockedRequestsBySite.collectAsState()
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = { Text(text = stringResource(id = R.string.web_tweaks_title)) },
                navigationIcon = { BackButton(onBack = onBack) },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) { paddingValues ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(id = R.string.web_tweaks_reload_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MovedNote(onOpenRoute = onOpenRoute)
            PausedNotes()
            LeakNotes()
            CruxPlatform.entries
                .mapNotNull { platform -> platform.site?.let { platform to it } }
                .forEach { (platform, site) ->
                    SiteCard(
                        platform = platform,
                        site = site,
                        settings = settings,
                        blockedCount = blockedBySite[site] ?: 0L,
                        onChange = store::update,
                        onOpenSiteUrl = onOpenSiteUrl,
                    )
                }
        }
    }
}

@Composable
private fun SiteCard(
    platform: CruxPlatform,
    site: LiveWebSite,
    settings: WebPrivacySettings,
    blockedCount: Long,
    onChange: ((WebPrivacySettings) -> WebPrivacySettings) -> Unit,
    onOpenSiteUrl: (LiveWebSite, String) -> Unit,
) {
    val siteSettings = settings.site(site)
    val tweaksForSite = remember(site) { SiteTweak.forSite(site) }
    val enabledCount = tweaksForSite.count { siteSettings.isOn(it) }
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(targetValue = if (expanded) 90f else 0f, label = "siteCardChevron")
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlatformBadge(platform = platform, size = 36.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = platform.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val levelLabel =
                        stringResource(
                            if (siteSettings.protection == ProtectionLevel.Strict) R.string.web_tweaks_strict else R.string.web_tweaks_standard,
                        )
                    val summary =
                        if (blockedCount > 0L) {
                            stringResource(
                                R.string.web_tweaks_site_summary_blocked,
                                levelLabel,
                                enabledCount,
                                tweaksForSite.size,
                                blockedCount.toInt(),
                            )
                        } else {
                            stringResource(
                                R.string.web_tweaks_site_summary,
                                levelLabel,
                                enabledCount,
                                tweaksForSite.size,
                            )
                        }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SectionLabel(R.string.web_tweaks_protection)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProtectionLevel.entries.forEach { level ->
                            FilterChip(
                                selected = siteSettings.protection == level,
                                onClick = { onChange { it.updateSite(site) { s -> s.withProtection(level) } } },
                                label = {
                                    Text(
                                        text =
                                            stringResource(
                                                if (level == ProtectionLevel.Standard) R.string.web_tweaks_standard else R.string.web_tweaks_strict,
                                            ),
                                    )
                                },
                            )
                        }
                    }
                    val strict = siteSettings.protection == ProtectionLevel.Strict
                    Text(
                        text =
                            stringResource(
                                when {
                                    strict -> R.string.web_tweaks_strict_description
                                    site == LiveWebSite.Instagram -> R.string.web_tweaks_standard_description_instagram
                                    site == LiveWebSite.LinkedIn -> R.string.web_tweaks_standard_description_hide_only
                                    else -> R.string.web_tweaks_standard_description
                                },
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (strict && site.isSignedInAccount) {
                        Text(
                            text = stringResource(R.string.web_tweaks_strict_account_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    SectionLabel(R.string.web_tweaks_focus_header)
                    tweaksForSite.forEach { tweak ->
                        ToggleRow(
                            title = stringResource(tweak.labelRes()),
                            description = tweak.descriptionRes()?.let { stringResource(it) },
                            checked = siteSettings.isOn(tweak),
                            onCheckedChange = { on -> onChange { it.updateSite(site) { s -> s.withTweak(tweak, on) } } },
                        )
                    }
                    ToggleRow(
                        title = stringResource(R.string.web_tweaks_block_autoplay),
                        description = stringResource(R.string.web_tweaks_block_autoplay_description),
                        checked = siteSettings.blockAutoplay,
                        onCheckedChange = { on -> onChange { it.updateSite(site) { s -> s.withBlockAutoplay(on) } } },
                    )

                    Text(
                        text = stringResource(R.string.web_tweaks_ai_privacy_note, platform.displayName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { onOpenSiteUrl(site, site.aiPrivacyUrl) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.web_tweaks_ai_privacy_button))
                    }
                    ReportAdsRow(site = site, settings = settings)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ToggleRow(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Passive: the row owns the tap and the state; keep the row height.
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
    }
}

/** One note per site whose page changed under some switches, so they were paused this session. */
@Composable
private fun PausedNotes() {
    val pausedBySite by SiteRuleHealth.paused.collectAsState()
    CruxPlatform.entries
        .mapNotNull { platform -> platform.site?.let { site -> pausedBySite[site]?.takeIf { it.isNotEmpty() }?.let { platform to it } } }
        .forEach { (platform, tweaks) ->
            val names = tweaks.sortedBy { it.ordinal }.map { stringResource(it.labelRes()) }.joinToString(", ")
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.web_tweaks_paused_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(R.string.web_tweaks_paused_body, platform.displayName, names),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
}

/** One note per site whose ads got past its data filter this session (only X has one). */
@Composable
private fun LeakNotes() {
    val leaksBySite by SiteRuleHealth.leaks.collectAsState()
    CruxPlatform.entries
        .mapNotNull { platform -> platform.site?.let { site -> leaksBySite[site]?.takeIf { it > 0 }?.let { platform to it } } }
        .forEach { (platform, count) ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.web_tweaks_leak_title, platform.displayName),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = pluralStringResource(R.plurals.web_tweaks_leak_body, count, count, platform.displayName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }
}

/**
 * "I still see ads": opens a filled-in GitHub issue in the browser. It carries only the app
 * and Android versions, the site's protection and switches, the fixes setting and version, and the
 * session's ad-leak count; the person reads it and decides to send it.
 */
@Composable
private fun ReportAdsRow(
    site: LiveWebSite,
    settings: WebPrivacySettings,
) {
    val context = LocalContext.current
    val leaks by SiteRuleHealth.leaks.collectAsState()
    val siteSettings = settings.site(site)
    Text(
        text = stringResource(R.string.web_tweaks_report_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
        onClick = {
            val prefs = SiteRulesPrefs.get(context)
            val url =
                siteReportUrl(
                    SiteReportInfo(
                        site = site,
                        appVersion = BuildConfig.VERSION_NAME,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        androidSdk = Build.VERSION.SDK_INT,
                        protection = siteSettings.protection,
                        switchesOn = SiteTweak.forSite(site).filter { siteSettings.isOn(it) },
                        siteFixesOn = prefs.enabled.value,
                        siteFixesVersion = SiteRulesStore.overlay.value.version,
                        leaksThisSession = leaks[site] ?: 0,
                    ),
                )
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(context, R.string.web_tweaks_report_no_browser, Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = stringResource(R.string.web_tweaks_report_button))
    }
}

@Composable
private fun MovedNote(onOpenRoute: (Route) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.settings_web_tweaks_moved_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onOpenRoute(Route.Settings.Privacy) }) {
                    Text(text = stringResource(R.string.settings_privacy_security_title))
                }
                TextButton(onClick = { onOpenRoute(Route.Settings.Behavior) }) {
                    Text(text = stringResource(R.string.settings_browsing_title))
                }
            }
        }
    }
}
