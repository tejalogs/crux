package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ChevronDown
import compose.icons.fontawesomeicons.solid.ChevronUp
import compose.icons.fontawesomeicons.solid.CircleInfo
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.theme.segmentedShapes2

/**
 * The site's switches by group: a few at first, all of them one tap away. What each one does is
 * behind a line of its own, so the list stays a list and not a wall of text.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SheetSwitchList(
    state: SiteSheetState,
    onChange: (SheetSwitch, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val switches = state.switches
    var showAll by rememberSaveable { mutableStateOf(false) }
    var explain by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        SheetHeading(
            text = stringResource(R.string.site_sheet_switches),
            note = if (switches.othersKept) null else stringResource(R.string.site_sheet_switches_on, switches.onCount, switches.count),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (switches.othersKept) {
            KeptChoicesNote(state.hiding)
        } else {
            ListButton(
                text = stringResource(if (explain) R.string.site_sheet_explain_less else R.string.site_sheet_explain),
                icon = FontAwesomeIcons.Solid.CircleInfo,
                onClick = { explain = !explain },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            (if (showAll) switches.all else switches.few).forEach { group ->
                key(group.group) {
                    // The one switch that still counts while the site is off explains itself.
                    SwitchGroup(state.site, group, explain = explain || switches.othersKept, onChange = onChange)
                }
            }
        }
        if (switches.hasMore) {
            ListButton(
                text =
                    if (showAll) {
                        stringResource(R.string.site_sheet_switches_few)
                    } else {
                        stringResource(R.string.site_sheet_switches_all, switches.count)
                    },
                icon = if (showAll) FontAwesomeIcons.Solid.ChevronUp else FontAwesomeIcons.Solid.ChevronDown,
                onClick = { showAll = !showAll },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun KeptChoicesNote(hiding: SiteHiding) {
    val note =
        when (hiding) {
            is SiteHiding.AllShown -> R.string.site_sheet_kept_shown
            // Not "kept": the notice may have turned the two switches that edit Instagram's data off.
            is SiteHiding.SteppedBack -> R.string.site_sheet_kept_stepped_back
            else -> R.string.site_sheet_kept_off
        }
    Text(
        text = stringResource(note),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 12.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SwitchGroup(
    site: LiveWebSite,
    group: SheetSwitchGroup,
    explain: Boolean,
    onChange: (SheetSwitch, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        Text(
            text = stringResource(group.group.titleRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp).semantics { heading() },
        )
        group.switches.forEachIndexed { index, switch ->
            key(switch.key) {
                SwitchRow(site, switch, index, group.switches.size, explain) { onChange(switch, it) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SwitchRow(
    site: LiveWebSite,
    switch: SheetSwitch,
    index: Int,
    count: Int,
    explain: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val label = stringResource(switch.labelRes)
    val status =
        when {
            switch.isResting -> stringResource(R.string.site_sheet_resting)
            switch.isPaused -> stringResource(R.string.site_sheet_paused)
            else -> null
        }
    val more = listOfNotNull(status, switch.descriptionRes?.takeIf { explain }?.let { stringResource(it) })
    // Heard alone, "Hide trends" could be about any site.
    val spoken = (listOf(stringResource(R.string.site_sheet_switch_on_site, label, site.label)) + more).joinToString(". ")
    SegmentedListItem(
        onClick = { onChange(!switch.isOn) },
        shapes = ListItemDefaults.segmentedShapes2(index, count),
        colors = sheetRowColors(),
        modifier = Modifier.toggleRowSemantics(switch.isOn).semantics { contentDescription = spoken },
        supportingContent = if (more.isEmpty()) null else ({ SwitchNotes(more) }),
        trailingContent = { Switch(checked = switch.isOn, onCheckedChange = null) },
        content = { Text(text = label) },
    )
}

@Composable
private fun SwitchNotes(notes: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        notes.forEach { Text(text = it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** A quiet button that belongs to a list: as wide as the list, its words at the list's edge. */
@Composable
internal fun ListButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        contentPadding = ButtonDefaults.TextButtonContentPadding,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        FAIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(text = text, modifier = Modifier.padding(start = 10.dp).weight(1f))
    }
}
