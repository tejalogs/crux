package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Flag
import compose.icons.fontawesomeicons.solid.UserShield
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SheetSwitch
import org.crux.ui.screen.home.SheetSwitchGroup
import org.crux.ui.screen.home.SiteHiding
import org.crux.ui.screen.home.SiteReset
import org.crux.ui.screen.home.SiteSheetState
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.label

/** What an open card shows: the switches by group, how far Crux goes, and what else there is to do. */
@Composable
internal fun SiteCardBody(
    state: SiteSheetState,
    settings: SiteWebSettings,
    actions: SiteCardActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (state.switches.othersKept) KeptNote(state.hiding)
        state.switches.all.forEach { group -> key(group.group) { SwitchGroup(state.site, group, actions.onSwitch) } }
        // The level counts only while something is hidden, like the switches above.
        if (state.hiding.hides) ProtectionChoice(state.site, settings, actions.onProtection)
        MoreRows(state, actions)
    }
}

@Composable
private fun KeptNote(hiding: SiteHiding) {
    val note =
        when (hiding) {
            is SiteHiding.AllShown -> R.string.site_sheet_kept_shown
            is SiteHiding.SteppedBack -> R.string.site_sheet_kept_stepped_back
            else -> R.string.site_sheet_kept_off
        }
    Text(
        text = stringResource(note),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = CARD_EDGE, end = CARD_EDGE, top = 14.dp),
    )
}

@Composable
private fun SwitchGroup(
    site: LiveWebSite,
    group: SheetSwitchGroup,
    onSwitch: (SheetSwitch, Boolean) -> Unit,
) {
    Column {
        CardHeading(stringResource(group.group.titleRes))
        group.switches.forEach { switch ->
            key(switch.key) { SiteSwitchRow(site, switch) { on -> onSwitch(switch, on) } }
        }
    }
}

@Composable
private fun SiteSwitchRow(
    site: LiveWebSite,
    switch: SheetSwitch,
    onChange: (Boolean) -> Unit,
) {
    val title = stringResource(switch.labelRes)
    val status =
        when {
            switch.isResting -> stringResource(R.string.site_sheet_resting)
            switch.isPaused -> stringResource(R.string.site_sheet_paused)
            else -> null
        }
    CardSwitchRow(
        title = title,
        checked = switch.isOn,
        onChange = onChange,
        notes = listOfNotNull(status, switch.descriptionRes?.let { stringResource(it) }),
        // Heard alone, "Hide trends" could be about any site.
        spokenTitle = stringResource(R.string.site_sheet_switch_on_site, title, site.label),
        modifier = Modifier.settingsSearchTarget(siteSwitchSearchId(site, switch)),
    )
}

@Composable
private fun ProtectionChoice(
    site: LiveWebSite,
    settings: SiteWebSettings,
    onSelect: (ProtectionLevel) -> Unit,
) {
    CardHeading(stringResource(R.string.web_tweaks_protection))
    Column(modifier = Modifier.selectableGroup()) {
        ProtectionLevel.entries.forEach { level ->
            val isStrict = level == ProtectionLevel.Strict
            // Said before the choice, not after it.
            val warning = if (isStrict && site.isSignedInAccount) stringResource(R.string.web_tweaks_strict_account_warning) else null
            CardChoiceRow(
                title = stringResource(if (isStrict) R.string.web_tweaks_strict else R.string.web_tweaks_standard),
                notes = listOfNotNull(stringResource(protectionTextRes(site, level, settings)), warning),
                selected = settings.protection == level,
                onSelect = { onSelect(level) },
            )
        }
    }
}

@Composable
private fun MoreRows(
    state: SiteSheetState,
    actions: SiteCardActions,
) {
    val site = state.site
    CardHeading(stringResource(R.string.ads_site_more))
    if (state.canReport) {
        CardActionRow(
            title = stringResource(R.string.site_sheet_report),
            icon = FontAwesomeIcons.Solid.Flag,
            onClick = actions.onReport,
            note = stringResource(R.string.ads_report_text),
        )
    }
    CardActionRow(
        title = stringResource(R.string.ads_site_privacy, site.label),
        icon = FontAwesomeIcons.Solid.UserShield,
        onClick = actions.onSitePrivacy,
        note = stringResource(R.string.ads_site_privacy_text),
    )
    if (state.reset != SiteReset.NotNow) {
        CardResetRow(
            title = stringResource(R.string.site_sheet_reset),
            text = null,
            doneText = stringResource(R.string.site_sheet_reset_done, site.label),
            canReset = state.reset == SiteReset.Offered,
            onReset = actions.onReset,
            onUndo = actions.onUndoReset,
        )
    }
}
