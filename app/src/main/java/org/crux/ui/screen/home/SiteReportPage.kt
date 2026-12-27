package org.crux.ui.screen.home

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.brands.Github
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.Copy
import compose.icons.fontawesomeicons.solid.ShareNodes
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.ui.component.FAIcon

/** What "I still see an ad" needs to know about the page behind the sheet. */
internal class SiteReportPageState(
    val site: LiveWebSite,
    val place: SitePlace,
    /** The report for what the person picked; the page shows it word for word and sends nothing else. */
    val info: (AdSpot) -> SiteReportInfo,
    val rules: SheetRules,
    val check: RulesCheck,
    /** Nobody looked for newer rules lately, so the ad may already have an answer. */
    val rulesMayBeOld: Boolean,
    /** The page behind the sheet gets newer rules only once the person has moved on from it. */
    val pageStays: Boolean = false,
)

/** The three ways a report can leave the phone, always by the person's own hand. */
internal class SiteReportSenders(
    val openOnGitHub: (SiteReportInfo) -> Unit,
    val copy: suspend (SiteReportText) -> Unit,
    val share: (SiteReportText) -> Unit,
)

/**
 * The sheet's second page: what was seen, exactly what will be sent, and three ways to send it. It
 * needs no typing, and nothing leaves the phone before the person sends it from there.
 */
@Composable
internal fun SiteReportPage(
    state: SiteReportPageState,
    senders: SiteReportSenders,
    onBack: () -> Unit,
    onCheckRules: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var spot by rememberSaveable { mutableStateOf(likelyAdSpot(state.site, state.place)) }
    val info = state.info(spot)
    val text = remember(info) { siteReportText(info) }
    val title = stringResource(R.string.site_sheet_report)
    Column(
        modifier = modifier.fillMaxWidth().semantics { paneTitle = title },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ReportTitle(title, onBack)
        SpotChoice(state.site, spot) { spot = it }
        RulesOffer(state, onCheckRules, onOpenSettings)
        ReportPreview(text)
        ReportButtons(info, text, senders)
    }
}

@Composable
private fun ReportTitle(
    title: String,
    onBack: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = onBack) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                contentDescription = stringResource(R.string.site_report_back),
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

@Composable
private fun SpotChoice(
    site: LiveWebSite,
    chosen: AdSpot,
    onChoose: (AdSpot) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetHeading(stringResource(R.string.site_report_spot_title), modifier = Modifier.padding(horizontal = 4.dp))
        Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.selectableGroup()) {
                AdSpot.forSite(site).forEach { spot ->
                    SpotRow(stringResource(spot.labelRes), selected = spot == chosen) { onChoose(spot) }
                }
            }
        }
    }
}

@Composable
private fun SpotRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** An ad may be gone with rules this phone has not fetched yet, which helps sooner than any report. */
@Composable
private fun RulesOffer(
    state: SiteReportPageState,
    onCheckRules: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    if (!state.rulesMayBeOld && state.check == RulesCheck.Idle) return
    val fixesOff = state.rules is SheetRules.FixesOff
    Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        RulesCheckRow(
            text = stringResource(rulesOfferText(state.check, fixesOff, state.pageStays)),
            check = state.check,
            fixesOff = fixesOff,
            onCheck = onCheckRules,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        )
    }
}

@StringRes
private fun rulesOfferText(
    check: RulesCheck,
    fixesOff: Boolean,
    pageStays: Boolean,
): Int =
    when (check) {
        RulesCheck.Checking -> R.string.site_sheet_rules_checking
        RulesCheck.Newest -> R.string.site_sheet_rules_newest
        RulesCheck.NewOnes -> if (pageStays) R.string.site_report_rules_new_later else R.string.site_report_rules_new
        RulesCheck.Failed -> R.string.site_sheet_rules_failed
        RulesCheck.Idle -> if (fixesOff) R.string.site_report_rules_off else R.string.site_report_rules_old
    }

@Composable
private fun ReportPreview(text: SiteReportText) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetHeading(stringResource(R.string.site_report_text_title), modifier = Modifier.padding(horizontal = 4.dp))
        Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            SelectionContainer {
                Text(text = text.whole, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
            }
        }
        Text(
            text = stringResource(R.string.site_report_text_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ReportButtons(
    info: SiteReportInfo,
    text: SiteReportText,
    senders: SiteReportSenders,
) {
    val scope = rememberCoroutineScope()
    var copied by remember(text) { mutableStateOf(false) }
    val copyLabel = stringResource(if (copied) R.string.site_report_copied else R.string.site_report_copy)
    val copyIcon = if (copied) FontAwesomeIcons.Solid.Check else FontAwesomeIcons.Solid.Copy
    val onCopy: () -> Unit = {
        scope.launch {
            senders.copy(text)
            copied = true
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { senders.openOnGitHub(info) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            ButtonLabel(FontAwesomeIcons.Brands.Github, stringResource(R.string.site_report_github))
        }
        Text(
            text = stringResource(R.string.site_report_public),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onCopy, colors = sheetButtonColors(), modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 52.dp)) {
                ButtonLabel(copyIcon, copyLabel, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Button(
                onClick = { senders.share(text) },
                colors = sheetButtonColors(),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 52.dp),
            ) {
                ButtonLabel(FontAwesomeIcons.Solid.ShareNodes, stringResource(R.string.site_report_share))
            }
        }
    }
}

@Composable
private fun ButtonLabel(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    FAIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
    Text(text = text, modifier = modifier.padding(start = 10.dp))
}

/** Sends through the phone's own apps. Where none can take it, the person is told and can still copy the text. */
@Composable
internal fun rememberSiteReportSenders(): SiteReportSenders {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val shareTitle = stringResource(R.string.site_report_share)
    return remember(context, clipboard, shareTitle) {
        SiteReportSenders(
            openOnGitHub = { context.startOrSay(Intent(Intent.ACTION_VIEW, siteReportUrl(it).toUri())) },
            copy = { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(it.title, it.whole))) },
            share = { context.startOrSay(Intent.createChooser(shareIntent(it), shareTitle)) },
        )
    }
}

internal fun shareIntent(text: SiteReportText): Intent =
    Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, text.title)
        .putExtra(Intent.EXTRA_TEXT, text.whole)

private fun Context.startOrSay(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(this, R.string.site_report_no_app, Toast.LENGTH_SHORT).show() }
}
