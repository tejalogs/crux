package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.crux.R

/**
 * Said once, over Instagram's own notice about the account: what Crux does now, and that the answer is
 * the person's. It has one button on purpose. Turning things back on is in the site's sheet, not here,
 * where a hurried tap would do it.
 */
@Composable
internal fun InstagramCareDialog(
    care: InstagramCare,
    onRead: () -> Unit,
) {
    val until = LocalContext.current.weekdayAndTime(care.untilMs)
    AlertDialog(
        onDismissRequest = onRead,
        title = { Text(stringResource(R.string.ux_instagram_care_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    if (care.notice == InstagramNotice.Check) {
                        stringResource(R.string.ux_instagram_care_check, until)
                    } else {
                        stringResource(R.string.ux_instagram_care_warning, until)
                    },
                )
                if (care.notice.turnsDataFiltersOff) Text(stringResource(R.string.ux_instagram_care_data_filters))
            }
        },
        confirmButton = { TextButton(onClick = onRead) { Text(stringResource(R.string.ux_instagram_care_ok)) } },
    )
}
