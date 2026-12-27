package org.crux.ui.screen.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.Minus
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.home.hasLargeText

/*
 * What every rule on the Calm page is made of: its name, one line about what it does, the switch or
 * the number on the right, "Why" under that, and the chips below.
 */

/** Room for the switch or the number, and for "Why" under it, so that no word runs beneath them. */
private val SIDE_WIDTH = 76.dp
private val HEAD_HEIGHT = 96.dp

/** One card of a group. [id] is its name for the search in Settings. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmCard(
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
    id: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = shapes.shape,
        // The color of the site cards. The list's own row color is the page's in the dark, so the cards would vanish.
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = (if (id == null) modifier else modifier.settingsSearchTarget(id)).fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

/** What lies in a card: the page's own color, which is darker than the card in the dark and in the light. */
@Composable
internal fun insetColor(): Color = MaterialTheme.colorScheme.background

/** What a rule's head says: its name, what it does, and why it does nothing just now. */
internal class CalmRuleWords(
    val title: String,
    val text: String,
    val notes: List<String> = emptyList(),
) {
    /** All of it in one go, for a screen reader. */
    val spoken: String get() = (listOf(title, text) + notes).joinToString(". ") { it.trimEnd('.') }
}

/** The head of a rule's card. [control] is the switch or the number; [tap] makes the whole of it one control. */
@Composable
internal fun CalmRuleHead(
    words: CalmRuleWords,
    control: @Composable () -> Unit,
    whyButton: @Composable () -> Unit,
    tap: Modifier = Modifier,
) {
    if (hasLargeText()) {
        LargeRuleHead(words, control, whyButton, tap)
        return
    }
    Box {
        Row(
            modifier = tap.fillMaxWidth().heightIn(min = HEAD_HEIGHT).padding(start = CARD_EDGE, end = CARD_EDGE, top = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = words.title, style = MaterialTheme.typography.bodyLarge)
                RuleLines(words)
            }
            Box(modifier = Modifier.widthIn(min = SIDE_WIDTH), contentAlignment = Alignment.TopEnd) { control() }
        }
        WhyCorner(whyButton)
    }
}

/** Over the head, not inside it: a button inside a switch would be read out as part of it. */
@Composable
private fun BoxScope.WhyCorner(whyButton: @Composable () -> Unit) {
    Box(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp)) { whyButton() }
}

/** Large words need the whole width of the card. */
@Composable
private fun LargeRuleHead(
    words: CalmRuleWords,
    control: @Composable () -> Unit,
    whyButton: @Composable () -> Unit,
    tap: Modifier,
) {
    Column(
        modifier = tap.fillMaxWidth().padding(start = CARD_EDGE, end = CARD_EDGE, top = 14.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = words.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            control()
        }
        RuleLines(words)
    }
    Box(modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)) { whyButton() }
}

@Composable
private fun RuleLines(words: CalmRuleWords) {
    Text(text = words.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    words.notes.forEach { note -> Text(text = note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp)) }
}

/** "Why", which opens the reason under the rule. [title] tells a screen reader whose reason it is. */
@Composable
internal fun WhyButton(
    title: String,
    isOpen: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val spoken = stringResource(R.string.calm_why_spoken, title)
    TextButton(
        onClick = { onChange(!isOpen) },
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }.opensAndCloses(isOpen, onChange),
    ) {
        Text(text = stringResource(R.string.calm_why), modifier = Modifier.padding(end = 6.dp))
        Chevron(isOpen)
    }
}

/** The reason and how sure it is. */
@Composable
internal fun WhyText(
    why: CalmWhy,
    isOpen: Boolean,
) {
    AnimatedVisibility(visible = isOpen) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = insetColor(),
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = stringResource(why.textRes), style = MaterialTheme.typography.bodyMedium)
                why.howSure.textRes?.let { sure ->
                    Text(
                        text = stringResource(sure),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A chip that is on, partly on or off. The sign in it says so too, not only the color. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalmChip(
    text: String,
    /** The whole choice, since a chip can be heard without its rule. */
    spoken: String,
    state: RuleState,
    role: Role,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sign =
        when (state) {
            RuleState.On -> FontAwesomeIcons.Solid.Check
            RuleState.Partly -> FontAwesomeIcons.Solid.Minus
            RuleState.Off -> null
        }
    FilterChip(
        selected = state != RuleState.Off,
        onClick = onClick,
        // Wide enough that a chip with one letter is still as wide as a finger, with the letter in its middle.
        label = { Text(text = text, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 16.dp)) },
        leadingIcon = sign?.let { icon -> { FAIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(12.dp)) } },
        colors =
            FilterChipDefaults.filterChipColors(
                // The same breath of color as a site's card while it is on.
                selectedContainerColor = colors.primary.copy(alpha = 0.12f).compositeOver(colors.surfaceContainerHigh),
                selectedLabelColor = colors.onSurface,
                selectedLeadingIconColor = colors.primary,
            ),
        modifier =
            Modifier.semantics {
                this.role = role
                contentDescription = spoken
            },
    )
}
