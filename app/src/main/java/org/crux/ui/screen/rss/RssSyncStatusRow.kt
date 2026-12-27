package org.crux.ui.screen.rss

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import java.text.DateFormat
import java.util.Date
import org.crux.R
import org.crux.rss.RssSyncStatus

internal fun formatRelativeTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val now = System.currentTimeMillis()
    return runCatching {
        DateUtils
            .getRelativeTimeSpanString(
                epochMs,
                now,
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE,
            ).toString()
    }.getOrDefault("")
}

internal fun formatFullDateTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
    }.getOrDefault("")
}

/** What the quiet one-line status under the list header says after a sync. */
internal sealed interface RssSyncStatusLine {
    /** Every feed synced: when it finished. */
    data class Updated(
        val at: Long,
    ) : RssSyncStatusLine

    /** Some feeds failed; the rest were updated at [at] (null when none of them were). */
    data class SomeFailed(
        val failed: Int,
        val at: Long?,
    ) : RssSyncStatusLine

    /** No feed could be updated, which is usually a lost connection. */
    data object AllFailed : RssSyncStatusLine
}

/** Null while a sync runs or before any sync finished in this session, so nothing extra is shown then. */
internal fun rssSyncStatusLine(status: RssSyncStatus): RssSyncStatusLine? =
    when {
        status.syncing || status.lastSyncedAt <= 0L -> null
        status.errorCount <= 0 -> RssSyncStatusLine.Updated(status.lastSyncedAt)
        status.totalFeeds > 1 && status.errorCount >= status.totalFeeds -> RssSyncStatusLine.AllFailed
        else ->
            RssSyncStatusLine.SomeFailed(
                failed = status.errorCount,
                at = status.lastSyncedAt.takeIf { status.errorCount < status.totalFeeds },
            )
    }

@Composable
internal fun RssSyncStatusRow(
    line: RssSyncStatusLine,
    onOpenSubscriptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    fun timeOf(at: Long): String =
        if (DateUtils.isToday(at)) {
            android.text.format.DateFormat.getTimeFormat(context).format(Date(at))
        } else {
            formatFullDateTime(at)
        }
    val text =
        when (line) {
            is RssSyncStatusLine.Updated -> stringResource(R.string.ux_rss_sync_updated_at, timeOf(line.at))
            is RssSyncStatusLine.SomeFailed -> {
                val failed = pluralStringResource(R.plurals.ux_rss_sync_feeds_failed, line.failed, line.failed)
                val updated = line.at?.let { stringResource(R.string.ux_rss_sync_updated_at, timeOf(it)) }
                if (updated != null) "$failed · $updated" else failed
            }
            RssSyncStatusLine.AllFailed -> stringResource(R.string.ux_rss_sync_all_failed)
        }
    val hasErrors = line !is RssSyncStatusLine.Updated
    val openLabel = stringResource(R.string.ux_rss_sync_open_subscriptions)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = if (hasErrors) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            if (hasErrors) {
                modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpenSubscriptions)
                    .minimumInteractiveComponentSize()
                    .wrapContentHeight(Alignment.CenterVertically)
            } else {
                modifier.fillMaxWidth()
            },
    )
}
