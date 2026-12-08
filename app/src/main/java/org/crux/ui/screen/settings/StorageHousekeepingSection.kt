package org.crux.ui.screen.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.common.ComposeInAppNotification
import org.crux.data.cache.CacheEvictionManager
import org.crux.data.cache.OfflineCacheConfig
import org.crux.data.cache.OfflineCacheRepository
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.presenter.invoke
import org.crux.ui.presenter.settings.StoragePresenter
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last
import org.koin.compose.koinInject
import kotlin.time.Clock

private const val MS_PER_HOUR = 3_600_000L

/** Whole hours since the last prune, or null when it never ran (`lastPruneMs <= 0`). */
internal fun hoursSincePrune(
    lastPruneMs: Long,
    nowMs: Long,
): Long? = if (lastPruneMs <= 0) null else (nowMs - lastPruneMs) / MS_PER_HOUR

/**
 * Clear saved article text, feed cache retention, auto-prune and prune-now rows, shown under
 * Advanced > Data housekeeping. Owns its presenter so the Advanced screen does not need one.
 */
@Composable
internal fun DataHousekeepingSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val offlineCacheRepo = koinInject<OfflineCacheRepository>()
    val cacheEvictionManager = koinInject<CacheEvictionManager>()
    val config by offlineCacheRepo.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val housekeeping by producePresenter("storage_housekeeping") { housekeepingPresenter() }

    var showClearConfirmation by remember { mutableStateOf(false) }
    var showRetentionDaysDialog by remember { mutableStateOf(false) }
    var isPruning by remember { mutableStateOf(false) }

    if (showClearConfirmation) {
        ClearSavedTextDialog(
            onDismiss = { showClearConfirmation = false },
            onConfirm = {
                showClearConfirmation = false
                housekeeping.clearDatabase()
            },
        )
    }

    if (showRetentionDaysDialog) {
        RetentionDaysDialog(
            selectedDays = config.timelineCacheRetentionDays,
            onSelect = { days ->
                scope.launch { offlineCacheRepo.setTimelineCacheRetentionDays(days) }
                showRetentionDaysDialog = false
            },
            onDismiss = { showRetentionDaysDialog = false },
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        SegmentedListItem(
            modifier = Modifier.settingsSearchTarget("clear_database"),
            onClick = { showClearConfirmation = true },
            shapes = ListItemDefaults.first(),
            content = {
                Text(text = stringResource(id = R.string.settings_storage_clear_database))
            },
            supportingContent = {
                Text(
                    text =
                        pluralStringResource(
                            R.plurals.settings_storage_clear_saved_text_description,
                            housekeeping.statusCount.toInt(),
                            housekeeping.statusCount.toInt(),
                        ),
                )
            },
            trailingContent = {
                if (housekeeping.isClearing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                }
            },
        )

        SegmentedListItem(
            modifier = Modifier.settingsSearchTarget("retention"),
            onClick = { showRetentionDaysDialog = true },
            shapes = ListItemDefaults.item(),
            content = {
                Text(text = stringResource(id = R.string.storage_feed_cache_retention))
            },
            supportingContent = {
                Text(text = stringResource(id = R.string.storage_retention_summary, config.timelineCacheRetentionDays))
            },
        )

        SegmentedListItem(
            modifier = Modifier.toggleRowSemantics(config.autoPruneDatabaseCache).settingsSearchTarget("auto_prune"),
            onClick = {
                scope.launch {
                    offlineCacheRepo.setAutoPruneDatabaseCache(!config.autoPruneDatabaseCache)
                }
            },
            shapes = ListItemDefaults.item(),
            content = {
                Text(text = stringResource(id = R.string.storage_auto_prune))
            },
            supportingContent = {
                Text(text = stringResource(id = R.string.storage_auto_prune_desc))
            },
            trailingContent = {
                Switch(
                    checked = config.autoPruneDatabaseCache,
                    onCheckedChange = null,
                )
            },
        )

        SegmentedListItem(
            modifier = Modifier.settingsSearchTarget("prune_now"),
            onClick = {
                if (!isPruning) {
                    scope.launch {
                        isPruning = true
                        try {
                            val result = cacheEvictionManager.purgeExpiredCache()
                            Toast
                                .makeText(
                                    context,
                                    context.applicationContext.getString(
                                        R.string.storage_purge_success,
                                        result.purgedTimelineEntries,
                                        result.purgedStatuses,
                                        result.durationMs,
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                        } catch (e: Exception) {
                            Toast
                                .makeText(
                                    context,
                                    context.applicationContext.getString(
                                        R.string.storage_purge_failed,
                                        e.message.orEmpty(),
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                        } finally {
                            isPruning = false
                            housekeeping.refresh()
                        }
                    }
                }
            },
            shapes = ListItemDefaults.last(),
            content = {
                Text(text = stringResource(id = R.string.storage_prune_now))
            },
            supportingContent = {
                if (isPruning) {
                    Text(text = stringResource(id = R.string.storage_pruning))
                } else {
                    PruneSummary(
                        retentionDays = config.timelineCacheRetentionDays,
                        lastPruneMs = config.lastDatabasePruneTimestamp,
                    )
                }
            },
            trailingContent = {
                if (isPruning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                }
            },
        )
    }
}

@Composable
private fun PruneSummary(
    retentionDays: Int,
    lastPruneMs: Long,
) {
    val hoursAgo = hoursSincePrune(lastPruneMs, Clock.System.now().toEpochMilliseconds())
    val lastPruneStr =
        when {
            hoursAgo == null -> stringResource(id = R.string.storage_never)
            hoursAgo == 0L -> stringResource(id = R.string.storage_just_now)
            else -> stringResource(id = R.string.storage_hours_ago, hoursAgo)
        }
    Text(text = stringResource(id = R.string.storage_prune_summary, retentionDays, lastPruneStr))
}

@Composable
private fun ClearSavedTextDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(id = R.string.settings_storage_clear_database_confirm_title)) },
        text = { Text(text = stringResource(id = R.string.settings_storage_clear_database_confirm_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(id = R.string.settings_storage_clear_database_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun RetentionDaysDialog(
    selectedDays: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(id = R.string.storage_feed_cache_retention)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OfflineCacheConfig.ALLOWED_RETENTION_DAYS.forEach { days ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(days) }
                                .padding(vertical = 8.dp),
                    ) {
                        RadioButton(
                            selected = selectedDays == days,
                            onClick = { onSelect(days) },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(id = R.string.storage_retention_days, days))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.action_done))
            }
        },
    )
}

/** Presenter for the saved-text count and the clear action. Must not read LocalContext. */
@Composable
private fun housekeepingPresenter() =
    run {
        val presenter = remember { StoragePresenter() }
        val state = presenter.invoke()
        val notification = koinInject<ComposeInAppNotification>()
        val scope = rememberCoroutineScope()
        var isClearing by remember { mutableStateOf(false) }

        object {
            val statusCount: Long = state.statusCount
            val isClearing: Boolean = isClearing

            fun clearDatabase() {
                if (isClearing) return
                scope.launch {
                    isClearing = true
                    try {
                        presenter.clearCacheSuspend()
                        notification.message(R.string.settings_storage_clear_database_done)
                    } finally {
                        isClearing = false
                    }
                }
            }

            fun refresh() {
                presenter.refresh()
            }
        }
    }
