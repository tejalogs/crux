package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.label

/** A rule that is on or off: the whole head is the switch. [below] is what belongs to it once it is on, or its chips. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmSwitchCard(
    id: String,
    words: CalmRuleWords,
    why: CalmWhy,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    shapes: ListItemShapes,
    /** Said instead of "On", where that would be too much. */
    stateText: String? = null,
    below: @Composable () -> Unit = {},
) {
    var isWhyOpen by rememberSaveable { mutableStateOf(false) }
    CalmCard(shapes = shapes, id = id) {
        CalmRuleHead(
            words = words,
            // Passive: the head owns the tap and the state.
            control = { Switch(checked = isOn, onCheckedChange = null) },
            whyButton = { WhyButton(words.title, isWhyOpen) { isWhyOpen = it } },
            tap =
                Modifier
                    .toggleable(value = isOn, role = Role.Switch, onValueChange = onChange)
                    .semantics {
                        contentDescription = words.spoken
                        if (stateText != null) stateDescription = stateText
                    },
        )
        WhyText(why, isWhyOpen)
        below()
    }
}

/** A rule for one site or several, with a chip for each site where there are several. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmSiteRuleCard(
    rule: CalmSiteRule,
    web: WebPrivacySettings,
    now: Map<LiveWebSite, CalmSiteNow>,
    onChange: (Boolean, List<LiveWebSite>) -> Unit,
    shapes: ListItemShapes,
) {
    val state = rule.stateIn(web)
    CalmSwitchCard(
        id = rule.id,
        words = CalmRuleWords(stringResource(rule.titleRes), stringResource(rule.textRes), notes = restTexts(rule, rule.rests(web, now))),
        why = rule.why,
        isOn = state != RuleState.Off,
        onChange = { onChange(it, rule.sites) },
        shapes = shapes,
        stateText =
            stringResource(R.string.calm_rule_on_some_sites, rule.sitesOnIn(web), rule.sites.size)
                .takeIf { state == RuleState.Partly },
        below = { if (rule.sites.size > 1) SiteChips(rule, web, onChange) },
    )
}

@Composable
private fun restTexts(
    rule: CalmSiteRule,
    rests: List<Pair<LiveWebSite, CalmRest>>,
): List<String> =
    rests.groupBy({ it.second }, { it.first.label }).map { (rest, sites) ->
        val reason = stringResource(rest.textRes)
        if (rule.sites.size == 1) reason else stringResource(R.string.calm_rule_site_rests, sites.joinToString(", "), reason)
    }

@Composable
private fun SiteChips(
    rule: CalmSiteRule,
    web: WebPrivacySettings,
    onChange: (Boolean, List<LiveWebSite>) -> Unit,
) {
    val title = stringResource(rule.titleRes)
    ChipRow {
        rule.sites.forEach { site ->
            val state = rule.stateOn(site, web)
            val text = if (state == RuleState.Partly) stringResource(R.string.calm_rule_site_partly, site.label) else site.label
            CalmChip(
                text = text,
                spoken = stringResource(R.string.calm_rule_on_site, title, text),
                state = state,
                role = Role.Checkbox,
                onClick = { onChange(state == RuleState.Off, listOf(site)) },
            )
        }
    }
}

/** A rule with a number: the number stands beside its name, the choices below. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmChoiceCard(
    rule: CalmChoiceRule,
    selected: Int,
    onSelect: (Int) -> Unit,
    shapes: ListItemShapes,
) {
    val title = stringResource(rule.titleRes)
    var isWhyOpen by rememberSaveable { mutableStateOf(false) }
    CalmCard(shapes = shapes, id = rule.id) {
        CalmRuleHead(
            words = CalmRuleWords(title, rule.textNumber?.let { stringResource(rule.textRes, it) } ?: stringResource(rule.textRes)),
            control = {
                Text(
                    text = choiceText(rule, selected),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(top = 2.dp),
                )
            },
            whyButton = { WhyButton(title, isWhyOpen) { isWhyOpen = it } },
            // One stop for a screen reader, without a tap of its own: the choices are the chips.
            tap = Modifier.semantics(mergeDescendants = true) {},
        )
        WhyText(rule.why, isWhyOpen)
        ChipRow(modifier = Modifier.selectableGroup()) {
            rule.choices.forEach { choice ->
                CalmChip(
                    text = if (choice == 0) stringResource(R.string.calm_choice_off) else "$choice",
                    spoken = stringResource(R.string.calm_rule_on_site, title, choiceText(rule, choice)),
                    state = if (choice == selected) RuleState.On else RuleState.Off,
                    role = Role.RadioButton,
                    onClick = { onSelect(choice) },
                )
            }
        }
    }
}

/** "6 seconds", or "Off". */
@Composable
private fun choiceText(
    rule: CalmChoiceRule,
    choice: Int,
): String = if (choice == 0) stringResource(R.string.calm_choice_off) else pluralStringResource(rule.unitRes, choice, choice)

@Composable
private fun ChipRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(start = CARD_EDGE, end = CARD_EDGE, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}
