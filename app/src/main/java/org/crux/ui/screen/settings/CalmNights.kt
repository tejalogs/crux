package org.crux.ui.screen.settings

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputColors
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import org.crux.R
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmTimeFormat
import org.crux.ui.screen.home.calm.EXTRA_MINUTES
import org.crux.ui.screen.home.hasLargeText

private const val MINUTES_PER_HOUR = 60

/** The row's name for the search in Settings. */
internal const val CALM_NIGHTS_ID = "calm_nights"

private enum class NightEdge { From, To }

/** Quiet nights: on or off, and from when to when. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalmNightsCard(
    calm: CalmSettings,
    onChange: ((CalmSettings) -> CalmSettings) -> Unit,
    shapes: ListItemShapes,
) {
    var asking by rememberSaveable { mutableStateOf<NightEdge?>(null) }
    CalmSwitchCard(
        id = CALM_NIGHTS_ID,
        words = CalmRuleWords(stringResource(R.string.calm_rule_nights), stringResource(R.string.calm_rule_nights_text, EXTRA_MINUTES)),
        why = CalmWhy.Nights,
        isOn = calm.nightPause,
        onChange = { on -> onChange { it.copy(nightPause = on) } },
        shapes = shapes,
        below = { if (calm.nightPause) NightHours(calm, onAsk = { asking = it }) },
    )
    asking?.let { edge ->
        val isFrom = edge == NightEdge.From
        NightTimeDialog(
            title = stringResource(if (isFrom) R.string.calm_nights_from_title else R.string.calm_nights_to_title),
            minute = if (isFrom) calm.nightStartMinute else calm.nightEndMinute,
            onSet = { minute ->
                asking = null
                onChange { if (isFrom) it.copy(nightStartMinute = minute) else it.copy(nightEndMinute = minute) }
            },
            onDismiss = { asking = null },
        )
    }
}

@Composable
private fun NightHours(
    calm: CalmSettings,
    onAsk: (NightEdge) -> Unit,
) {
    val from: @Composable (Modifier) -> Unit = { modifier ->
        HourButton(R.string.calm_nights_from, R.string.calm_nights_from_title, calm.nightStartMinute, modifier) { onAsk(NightEdge.From) }
    }
    val to: @Composable (Modifier) -> Unit = { modifier ->
        HourButton(R.string.calm_nights_to, R.string.calm_nights_to_title, calm.nightEndMinute, modifier) { onAsk(NightEdge.To) }
    }
    Column(
        modifier = Modifier.padding(start = CARD_EDGE, end = CARD_EDGE, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (hasLargeText()) {
            from(Modifier.fillMaxWidth())
            to(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                from(Modifier.weight(1f))
                to(Modifier.weight(1f))
            }
        }
        if (calm.nightStartMinute == calm.nightEndMinute) {
            Text(text = stringResource(R.string.calm_nights_same), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun HourButton(
    label: Int,
    spokenLabel: Int,
    minute: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val time = timeText(minute)
    val spoken = "${stringResource(spokenLabel)} $time"
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = insetColor(),
        modifier =
            modifier.semantics {
                role = Role.Button
                contentDescription = spoken
            },
    ) {
        Column(modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.Start) {
            Text(text = stringResource(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = time, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** [minuteOfDay] the way this phone writes times. */
@Composable
private fun timeText(minuteOfDay: Int): String {
    val time = LocalTime.of(minuteOfDay / MINUTES_PER_HOUR, minuteOfDay % MINUTES_PER_HOUR)
    return CalmTimeFormat(now = time, is24Hour = DateFormat.is24HourFormat(LocalContext.current), locale = LocalConfiguration.current.locales[0]).text(time)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightTimeDialog(
    title: String,
    minute: Int,
    onSet: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state =
        rememberTimePickerState(
            initialHour = minute / MINUTES_PER_HOUR,
            initialMinute = minute % MINUTES_PER_HOUR,
            is24Hour = DateFormat.is24HourFormat(LocalContext.current),
        )
    // The clock face needs a high window, and large words need its room.
    val hasRoom = LocalConfiguration.current.screenHeightDp.dp > TimePickerDialogDefaults.MinHeightForTimePicker && !hasLargeText()
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) },
        confirmButton = {
            TextButton(onClick = { onSet(state.hour * MINUTES_PER_HOUR + state.minute) }) { Text(text = stringResource(R.string.calm_time_set)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.calm_time_cancel)) } },
    ) {
        if (hasRoom) TimePicker(state = state, colors = calmTimeColors()) else SmallTimeInput(state)
    }
}

/** Its boxes have a fixed height: with larger words than this "AM" and "PM" are cut off. The digits are large anyway. */
private const val LARGEST_INPUT_SCALE = 1.3f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmallTimeInput(state: TimePickerState) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(LARGEST_INPUT_SCALE))) {
        TimeInput(state = state, colors = calmInputColors())
    }
}

/** The breath of color of everything else here that is chosen, in place of the bright boxes of the default. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun calmTimeColors(): TimePickerColors {
    val colors = MaterialTheme.colorScheme
    val chosen = chosenColor()
    return TimePickerDefaults.colors(
        timeSelectorSelectedContainerColor = chosen,
        timeSelectorSelectedContentColor = colors.onSurface,
        periodSelectorSelectedContainerColor = chosen,
        periodSelectorSelectedContentColor = colors.onSurface,
    )
}

/** The same for the clock that is typed into. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun calmInputColors(): TimeInputColors {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val chosen = chosenColor()
    val fields = TimeInputDefaults.colors().timeTextFieldColors
    return TimeInputDefaults.colors(
        periodSelectorSelectedContainerColor = chosen,
        periodSelectorSelectedContentColor = onSurface,
        timeTextFieldColors = fields.copy(focusedContainerColor = chosen, focusedTextColor = onSurface),
    )
}

@Composable
private fun chosenColor(): Color {
    val colors = MaterialTheme.colorScheme
    return colors.primary.copy(alpha = 0.2f).compositeOver(colors.surfaceContainerHigh)
}
