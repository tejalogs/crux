package org.crux.ui.screen.crux

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.rss.CuratedRssDirectory

/** The starter feeds as the person sees them, and what taps on them do. */
internal class StarterFeeds(
    val selected: List<CuratedRssDirectory.CuratedFeed>,
    val alreadyAdded: Set<String>,
    val onToggle: (CuratedRssDirectory.CuratedFeed, Boolean) -> Unit,
    val onReplace: (List<CuratedRssDirectory.CuratedFeed>) -> Unit,
)

/** Which sites, and whether feeds, one checkbox each. */
@Composable
internal fun PlatformsStep(
    selected: List<CruxPlatform>,
    starterFeeds: StarterFeeds,
    onTogglePlatform: (CruxPlatform) -> Unit,
    onContinue: () -> Unit,
) {
    StepScaffold(
        title = stringResource(R.string.crux_onboarding_platforms_title),
        subtitle = stringResource(R.string.crux_onboarding_platforms_subtitle),
        button =
            StepButton(
                text = stringResource(R.string.crux_onboarding_continue),
                onClick = onContinue,
                enabled = selected.isNotEmpty(),
                note = if (selected.isEmpty()) stringResource(R.string.crux_onboarding_pick_one) else null,
            ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CruxPlatform.entries.forEach { platform ->
                val isPicked = platform in selected
                PlatformCard(platform, isPicked, onToggle = { onTogglePlatform(platform) }) {
                    AnimatedVisibility(visible = platform == CruxPlatform.Rss && isPicked) { StarterFeedsPicker(starterFeeds) }
                }
            }
        }
    }
}

@Composable
private fun PlatformCard(
    platform: CruxPlatform,
    isPicked: Boolean,
    onToggle: () -> Unit,
    more: @Composable () -> Unit,
) {
    Surface(
        shape = ONBOARDING_CARD_SHAPE,
        color = pickedCardColor(isPicked),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (isPicked) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = isPicked, role = Role.Checkbox, onValueChange = { onToggle() })
                        .heightIn(min = 72.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // The name is read out once, from the text beside it.
                Box(Modifier.clearAndSetSemantics {}) { PlatformBadge(platform = platform, size = 40.dp) }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(platform.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = stringResource(platform.tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(checked = isPicked, onCheckedChange = null)
            }
            more()
        }
    }
}
