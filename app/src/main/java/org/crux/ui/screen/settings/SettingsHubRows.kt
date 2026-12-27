package org.crux.ui.screen.settings

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ChevronRight
import compose.icons.fontawesomeicons.solid.CircleInfo
import compose.icons.fontawesomeicons.solid.CircleUser
import compose.icons.fontawesomeicons.solid.Database
import compose.icons.fontawesomeicons.solid.EyeSlash
import compose.icons.fontawesomeicons.solid.Gear
import compose.icons.fontawesomeicons.solid.Leaf
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.Palette
import compose.icons.fontawesomeicons.solid.Robot
import compose.icons.fontawesomeicons.solid.Sliders
import org.crux.BuildConfig
import org.crux.R
import org.crux.data.model.Theme
import org.crux.ui.component.FAIcon
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.component.ThemeIconData
import org.crux.ui.component.ThemedIcon
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.rememberCruxConnections
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.screen.home.label
import org.crux.ui.screen.home.rememberSteppedBack
import org.crux.ui.theme.segmentedShapes2

/** One row of Settings' front page. */
internal data class HubRow(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconColor: ThemeIconData.Color,
    val route: Route.Settings,
    /** A short fact beside the title, such as the theme in use. */
    val badge: String? = null,
)

/** What Crux is for, before everything else: what it hides, and what it does against endless scrolling. */
@Composable
internal fun frontHubRows(): List<HubRow> =
    listOf(
        HubRow(
            title = stringResource(R.string.web_tweaks_title),
            subtitle = adsHomeText(),
            icon = FontAwesomeIcons.Solid.EyeSlash,
            iconColor = ThemeIconData.Color.DeepTeal,
            route = Route.Settings.PrivacyTweaks(),
        ),
        HubRow(
            title = stringResource(R.string.calm_page_title),
            subtitle = calmHomeLine(),
            icon = FontAwesomeIcons.Solid.Leaf,
            iconColor = ThemeIconData.Color.ForestGreen,
            route = Route.Settings.Calm,
        ),
    )

/** One line on the week's ads, or on being on, and a second one only if a site shows everything. */
@Composable
internal fun adsHomeText(): String {
    val context = LocalContext.current
    val settings by remember(context) { LiveWebPrivacyStore.get(context) }.settings.collectAsState()
    val log = remember(context) { DayLog.get(context) }
    val days by log.days.collectAsState()
    val shown by ShowForNow.state.collectAsState()
    val steppedBack = SITES_IN_ORDER.filter { rememberSteppedBack(it) != null }
    val line = adsHomeLine(settings, days.lastWeek(log.currentDay()), shown.showingEverything() + steppedBack)
    return adsHomeSentences(line).joinToString("\n")
}

@Composable
private fun adsHomeSentences(line: AdsHomeLine): List<String> {
    val resources = LocalResources.current
    if (line.allOff) return listOf(stringResource(R.string.ads_home_all_off))
    if (line.onEverywhere) return listOf(stringResource(R.string.ads_home_on))
    return listOfNotNull(
        adsOfTheWeek(line).takeIf { line.ads > 0 },
        line.off.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.ads_home_off, resources.siteNames(it)) },
        line.shownForNow.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.ads_home_shown, resources.siteNames(it)) },
    )
}

/** Up to three sites by name, more as a number. */
private fun Resources.siteNames(sites: List<LiveWebSite>): String =
    when (sites.size) {
        1 -> sites[0].label
        2 -> getString(R.string.calm_sites_two, sites[0].label, sites[1].label)
        3 -> getString(R.string.calm_sites_three, sites[0].label, sites[1].label, sites[2].label)
        else -> getQuantityString(R.plurals.calm_sites_many, sites.size, sites.size)
    }

@Composable
private fun adsOfTheWeek(line: AdsHomeLine): String =
    stringResource(
        R.string.ads_home_count,
        pluralStringResource(R.plurals.site_sheet_ads_hidden, line.ads, line.ads),
        WEEK_DAYS,
        pluralStringResource(R.plurals.ads_home_sites, line.adSites, line.adSites),
    )

@Composable
internal fun mainHubRows(): List<HubRow> {
    val connectedCount = rememberCruxConnections().enabled.size
    val themeLabel =
        when (LocalGlobalAppearance.current.theme) {
            Theme.LIGHT -> R.string.settings_appearance_theme_light
            Theme.SYSTEM -> R.string.settings_appearance_theme_auto
            Theme.DARK -> R.string.settings_appearance_theme_dark
        }
    return listOf(
        HubRow(
            title = stringResource(R.string.settings_accounts_sites_title),
            subtitle = stringResource(R.string.settings_accounts_sites_subtitle),
            badge = if (connectedCount > 0) stringResource(R.string.settings_platforms_in_use, connectedCount) else null,
            icon = FontAwesomeIcons.Solid.CircleUser,
            iconColor = ThemeIconData.Color.ImperialMagenta,
            route = Route.Settings.Accounts,
        ),
        HubRow(
            title = stringResource(R.string.settings_appearance_hub_title),
            subtitle = stringResource(R.string.settings_appearance_hub_subtitle),
            badge = stringResource(themeLabel),
            icon = FontAwesomeIcons.Solid.Palette,
            iconColor = ThemeIconData.Color.RoyalPurple,
            route = Route.Settings.AppearanceTheme,
        ),
        HubRow(
            title = stringResource(R.string.settings_browsing_title),
            subtitle = stringResource(R.string.settings_browsing_subtitle),
            icon = FontAwesomeIcons.Solid.Sliders,
            iconColor = ThemeIconData.Color.SapphireBlue,
            route = Route.Settings.Behavior,
        ),
        HubRow(
            title = stringResource(R.string.settings_privacy_security_title),
            subtitle = stringResource(R.string.privacy_hub_subtitle),
            icon = FontAwesomeIcons.Solid.Lock,
            iconColor = ThemeIconData.Color.ForestGreen,
            route = Route.Settings.Privacy,
        ),
        HubRow(
            title = stringResource(R.string.settings_ai_config_title),
            subtitle = stringResource(R.string.settings_ai_config_description),
            icon = FontAwesomeIcons.Solid.Robot,
            iconColor = ThemeIconData.Color.BurntUmber,
            route = Route.Settings.AiConfig,
        ),
        HubRow(
            title = stringResource(R.string.settings_storage_backup_title),
            subtitle = stringResource(R.string.settings_storage_backup_subtitle),
            icon = FontAwesomeIcons.Solid.Database,
            iconColor = ThemeIconData.Color.DarkAmber,
            route = Route.Settings.Storage,
        ),
    )
}

@Composable
internal fun footerHubRows(): List<HubRow> =
    listOf(
        HubRow(
            title = stringResource(R.string.settings_advanced_title),
            subtitle = stringResource(R.string.settings_advanced_subtitle),
            icon = FontAwesomeIcons.Solid.Gear,
            iconColor = ThemeIconData.Color.CharcoalGrey,
            route = Route.Settings.Advanced,
        ),
        HubRow(
            title = stringResource(R.string.settings_about_title),
            subtitle = stringResource(R.string.settings_about_subtitle),
            badge = "v${BuildConfig.VERSION_NAME}",
            icon = FontAwesomeIcons.Solid.CircleInfo,
            iconColor = ThemeIconData.Color.CharcoalGrey,
            route = Route.Settings.About,
        ),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsHubGroup(
    rows: List<HubRow>,
    navigate: (Route) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, row ->
            SegmentedListItem(
                onClick = { navigate(row.route) },
                shapes = ListItemDefaults.segmentedShapes2(index, rows.size),
                verticalAlignment = Alignment.CenterVertically,
                // The title says it already, so a screen reader need not hear it twice.
                leadingContent = { ThemedIcon(imageVector = row.icon, contentDescription = null, color = row.iconColor) },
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
internal fun ChevronTrailing() {
    FAIcon(
        imageVector = FontAwesomeIcons.Solid.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(13.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
