package org.crux.ui.screen.rss

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.crux.R

/** Asks before a feed is unsubscribed. Used everywhere a feed can be removed so the wording stays the same. */
@Composable
internal fun RemoveFeedDialog(
    feedTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ux_rss_remove_feed_title)) },
        text = { Text(stringResource(R.string.ux_rss_remove_feed_message, feedTitle)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.ux_rss_remove_feed_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
