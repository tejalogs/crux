package org.crux.ui.screen.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SHEET_CARD_SHAPE
import org.crux.ui.screen.home.SheetSwitch
import org.crux.ui.screen.home.SiteHiding
import org.crux.ui.screen.home.SiteSheetState
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.calm.SiteDay
import org.crux.ui.screen.home.hasLargeText
import org.crux.ui.screen.home.label
import org.crux.ui.screen.home.sentence

/** What a site's card can do. */
internal class SiteCardActions(
    val onOpen: (Boolean) -> Unit = {},
    val onHide: (Boolean) -> Unit = {},
    val onSwitch: (SheetSwitch, Boolean) -> Unit = { _, _ -> },
    val onProtection: (ProtectionLevel) -> Unit = {},
    val onReport: () -> Unit = {},
    val onSitePrivacy: () -> Unit = {},
    val onReset: () -> Unit = {},
    /** Null when there is nothing to undo. */
    val onUndoReset: (() -> Unit)? = null,
)

/** One site: how it stands, the switch for all of it, and, opened, every switch it has. */
@Composable
internal fun SiteSettingsCard(
    state: SiteSheetState,
    settings: SiteWebSettings,
    week: SiteDay,
    isOpen: Boolean,
    actions: SiteCardActions,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = SHEET_CARD_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SiteCardHeader(state, week, isOpen, actions)
            AnimatedVisibility(visible = isOpen) {
                SiteCardBody(state, settings, actions, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

/** The same breath of color as a site's sheet while hiding is on. */
@Composable
private fun headerColor(isOn: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return if (isOn) colors.primary.copy(alpha = 0.12f).compositeOver(colors.surfaceContainerHigh) else colors.surfaceContainerHigh
}

@Composable
private fun SiteCardHeader(
    state: SiteSheetState,
    week: SiteDay,
    isOpen: Boolean,
    actions: SiteCardActions,
) {
    val site = state.site
    // Large words, and the long word about a notice, need the whole width and not the gap between a badge and a switch.
    val statusBelow = hasLargeText() || state.hiding is SiteHiding.SteppedBack
    Column(modifier = Modifier.fillMaxWidth().background(headerColor(state.hiding.hides))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(
                            onClickLabel = stringResource(if (isOpen) R.string.ads_site_close else R.string.ads_site_open),
                            role = Role.Button,
                        ) { actions.onOpen(!isOpen) }
                        .opensAndCloses(isOpen, actions.onOpen)
                        .heightIn(min = 72.dp)
                        .padding(start = CARD_EDGE, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // The name stands beside it, so TalkBack need not say it twice.
                PlatformBadge(platform = CruxPlatform.forSite(site), modifier = Modifier.clearAndSetSemantics { }, size = 40.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = site.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (!statusBelow) SiteCardStatus(state, week)
                }
                Chevron(isOpen)
            }
            val label = stringResource(R.string.site_sheet_switch_label, site.label)
            Switch(
                checked = state.hiding.hides,
                onCheckedChange = actions.onHide,
                modifier = Modifier.padding(horizontal = CARD_EDGE).semantics { contentDescription = label },
            )
        }
        if (statusBelow) {
            Column(modifier = Modifier.padding(start = CARD_EDGE, end = CARD_EDGE, bottom = 14.dp)) { SiteCardStatus(state, week) }
        }
    }
}

/** "10 of 12 switches on", or why nothing is hidden, and what came of it lately. */
@Composable
private fun SiteCardStatus(
    state: SiteSheetState,
    week: SiteDay,
) {
    val switches = state.switches
    val stands =
        when (state.hiding) {
            is SiteHiding.On -> pluralStringResource(R.plurals.ads_site_switches_on, switches.onCount, switches.onCount, switches.count)
            SiteHiding.Off -> stringResource(R.string.ads_site_off)
            else -> state.hiding.sentence(state.site)
        }
    val changed = if (state.siteChanged) stringResource(R.string.site_sheet_changed, state.site.label) else null
    listOfNotNull(stands, weekText(week), changed).forEach { line ->
        Text(text = line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "128 ads hidden in the last 7 days". Ads come first; without any, what else was hidden. Null when there is nothing to tell. */
@Composable
internal fun weekText(week: SiteDay): String? {
    val count =
        when {
            week.adsRemoved > 0 -> pluralStringResource(R.plurals.site_sheet_ads_hidden, week.adsRemoved, week.adsRemoved)
            week.hidden > 0 -> pluralStringResource(R.plurals.site_sheet_extras_hidden, week.hidden, week.hidden)
            else -> return null
        }
    return stringResource(R.string.ads_site_week, count, WEEK_DAYS)
}
