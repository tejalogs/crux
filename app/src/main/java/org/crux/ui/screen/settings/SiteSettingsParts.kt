package org.crux.ui.screen.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowRotateLeft
import compose.icons.fontawesomeicons.solid.ChevronDown
import org.crux.R
import org.crux.ui.component.FAIcon

/*
 * The rows inside a card of "Ads and distractions". They lie on the card itself, edge to edge, so an
 * open card stays one thing and does not fall apart into many small ones.
 */

/** Room between a card's edge and its words. */
internal val CARD_EDGE = 16.dp

private val ROW_ROOM = 10.dp
private const val DISABLED_ALPHA = 0.5f

/** A heading inside a card, for the eye and for TalkBack. */
@Composable
internal fun CardHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = CARD_EDGE, end = CARD_EDGE, top = 16.dp, bottom = 2.dp).semantics { heading() },
    )
}

@Composable
private fun RowScope.CardRowText(
    title: String,
    notes: List<String>,
) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        notes.forEach { note ->
            Text(text = note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One switch. The whole row is the switch; [spokenTitle] says what the title alone would leave open. */
@Composable
internal fun CardSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    notes: List<String> = emptyList(),
    spokenTitle: String = title,
) {
    val spoken = (listOf(spokenTitle) + notes).joinToString(". ")
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .semantics { contentDescription = spoken }
                .heightIn(min = 56.dp)
                .padding(horizontal = CARD_EDGE, vertical = ROW_ROOM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CardRowText(title, notes)
        // Passive: the row owns the tap and the state.
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** One of a few choices that exclude each other. Put them in a Column with selectableGroup(). */
@Composable
internal fun CardChoiceRow(
    title: String,
    notes: List<String>,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = 56.dp)
                .padding(horizontal = CARD_EDGE, vertical = ROW_ROOM),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(top = 2.dp))
        CardRowText(title, notes)
    }
}

/** A row that leads somewhere or does one thing. */
@Composable
internal fun CardActionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = CARD_EDGE, vertical = ROW_ROOM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val faded = Modifier.alpha(if (enabled || trailing != null) 1f else DISABLED_ALPHA)
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = faded.size(18.dp),
        )
        Row(modifier = faded.weight(1f)) { CardRowText(title, listOfNotNull(note)) }
        trailing?.invoke()
    }
}

/** "Reset", and right after it the way back in the same place. */
@Composable
internal fun CardResetRow(
    title: String,
    text: String?,
    doneText: String,
    canReset: Boolean,
    onReset: () -> Unit,
    /** Null when there is nothing to undo. */
    onUndo: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val note =
        when {
            onUndo != null -> doneText
            !canReset -> stringResource(R.string.site_sheet_reset_nothing)
            else -> text
        }
    CardActionRow(
        title = title,
        icon = FontAwesomeIcons.Solid.ArrowRotateLeft,
        onClick = onReset,
        note = note,
        enabled = canReset,
        modifier = modifier.semantics { if (onUndo != null) liveRegion = LiveRegionMode.Polite },
        trailing = onUndo?.let { undo -> { TextButton(onClick = undo) { Text(text = stringResource(R.string.site_sheet_undo)) } } },
    )
}

/** Tells TalkBack that this opens and closes something, and how it stands. The tap itself is the row's own. */
@Composable
internal fun Modifier.opensAndCloses(
    isOpen: Boolean,
    onChange: (Boolean) -> Unit,
): Modifier {
    val now = stringResource(if (isOpen) R.string.ads_site_is_open else R.string.ads_site_is_closed)
    val change = {
        onChange(!isOpen)
        true
    }
    return semantics {
        stateDescription = now
        if (isOpen) collapse(action = change) else expand(action = change)
    }
}

/** Points down while closed and up while open. */
@Composable
internal fun Chevron(isOpen: Boolean) {
    val rotation by animateFloatAsState(targetValue = if (isOpen) 180f else 0f, label = "chevron")
    FAIcon(
        imageVector = FontAwesomeIcons.Solid.ChevronDown,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = rotation },
    )
}
