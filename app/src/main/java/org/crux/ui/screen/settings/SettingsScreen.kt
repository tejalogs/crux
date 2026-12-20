package org.crux.ui.screen.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ChevronRight
import compose.icons.fontawesomeicons.solid.CircleInfo
import compose.icons.fontawesomeicons.solid.CircleUser
import compose.icons.fontawesomeicons.solid.Database
import compose.icons.fontawesomeicons.solid.Feather
import compose.icons.fontawesomeicons.solid.Gear
import compose.icons.fontawesomeicons.solid.Leaf
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import compose.icons.fontawesomeicons.solid.Palette
import compose.icons.fontawesomeicons.solid.Robot
import compose.icons.fontawesomeicons.solid.Sliders
import compose.icons.fontawesomeicons.solid.Xmark
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.BuildConfig
import org.crux.R
import org.crux.data.model.Theme
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.data.privacy.PrivacyLog
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.FAIcon
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.component.ThemeIconData
import org.crux.ui.component.ThemedIcon
import org.crux.ui.component.platform.isBigScreen
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.CalmToggle
import org.crux.ui.screen.crux.rememberCruxConnections
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.segmentedShapes2

/** One row of the flat settings hub. */
private data class HubRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String?,
    val icon: ImageVector,
    val iconColor: ThemeIconData.Color,
    val route: Route.Settings,
)

@Composable
internal fun SettingsDetailPlaceholder(modifier: Modifier = Modifier) {
    CruxScaffold(
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(it),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement =
                Arrangement.spacedBy(
                    8.dp,
                    alignment = Alignment.CenterVertically,
                ),
        ) {
            FAIcon(
                FontAwesomeIcons.Solid.Gear,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsScreen(
    navigate: (Route) -> Unit,
    onBack: () -> Unit,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val appearanceState by producePresenter { appearancePresenter() }
    val globalAppearance = LocalGlobalAppearance.current
    val resources = LocalResources.current
    val bigScreen = isBigScreen()

    var searchQuery by rememberSaveable { mutableStateOf("") }

    val index =
        remember(resources, bigScreen) {
            buildSettingsSearchIndex(
                text = { id -> resources.getString(id) },
                sdkInt = Build.VERSION.SDK_INT,
                isDebug = BuildConfig.DEBUG,
                isBigScreen = bigScreen,
            )
        }
    val results = remember(index, searchQuery) { filterSettingsSearch(index, searchQuery) }

    val mainRows = mainHubRows()
    val footerRows = footerHubRows()

    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_title))
                },
                scrollBehavior = topAppBarScrollBehavior,
                navigationIcon = {
                    BackButton(onBack)
                },
            )
        },
        modifier =
            Modifier
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) { contentPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = {
                    Text(
                        text = stringResource(id = R.string.settings_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.MagnifyingGlass,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            FAIcon(
                                imageVector = FontAwesomeIcons.Solid.Xmark,
                                contentDescription = stringResource(id = R.string.settings_search_clear),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                },
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    ),
            )

            if (searchQuery.isBlank()) {
                // Calm mode: the paper-like reading look that makes feeds less compelling.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalmToggle(
                        icon = FontAwesomeIcons.Solid.Leaf,
                        title = stringResource(R.string.crux_grayscale_title),
                        body = stringResource(R.string.crux_grayscale_description),
                        checked = globalAppearance.grayscale,
                        onCheckedChange = { appearanceState.update(AppearanceKeys.Grayscale, it) },
                    )
                    CalmToggle(
                        icon = FontAwesomeIcons.Solid.Feather,
                        title = stringResource(R.string.crux_paper_tint_title),
                        body = stringResource(R.string.crux_paper_tint_description),
                        checked = globalAppearance.paperTint,
                        onCheckedChange = { appearanceState.update(AppearanceKeys.PaperTint, it) },
                    )
                }
                SettingsHubGroup(rows = mainRows, navigate = navigate)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingsHubGroup(rows = footerRows, navigate = navigate)
            } else if (results.isEmpty()) {
                SettingsSearchEmpty(query = searchQuery, onReset = { searchQuery = "" })
            } else {
                SettingsSearchResults(results = results, navigate = navigate)
            }
        }
    }
}

@Composable
private fun mainHubRows(): List<HubRow> {
    val connectedCount = rememberCruxConnections().enabled.size
    val blockedCount = PrivacyLog.get().entries.collectAsState().value.count { it.blocked }
    val themeLabel =
        when (LocalGlobalAppearance.current.theme) {
            Theme.LIGHT -> stringResource(R.string.settings_appearance_theme_light)
            Theme.SYSTEM -> stringResource(R.string.settings_appearance_theme_auto)
            Theme.DARK -> stringResource(R.string.settings_appearance_theme_dark)
        }
    val platformsBadge =
        if (connectedCount > 0) stringResource(R.string.settings_platforms_in_use, connectedCount) else null
    val privacyBadge =
        if (blockedCount > 0) stringResource(R.string.settings_privacy_blocked_badge, blockedCount) else null
    return listOf(
        HubRow(
            id = "accounts",
            title = stringResource(R.string.settings_accounts_sites_title),
            subtitle = stringResource(R.string.settings_accounts_sites_subtitle),
            badge = platformsBadge,
            icon = FontAwesomeIcons.Solid.CircleUser,
            iconColor = ThemeIconData.Color.ImperialMagenta,
            route = Route.Settings.Accounts,
        ),
        HubRow(
            id = "appearance",
            title = stringResource(R.string.settings_appearance_hub_title),
            subtitle = stringResource(R.string.settings_appearance_hub_subtitle),
            badge = themeLabel,
            icon = FontAwesomeIcons.Solid.Palette,
            iconColor = ThemeIconData.Color.RoyalPurple,
            route = Route.Settings.AppearanceTheme,
        ),
        HubRow(
            id = "browsing",
            title = stringResource(R.string.settings_browsing_title),
            subtitle = stringResource(R.string.settings_browsing_subtitle),
            badge = null,
            icon = FontAwesomeIcons.Solid.Sliders,
            iconColor = ThemeIconData.Color.SapphireBlue,
            route = Route.Settings.Behavior,
        ),
        HubRow(
            id = "privacy",
            title = stringResource(R.string.settings_privacy_security_title),
            subtitle = stringResource(R.string.privacy_hub_subtitle),
            badge = privacyBadge,
            icon = FontAwesomeIcons.Solid.Lock,
            iconColor = ThemeIconData.Color.ForestGreen,
            route = Route.Settings.Privacy,
        ),
        HubRow(
            id = "ai",
            title = stringResource(R.string.settings_ai_config_title),
            subtitle = stringResource(R.string.settings_ai_config_description),
            badge = null,
            icon = FontAwesomeIcons.Solid.Robot,
            iconColor = ThemeIconData.Color.ForestGreen,
            route = Route.Settings.AiConfig,
        ),
        HubRow(
            id = "storage",
            title = stringResource(R.string.settings_storage_backup_title),
            subtitle = stringResource(R.string.settings_storage_backup_subtitle),
            badge = null,
            icon = FontAwesomeIcons.Solid.Database,
            iconColor = ThemeIconData.Color.DarkAmber,
            route = Route.Settings.Storage,
        ),
    )
}

@Composable
private fun footerHubRows(): List<HubRow> =
    listOf(
        HubRow(
            id = "about",
            title = stringResource(R.string.settings_about_title),
            subtitle = stringResource(R.string.settings_about_subtitle),
            badge = "v${BuildConfig.VERSION_NAME}",
            icon = FontAwesomeIcons.Solid.CircleInfo,
            iconColor = ThemeIconData.Color.CharcoalGrey,
            route = Route.Settings.About,
        ),
        HubRow(
            id = "advanced",
            title = stringResource(R.string.settings_advanced_title),
            subtitle = stringResource(R.string.settings_advanced_subtitle),
            badge = null,
            icon = FontAwesomeIcons.Solid.Gear,
            iconColor = ThemeIconData.Color.CharcoalGrey,
            route = Route.Settings.Advanced,
        ),
    )

@Composable
private fun SettingsSearchEmpty(
    query: String,
    onReset: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(id = R.string.settings_search_empty, query),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = stringResource(id = R.string.settings_search_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onReset) {
                Text(text = stringResource(id = R.string.settings_search_reset))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsSearchResults(
    results: List<SettingsSearchEntry>,
    navigate: (Route) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        results.forEachIndexed { index, entry ->
            val breadcrumb = entry.breadcrumb()
            SegmentedListItem(
                onClick = {
                    if (entry.scrollsToRow()) SettingsSearchFocus.request(entry.id) else SettingsSearchFocus.clear()
                    navigate(entry.destination())
                },
                shapes = ListItemDefaults.segmentedShapes2(index, results.size),
                content = { Text(text = entry.title) },
                supportingContent =
                    if (breadcrumb.isEmpty()) {
                        null
                    } else {
                        { Text(text = breadcrumb) }
                    },
                trailingContent = { ChevronTrailing() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsHubGroup(
    rows: List<HubRow>,
    navigate: (Route) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, row ->
            SegmentedListItem(
                onClick = { navigate(row.route) },
                shapes = ListItemDefaults.segmentedShapes2(index, rows.size),
                leadingContent = {
                    ThemedIcon(
                        imageVector = row.icon,
                        contentDescription = row.title,
                        color = row.iconColor,
                    )
                },
                content = { HubRowTitle(title = row.title, badge = row.badge) },
                supportingContent = { Text(text = row.subtitle) },
                trailingContent = { ChevronTrailing() },
            )
        }
    }
}

@Composable
private fun HubRowTitle(
    title: String,
    badge: String?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f, fill = false),
        )
        badge?.let { badgeText ->
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ChevronTrailing() {
    FAIcon(
        imageVector = FontAwesomeIcons.Solid.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(13.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
