package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.data.datastore.model.AppSettings
import org.crux.data.datastore.model.TimelineAutoRefreshInterval
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.component.SwitchListItem
import org.crux.ui.model.takeSuccessOr
import org.crux.ui.presenter.SettingsPresenter
import org.crux.ui.presenter.invoke
import org.crux.ui.presenter.settings.LinkOpenDefaultsPresenter
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.NativeBookmarkMode
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.single

internal fun nativeBookmarkModeLabelRes(mode: NativeBookmarkMode): Int =
    when (mode) {
        NativeBookmarkMode.Ask -> R.string.web_native_bookmark_ask
        NativeBookmarkMode.Always -> R.string.web_native_bookmark_always
        NativeBookmarkMode.Off -> R.string.web_native_bookmark_off
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BehaviorScreen(
    toLinkOpenDefaults: () -> Unit,
    onBack: () -> Unit,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val state by producePresenter("behavior_settings") {
        remember { SettingsPresenter() }.invoke()
    }
    val appSettings = state.appSettings.takeSuccessOr(AppSettings(version = ""))
    val context = LocalContext.current
    val webStore = remember(context) { LiveWebPrivacyStore.get(context) }
    val web by webStore.settings.collectAsState()
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_browsing_title))
                },
                navigationIcon = {
                    BackButton(onBack = onBack)
                },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier =
            Modifier
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(it)
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            Text(
                text = stringResource(id = R.string.settings_browsing_links_info),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            RefreshSection(appSettings = appSettings, state = state)
            LinksSection(
                web = web,
                webStore = webStore,
                toLinkOpenDefaults = toLinkOpenDefaults,
            )
            WebTabsSection(
                appSettings = appSettings,
                state = state,
                web = web,
                webStore = webStore,
            )
            GeneralSection(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RefreshSection(
    appSettings: AppSettings,
    state: SettingsPresenter.State,
) {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_browser_refresh_header))
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("refresh_on_launch"),
        checked = appSettings.refreshHomeTimelineOnLaunch,
        onCheckedChange = state::updateRefreshHomeTimelineOnLaunch,
        shapes = ListItemDefaults.first(),
        supportingContent = {
            Text(text = stringResource(id = R.string.settings_refresh_home_timeline_on_launch_description))
        },
        content = {
            Text(text = stringResource(id = R.string.settings_refresh_home_timeline_on_launch))
        },
    )
    SingleChoiceSettingsItem(
        modifier = Modifier.settingsSearchTarget("auto_refresh"),
        headline = {
            Text(text = stringResource(id = R.string.settings_home_timeline_auto_refresh_interval))
        },
        supporting = {
            Text(text = stringResource(id = R.string.settings_home_timeline_auto_refresh_interval_description))
        },
        items =
            persistentMapOf(
                TimelineAutoRefreshInterval.DISABLED to
                    stringResource(id = R.string.settings_auto_refresh_disabled),
                TimelineAutoRefreshInterval.ONE_MINUTE to
                    stringResource(id = R.string.settings_auto_refresh_one_minute),
                TimelineAutoRefreshInterval.FIVE_MINUTES to
                    stringResource(id = R.string.settings_auto_refresh_five_minutes),
                TimelineAutoRefreshInterval.FIFTEEN_MINUTES to
                    stringResource(id = R.string.settings_auto_refresh_fifteen_minutes),
                TimelineAutoRefreshInterval.THIRTY_MINUTES to
                    stringResource(id = R.string.settings_auto_refresh_thirty_minutes),
                TimelineAutoRefreshInterval.ONE_HOUR to
                    stringResource(id = R.string.settings_auto_refresh_one_hour),
            ),
        selected = appSettings.homeTimelineAutoRefreshInterval,
        onSelected = state::updateHomeTimelineAutoRefreshInterval,
        shapes = ListItemDefaults.last(),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LinksSection(
    web: WebPrivacySettings,
    webStore: LiveWebPrivacyStore,
    toLinkOpenDefaults: () -> Unit,
) {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_section_links))
    SegmentedListItem(
        onClick = toLinkOpenDefaults,
        shapes = ListItemDefaults.first(),
        content = {
            Text(text = stringResource(id = R.string.settings_link_open_defaults_title))
        },
        supportingContent = {
            Text(text = stringResource(id = R.string.settings_link_open_defaults_description))
        },
    )
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("open_in_reader"),
        checked = web.openLinksInReader,
        onCheckedChange = { on -> webStore.update { it.copy(openLinksInReader = on) } },
        shapes = ListItemDefaults.last(),
        supportingContent = {
            Text(text = stringResource(id = R.string.web_tweaks_open_in_reader_description))
        },
        content = {
            Text(text = stringResource(id = R.string.web_tweaks_open_in_reader))
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WebTabsSection(
    appSettings: AppSettings,
    state: SettingsPresenter.State,
    web: WebPrivacySettings,
    webStore: LiveWebPrivacyStore,
) {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_section_web_tabs))
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("unread_dots"),
        checked = appSettings.unreadDotsOnTabs,
        onCheckedChange = { state.updateAppSettings { copy(unreadDotsOnTabs = !unreadDotsOnTabs) } },
        shapes = ListItemDefaults.first(),
        supportingContent = {
            Text(text = stringResource(id = R.string.settings_unread_dots_description))
        },
        content = {
            Text(text = stringResource(id = R.string.settings_unread_dots_title))
        },
    )
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("remember_tab"),
        checked = web.rememberTabPosition,
        onCheckedChange = { on -> webStore.update { it.copy(rememberTabPosition = on) } },
        shapes = ListItemDefaults.item(),
        supportingContent = {
            Text(text = stringResource(id = R.string.web_tweaks_remember_tab_position_description))
        },
        content = {
            Text(text = stringResource(id = R.string.web_tweaks_remember_tab_position))
        },
    )
    SingleChoiceSettingsItem(
        modifier = Modifier.settingsSearchTarget("native_bookmark"),
        headline = { Text(text = stringResource(id = R.string.web_native_bookmark_title)) },
        supporting = { Text(text = stringResource(id = R.string.web_native_bookmark_description)) },
        items =
            persistentMapOf(
                NativeBookmarkMode.Ask to stringResource(id = nativeBookmarkModeLabelRes(NativeBookmarkMode.Ask)),
                NativeBookmarkMode.Always to stringResource(id = nativeBookmarkModeLabelRes(NativeBookmarkMode.Always)),
                NativeBookmarkMode.Off to stringResource(id = nativeBookmarkModeLabelRes(NativeBookmarkMode.Off)),
            ),
        selected = web.nativeBookmarkMode,
        onSelected = { mode -> webStore.update { it.copy(nativeBookmarkMode = mode) } },
        shapes = ListItemDefaults.item(),
    )
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("engagement_counts"),
        checked = web.hideEngagementCounts,
        onCheckedChange = { on -> webStore.update { it.copy(hideEngagementCounts = on) } },
        shapes = ListItemDefaults.item(),
        supportingContent = {
            Text(text = stringResource(id = R.string.web_tweaks_calm_metrics_description))
        },
        content = {
            Text(text = stringResource(id = R.string.web_tweaks_calm_metrics))
        },
    )
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("pinch_zoom"),
        checked = web.allowPinchZoom,
        onCheckedChange = { on -> webStore.update { it.copy(allowPinchZoom = on) } },
        shapes = ListItemDefaults.last(),
        supportingContent = {
            Text(text = stringResource(id = R.string.web_tweaks_pinch_zoom_description))
        },
        content = {
            Text(text = stringResource(id = R.string.web_tweaks_pinch_zoom))
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GeneralSection(state: SettingsPresenter.State) {
    val globalAppearance = LocalGlobalAppearance.current
    SettingsSectionHeader(text = stringResource(id = R.string.settings_section_general))
    SwitchListItem(
        modifier = Modifier.settingsSearchTarget("haptics"),
        checked = globalAppearance.hapticsEnabled,
        onCheckedChange = { on -> state.update(AppearanceKeys.HapticsEnabled, on) },
        shapes = ListItemDefaults.single(),
        supportingContent = {
            Text(text = stringResource(id = R.string.settings_appearance_haptics_description))
        },
        content = {
            Text(text = stringResource(id = R.string.settings_appearance_haptics))
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LinkOpenDefaultsScreen(onBack: () -> Unit) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val linkOpenDefaultsState by producePresenter("link_open_defaults_settings") {
        remember { LinkOpenDefaultsPresenter() }.invoke()
    }
    val linkOpenTargets = linkOpenDefaultsState.targets.takeSuccessOr(persistentListOf())
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_link_open_defaults_title))
                },
                navigationIcon = {
                    BackButton(onBack = onBack)
                },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier =
            Modifier
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(it)
                    .padding(horizontal = screenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            linkOpenTargets.forEachIndexed { index, target ->
                LinkOpenDefaultSettingsItem(
                    target = target,
                    state = linkOpenDefaultsState,
                    shapes =
                        when (index) {
                            0 -> if (linkOpenTargets.size == 1) ListItemDefaults.single() else ListItemDefaults.first()
                            linkOpenTargets.lastIndex -> ListItemDefaults.last()
                            else -> ListItemDefaults.item()
                        },
                )
            }
        }
    }
}

@Composable
private fun LinkOpenDefaultSettingsItem(
    target: LinkOpenDefaultsPresenter.Target,
    state: LinkOpenDefaultsPresenter.State,
    shapes: ListItemShapes,
) {
    val askLabel = stringResource(id = R.string.settings_link_open_default_ask_every_time)
    val browserLabel = stringResource(id = R.string.deeplink_account_selection_browser)
    var showMenu by remember { mutableStateOf(false) }
    SegmentedListItem(
        checked = showMenu,
        onCheckedChange = { showMenu = it },
        shapes = shapes,
        content = {
            Text(text = target.title)
        },
        supportingContent = {
            LinkOpenDefaultOptionContent(
                option = target.selectedOption,
                askLabel = askLabel,
                browserLabel = browserLabel,
            )
        },
        trailingContent = {
            CruxDropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
            ) {
                target.options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            LinkOpenDefaultOptionContent(
                                option = option,
                                askLabel = askLabel,
                                browserLabel = browserLabel,
                            )
                        },
                        onClick = {
                            state.select(target, option)
                            showMenu = false
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun LinkOpenDefaultOptionContent(
    option: LinkOpenDefaultsPresenter.Option,
    askLabel: String,
    browserLabel: String,
) {
    when {
        option.isAsk -> Text(text = askLabel)
        option.isBrowser -> Text(text = browserLabel)
    }
}
