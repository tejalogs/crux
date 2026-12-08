package org.crux.ui.screen.settings

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Lock
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.privacy.PrivacySettings
import org.crux.data.privacy.PrivacySettingsRepository
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.FAIcon
import org.crux.ui.component.SwitchListItem
import org.crux.ui.lock.AppLock
import org.crux.ui.lock.AppLockToggleAction
import org.crux.ui.lock.appLockToggleAction
import org.crux.ui.lock.deviceCredentialIntent
import org.crux.ui.lock.isDeviceSecure
import org.crux.ui.screen.home.LiveWebPrivacyCounters
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.single
import org.koin.compose.koinInject

/**
 * Privacy controls.
 *
 * Every toggle is a real restriction the client enforces itself. The Privacy Checkup is the one
 * exception: it only opens each site's own settings pages, where the person asks the site to
 * collect or use less. The limits card says plainly what no client can stop inside a signed-in site.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacySettingsScreen(
    onBack: () -> Unit,
    toTrafficLog: () -> Unit,
    toPrivacyTweaks: () -> Unit,
    toPrivacyCheckup: () -> Unit = {},
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val repository = koinInject<PrivacySettingsRepository>()
    val settings by repository.settings().collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val webStore = remember(context) { LiveWebPrivacyStore.get(context) }
    val web by webStore.settings.collectAsState()

    fun update(transform: (PrivacySettings) -> PrivacySettings) {
        scope.launch { repository.update(transform(settings)) }
    }

    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = { Text(text = stringResource(id = R.string.settings_privacy_security_title)) },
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
                    .padding(horizontal = screenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Real totals from the web tabs: refused requests (Strict sites) and link cleaning.
            val counters = LiveWebPrivacyCounters.get(LocalContext.current)
            val blockedTrackers by counters.blockedRequests.collectAsState()
            val strippedParams by counters.parametersRemoved.collectAsState()

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            FAIcon(
                                imageVector = FontAwesomeIcons.Solid.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.privacy_hub_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(id = R.string.privacy_hub_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    // Live Egress Stats Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EgressMetricBadge(
                            value = "$blockedTrackers",
                            label = stringResource(id = R.string.privacy_blocked_trackers),
                            color = if (blockedTrackers > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        EgressMetricBadge(
                            value = "$strippedParams",
                            label = stringResource(id = R.string.privacy_params_stripped),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            SecuritySection(
                settings = settings,
                web = web,
                update = ::update,
                onWebChange = webStore::update,
            )
            CleanLinksSection(
                settings = settings,
                web = web,
                update = ::update,
                onWebChange = webStore::update,
            )
            WebProtectionSection(
                web = web,
                onWebChange = webStore::update,
                toPrivacyTweaks = toPrivacyTweaks,
            )

            SegmentedListItemLike(
                title = stringResource(id = R.string.privacy_checkup_title),
                description = stringResource(id = R.string.privacy_checkup_entry_description),
                shapes = ListItemDefaults.single(),
                onClick = toPrivacyCheckup,
            )

            // The Privacy Checkup row above is the one way in; the card only states the limits.
            PrivacyLimitsCard()

            TrafficLogSection(
                settings = settings,
                update = ::update,
                toTrafficLog = toTrafficLog,
            )
        }
    }
}

private typealias PrivacyUpdate = ((PrivacySettings) -> PrivacySettings) -> Unit
private typealias WebUpdate = ((WebPrivacySettings) -> WebPrivacySettings) -> Unit

@Composable
private fun SecuritySection(
    settings: PrivacySettings,
    web: WebPrivacySettings,
    update: PrivacyUpdate,
    onWebChange: WebUpdate,
) {
    Column {
        SettingsSectionHeader(text = stringResource(id = R.string.settings_section_security))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            val context = LocalContext.current
            val needsScreenLockMessage = stringResource(id = R.string.settings_privacy_app_lock_needs_screen_lock)
            val confirmToTurnOff =
                rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    val confirmed = result.resultCode == Activity.RESULT_OK
                    AppLock.onConfirmPromptFinished(success = confirmed)
                    if (confirmed) update { s -> s.copy(requireAppLock = false) }
                }
            PrivacyToggle(
                title = stringResource(id = R.string.settings_privacy_app_lock),
                modifier = Modifier.settingsSearchTarget("app_lock"),
                description = stringResource(id = R.string.settings_privacy_app_lock_description),
                checked = settings.requireAppLock,
                shapes = ListItemDefaults.first(),
            ) { enable ->
                when (appLockToggleAction(enable = enable, deviceSecure = context.isDeviceSecure())) {
                    AppLockToggleAction.Save -> {
                        update { s -> s.copy(requireAppLock = enable) }
                    }

                    AppLockToggleAction.NeedsScreenLock -> {
                        Toast.makeText(context, needsScreenLockMessage, Toast.LENGTH_LONG).show()
                    }

                    AppLockToggleAction.ConfirmFirst -> {
                        val intent = context.deviceCredentialIntent()
                        if (intent == null) {
                            update { s -> s.copy(requireAppLock = false) }
                        } else if (AppLock.beginConfirmPrompt()) {
                            runCatching { confirmToTurnOff.launch(intent) }
                                .onFailure { AppLock.onConfirmPromptFinished(success = false) }
                        }
                    }
                }
            }
            PrivacyToggle(
                title = stringResource(id = R.string.web_tweaks_secure_window),
                modifier = Modifier.settingsSearchTarget("secure_window"),
                description = stringResource(id = R.string.web_tweaks_secure_window_description),
                checked = web.secureWindow,
                shapes = ListItemDefaults.last(),
            ) { on -> onWebChange { it.copy(secureWindow = on) } }
        }
    }
}

@Composable
private fun CleanLinksSection(
    settings: PrivacySettings,
    web: WebPrivacySettings,
    update: PrivacyUpdate,
    onWebChange: WebUpdate,
) {
    Column {
        SettingsSectionHeader(text = stringResource(id = R.string.settings_section_clean_links))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            PrivacyToggle(
                title = stringResource(id = R.string.settings_privacy_clean_links_feeds),
                modifier = Modifier.settingsSearchTarget("clean_links_feeds"),
                description = stringResource(id = R.string.settings_privacy_scrub_tracking_description),
                checked = settings.scrubTrackingParameters,
                shapes = ListItemDefaults.first(),
            ) { on -> update { s -> s.copy(scrubTrackingParameters = on) } }
            PrivacyToggle(
                title = stringResource(id = R.string.settings_privacy_clean_links_web),
                modifier = Modifier.settingsSearchTarget("clean_links_web"),
                description = stringResource(id = R.string.web_tweaks_clean_links_description),
                checked = web.cleanOutgoingLinks,
                shapes = ListItemDefaults.last(),
            ) { on -> onWebChange { it.copy(cleanOutgoingLinks = on) } }
        }
    }
}

@Composable
private fun WebProtectionSection(
    web: WebPrivacySettings,
    onWebChange: WebUpdate,
    toPrivacyTweaks: () -> Unit,
) {
    Column {
        SettingsSectionHeader(text = stringResource(id = R.string.settings_section_web_protection))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            PrivacyToggle(
                title = stringResource(id = R.string.web_tweaks_block_third_party_cookies),
                modifier = Modifier.settingsSearchTarget("third_party_cookies"),
                description = stringResource(id = R.string.web_tweaks_block_third_party_cookies_description),
                checked = web.blockThirdPartyCookies,
                shapes = ListItemDefaults.first(),
            ) { on -> onWebChange { it.copy(blockThirdPartyCookies = on) } }
            PrivacyToggle(
                title = stringResource(id = R.string.web_tweaks_gpc),
                modifier = Modifier.settingsSearchTarget("gpc"),
                description = stringResource(id = R.string.web_tweaks_gpc_description),
                checked = web.sendGlobalPrivacyControl,
                shapes = ListItemDefaults.item(),
            ) { on -> onWebChange { it.copy(sendGlobalPrivacyControl = on) } }
            SegmentedListItemLike(
                title = stringResource(id = R.string.web_tweaks_title),
                description = stringResource(id = R.string.settings_site_tweaks_subtitle),
                shapes = ListItemDefaults.last(),
                onClick = toPrivacyTweaks,
            )
        }
    }
}

@Composable
private fun TrafficLogSection(
    settings: PrivacySettings,
    update: PrivacyUpdate,
    toTrafficLog: () -> Unit,
) {
    Column {
        SettingsSectionHeader(text = stringResource(id = R.string.settings_privacy_traffic_log_title))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            PrivacyToggle(
                title = stringResource(id = R.string.settings_privacy_traffic_log),
                modifier = Modifier.settingsSearchTarget("record_requests"),
                description = stringResource(id = R.string.settings_privacy_traffic_log_description),
                checked = settings.loggingEnabled,
                shapes = ListItemDefaults.first(),
            ) { on -> update { s -> s.copy(loggingEnabled = on) } }
            SegmentedListItemLike(
                title = stringResource(id = R.string.settings_privacy_traffic_log_title),
                description = stringResource(id = R.string.settings_privacy_traffic_log_open_description),
                shapes = ListItemDefaults.last(),
                onClick = toTrafficLog,
            )
        }
    }
}

@Composable
private fun PrivacyToggle(
    title: String,
    description: String,
    checked: Boolean,
    shapes: ListItemShapes = ListItemDefaults.item(),
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    SwitchListItem(
        modifier = modifier,
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = shapes,
        supportingContent = { Text(text = description) },
    ) {
        Text(text = title)
    }
}

@Composable
private fun SegmentedListItemLike(
    title: String,
    description: String,
    onClick: () -> Unit,
    shapes: ListItemShapes = ListItemDefaults.item(),
    trailing: (@Composable () -> Unit)? = null,
) {
    androidx.compose.material3.SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        content = { Text(text = title) },
        supportingContent = { Text(text = description) },
        trailingContent = trailing,
    )
}

@Composable
private fun EgressMetricBadge(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
