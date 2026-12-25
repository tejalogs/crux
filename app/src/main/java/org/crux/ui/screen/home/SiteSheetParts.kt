package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.CircleStop
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.EyeSlash
import compose.icons.fontawesomeicons.solid.Flag
import compose.icons.fontawesomeicons.solid.LinkSlash
import compose.icons.fontawesomeicons.solid.RectangleAd
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge

/*
 * The parts of a site's sheet, top to bottom: what is hidden and the one big switch, what happened on
 * the open page, and the two buttons. Each draws plain values, so none of them knows a store.
 */

internal val SHEET_CARD_SHAPE = RoundedCornerShape(20.dp)

/** The rows of the sheet look like its cards. The list's own row color is the sheet's in the dark, so they would vanish. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun sheetRowColors(): ListItemColors =
    ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )

/** From this text size on, things that sit side by side are put below each other. */
private const val LARGE_FONT_SCALE = 1.5f

@Composable
internal fun hasLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_FONT_SCALE

/** A heading inside the sheet, for the eye and for TalkBack, with an optional quiet word at the end of its line. */
@Composable
internal fun SheetHeading(
    text: String,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (note != null) {
            Text(text = note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The site, one sentence about what is hidden on it, and the switch for all of it. The whole card is the switch. */
@Composable
internal fun SiteHidingCard(
    site: LiveWebSite,
    hiding: SiteHiding,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sentence = hiding.sentence(site)
    val label = stringResource(R.string.site_sheet_switch_label, site.label)
    val spoken = stringResource(R.string.site_sheet_switch_spoken, label, sentence)
    val colors = MaterialTheme.colorScheme
    Surface(
        checked = hiding.hides,
        onCheckedChange = onChange,
        shape = RoundedCornerShape(24.dp),
        // A breath of the switch's own color while it is on; a loud card would shout in a calm app.
        color = if (hiding.hides) colors.primary.copy(alpha = 0.12f).compositeOver(colors.surfaceContainerHigh) else colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        modifier = modifier.fillMaxWidth().semantics { role = Role.Switch },
    ) {
        Column(
            // One stop for TalkBack: what the switch does, then how things stand.
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken }.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val sentenceBelow = hasLargeText()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PlatformBadge(platform = CruxPlatform.forSite(site), size = 44.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = site.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (!sentenceBelow) Text(text = sentence, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = hiding.hides, onCheckedChange = null)
            }
            // Large words need the whole width, not the gap between a badge and a switch.
            if (sentenceBelow) Text(text = sentence, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private val SheetCount.Kind.icon: ImageVector
    get() =
        when (this) {
            SheetCount.Kind.Ads -> FontAwesomeIcons.Solid.RectangleAd
            SheetCount.Kind.Extras -> FontAwesomeIcons.Solid.EyeSlash
            SheetCount.Kind.Requests -> FontAwesomeIcons.Solid.LinkSlash
            SheetCount.Kind.Swipes -> FontAwesomeIcons.Solid.CircleStop
        }

/** What happened on the open page so far, one line per kind of thing. */
@Composable
internal fun SheetCounts(
    state: SiteSheetState,
    modifier: Modifier = Modifier,
) {
    Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.nothingYet) {
                CountLine(FontAwesomeIcons.Solid.Check, stringResource(R.string.site_sheet_counts_none))
            } else if (state.counts.isNotEmpty()) {
                SheetHeading(stringResource(R.string.site_sheet_counts_title))
                state.counts.forEach { CountLine(it.kind.icon, pluralStringResource(it.kind.textRes, it.count, it.count)) }
            }
            state.requestsNote?.let { note ->
                Text(
                    text = stringResource(note.textRes, state.site.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CountLine(
    icon: ImageVector,
    text: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "I still see an ad" beside "Show everything", or the way back while things are shown. */
@Composable
internal fun SheetButtons(
    state: SiteSheetState,
    onReport: () -> Unit,
    onShowEverything: () -> Unit,
    onHideAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val report = SheetButton(stringResource(R.string.site_sheet_report), FontAwesomeIcons.Solid.Flag, onReport)
    val showAll = SheetButton(stringResource(R.string.site_sheet_show_all, SHOW_FOR_NOW_MINUTES), FontAwesomeIcons.Solid.Clock, onShowEverything)
    val hideAgain = SheetButton(stringResource(R.string.site_sheet_hide_again), FontAwesomeIcons.Solid.EyeSlash, onHideAgain)
    val buttons =
        listOfNotNull(
            report.takeIf { state.canReport },
            showAll.takeIf { state.canShowEverything },
            // Where the person turned things off, or Crux stepped back, the big switch above is the way back.
            hideAgain.takeIf { state.hiding is SiteHiding.PartShown || state.hiding is SiteHiding.AllShown },
        )
    if (buttons.isEmpty()) return
    if (hasLargeText()) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons.forEach { SheetButtonView(it, Modifier.fillMaxWidth()) }
        }
    } else {
        // Both as high as the higher one, so neither looks more important.
        Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons.forEach { SheetButtonView(it, Modifier.weight(1f).fillMaxHeight(), fromStart = buttons.size > 1) }
        }
    }
}

/** A button that is one of the sheet's cards; only the one way to go on that matters most is colored. */
@Composable
internal fun sheetButtonColors(): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

private class SheetButton(
    val text: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun SheetButtonView(
    button: SheetButton,
    modifier: Modifier,
    fromStart: Boolean = false,
) {
    Button(
        onClick = button.onClick,
        shape = SHEET_CARD_SHAPE,
        colors = sheetButtonColors(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        FAIcon(imageVector = button.icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(text = button.text, textAlign = TextAlign.Start, modifier = Modifier.padding(start = 10.dp).weight(1f, fill = fromStart))
    }
}
