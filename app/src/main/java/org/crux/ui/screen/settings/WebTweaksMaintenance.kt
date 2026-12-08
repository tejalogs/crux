package org.crux.ui.screen.settings

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.crux.R
import org.crux.ui.screen.home.LiveWebPrivacyStore

/**
 * "Reset web tweaks to defaults" row with its confirm dialog. Self-contained so Advanced can place
 * it without owning the web privacy store; the caller passes the segment shapes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResetWebTweaksRow(
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var confirming by remember { mutableStateOf(false) }
    SegmentedListItem(
        onClick = { confirming = true },
        shapes = shapes,
        modifier = modifier.settingsSearchTarget("reset_web_tweaks"),
        content = { Text(text = stringResource(R.string.web_tweaks_reset_defaults)) },
        supportingContent = { Text(text = stringResource(R.string.web_tweaks_reset_message)) },
    )
    if (confirming) {
        val resetDoneMsg = stringResource(R.string.web_tweaks_reset_done)
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(text = stringResource(R.string.web_tweaks_reset_title)) },
            text = { Text(text = stringResource(R.string.web_tweaks_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        LiveWebPrivacyStore.get(context).resetToDefaults()
                        Toast.makeText(context, resetDoneMsg, Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text(text = stringResource(R.string.web_tweaks_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(text = stringResource(R.string.web_tweaks_clear_cancel))
                }
            },
        )
    }
}
