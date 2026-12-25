package org.crux.ui.screen.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.collections.immutable.persistentMapOf
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.data.datastore.model.AppSettings
import org.crux.data.datastore.model.browserHosts
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.component.SwitchListItem
import org.crux.ui.model.takeSuccessOr
import org.crux.ui.presenter.SettingsPresenter
import org.crux.ui.presenter.invoke
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.NativeBookmarkMode
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.multiProfileSupported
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
    /** Whether this phone's WebView can keep Crux's browser apart from the signed-in sites. */
    cruxPossible: Boolean = multiProfileSupported,
    /** Opens Crux's browser without an address. Null leaves its row out. */
    toBrowser: (() -> Unit)? = null,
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
            LinksSection(
                web = web,
                webStore = webStore,
                cruxPossible = cruxPossible,
                exceptions = appSettings.linkOpenDefaults.browserHosts().size,
                toLinkOpenDefaults = toLinkOpenDefaults,
            )
            if (toBrowser != null) CruxBrowserRow(onOpen = toBrowser)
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
private fun LinksSection(
    web: WebPrivacySettings,
    webStore: LiveWebPrivacyStore,
    cruxPossible: Boolean,
    exceptions: Int,
    toLinkOpenDefaults: () -> Unit,
) {
    SettingsSectionHeader(text = stringResource(id = R.string.ux_links_title))
    LinkChoiceRows(
        web = web,
        cruxPossible = cruxPossible,
        onChoose = { choice -> webStore.update { it.withLinkChoice(choice) } },
        modifier = Modifier.settingsSearchTarget("open_links_in"),
    )
    // Android 12+ never sends another app's x.com or reddit.com links to an app that isn't the
    // sites' own until the person turns each site on in system settings; the second row takes them there.
    val fromOtherApps = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    SegmentedListItem(
        modifier = Modifier.padding(top = 10.dp),
        onClick = toLinkOpenDefaults,
        shapes = if (fromOtherApps) ListItemDefaults.first() else ListItemDefaults.single(),
        content = {
            Text(text = stringResource(id = R.string.settings_link_open_defaults_title))
        },
        supportingContent = {
            Text(
                text =
                    if (exceptions == 0) {
                        stringResource(id = R.string.ux_links_exceptions_none)
                    } else {
                        pluralStringResource(id = R.plurals.ux_links_exceptions_some, exceptions, exceptions)
                    },
            )
        },
    )
    if (fromOtherApps) {
        val context = LocalContext.current
        SegmentedListItem(
            modifier = Modifier.settingsSearchTarget("open_links_from_apps"),
            onClick = { openSupportedLinksSettings(context) },
            shapes = ListItemDefaults.last(),
            content = {
                Text(text = stringResource(id = R.string.settings_open_links_from_apps_title))
            },
            supportingContent = {
                Text(text = stringResource(id = R.string.settings_open_links_from_apps_description))
            },
        )
    }
}

/** Crux's browser with an empty address field, for a page nobody linked to. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CruxBrowserRow(onOpen: () -> Unit) {
    SegmentedListItem(
        modifier = Modifier.padding(top = 10.dp),
        onClick = onOpen,
        shapes = ListItemDefaults.single(),
        content = { Text(text = stringResource(id = R.string.ux_browser_title)) },
        supportingContent = { Text(text = stringResource(id = R.string.settings_hardened_browser_description)) },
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

/** Opens Android's "Open by default" page for Crux, where each site's links can be allowed. */
@RequiresApi(Build.VERSION_CODES.S)
private fun openSupportedLinksSettings(context: Context) {
    val intent =
        Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, "package:${context.packageName}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Some phones hide this page; the app's own details page leads to it.
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

