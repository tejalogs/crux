package org.crux.ui.screen.browser

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.ui.screen.home.SHEET_CARD_SHAPE
import org.crux.ui.screen.home.SheetHeading
import org.crux.ui.screen.home.SiteShieldIcon
import org.crux.ui.screen.home.hasLargeText

/** What the shield's sheet shows. */
internal data class ShieldFacts(
    val site: String,
    val blocking: Blocking,
    val stopped: Int,
    val blocker: BlockerLine,
    /** When the public lists were last fetched, if they were. */
    val listsFrom: Long? = null,
    /** The names of the lists at work. */
    val lists: List<String> = emptyList(),
)

internal class ShieldActions(
    val onBlock: (Boolean) -> Unit = {},
    val onGetLists: () -> Unit = {},
    val onReloadWithout: () -> Unit = {},
    val onOpenOutside: () -> Unit = {},
)

/** What was stopped on the open page, by which blocker, and the ways out when that broke something. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShieldSheet(
    facts: ShieldFacts,
    actions: ShieldActions,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    // The page is what the person wants to see next, so the sheet is gone before anything happens to it.
    fun afterClosing(then: () -> Unit): () -> Unit =
        {
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                if (!sheetState.isVisible) {
                    onDismiss()
                    then()
                }
            }
        }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        ShieldSheetPage(
            facts = facts,
            actions =
                ShieldActions(
                    onBlock = actions.onBlock,
                    onGetLists = actions.onGetLists,
                    onReloadWithout = afterClosing(actions.onReloadWithout),
                    onOpenOutside = afterClosing(actions.onOpenOutside),
                ),
        )
    }
}

/** The sheet's content. It draws plain values and knows neither page nor blocker. */
@Composable
internal fun ShieldSheetPage(
    facts: ShieldFacts,
    actions: ShieldActions,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        BlockingCard(facts, actions.onBlock)
        if (facts.blocking == Blocking.On) StoppedCard(facts, actions.onGetLists)
        BrokenPage(facts, actions)
    }
}

/** The site and whether ads are blocked on it. The whole card is the switch, where there is one. */
@Composable
private fun BlockingCard(
    facts: ShieldFacts,
    onBlock: (Boolean) -> Unit,
) {
    val blocks = facts.blocking == Blocking.On
    val sentence =
        stringResource(
            when (facts.blocking) {
                Blocking.On -> R.string.ux_browser_blocking_on
                Blocking.Off -> R.string.ux_browser_blocking_off
                Blocking.LeftAlone -> R.string.ux_browser_left_alone
            },
        )
    val spoken = stringResource(R.string.site_sheet_switch_spoken, stringResource(R.string.ux_browser_block_on_site, facts.site), sentence)
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    // While it is on, a breath of the switch's own color, as on the sheet of a site tab.
    val container = if (blocks) colors.primary.copy(alpha = 0.12f).compositeOver(colors.surfaceContainerHigh) else colors.surfaceContainerHigh
    if (facts.blocking == Blocking.LeftAlone) {
        Surface(shape = shape, color = container, contentColor = colors.onSurface, modifier = Modifier.fillMaxWidth()) {
            BlockingRow(facts, sentence, blocks, Modifier.semantics(mergeDescendants = true) {}) {}
        }
        return
    }
    Surface(
        checked = blocks,
        onCheckedChange = onBlock,
        shape = shape,
        color = container,
        contentColor = colors.onSurface,
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Switch },
    ) {
        BlockingRow(facts, sentence, blocks, Modifier.clearAndSetSemantics { contentDescription = spoken }) {
            Switch(checked = blocks, onCheckedChange = null)
        }
    }
    Text(
        text = stringResource(R.string.ux_browser_blocking_reloads),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun BlockingRow(
    facts: ShieldFacts,
    sentence: String,
    blocks: Boolean,
    modifier: Modifier,
    trailing: @Composable () -> Unit,
) {
    // Large words need the whole width, not the gap between a badge and a switch.
    val largeText = hasLargeText()
    Column(modifier = modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!largeText) ShieldBadge(crossedOut = !blocks)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // In full, however long: the bar cuts it, and this is where to read whose page it is.
                Text(text = facts.site, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (!largeText) Text(text = sentence, style = MaterialTheme.typography.bodyMedium)
            }
            trailing()
        }
        if (largeText) Text(text = sentence, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ShieldBadge(crossedOut: Boolean) =
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
            SiteShieldIcon(crossedOut = crossedOut, modifier = Modifier.size(20.dp))
        }
    }

/** How many requests were stopped so far, and by what. */
@Composable
private fun StoppedCard(
    facts: ShieldFacts,
    onGetLists: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = SHEET_CARD_SHAPE, color = colors.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetHeading(
                if (facts.stopped == 0) {
                    stringResource(R.string.ux_browser_stopped_none)
                } else {
                    pluralStringResource(R.plurals.ux_browser_stopped, facts.stopped, facts.stopped)
                },
            )
            Text(
                text = blockerWords(facts),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (facts.blocker == BlockerLine.Brave && facts.lists.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.ux_browser_blocker_lists, listNames(facts.lists)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (facts.blocker == BlockerLine.Getting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            if (facts.blocker.offersLists) {
                FilledTonalButton(onClick = onGetLists, modifier = Modifier.padding(top = 6.dp)) {
                    Text(stringResource(R.string.ux_browser_lists_get))
                }
            }
        }
    }
}

@Composable
private fun blockerWords(facts: ShieldFacts): String {
    val context = LocalContext.current
    return when (facts.blocker) {
        BlockerLine.Brave -> {
            // The year is left out while it is the current one, and the order is the phone's own.
            val day = facts.listsFrom?.let { DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE) }
            if (day == null) stringResource(R.string.ux_browser_blocker_brave_undated) else stringResource(R.string.ux_browser_blocker_brave, day)
        }
        BlockerLine.BuiltInForNow -> stringResource(R.string.ux_browser_blocker_built_in)
        BlockerLine.BuiltInOnly -> stringResource(R.string.ux_browser_blocker_built_in_only)
        BlockerLine.Getting -> stringResource(R.string.ux_browser_lists_getting)
        BlockerLine.Failed -> stringResource(R.string.ux_browser_lists_failed)
        BlockerLine.BuiltInForGood -> stringResource(R.string.ux_browser_blocker_built_in_for_good)
    }
}

/** Two equally big ways on when a page does not work. */
@Composable
private fun BrokenPage(
    facts: ShieldFacts,
    actions: ShieldActions,
) {
    SheetHeading(stringResource(R.string.ux_browser_broken_title), modifier = Modifier.padding(start = 4.dp, top = 8.dp))
    val buttons =
        listOfNotNull(
            // Without blocking there is nothing to leave out.
            (stringResource(R.string.ux_browser_broken_reload) to actions.onReloadWithout).takeIf { facts.blocking == Blocking.On },
            stringResource(R.string.ux_browser_open_outside) to actions.onOpenOutside,
        )
    if (hasLargeText()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons.forEach { (label, onClick) -> WayOn(label, onClick, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            buttons.forEach { (label, onClick) -> WayOn(label, onClick, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@Composable
private fun WayOn(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
) = Button(
    onClick = onClick,
    shape = SHEET_CARD_SHAPE,
    colors =
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    modifier = modifier.heightIn(min = 56.dp),
) {
    Text(text = label, textAlign = TextAlign.Center)
}
