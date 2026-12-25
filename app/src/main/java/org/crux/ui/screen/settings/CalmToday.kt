package org.crux.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.calm.DAY_LOG_KEPT_DAYS
import org.crux.ui.screen.home.calm.SiteDay
import org.crux.ui.screen.home.label

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60

/** Up to here minutes are easier to compare with a limit, as on the stops themselves (CalmWords). */
private const val PLAIN_MINUTES = 90

/** The rows' names for the search in Settings. */
internal const val CALM_TODAY_ID = "calm_today"
internal const val CALM_CLEAR_ID = "calm_clear_counts"

/** Seconds per site, only the sites that were open, in the app's order. */
internal fun timeToday(today: Map<LiveWebSite, SiteDay>): List<Pair<LiveWebSite, Int>> =
    SITES_IN_ORDER.mapNotNull { site -> today[site]?.seconds?.takeIf { it > 0 }?.let { site to it } }

/** Plain lines: no chart, no color and no comparison with yesterday. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmTodayCard(
    today: Map<LiveWebSite, SiteDay>,
    shapes: ListItemShapes,
) {
    val times = timeToday(today)
    CalmCard(shapes = shapes, id = CALM_TODAY_ID) {
        Column(modifier = Modifier.padding(horizontal = CARD_EDGE, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.calm_today_title),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { heading() },
            )
            times.forEach { (site, seconds) -> TimeLine(site.label, seconds) }
            if (times.size > 1) TimeLine(stringResource(R.string.calm_today_all), times.sumOf { it.second }, isSum = true)
            if (times.isEmpty()) Text(text = stringResource(R.string.calm_today_none), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(R.string.calm_today_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TimeLine(
    name: String,
    seconds: Int,
    isSum: Boolean = false,
) {
    val weight = if (isSum) FontWeight.SemiBold else FontWeight.Normal
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = name, style = MaterialTheme.typography.bodyMedium, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(text = durationText(seconds), style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
    }
}

@Composable
private fun durationText(seconds: Int): String {
    val minutes = seconds / SECONDS_PER_MINUTE
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        minutes == 0 -> stringResource(R.string.calm_today_under_a_minute)
        minutes <= PLAIN_MINUTES -> pluralStringResource(R.plurals.calm_minutes, minutes, minutes)
        rest == 0 -> pluralStringResource(R.plurals.calm_hours, hours, hours)
        else ->
            stringResource(
                R.string.calm_hours_minutes,
                pluralStringResource(R.plurals.calm_hours, hours, hours),
                pluralStringResource(R.plurals.calm_minutes, rest, rest),
            )
    }
}

/** Counts can't be brought back, so this is the one thing on the page that asks first. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmClearCard(
    hasCounts: Boolean,
    onClear: () -> Unit,
    shapes: ListItemShapes,
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    CalmButtonCard(
        id = CALM_CLEAR_ID,
        title = stringResource(R.string.calm_clear_counts),
        text =
            if (hasCounts) {
                stringResource(R.string.calm_clear_counts_text, DAY_LOG_KEPT_DAYS)
            } else {
                stringResource(R.string.calm_clear_counts_none)
            },
        enabled = hasCounts,
        onClick = { isAsking = true },
        shapes = shapes,
    )
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(text = stringResource(R.string.calm_clear_counts_ask)) },
            text = { Text(text = stringResource(R.string.calm_clear_counts_ask_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        onClear()
                    },
                ) { Text(text = stringResource(R.string.calm_clear_counts_confirm)) }
            },
            dismissButton = { TextButton(onClick = { isAsking = false }) { Text(text = stringResource(R.string.calm_time_cancel)) } },
        )
    }
}

/** A row that does one thing. Without anything to do it says so instead of only going grey. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmButtonCard(
    title: String,
    text: String,
    onClick: () -> Unit,
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
    id: String? = null,
    enabled: Boolean = true,
    /** What a tap does, for a screen reader, where the title does not say it. */
    clickLabel: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    CalmCard(shapes = shapes, id = id, modifier = modifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled, onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
                    .heightIn(min = 72.dp)
                    .padding(horizontal = CARD_EDGE, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}
