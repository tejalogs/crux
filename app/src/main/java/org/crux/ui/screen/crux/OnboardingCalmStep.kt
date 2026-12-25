package org.crux.ui.screen.crux

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.screen.home.CommunityListsUpdater
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SheetHeading
import org.crux.ui.screen.home.SiteRulesPrefs
import org.crux.ui.screen.home.SiteRulesUpdater
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.screen.home.calm.CalmTimeFormat
import org.crux.ui.screen.home.hasLargeText
import org.crux.ui.screen.home.label
import org.crux.ui.screen.home.multiProfileSupported
import org.crux.ui.screen.home.sheetRowColors
import org.crux.ui.theme.segmentedShapes2
import org.crux.update.AppUpdatePrefs
import java.time.LocalTime

/**
 * The last step: the calm defaults with a switch each, the two limits only the person can choose, and
 * what Crux fetches by itself. Every switch changes the setting itself, so leaving here saves nothing more.
 */
@Composable
internal fun CalmStep(
    platforms: List<CruxPlatform>,
    onFinish: () -> Unit,
    linksPossible: Boolean = multiProfileSupported,
) {
    val context = LocalContext.current
    val webStore = remember(context) { LiveWebPrivacyStore.get(context) }
    val calmStore = remember(context) { CalmSettingsStore.get(context) }
    val web by webStore.settings.collectAsState()
    val calm by calmStore.settings.collectAsState()
    val calmBefore = remember { calmStore.settings.value }
    val sites = remember(platforms) { platforms.mapNotNull { it.site }.toSet() }
    val rules = remember(sites, web, linksPossible) { startRules(sites, web, linksPossible) }
    val subtitle = if (sites.isEmpty()) R.string.crux_onboarding_calm_subtitle_feeds else R.string.crux_onboarding_calm_subtitle

    fun change(
        rule: StartRule,
        on: Boolean,
    ) {
        webStore.update { StartSettings(it, calm).with(rule, on, sites, calmBefore).web }
        calmStore.update { StartSettings(web, it).with(rule, on, sites, calmBefore).calm }
    }
    StepScaffold(
        title = stringResource(R.string.crux_onboarding_calm_title),
        subtitle = stringResource(subtitle),
        button = StepButton(text = stringResource(R.string.crux_onboarding_finish), onClick = onFinish),
    ) {
        RowGroup {
            rules.forEachIndexed { index, rule ->
                SwitchRow(
                    title = stringResource(rule.titleRes),
                    text = rule.text(web, calm, sites),
                    isOn = StartSettings(web, calm).isOn(rule, sites),
                    index = index,
                    count = rules.size,
                    onChange = { change(rule, it) },
                )
            }
        }
        if (sites.isNotEmpty()) OwnLimits(calm) { transform -> calmStore.update(transform) }
        AdsAndUpdates(web, sites)
    }
}

private val StartRule.titleRes: Int
    get() =
        when (this) {
            StartRule.Reels -> R.string.calm_rule_reels
            StartRule.Following -> R.string.web_tweak_instagram_open_on_following
            StartRule.Pause -> R.string.calm_rule_pause
            StartRule.CheckIn -> R.string.calm_rule_check
            StartRule.FeedEnd -> R.string.calm_rule_feed_end
            StartRule.Links -> R.string.crux_onboarding_rule_links
        }

@Composable
private fun StartRule.text(
    web: WebPrivacySettings,
    calm: CalmSettings,
    sites: Set<LiveWebSite>,
): String {
    val number = calm.numberWhenOn(this)
    return when (this) {
        StartRule.Reels -> stringResource(R.string.calm_rule_reels_text)
        StartRule.Following -> stringResource(followingText(sites))
        StartRule.Pause -> pluralStringResource(R.plurals.crux_onboarding_rule_pause_text, number, number)
        StartRule.CheckIn -> pluralStringResource(R.plurals.crux_onboarding_rule_check_text, number, number)
        StartRule.FeedEnd -> pluralStringResource(R.plurals.crux_onboarding_rule_feed_end_text, number, number)
        StartRule.Links -> stringResource(web.linksTextRes)
    }
}

private fun followingText(sites: Set<LiveWebSite>): Int =
    when {
        LiveWebSite.Instagram !in sites -> R.string.web_tweak_x_open_on_following_description
        LiveWebSite.X !in sites -> R.string.web_tweak_instagram_open_on_following_description
        else -> R.string.calm_rule_following_text
    }

/** Where a tapped link goes now, for the line under the link switch. */
internal val WebPrivacySettings.linksTextRes: Int
    get() =
        when {
            openLinksInReader && openLinksInCrux -> R.string.ux_links_reader_then_crux
            openLinksInReader -> R.string.ux_links_reader_then_browser
            openLinksInCrux -> R.string.ux_links_crux_text
            else -> R.string.crux_onboarding_rule_links_off
        }

@Composable
private fun OwnLimits(
    calm: CalmSettings,
    onChange: ((CalmSettings) -> CalmSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetHeading(stringResource(R.string.crux_onboarding_limits_title))
        Surface(shape = ONBOARDING_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.calm_rule_limit), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.crux_onboarding_limit_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DailyLimitChoice(calm.dailyMinutes) { minutes -> onChange { it.copy(dailyMinutes = minutes) } }
            }
        }
        SwitchRow(
            title = stringResource(R.string.calm_rule_nights),
            text = nightsText(calm),
            isOn = calm.nightPause,
            onChange = { on -> onChange { it.copy(nightPause = on) } },
        )
    }
}

@Composable
private fun nightsText(calm: CalmSettings): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(context, locale) { CalmTimeFormat(LocalTime.MIDNIGHT, DateFormat.is24HourFormat(context), locale) }

    fun time(minuteOfDay: Int) = format.text(LocalTime.MIDNIGHT.plusMinutes(minuteOfDay.toLong()))
    return stringResource(R.string.crux_onboarding_nights_text, time(calm.nightStartMinute), time(calm.nightEndMinute))
}

/** None or a number, side by side; two by two with large text. "None" is what everybody starts with. */
@Composable
private fun DailyLimitChoice(
    chosen: Int,
    onChoose: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (hasLargeText()) 2 else CalmSettings.DAILY_CHOICES.size,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) {
        CalmSettings.DAILY_CHOICES.forEach { minutes ->
            LimitChip(minutes, isChosen = minutes == chosen, onClick = { onChoose(minutes) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun LimitChip(
    minutes: Int,
    isChosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val none = stringResource(R.string.crux_onboarding_limit_none)
    val spoken = if (minutes == 0) none else pluralStringResource(R.plurals.calm_minutes, minutes, minutes)
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = isChosen,
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isChosen) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (isChosen) colors.onPrimary else colors.onSurface,
        border = if (isChosen) null else BorderStroke(1.dp, colors.outline),
        modifier =
            modifier.semantics {
                role = Role.RadioButton
                contentDescription = spoken
            },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(
                text = if (minutes == 0) none else stringResource(R.string.crux_onboarding_limit_minutes, minutes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** How ads are hidden, said as it is, and the two things Crux may ask GitHub for. */
@Composable
private fun AdsAndUpdates(
    web: WebPrivacySettings,
    sites: Set<LiveWebSite>,
) {
    val context = LocalContext.current
    val fixes = remember(context) { SiteRulesPrefs.get(context) }
    val updates = remember(context) { AppUpdatePrefs.get(context) }
    val fixesOn by fixes.enabled.collectAsState()
    val updatesOn by updates.autoCheckEnabled.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetHeading(stringResource(R.string.crux_onboarding_protection_title))
        val body = listOfNotNull(stringResource(R.string.crux_onboarding_protection_body), adDataText(web, sites))
        body.forEach { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        RowGroup {
            SwitchRow(
                title = stringResource(R.string.settings_site_fixes),
                text = stringResource(R.string.crux_onboarding_site_fixes_body),
                isOn = fixesOn,
                index = 0,
                count = 2,
                onChange = { on ->
                    fixes.setEnabled(on)
                    // As in Settings: off also deletes the rules and lists saved so far.
                    if (!on) {
                        SiteRulesUpdater.clear(context)
                        CommunityListsUpdater.clear(context)
                    }
                },
            )
            SwitchRow(
                title = stringResource(R.string.crux_onboarding_update_check_title),
                text = stringResource(R.string.crux_onboarding_update_check_body),
                isOn = updatesOn,
                index = 1,
                count = 2,
                onChange = updates::setAutoCheckEnabled,
            )
        }
    }
}

private val EDITS_AD_DATA = listOf(SiteTweak.XFilterAdData, SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData)

/** Only for the sites where Crux really does it: picked, not shown whole, and the switch is on. */
@Composable
private fun adDataText(
    web: WebPrivacySettings,
    sites: Set<LiveWebSite>,
): String? {
    val resources = LocalResources.current
    val names = EDITS_AD_DATA.filter { it.site in sites && web.site(it.site).hiding && web.isOn(it) }.map { it.site.label }.distinct()
    if (names.isEmpty()) return null
    val joined = joinPlatformNames(names) { first, last -> resources.getString(R.string.crux_onboarding_names_and, first, last) }
    return stringResource(R.string.crux_onboarding_protection_data, joined)
}

@Composable
private fun RowGroup(content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) { content() }

/** One switch with a line of text; the whole row is the switch. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwitchRow(
    title: String,
    text: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    index: Int = 0,
    count: Int = 1,
) = SegmentedListItem(
    onClick = { onChange(!isOn) },
    shapes = ListItemDefaults.segmentedShapes2(index, count),
    colors = sheetRowColors(),
    modifier = Modifier.toggleRowSemantics(isOn),
    supportingContent = { Text(text) },
    trailingContent = { Switch(checked = isOn, onCheckedChange = null) },
    content = { Text(title) },
)
