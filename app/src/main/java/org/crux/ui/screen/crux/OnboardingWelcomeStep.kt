package org.crux.ui.screen.crux

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.LayerGroup
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.ShieldHalved
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.home.hasLargeText

/** On a screen lower than this, the three points come first and the ornaments make room. */
private const val SHORT_SCREEN_DP = 700

/**
 * What Crux is, in one heading and three short points. [isReturning] is true for someone who uses
 * Crux already and looks at setup again: skipping leaves everything as they have it.
 */
@Composable
internal fun WelcomeStep(
    isReturning: Boolean,
    onContinue: () -> Unit,
) {
    val title = stringResource(R.string.crux_onboarding_welcome_title)
    val skipNote = stringResource(if (isReturning) R.string.crux_onboarding_skip_note_returning else R.string.crux_onboarding_skip_note)
    // Large letters need the room above the button, so there the note scrolls with the rest.
    val noteScrolls = hasLargeText()
    val isShort = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
    val button =
        StepButton(
            text = stringResource(R.string.crux_onboarding_get_started),
            onClick = onContinue,
            note = skipNote.takeUnless { noteScrolls },
        )
    val titleStyle = if (isShort) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge
    StepColumn(name = title, button = button) {
        if (!isShort) Spacer(Modifier.height(12.dp))
        Image(
            painter = painterResource(R.drawable.ic_crux_mark),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(if (isShort) 36.dp else 56.dp),
        )
        Text(
            text = title,
            style = titleStyle.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            modifier = Modifier.semantics { heading() },
        )
        // For the eye only: the first point below names them, so a short screen does without.
        if (!isShort) SiteBadges()
        Column(verticalArrangement = Arrangement.spacedBy(if (isShort) 14.dp else 22.dp), modifier = Modifier.padding(top = if (isShort) 0.dp else 12.dp)) {
            WelcomePoint(FontAwesomeIcons.Solid.LayerGroup, R.string.crux_onboarding_welcome_place_title, R.string.crux_onboarding_welcome_place_text)
            WelcomePoint(FontAwesomeIcons.Solid.ShieldHalved, R.string.crux_onboarding_welcome_less_title, R.string.crux_onboarding_welcome_less_text)
            WelcomePoint(FontAwesomeIcons.Solid.Lock, R.string.crux_onboarding_welcome_private_title, R.string.crux_onboarding_welcome_private_text)
        }
        if (noteScrolls) {
            Text(text = skipNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SiteBadges() =
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.clearAndSetSemantics {},
    ) {
        CruxPlatform.entries.forEach { PlatformBadge(platform = it, size = 40.dp) }
    }

@Composable
private fun WelcomePoint(
    icon: ImageVector,
    title: Int,
    text: Int,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp).size(20.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text = stringResource(text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
