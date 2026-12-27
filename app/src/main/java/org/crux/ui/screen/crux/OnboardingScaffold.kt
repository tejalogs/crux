package org.crux.ui.screen.crux

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import org.crux.R
import org.crux.ui.component.FAIcon

/** Lines longer than this are hard to read, so on a tablet setup stays a column in the middle. */
private val WIDEST_COLUMN = 600.dp

internal val ONBOARDING_CARD_SHAPE = RoundedCornerShape(20.dp)

/** A card that is on or picked: a breath of the accent color, as on the site sheets, so its text stays readable. */
@Composable
internal fun pickedCardColor(isPicked: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return if (isPicked) colors.primary.copy(alpha = 0.12f).compositeOver(colors.surfaceContainerHigh) else colors.surfaceContainerHigh
}

@Composable
internal fun OnboardingTopBar(
    step: OnboardingStep,
    visibleSteps: List<OnboardingStep>,
    onBack: () -> Unit,
    onSkip: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (step != OnboardingStep.Welcome) {
                IconButton(onClick = onBack) {
                    FAIcon(FontAwesomeIcons.Solid.ArrowLeft, contentDescription = stringResource(R.string.navigate_back))
                }
            }
        }
        StepDots(step, visibleSteps, Modifier.weight(1f))
        // The last step's own button already finishes, so Skip is not offered there.
        if (step != visibleSteps.lastOrNull()) {
            TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.crux_onboarding_skip_setup))
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
private fun StepDots(
    step: OnboardingStep,
    visibleSteps: List<OnboardingStep>,
    modifier: Modifier,
) {
    val position = stringResource(R.string.crux_onboarding_step_of, onboardingStepPosition(step, visibleSteps), visibleSteps.size)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = position },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        visibleSteps.forEach {
            key(it) {
                val width by animateDpAsState(if (it == step) 22.dp else 8.dp, label = "dot")
                val color = if (it.ordinal <= step.ordinal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                Box(Modifier.height(8.dp).width(width).clip(CircleShape).background(color))
            }
        }
    }
}

/** What a step's one main button says and does, and an optional quiet line under it. */
internal class StepButton(
    val text: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val note: String? = null,
)

/** One step: its title and text, what scrolls under them, and the one main button that is always in reach. */
@Composable
internal fun StepScaffold(
    title: String,
    subtitle: String,
    button: StepButton,
    content: @Composable ColumnScope.() -> Unit,
) {
    StepColumn(name = title, button = button) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
        Spacer(Modifier.height(4.dp))
    }
}

/** The frame of every step, the first screen included. [name] is what a screen reader says when the step comes up. */
@Composable
internal fun StepColumn(
    name: String,
    button: StepButton,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().semantics { paneTitle = name },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = WIDEST_COLUMN).fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
        Column(
            modifier = Modifier.widthIn(max = WIDEST_COLUMN).fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = button.onClick,
                enabled = button.enabled,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(text = button.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
            button.note?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
