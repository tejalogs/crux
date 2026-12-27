package org.crux.ui.screen.settings

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Download
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.crux.BuildConfig
import org.crux.R
import org.crux.ui.lock.AppLock
import org.crux.ui.screen.crux.SelfOpeningSheet
import org.crux.ui.screen.crux.rememberItsTurn
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.update.AppReleaseInfo
import org.crux.update.AppUpdateManager
import org.crux.update.AppUpdateNotificationManager
import org.crux.update.AppUpdatePrefs
import org.crux.update.ChangelogBlock
import org.crux.update.ChangelogRun
import org.crux.update.UpdateCheckResult
import org.crux.update.formatApkSizeLabel
import org.crux.update.parseChangelogBlocks
import org.crux.update.shouldPromptRelease

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppUpdateBottomSheet(
    updateInfo: AppReleaseInfo,
    onDismissRequest: () -> Unit,
    onSkipVersion: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    // One inline note at a time: a failure in error colour, a deliberate Cancel in calm text.
    var note by remember { mutableStateOf<UpdateSheetNote?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    // A cancelled download can still be inside blocking file work on the same APK path, so a new
    // download waits for it to finish instead of racing it.
    var cancelledJob by remember { mutableStateOf<Job?>(null) }
    // The download runs in this sheet's scope, so closing the sheet would cancel it with no word.
    // While it runs, swipe, scrim tap and Back are refused; Cancel is the explicit way out.
    val sheetState =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { target -> canDismissUpdateSheet(target == SheetValue.Hidden, isDownloading) },
        )
    val cancelledMessage = stringResource(R.string.settings_update_download_cancelled)
    val notificationsGranted =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    // Crux only checks for updates while it is open and auto-check is on, so the permission is
    // offered only then; with auto-check off no notification would ever come.
    val updatePrefs = remember(context) { AppUpdatePrefs.get(context) }
    val autoCheckEnabled by updatePrefs.autoCheckEnabled.collectAsState()
    // Asked here, once an update exists, instead of the moment Crux opens.
    var notifyMeAnswered by remember { mutableStateOf(false) }
    val notificationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Granted or not, the choice is made; don't keep offering it in this sheet.
            notifyMeAnswered = true
        }

    ModalBottomSheet(
        onDismissRequest = {
            if (canDismissUpdateSheet(hiding = true, isDownloading = isDownloading)) onDismissRequest()
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.settings_update_available, updateInfo.tagName),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))

            val sizeLabel = remember(updateInfo.apkSizeBytes) { formatApkSizeLabel(updateInfo.apkSizeBytes) }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} → ${updateInfo.tagName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (sizeLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = sizeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Formatted Changelog Card
            ChangelogCard(
                changelog = updateInfo.changelog,
                modifier = Modifier.fillMaxWidth(),
            )

            note?.let { current ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text =
                        when (current) {
                            UpdateSheetNote.Cancelled -> cancelledMessage
                            is UpdateSheetNote.Failed -> current.message ?: UPDATE_FAILED_FALLBACK_MESSAGE
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (current.isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }

            if (isDownloading) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { downloadProgress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_update_downloading, downloadProgress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            downloadJob?.let { job ->
                                job.cancel()
                                cancelledJob = job
                            }
                            downloadJob = null
                            isDownloading = false
                            downloadProgress = 0
                            // Shown once, inline: the sheet stays open, so a Toast would only repeat it.
                            note = UpdateSheetNote.Cancelled
                        },
                    ) {
                        Text(text = stringResource(R.string.settings_update_cancel_download))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    // A page to save the app from: the phone's browser can, Crux's own hands files on anyway.
                    onClick = { openInSystemBrowser(context, updateInfo.releaseUrl) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Text(
                        text = stringResource(R.string.settings_update_view_release),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (updateInfo.apkUrl != null) {
                    Button(
                        onClick = {
                            val activity = context as? Activity
                            if (activity != null) {
                                isDownloading = true
                                downloadProgress = 0
                                note = null
                                val previous = cancelledJob
                                downloadJob =
                                    coroutineScope.launch {
                                        previous?.join()
                                        if (cancelledJob === previous) cancelledJob = null
                                        val result =
                                            AppUpdateManager.downloadAndInstallApk(
                                                activity = activity,
                                                apkUrl = updateInfo.apkUrl,
                                                expectedSizeBytes = updateInfo.apkSizeBytes,
                                                onProgress = { progress -> downloadProgress = progress },
                                            )
                                        // A cancelled download never gets here: the job stops at its next suspension.
                                        ensureActive()
                                        isDownloading = false
                                        downloadJob = null
                                        result.onFailure { error ->
                                            val failure = UpdateSheetNote.Failed(error.localizedMessage)
                                            note = failure
                                            Toast
                                                .makeText(context, failure.message ?: UPDATE_FAILED_FALLBACK_MESSAGE, Toast.LENGTH_LONG)
                                                .show()
                                        }
                                    }
                            }
                        },
                        enabled = !isDownloading,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_update_download_install),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (showNotifyMeButton(notificationsGranted, notifyMeAnswered, autoCheckEnabled, isDownloading)) {
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            notifyMeAnswered = true
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.settings_update_notify_me))
                }
            }

            if (onSkipVersion != null && !isDownloading) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onSkipVersion) {
                        Text(text = stringResource(R.string.settings_update_skip_version))
                    }
                    TextButton(onClick = onDismissRequest) {
                        Text(text = stringResource(R.string.settings_update_later))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoAppUpdatePrompt() {
    val context = LocalContext.current
    val prefs = remember(context) { AppUpdatePrefs.get(context) }
    val autoCheckEnabled by prefs.autoCheckEnabled.collectAsState()
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }

    LaunchedEffect(Unit) {
        AppUpdateManager.pendingPromptUpdate?.let { pending ->
            updateInfo = pending
            AppUpdateManager.pendingPromptUpdate = null
        }
    }

    LaunchedEffect(autoCheckEnabled) {
        // Checks silently. Notification permission is only offered from the sheet, once an update exists.
        if (!autoCheckEnabled) return@LaunchedEffect
        delay(1500L)
        if (!prefs.tryStartSessionCheck()) return@LaunchedEffect
        when (val result = AppUpdateManager.checkForUpdates(BuildConfig.VERSION_NAME)) {
            is UpdateCheckResult.UpToDate -> prefs.recordCheckCompleted()
            is UpdateCheckResult.UpdateAvailable -> {
                prefs.recordCheckCompleted()
                if (shouldPromptRelease(result.info.tagName, prefs.skippedTag(), BuildConfig.VERSION_NAME)) {
                    updateInfo = result.info
                    AppUpdateNotificationManager.showUpdateNotification(context, result.info)
                }
            }

            is UpdateCheckResult.Error -> Unit
        }
    }

    // It never opens over the lock. Once open it stays, under the lock's cover: closing it would stop a download.
    var isOpen by remember { mutableStateOf(false) }
    // "What changed" opens by itself on Home too; only one of them at a time.
    val isItsTurn = rememberItsTurn(SelfOpeningSheet.AppUpdate, wants = updateInfo != null && (isOpen || AppLock.isUnlocked))
    SideEffect { isOpen = isItsTurn }
    updateInfo?.takeIf { isItsTurn }?.let { current ->
        AppUpdateBottomSheet(
            updateInfo = current,
            onDismissRequest = {
                AppUpdateNotificationManager.cancelUpdateNotification(context)
                updateInfo = null
            },
            onSkipVersion = {
                prefs.skipVersion(current.tagName)
                AppUpdateNotificationManager.cancelUpdateNotification(context)
                updateInfo = null
            },
        )
    }
}

/**
 * Whether the update sheet may close. While the APK downloads, closing would cancel it silently,
 * so only the explicit Cancel button stops it.
 */
/** Structured, Material 3 release-notes card rendering headings, bullets, bold lead-ins, and inline code. */
@Composable
private fun ChangelogCard(
    changelog: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(changelog) { parseChangelogBlocks(changelog) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.changelog_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = primaryColor,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            if (blocks.isEmpty()) {
                Text(
                    text = changelog,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = onSurfaceVariant,
                )
            } else {
                blocks.forEachIndexed { index, block ->
                    when (block) {
                        is ChangelogBlock.Section -> {
                            if (index > 0) Spacer(Modifier.height(2.dp))
                            Text(
                                text = block.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = onSurface,
                            )
                        }

                        is ChangelogBlock.Bullet -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .padding(top = 7.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(primaryColor.copy(alpha = 0.85f)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text =
                                        remember(block.runs, onSurface, onSurfaceVariant, codeBg) {
                                            buildChangelogAnnotatedString(
                                                runs = block.runs,
                                                boldColor = onSurface,
                                                codeBackground = codeBg,
                                                codeColor = onSurface,
                                            )
                                        },
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                    color = onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        is ChangelogBlock.Paragraph -> {
                            Text(
                                text =
                                    remember(block.runs, onSurface, onSurfaceVariant, codeBg) {
                                        buildChangelogAnnotatedString(
                                            runs = block.runs,
                                            boldColor = onSurface,
                                            codeBackground = codeBg,
                                            codeColor = onSurface,
                                        )
                                    },
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                color = onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildChangelogAnnotatedString(
    runs: List<ChangelogRun>,
    boldColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color,
    codeColor: androidx.compose.ui.graphics.Color,
) = buildAnnotatedString {
    runs.forEach { run ->
        when (run) {
            is ChangelogRun.Plain -> append(run.text)
            is ChangelogRun.Bold -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = boldColor)) {
                    append(run.text)
                }
            }

            is ChangelogRun.Code -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = codeColor,
                        background = codeBackground,
                    ),
                ) {
                    append(" ${run.text} ")
                }
            }
        }
    }
}

internal fun canDismissUpdateSheet(
    hiding: Boolean,
    isDownloading: Boolean,
): Boolean = !hiding || !isDownloading

/** Shown when a failed download carries no message of its own (unchanged from before this sheet had notes). */
private const val UPDATE_FAILED_FALLBACK_MESSAGE = "Failed to install update"

/** The one inline note under the changelog. Only a failure uses error colour; Cancel was the user's choice. */
internal sealed interface UpdateSheetNote {
    val isError: Boolean

    data object Cancelled : UpdateSheetNote {
        override val isError: Boolean = false
    }

    /** [message] is the failure's own text when it has one; the sheet falls back to a generic line. */
    data class Failed(
        val message: String?,
    ) : UpdateSheetNote {
        override val isError: Boolean = true
    }
}

/**
 * Whether to offer the notification permission. Crux checks for updates only while it is open and
 * auto-check is on, so with auto-check off the permission would never bring a notification.
 */
internal fun showNotifyMeButton(
    notificationsGranted: Boolean,
    alreadyAnswered: Boolean,
    autoCheckEnabled: Boolean,
    isDownloading: Boolean,
): Boolean = !notificationsGranted && !alreadyAnswered && autoCheckEnabled && !isDownloading
