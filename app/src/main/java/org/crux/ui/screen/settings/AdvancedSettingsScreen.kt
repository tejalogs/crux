package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.crux.BuildConfig
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.route.Route
import org.crux.ui.theme.first
import org.crux.ui.theme.last
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.single

/** Rarely needed tools, kept off the main hub: diagnostics, AI engine, housekeeping and developer options. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AdvancedSettingsScreen(
    onBack: () -> Unit,
    navigate: (Route) -> Unit,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_advanced_title))
                },
                navigationIcon = {
                    BackButton(onBack = onBack)
                },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) { contentPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 24.dp),
        ) {
            DiagnosticsSection(navigate)
            AiEngineGroup()
            HousekeepingGroup()
            ToolsSection(navigate)
            WebTabsSection()
            if (BuildConfig.DEBUG) {
                DeveloperSection(navigate)
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(navigate: (Route) -> Unit) {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_advanced_section_diagnostics))
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        AdvancedNavRow(
            title = stringResource(id = R.string.settings_storage_app_log),
            description = stringResource(id = R.string.settings_storage_app_log_description),
            shapes = ListItemDefaults.first(),
            onClick = { navigate(Route.Settings.AppLogging) },
        )
        AdvancedNavRow(
            title = stringResource(id = R.string.settings_privacy_open_blocklist),
            description = stringResource(id = R.string.settings_privacy_open_blocklist_description),
            shapes = ListItemDefaults.last(),
            onClick = { navigate(Route.Settings.PrivacyBlocklist) },
        )
    }
}

@Composable
private fun AiEngineGroup() {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_advanced_section_ai_engine))
    AiEngineSettingsSection()
}

@Composable
private fun HousekeepingGroup() {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_advanced_section_housekeeping))
    DataHousekeepingSection()
}

@Composable
private fun ToolsSection(navigate: (Route) -> Unit) {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_advanced_section_tools))
    AdvancedNavRow(
        title = stringResource(id = R.string.settings_hardened_browser_title),
        description = stringResource(id = R.string.settings_hardened_browser_description),
        shapes = ListItemDefaults.single(),
        onClick = { navigate(Route.Settings.HardenedBrowser) },
    )
}

@Composable
private fun WebTabsSection() {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_section_web_tabs))
    ResetWebTweaksRow(shapes = ListItemDefaults.single())
}

@Composable
private fun DeveloperSection(navigate: (Route) -> Unit) {
    SettingsSectionHeader(text = stringResource(id = R.string.settings_advanced_section_developer))
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SimulateUpdateRow(shapes = ListItemDefaults.first())
        AdvancedNavRow(
            title = stringResource(id = R.string.settings_color_space_title),
            description = stringResource(id = R.string.settings_color_space_subtitle),
            shapes = ListItemDefaults.last(),
            onClick = { navigate(Route.Settings.ColorSpace) },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AdvancedNavRow(
    title: String,
    description: String,
    shapes: ListItemShapes,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        content = { Text(text = title) },
        supportingContent = { Text(text = description) },
    )
}
