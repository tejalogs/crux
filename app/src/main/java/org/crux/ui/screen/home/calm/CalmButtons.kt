package org.crux.ui.screen.home.calm

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.crux.R

private val BUTTON_GAP = 12.dp
private val BUTTON_HEIGHT = 56.dp
private val BUTTON_SHAPE = RoundedCornerShape(18.dp)
private const val WAITING_ALPHA = 0.45f

/** What the buttons of a stop do. Links without a target are not shown. */
internal class CalmActions(
    val onStop: () -> Unit,
    val onGoOn: () -> Unit,
    val onChangeRules: (() -> Unit)? = null,
    val onOpenMessages: (() -> Unit)? = null,
    /** Lets go of the posts a card lies over and shows nothing that is hidden. */
    val onBackToPosts: (() -> Unit)? = null,
)

/**
 * The way out and the way on, in one size, one colour and one weight, so neither is pushed. The
 * way out comes first and always works; [waitingText] is what the way on says while it waits.
 */
@Composable
internal fun CalmButtons(
    words: CalmWords,
    actions: CalmActions,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    isReady: Boolean = true,
    waitingText: String? = null,
) {
    EqualButtons(modifier.fillMaxWidth()) {
        words.stop?.let { CalmButton(text = it, onClick = actions.onStop, container = container) }
        CalmButton(
            text = words.goOn,
            onClick = actions.onGoOn,
            container = container,
            isReady = isReady,
            waitingText = waitingText,
        )
    }
}

@Composable
private fun CalmButton(
    text: String,
    onClick: () -> Unit,
    container: Color,
    isReady: Boolean = true,
    waitingText: String? = null,
) {
    val content = MaterialTheme.colorScheme.onSurface
    Button(
        onClick = onClick,
        enabled = isReady,
        shape = BUTTON_SHAPE,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = container,
                disabledContentColor = content.copy(alpha = WAITING_ALPHA),
            ),
        // The fine line keeps both buttons the same size to the eye while one of them waits.
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier =
            Modifier
                .heightIn(min = BUTTON_HEIGHT)
                .semantics { if (!isReady && waitingText != null) stateDescription = waitingText },
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/**
 * One or two buttons of exactly the same size: side by side where both texts fit on one line, one
 * above the other on narrow screens and with large text.
 */
@Composable
private fun EqualButtons(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = BUTTON_GAP.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap) / 2
        val isRow = measurables.size == 2 && measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= half }
        val each = if (isRow) half else width
        val height = measurables.maxOf { it.minIntrinsicHeight(each) }
        val placeables = measurables.map { it.measure(Constraints.fixed(each, height)) }
        val total = if (isRow) height else height * placeables.size + gap * (placeables.size - 1)
        layout(width, total) {
            placeables.forEachIndexed { index, placeable ->
                if (isRow) {
                    placeable.placeRelative(x = index * (each + gap), y = 0)
                } else {
                    placeable.placeRelative(x = 0, y = index * (height + gap))
                }
            }
        }
    }
}

/** The quiet links under the buttons: back to the page, to messages, which no rule holds up, and to the rule itself. */
@Composable
internal fun CalmLinks(
    actions: CalmActions,
    modifier: Modifier = Modifier,
) {
    if (actions.onBackToPosts == null && actions.onOpenMessages == null && actions.onChangeRules == null) return
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.Center) {
        actions.onBackToPosts?.let { CalmLink(text = stringResource(R.string.calm_back_to_posts), onClick = it) }
        actions.onOpenMessages?.let { CalmLink(text = stringResource(R.string.calm_open_messages), onClick = it) }
        actions.onChangeRules?.let { CalmLink(text = stringResource(R.string.calm_change), onClick = it) }
    }
}

@Composable
private fun CalmLink(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
