package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowRotateLeft
import compose.icons.fontawesomeicons.solid.Globe
import compose.icons.fontawesomeicons.solid.LayerGroup
import compose.icons.fontawesomeicons.solid.Leaf
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.theme.segmentedShapes2

/*
 * The end of a site's sheet: which rules the page runs with, and the ways on to other screens.
 */

/** How new the rules are with "Check now", and the reason when some things may show. */
@Composable
internal fun SheetRulesLine(
    state: SiteSheetState,
    rules: SheetRules,
    check: RulesCheck,
    onCheck: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    pageStays: Boolean = false,
) {
    Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            if (state.siteChanged) {
                Text(
                    text = stringResource(R.string.site_sheet_changed, state.site.label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(end = 8.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            RulesCheckRow(
                text = rulesText(rules, check, inUse = state.hiding.usesRules, pageStays),
                check = check,
                fixesOff = rules is SheetRules.FixesOff,
                onCheck = onCheck,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

/** One line about the rules with the one thing to do about them; the report page shows it too. */
@Composable
internal fun RulesCheckRow(
    text: String,
    check: RulesCheck,
    fixesOff: Boolean,
    onCheck: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val button: @Composable () -> Unit = {
        when {
            check == RulesCheck.Checking ->
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(14.dp).size(20.dp).clearAndSetSemantics { })
            fixesOff -> TextButton(onClick = onOpenSettings) { Text(text = stringResource(R.string.site_sheet_rules_settings)) }
            // Asking again right after an answer would only repeat it.
            check == RulesCheck.Newest || check == RulesCheck.NewOnes -> Unit
            else -> TextButton(onClick = onCheck) { Text(text = stringResource(R.string.site_sheet_rules_check)) }
        }
    }
    val line: @Composable (Modifier) -> Unit = { lineModifier ->
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = lineModifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (hasLargeText()) {
        Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            line(Modifier.padding(end = 8.dp))
            // A text button has room inside its edges; without it, its words stand under the line above.
            Box(Modifier.offset(x = (-12).dp)) { button() }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            line(Modifier.weight(1f))
            button()
        }
    }
}

/** "Checked 31 December. Crux's own rules are from 17 December." */
@Composable
internal fun updatedRulesText(rules: SheetRules.Updated): String {
    val from = rules.date?.asSheetDate() ?: return stringResource(R.string.site_sheet_rules_version, rules.version)
    val checked = rules.checkedOn?.asSheetDate() ?: return stringResource(R.string.site_sheet_rules_updated, from)
    return stringResource(R.string.site_sheet_rules_checked, checked, from)
}

@Composable
private fun rulesText(
    rules: SheetRules,
    check: RulesCheck,
    inUse: Boolean,
    pageStays: Boolean,
): String =
    when (check) {
        RulesCheck.Checking -> stringResource(R.string.site_sheet_rules_checking)
        RulesCheck.Newest -> stringResource(R.string.site_sheet_rules_newest)
        RulesCheck.NewOnes ->
            when {
                !inUse -> stringResource(R.string.site_sheet_rules_new_unused)
                pageStays -> stringResource(R.string.site_sheet_rules_new_later)
                else -> stringResource(R.string.site_sheet_rules_new)
            }
        RulesCheck.Failed -> stringResource(R.string.site_sheet_rules_failed)
        RulesCheck.Idle ->
            when (rules) {
                is SheetRules.Updated -> updatedRulesText(rules)
                SheetRules.BuiltIn -> stringResource(R.string.site_sheet_rules_built_in)
                SheetRules.FixesOff -> stringResource(R.string.site_sheet_rules_off)
            }
    }

/** Where the sheet leads to. [onEditTabs] is null where the site is not a tab of the home screen. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SheetLinks(
    state: SiteSheetState,
    wasReset: Boolean,
    onEditTabs: (() -> Unit)?,
    onCalmSettings: () -> Unit,
    onAllSites: () -> Unit,
    onReset: () -> Unit,
    onUndoReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val links =
        listOfNotNull(
            onEditTabs?.let { SheetLink(stringResource(R.string.site_sheet_edit_tabs), FontAwesomeIcons.Solid.LayerGroup, it) },
            SheetLink(stringResource(R.string.site_sheet_calm), FontAwesomeIcons.Solid.Leaf, onCalmSettings),
            SheetLink(stringResource(R.string.site_sheet_all_sites), FontAwesomeIcons.Solid.Globe, onAllSites),
        )
    val rows = if (state.reset == SiteReset.NotNow) links.size else links.size + 1
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        links.forEachIndexed { index, link -> LinkRow(link, index, rows) }
        if (rows > links.size) ResetRow(state, wasReset, onReset, onUndoReset, links.size, rows)
    }
}

private class SheetLink(
    val text: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LinkRow(
    link: SheetLink,
    index: Int,
    count: Int,
) {
    SegmentedListItem(
        onClick = link.onClick,
        shapes = ListItemDefaults.segmentedShapes2(index, count),
        colors = sheetRowColors(),
        leadingContent = { FAIcon(imageVector = link.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        content = { Text(text = link.text) },
    )
}

/** "Reset this site", and right after it the way back in the same place. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ResetRow(
    state: SiteSheetState,
    wasReset: Boolean,
    onReset: () -> Unit,
    onUndoReset: () -> Unit,
    index: Int,
    count: Int,
) {
    val note =
        when {
            wasReset -> stringResource(R.string.site_sheet_reset_done, state.site.label)
            state.reset == SiteReset.NothingToDo -> stringResource(R.string.site_sheet_reset_nothing)
            else -> null
        }
    SegmentedListItem(
        onClick = onReset,
        enabled = state.reset == SiteReset.Offered,
        shapes = ListItemDefaults.segmentedShapes2(index, count),
        colors = sheetRowColors(),
        leadingContent = {
            FAIcon(imageVector = FontAwesomeIcons.Solid.ArrowRotateLeft, contentDescription = null, modifier = Modifier.size(18.dp))
        },
        supportingContent = note?.let { text -> { Text(text = text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        trailingContent = if (wasReset) ({ TextButton(onClick = onUndoReset) { Text(text = stringResource(R.string.site_sheet_undo)) } }) else null,
        content = { Text(text = stringResource(R.string.site_sheet_reset)) },
    )
}
