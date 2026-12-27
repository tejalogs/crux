package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.calm.CalmSession
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.segmentedShapes2

/** Every rule against endless scrolling on one page: what it does, why, and the way to turn it off. */
@Composable
internal fun CalmSettingsScreen(
    onBack: () -> Unit,
    onOpenRoute: (Route) -> Unit = {},
) {
    val edits = rememberCalmPageEdits()
    val sitesNow = rememberCalmSitesNow(edits.web)
    CalmPageFrame(onBack) {
        Text(
            text = stringResource(R.string.calm_page_intro) + " " + stringResource(R.string.calm_page_reload),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        )
        CalmSiteNotes(sitesNow, onOpenSite = { onOpenRoute(Route.Settings.PrivacyTweaks(it.name)) })
        CalmSection.entries.forEach { section ->
            key(section) {
                SettingsSectionHeader(text = stringResource(section.titleRes), modifier = Modifier.semantics { heading() })
                CalmGroup(rowsOf(section, edits, sitesNow))
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        CalmPageEnd(page = edits.page, undoable = edits.undoable, onButton = edits::onButton, onUndo = edits::onUndo)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalmPageFrame(
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = { Text(text = stringResource(R.string.calm_page_title)) },
                navigationIcon = { BackButton(onBack = onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 24.dp),
        ) { content() }
    }
}

/** One card of a group; the group tells it which of its corners are round. */
private class CalmRow(
    val key: String,
    val card: @Composable (ListItemShapes) -> Unit,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalmGroup(rows: List<CalmRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, row ->
            key(row.key) { row.card(ListItemDefaults.segmentedShapes2(index, rows.size)) }
        }
    }
}

/** The rules of [section], those with a switch first and those with a number after them. */
private fun rowsOf(
    section: CalmSection,
    edits: CalmPageEdits,
    sitesNow: Map<LiveWebSite, CalmSiteNow>,
): List<CalmRow> {
    val switches =
        CalmSiteRule.entries.filter { it.section == section }.map { rule ->
            CalmRow(rule.id) { shapes ->
                CalmSiteRuleCard(rule, edits.web, sitesNow, onChange = { on, sites -> edits.onRule(rule, on, sites) }, shapes = shapes)
            }
        }
    val choices =
        CalmChoiceRule.entries.filter { it.section == section }.map { rule ->
            CalmRow(rule.id) { shapes ->
                CalmChoiceCard(rule, selected = rule.read(edits.calm), onSelect = { choice -> edits.onCalm { rule.write(it, choice) } }, shapes = shapes)
            }
        }
    return switches + choices +
        when (section) {
            CalmSection.Time -> timeRows(edits)
            CalmSection.Look -> lookRows(edits)
            else -> emptyList()
        }
}

private fun timeRows(edits: CalmPageEdits): List<CalmRow> =
    listOf(
        CalmRow(CALM_TODAY_ID) { shapes ->
            val log = rememberDayLog()
            log.days.collectAsState().value
            CalmTodayCard(today = log.today(), shapes = shapes)
        },
        CalmRow(CALM_NIGHTS_ID) { shapes -> CalmNightsCard(edits.calm, onChange = edits::onCalm, shapes = shapes) },
        CalmRow(CALM_CLEAR_ID) { shapes ->
            val context = LocalContext.current
            val days by rememberDayLog().days.collectAsState()
            // The session forgets the day log and what the rules remember, such as a daily limit that was put off.
            CalmClearCard(hasCounts = days.isNotEmpty(), onClear = { CalmSession.get(context).clearCounts() }, shapes = shapes)
        },
    )

@Composable
private fun rememberDayLog(): DayLog {
    val context = LocalContext.current
    return remember(context) { DayLog.get(context) }
}

private fun lookRows(edits: CalmPageEdits): List<CalmRow> =
    CalmLookRule.entries.map { rule ->
        CalmRow(rule.id) { shapes ->
            CalmSwitchCard(
                id = rule.id,
                words = CalmRuleWords(stringResource(rule.titleRes), stringResource(rule.textRes)),
                why = rule.why,
                isOn = rule.isOn(edits.page),
                onChange = { on ->
                    when (rule) {
                        CalmLookRule.Counts -> edits.onHideCounts(on)
                        CalmLookRule.Grayscale -> edits.onGrayscale(on)
                        CalmLookRule.PaperTint -> edits.onPaperTint(on)
                    }
                },
                shapes = shapes,
            )
        }
    }
