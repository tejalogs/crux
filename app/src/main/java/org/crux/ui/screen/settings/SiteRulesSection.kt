package org.crux.ui.screen.settings

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CircleInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.crux.R
import org.crux.ui.screen.home.CommunityListsUpdater
import org.crux.ui.screen.home.CommunityRules
import org.crux.ui.screen.home.CommunityRulesStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.RefreshResult
import org.crux.ui.screen.home.RulesCheck
import org.crux.ui.screen.home.RulesCheckRow
import org.crux.ui.screen.home.RulesInForce
import org.crux.ui.screen.home.SHEET_CARD_SHAPE
import org.crux.ui.screen.home.SheetRules
import org.crux.ui.screen.home.SheetRulesState
import org.crux.ui.screen.home.SiteRulesPrefs
import org.crux.ui.screen.home.SiteRulesStore
import org.crux.ui.screen.home.SiteRulesUpdater
import org.crux.ui.screen.home.asSheetDate
import org.crux.ui.screen.home.rememberSheetRules
import org.crux.ui.screen.home.rulesCheckResult

/** The rules of all five sites. The check in a site's sheet asks about that site only. */
private fun rulesOfAllSites(): Map<LiveWebSite, RulesInForce> {
    val version = SiteRulesStore.overlay.value.version
    val lists = CommunityRulesStore.rules.value
    return LiveWebSite.entries.associateWith { RulesInForce(version, lists[it] ?: CommunityRules.Empty) }
}

/** What a check over all sites means: new rules for one site are news, whatever the others say. */
internal fun rulesCheckOverSites(
    before: Map<LiveWebSite, RulesInForce>,
    after: Map<LiveWebSite, RulesInForce>,
    results: List<RefreshResult>,
): RulesCheck {
    val bySite = before.map { (site, rules) -> rulesCheckResult(rules, after[site] ?: rules, results) }
    return bySite.firstOrNull { it == RulesCheck.NewOnes } ?: bySite.firstOrNull() ?: RulesCheck.Idle
}

/** Asks for newer rules of both kinds, as turning "Get site fixes" on does. Never asks the sites themselves. */
private suspend fun checkRules(context: Context): RulesCheck {
    val before = rulesOfAllSites()
    val results = listOf(SiteRulesUpdater.refresh(context, force = true), CommunityListsUpdater.refresh(context, force = true))
    return rulesCheckOverSites(before, rulesOfAllSites(), results)
}

/** Turns "Get site fixes" on, with newer rules at once, or off, with what was downloaded for the five sites removed. */
private suspend fun setSiteFixes(
    context: Context,
    on: Boolean,
) {
    SiteRulesPrefs.get(context).setEnabled(on)
    if (on) {
        checkRules(context)
    } else {
        SiteRulesUpdater.clear(context)
        CommunityListsUpdater.clear(context)
    }
}

/** How old the rules are, the switch that keeps them new, and what that means. */
@Composable
internal fun SiteRulesSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val rules = rememberSheetRules()
    val check = remember { SheetRulesState(scope) { checkRules(context) } }
    val fixesOn = rules !is SheetRules.FixesOff
    Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Column {
            // Turned off, there is nothing to look for, and the switch right below says so.
            if (fixesOn) {
                RulesCheckRow(
                    text = rulesLine(rules, check.check),
                    check = check.check,
                    fixesOff = false,
                    onCheck = check::checkNow,
                    onOpenSettings = {},
                    modifier = Modifier.padding(start = CARD_EDGE, end = 8.dp, top = 8.dp),
                )
            }
            CardSwitchRow(
                title = stringResource(R.string.settings_site_fixes),
                checked = fixesOn,
                // Leaving the page must not leave half of it done.
                onChange = { on -> scope.launch { withContext(NonCancellable + Dispatchers.IO) { setSiteFixes(context, on) } } },
                notes = listOf(stringResource(R.string.ads_rules_get_text)),
                modifier = Modifier.settingsSearchTarget("site_fixes"),
            )
            HowItWorks()
        }
    }
}

@Composable
private fun rulesLine(
    rules: SheetRules,
    check: RulesCheck,
): String =
    when (check) {
        RulesCheck.Checking -> stringResource(R.string.site_sheet_rules_checking)
        RulesCheck.Newest -> stringResource(R.string.site_sheet_rules_newest)
        RulesCheck.NewOnes -> stringResource(R.string.site_sheet_rules_new_unused)
        RulesCheck.Failed -> stringResource(R.string.site_sheet_rules_failed)
        RulesCheck.Idle ->
            when (rules) {
                is SheetRules.Updated ->
                    rules.date?.let { stringResource(R.string.site_sheet_rules_updated, it.asSheetDate()) }
                        ?: stringResource(R.string.site_sheet_rules_version, rules.version)
                SheetRules.BuiltIn -> stringResource(R.string.site_sheet_rules_built_in)
                SheetRules.FixesOff -> stringResource(R.string.site_sheet_rules_off)
            }
    }

private val HOW_IT_WORKS =
    listOf(
        R.string.ads_rules_how_what,
        R.string.ads_rules_how_size,
        R.string.ads_rules_how_sites,
        R.string.ads_rules_how_who,
        R.string.ads_rules_how_off,
    )

@Composable
private fun HowItWorks() {
    var open by rememberSaveable { mutableStateOf(false) }
    CardActionRow(
        title = stringResource(R.string.ads_rules_how),
        icon = FontAwesomeIcons.Solid.CircleInfo,
        onClick = { open = !open },
        modifier = Modifier.opensAndCloses(open) { open = it },
        trailing = { Chevron(open) },
    )
    AnimatedVisibility(visible = open) {
        Column(
            modifier = Modifier.padding(start = CARD_EDGE, end = CARD_EDGE, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HOW_IT_WORKS.forEach { paragraph ->
                Text(text = stringResource(paragraph), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
