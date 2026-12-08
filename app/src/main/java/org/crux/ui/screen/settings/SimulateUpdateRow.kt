package org.crux.ui.screen.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.crux.BuildConfig
import org.crux.CruxLinks
import org.crux.R
import org.crux.update.AppReleaseInfo
import org.crux.update.AppUpdateNotificationManager

/** The fake release used by the debug-only update preview. */
internal fun simulatedUpdateInfo(): AppReleaseInfo =
    AppReleaseInfo(
        tagName = "v9.9.9",
        versionName = "9.9.9",
        title = "Crux 9.9.9 (Preview Test)",
        changelog =
            "### Highlights\n" +
                "- **On-device Daily Digest**: Calm, feed-balanced RSS picks ranked privately on your phone.\n" +
                "- **Smoother X timeline**: Fixed scroll jumps and added opt-in video hiding.\n" +
                "### Fixes\n" +
                "- **Navigation dock**: Respects `AlwaysShow` and reveals reliably on swipe or tap.",
        releaseUrl = CruxLinks.RELEASES,
        apkUrl = null,
        apkSizeBytes = 30L * 1024L * 1024L,
    )

/**
 * Debug-only row that previews the update notification and bottom sheet. A fake update is a test
 * tool, so it renders nothing in release builds.
 */
@Composable
internal fun SimulateUpdateRow(
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
) {
    if (!BuildConfig.DEBUG) return
    val context = LocalContext.current
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(context, R.string.settings_notification_permission_needed, Toast.LENGTH_SHORT).show()
            }
        }

    SegmentedListItem(
        modifier = modifier.settingsSearchTarget("simulate_update"),
        onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val mockInfo = simulatedUpdateInfo()
            updateInfo = mockInfo
            val posted = AppUpdateNotificationManager.showUpdateNotification(context, mockInfo)
            if (!posted && !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                Toast.makeText(context, R.string.settings_notification_permission_needed, Toast.LENGTH_SHORT).show()
            }
        },
        shapes = shapes,
        content = {
            Text(text = stringResource(id = R.string.settings_test_update_prompt))
        },
        supportingContent = {
            Text(text = stringResource(id = R.string.settings_test_update_prompt_desc))
        },
    )

    updateInfo?.let { info ->
        AppUpdateBottomSheet(
            updateInfo = info,
            onDismissRequest = { updateInfo = null },
        )
    }
}
