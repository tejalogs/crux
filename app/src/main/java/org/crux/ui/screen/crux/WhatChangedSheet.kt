package org.crux.ui.screen.crux

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CircleStop
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Flag
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.ShieldHalved
import compose.icons.fontawesomeicons.solid.UserGroup
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.lock.AppLock
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.screen.home.hasLargeText
import org.crux.ui.screen.home.label
import org.crux.ui.screen.home.multiProfileSupported
import org.crux.ui.screen.home.sheetButtonColors

/**
 * Put this once on Home: it opens "What changed" when it is due, on its own. [onSite] is true while a
 * site's tab is in front and Home has another kind of tab to wait for. Another screen or sheet over Home, or the app lock, makes it wait.
 */
@Composable
internal fun WhatChangedOnHome(
    onSite: Boolean,
    onOpenRoute: (Route) -> Unit,
    linksPossible: Boolean = multiProfileSupported,
) {
    val context = LocalContext.current
    val connections = rememberCruxConnections()
    val calm by remember(context) { CalmSettingsStore.get(context) }.settings.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var isOpen by remember { mutableStateOf(false) }
    val isDue =
        shouldShowWhatChanged(
            introSeen = calm.introSeen,
            setupDone = connections.loaded && connections.onboardingCompleted,
            onSite = onSite,
            // Once open, it stays through a call or a look at another app, but never over the lock.
            inFront = AppLock.isUnlocked && (isOpen || lifecycle.isAtLeast(Lifecycle.State.RESUMED)),
            hasNews = connections.enabled.any { it.site != null } || linksPossible,
        )
    if (rememberItsTurn(SelfOpeningSheet.WhatChanged, wants = isDue)) {
        WhatChangedSheet(onDismiss = { isOpen = false }, onOpenRoute = onOpenRoute, linksPossible = linksPossible)
        SideEffect { isOpen = true }
    }
}

/**
 * What this update changed for someone who used Crux before, with a real choice. However it is closed,
 * it counts as seen and does not come back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatChangedSheet(
    onDismiss: () -> Unit,
    onOpenRoute: (Route) -> Unit,
    linksPossible: Boolean = multiProfileSupported,
) {
    val context = LocalContext.current
    val calmStore = remember(context) { CalmSettingsStore.get(context) }
    val webStore = remember(context) { LiveWebPrivacyStore.get(context) }
    val calm by calmStore.settings.collectAsState()
    val web by webStore.settings.collectAsState()
    val connections = rememberCruxConnections()
    val sites = remember(connections.enabled) { connections.enabled.mapNotNull { it.site }.toSet() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun seen() {
        calmStore.update { it.copy(introSeen = maxOf(it.introSeen, CALM_INTRO_VERSION)) }
        onDismiss()
    }

    fun close(then: () -> Unit = {}) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            // Held back by a finger on its way down, the sheet stays, and so does the person.
            if (!sheetState.isVisible) {
                seen()
                then()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = ::seen,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.what_changed_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                ChangedLines(changedFacts(sites, web, calm, linksPossible))
                if (linksPossible) {
                    SwitchRow(
                        title = stringResource(R.string.crux_onboarding_rule_links),
                        text = stringResource(web.linksTextRes),
                        isOn = web.openLinksInCrux,
                        onChange = { on -> webStore.update { it.copy(openLinksInCrux = on) } },
                    )
                }
                Text(
                    text = stringResource(R.string.what_changed_later),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            WhatChangedButtons(onKeep = { close() }, onChoose = { close { onOpenRoute(Route.Settings.Calm) } })
        }
    }
}

@Composable
private fun ChangedLines(facts: ChangedFacts) {
    val lines =
        listOfNotNull(
            oneVideoText(facts.oneVideo)?.let { FontAwesomeIcons.Solid.CircleStop to it },
            waitForTapText(facts.waitForTap)?.let { FontAwesomeIcons.Solid.Play to it },
            followingText(facts)?.let { FontAwesomeIcons.Solid.UserGroup to it },
            pausesText(facts)?.let { FontAwesomeIcons.Solid.Clock to it },
            facts.feedEndPosts.takeIf { it > 0 }?.let {
                FontAwesomeIcons.Solid.Flag to pluralStringResource(R.plurals.what_changed_feed_end, it, it)
            },
            if (facts.hasShield) FontAwesomeIcons.Solid.ShieldHalved to stringResource(R.string.what_changed_shield) else null,
        )
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        lines.forEach { (icon, text) -> ChangedLine(icon, text) }
    }
}

@Composable
private fun oneVideoText(sites: List<LiveWebSite>): String? =
    when {
        sites.isEmpty() -> null
        sites.size > 1 -> stringResource(R.string.what_changed_one_video_both)
        sites.single() == LiveWebSite.X -> stringResource(R.string.what_changed_one_video_x)
        else -> stringResource(R.string.what_changed_one_video_instagram)
    }

@Composable
private fun waitForTapText(sites: List<LiveWebSite>): String? =
    when (sites.size) {
        0 -> null
        1 -> stringResource(R.string.what_changed_tap_one, sites.single().label)
        else -> stringResource(R.string.what_changed_tap_both)
    }

@Composable
private fun followingText(facts: ChangedFacts): String? {
    val sites = facts.openOnFollowing
    return joined(
        when (sites.size) {
            0 -> null
            1 -> stringResource(R.string.what_changed_following_one, sites.single().label)
            else -> stringResource(R.string.what_changed_following_both)
        },
        if (facts.hidesForYou) stringResource(R.string.what_changed_for_you) else null,
        if (facts.hidesSuggestions) stringResource(R.string.what_changed_suggested) else null,
    )
}

@Composable
private fun pausesText(facts: ChangedFacts): String? =
    joined(
        facts.pauseSeconds.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.what_changed_pause, it, it) },
        facts.checkInMinutes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.what_changed_check, it, it) },
    )

private fun joined(vararg sentences: String?): String? = sentences.filterNotNull().joinToString(" ").ifEmpty { null }

@Composable
private fun ChangedLine(
    icon: ImageVector,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 3.dp).size(18.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Both the same size and look, so neither answer is pushed; below each other with large text. */
@Composable
private fun WhatChangedButtons(
    onKeep: () -> Unit,
    onChoose: () -> Unit,
) {
    val keep = stringResource(R.string.what_changed_keep)
    val choose = stringResource(R.string.what_changed_choose)
    if (hasLargeText()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EqualButton(keep, onKeep, Modifier.fillMaxWidth())
            EqualButton(choose, onChoose, Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EqualButton(keep, onKeep, Modifier.weight(1f).fillMaxHeight())
            EqualButton(choose, onChoose, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun EqualButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = sheetButtonColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}
