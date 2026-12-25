package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowUpRightFromSquare
import compose.icons.fontawesomeicons.solid.ChevronRight
import org.crux.CruxLinks
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteHiding
import org.crux.ui.screen.home.label
import org.crux.ui.screen.home.sentence
import org.crux.ui.theme.segmentedShapes2

/** The rows' names for the search in Settings. */
internal const val CALM_RECOMMENDED_ID = "calm_recommended"
internal const val CALM_ALL_OFF_ID = "calm_all_off"

private const val END_ROWS = 3
private const val SOURCES = "${CruxLinks.REPOSITORY}/blob/main/docs/CALM_RULES.md"

/** What stands above the rules: sites that hide nothing right now, each with the way to its own switches. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmSiteNotes(
    now: Map<LiveWebSite, CalmSiteNow>,
    onOpenSite: (LiveWebSite) -> Unit,
) {
    val waiting = now.filterValues { !it.hiding.hides }.toList()
    if (waiting.isEmpty()) return
    Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        waiting.forEachIndexed { index, (site, today) ->
            val sentence = today.hiding.sentence(site)
            val note = if (today.hiding is SiteHiding.Off) R.string.calm_page_site_off else R.string.calm_page_site_waits
            CalmButtonCard(
                title = site.label,
                clickLabel = stringResource(R.string.calm_page_site_open, site.label),
                text = stringResource(note, sentence),
                onClick = { onOpenSite(site) },
                shapes = ListItemDefaults.segmentedShapes2(index, waiting.size),
                trailing = { RowSign(FontAwesomeIcons.Solid.ChevronRight) },
            )
        }
    }
}

@Composable
private fun RowSign(icon: ImageVector) {
    FAIcon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
}

/** The two buttons for the whole page, each with its way back, and where the rules come from. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmPageEnd(
    page: CalmPageState,
    /** The button that was just used, while it can still be taken back. */
    undoable: CalmPageButton?,
    onButton: (CalmPageButton) -> Unit,
    onUndo: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        PageButtonCard(
            id = CALM_RECOMMENDED_ID,
            title = R.string.calm_page_recommended,
            text = R.string.calm_page_recommended_text,
            doneText = if (undoable == CalmPageButton.Recommended) R.string.calm_page_recommended_done else R.string.calm_page_recommended_now,
            isDone = page.isRecommended,
            onClick = { onButton(CalmPageButton.Recommended) },
            onUndo = onUndo.takeIf { undoable == CalmPageButton.Recommended },
            index = 0,
        )
        PageButtonCard(
            id = CALM_ALL_OFF_ID,
            title = R.string.calm_page_off,
            text = R.string.calm_page_off_text,
            doneText = R.string.calm_page_off_now,
            isDone = page.isAllOff,
            onClick = { onButton(CalmPageButton.AllOff) },
            onUndo = onUndo.takeIf { undoable == CalmPageButton.AllOff },
            index = 1,
        )
        CalmButtonCard(
            title = stringResource(R.string.calm_page_sources),
            text = stringResource(R.string.calm_page_sources_text),
            onClick = { uriHandler.openUri(SOURCES) },
            shapes = ListItemDefaults.segmentedShapes2(2, END_ROWS),
            trailing = { RowSign(FontAwesomeIcons.Solid.ArrowUpRightFromSquare) },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PageButtonCard(
    id: String,
    title: Int,
    text: Int,
    doneText: Int,
    isDone: Boolean,
    onClick: () -> Unit,
    onUndo: (() -> Unit)?,
    index: Int,
) {
    CalmButtonCard(
        id = id,
        title = stringResource(title),
        text = stringResource(if (isDone) doneText else text),
        enabled = !isDone,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes2(index, END_ROWS),
        // Said aloud when it is done, since the row itself changes under the finger.
        modifier = Modifier.semantics { if (onUndo != null) liveRegion = LiveRegionMode.Polite },
        trailing = { if (onUndo != null) TextButton(onClick = onUndo) { Text(text = stringResource(R.string.site_sheet_undo)) } },
    )
}
