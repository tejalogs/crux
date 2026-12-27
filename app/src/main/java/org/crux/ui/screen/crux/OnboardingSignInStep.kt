package org.crux.ui.screen.crux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BellSlash
import compose.icons.fontawesomeicons.solid.ChevronRight
import compose.icons.fontawesomeicons.solid.CircleCheck
import compose.icons.fontawesomeicons.solid.Lock
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.home.multiProfileSupported

/** One row per picked site. Nothing is opened before the person taps it, and all of it can wait. */
@Composable
internal fun SignInStep(
    platforms: List<CruxPlatform>,
    signedIn: Set<CruxPlatform>,
    onSignIn: (CruxPlatform) -> Unit,
    onContinue: () -> Unit,
    /** False on a phone where all sites share one cookie store. */
    sitesKeptApart: Boolean = multiProfileSupported,
) {
    val hasSignedIn = platforms.any { it in signedIn }
    StepScaffold(
        title = stringResource(R.string.crux_onboarding_signin_title),
        subtitle = stringResource(R.string.crux_onboarding_signin_subtitle),
        button =
            StepButton(
                text = stringResource(if (hasSignedIn) R.string.crux_onboarding_continue else R.string.crux_onboarding_signin_later),
                onClick = onContinue,
            ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            platforms.forEach { platform -> SignInRow(platform, platform in signedIn) { onSignIn(platform) } }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val privacy = if (sitesKeptApart) R.string.crux_onboarding_signin_privacy else R.string.crux_onboarding_signin_privacy_shared
            SmallPrint(FontAwesomeIcons.Solid.Lock, stringResource(privacy))
            SmallPrint(FontAwesomeIcons.Solid.BellSlash, stringResource(R.string.crux_onboarding_signin_no_notifications))
        }
    }
}

@Composable
private fun SignInRow(
    platform: CruxPlatform,
    isSignedIn: Boolean,
    onSignIn: () -> Unit,
) {
    val status =
        when {
            isSignedIn -> R.string.crux_status_signed_in
            platform.worksSignedOut -> R.string.crux_onboarding_signin_optional
            else -> R.string.crux_status_sign_in_needed
        }
    val signInLabel = stringResource(R.string.crux_action_sign_in)
    val rowSemantics =
        if (isSignedIn) {
            Modifier.semantics(mergeDescendants = true) {}
        } else {
            Modifier.semantics {
                role = Role.Button
                onClick(label = signInLabel, action = null)
            }
        }
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.clearAndSetSemantics {}) { PlatformBadge(platform = platform, size = 40.dp) }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(platform.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = stringResource(status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isSignedIn) {
                FAIcon(
                    FontAwesomeIcons.Solid.CircleCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                FAIcon(
                    FontAwesomeIcons.Solid.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
    val modifier = Modifier.fillMaxWidth().then(rowSemantics)
    val color = pickedCardColor(isSignedIn)
    val contentColor = MaterialTheme.colorScheme.onSurface
    if (isSignedIn) {
        Surface(shape = ONBOARDING_CARD_SHAPE, color = color, contentColor = contentColor, modifier = modifier, content = content)
    } else {
        Surface(onClick = onSignIn, shape = ONBOARDING_CARD_SHAPE, color = color, contentColor = contentColor, modifier = modifier, content = content)
    }
}

@Composable
private fun SmallPrint(
    icon: ImageVector,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp).size(14.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
