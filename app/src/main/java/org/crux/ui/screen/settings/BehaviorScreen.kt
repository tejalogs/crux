package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.data.datastore.model.AppSettings
import org.crux.data.datastore.model.TimelineAutoRefreshInterval
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.ui.component.AvatarComponent
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.component.RichText
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.model.onError
import org.crux.ui.model.onLoading
import org.crux.ui.model.onSuccess
import org.crux.ui.model.takeSuccessOr
import org.crux.ui.presenter.SettingsPresenter
import org.crux.ui.presenter.invoke
import org.crux.ui.presenter.settings.LinkOpenDefaultsPresenter
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.single

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BehaviorScreen(
    toLinkOpenDefaults: () -> Unit,
    toHardenedBrowser: () -> Unit,
    onBack: () -> Unit,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val state by producePresenter("behavior_settings") {
        remember { SettingsPresenter() }.invoke()
    }
    val appSettings = state.appSettings.takeSuccessOr(AppSettings(version = ""))
    val globalAppearance = LocalGlobalAppearance.current
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_behavior_title))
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
            Text(
                text = stringResource(id = R.string.settings_browser_links_info),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            SegmentedListItem(
                onClick = toHardenedBrowser,
                shapes = ListItemDefaults.first(),
                content = {
                    Text(text = stringResource(id = R.string.settings_hardened_browser_title))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_hardened_browser_description))
                },
            )
            SegmentedListItem(
                onClick = toLinkOpenDefaults,
                shapes = ListItemDefaults.last(),
                content = {
                    Text(text = stringResource(id = R.string.settings_link_open_defaults_title))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_link_open_defaults_description))
                },
            )
            SegmentedListItem(
                onClick = { state.updateAppSettings { copy(unreadDotsOnTabs = !unreadDotsOnTabs) } },
                modifier = Modifier.padding(top = 16.dp).toggleRowSemantics(appSettings.unreadDotsOnTabs),
                shapes = ListItemDefaults.single(),
                content = {
                    Text(text = stringResource(id = R.string.settings_unread_dots_title))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_unread_dots_description))
                },
                trailingContent = {
                    Switch(
                        checked = appSettings.unreadDotsOnTabs,
                        onCheckedChange = null,
                    )
                },
            )
            Text(
                text = stringResource(id = R.string.settings_browser_refresh_header),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
            )
            SegmentedListItem(
                modifier = Modifier.toggleRowSemantics(appSettings.refreshHomeTimelineOnLaunch),
                onClick = {
                    state.updateRefreshHomeTimelineOnLaunch(!appSettings.refreshHomeTimelineOnLaunch)
                },
                shapes = ListItemDefaults.first(),
                content = {
                    Text(text = stringResource(id = R.string.settings_refresh_home_timeline_on_launch))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_refresh_home_timeline_on_launch_description))
                },
                trailingContent = {
                    Switch(
                        checked = appSettings.refreshHomeTimelineOnLaunch,
                        onCheckedChange = null,
                    )
                },
            )
            SingleChoiceSettingsItem(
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
    }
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
