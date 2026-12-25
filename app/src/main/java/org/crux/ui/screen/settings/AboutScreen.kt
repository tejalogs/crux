package org.crux.ui.screen.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.RotateRight
import compose.icons.fontawesomeicons.solid.Wrench
import kotlinx.coroutines.launch
import org.crux.BuildConfig
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.listCard
import org.crux.ui.screen.crux.rememberCruxConnections
import org.crux.update.AppReleaseInfo
import org.crux.update.AppUpdateManager
import org.crux.update.AppUpdateNotificationManager
import org.crux.update.AppUpdatePrefs
import org.crux.update.UpdateCheckResult

/** Which Crux this is, how it stays new, its papers, and whose work it stands on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(
    onBack: () -> Unit,
    toOpenSourceLicenses: () -> Unit,
    /** Opens "Ads and distractions", where "Get site fixes" is now. Null leaves the pointer out. */
    toSiteRules: (() -> Unit)? = null,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val resources = LocalResources.current
    val connections = rememberCruxConnections()
    val coroutineScope = rememberCoroutineScope()
    val updatePrefs = remember(context) { AppUpdatePrefs.get(context) }
    val autoCheckUpdates by updatePrefs.autoCheckEnabled.collectAsState()
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var updateStatusSupporting by remember { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(context, R.string.settings_notification_permission_needed, Toast.LENGTH_SHORT).show()
            }
        }
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_about_title))
                },
                navigationIcon = {
                    BackButton(onBack = onBack)
                },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier =
            Modifier
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) {
        Column(
            modifier =
                Modifier
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(it),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_crux_mark),
                contentDescription = stringResource(id = R.string.app_name),
                modifier =
                    Modifier
                        .height(64.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(id = R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            Text(
                text = stringResource(id = R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(id = R.string.settings_about_description),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            val updateRows =
                listOfNotNull(
                    AboutRow(
                        icon = FontAwesomeIcons.Solid.RotateRight,
                        title = R.string.settings_check_for_updates,
                        modifier = Modifier.settingsSearchTarget("check_updates"),
                        supporting = updateStatusSupporting ?: stringResource(id = R.string.about_check_text),
                        onClick = {
                            if (!isCheckingUpdates) {
                                isCheckingUpdates = true
                                updateStatusSupporting = resources.getString(R.string.settings_checking_for_updates)
                                coroutineScope.launch {
                                    val result = AppUpdateManager.checkForUpdates(BuildConfig.VERSION_NAME)
                                    isCheckingUpdates = false
                                    when (result) {
                                        is UpdateCheckResult.UpToDate -> {
                                            updatePrefs.recordCheckCompleted()
                                            val msg = resources.getString(R.string.settings_up_to_date, BuildConfig.VERSION_NAME)
                                            updateStatusSupporting = msg
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }

                                        is UpdateCheckResult.UpdateAvailable -> {
                                            updatePrefs.recordCheckCompleted()
                                            updatePrefs.clearSkippedVersion()
                                            updateStatusSupporting =
                                                resources.getString(
                                                    R.string.settings_update_available,
                                                    result.info.tagName,
                                                )
                                            updateInfo = result.info
                                            AppUpdateNotificationManager.showUpdateNotification(context, result.info)
                                        }

                                        is UpdateCheckResult.Error -> {
                                            val err = resources.getString(R.string.settings_update_failed)
                                            updateStatusSupporting = err
                                            Toast.makeText(context, "$err: ${result.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }
                        },
                    ),
                    AboutRow(
                        icon = FontAwesomeIcons.Solid.RotateRight,
                        title = R.string.settings_auto_check_updates,
                        modifier = Modifier.settingsSearchTarget("auto_check_updates"),
                        supportingRes = R.string.settings_auto_check_updates_description,
                        trailing = {
                            // Passive: the row click below does the toggle and the permission request.
                            Switch(checked = autoCheckUpdates, onCheckedChange = null)
                        },
                        checked = autoCheckUpdates,
                        onClick = {
                            val next = !autoCheckUpdates
                            updatePrefs.setAutoCheckEnabled(next)
                            if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    ),
                    toSiteRules?.let { open ->
                        AboutRow(
                            icon = FontAwesomeIcons.Solid.Wrench,
                            title = R.string.settings_site_fixes,
                            supportingRes = R.string.about_site_fixes_moved,
                            onClick = open,
                        )
                    },
                )
            AboutRowGroup(R.string.about_section_updates, updateRows)
            AboutRowGroup(R.string.app_name, aboutCruxRows(context, connections::resetOnboarding, toOpenSourceLicenses))
            AboutRowGroup(R.string.about_section_credits, aboutCreditRows(context))
            Spacer(Modifier.height(24.dp))
        }
    }

    val currentUpdate = updateInfo
    if (currentUpdate != null) {
        AppUpdateBottomSheet(
            updateInfo = currentUpdate,
            onDismissRequest = { updateInfo = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColorSpaceScreen(onBack: () -> Unit) {
    val colors =
        mapOf(
            "primary" to MaterialTheme.colorScheme.primary,
            "onPrimary" to MaterialTheme.colorScheme.onPrimary,
            "primaryContainer" to MaterialTheme.colorScheme.primaryContainer,
            "onPrimaryContainer" to MaterialTheme.colorScheme.onPrimaryContainer,
            "inversePrimary" to MaterialTheme.colorScheme.inversePrimary,
            "secondary" to MaterialTheme.colorScheme.secondary,
            "onSecondary" to MaterialTheme.colorScheme.onSecondary,
            "secondaryContainer" to MaterialTheme.colorScheme.secondaryContainer,
            "onSecondaryContainer" to MaterialTheme.colorScheme.onSecondaryContainer,
            "tertiary" to MaterialTheme.colorScheme.tertiary,
            "onTertiary" to MaterialTheme.colorScheme.onTertiary,
            "tertiaryContainer" to MaterialTheme.colorScheme.tertiaryContainer,
            "onTertiaryContainer" to MaterialTheme.colorScheme.onTertiaryContainer,
            "background" to MaterialTheme.colorScheme.background,
            "onBackground" to MaterialTheme.colorScheme.onBackground,
            "surface" to MaterialTheme.colorScheme.surface,
            "onSurface" to MaterialTheme.colorScheme.onSurface,
            "surfaceVariant" to MaterialTheme.colorScheme.surfaceVariant,
            "onSurfaceVariant" to MaterialTheme.colorScheme.onSurfaceVariant,
            "surfaceTint" to MaterialTheme.colorScheme.surfaceTint,
            "inverseSurface" to MaterialTheme.colorScheme.inverseSurface,
            "inverseOnSurface" to MaterialTheme.colorScheme.inverseOnSurface,
            "error" to MaterialTheme.colorScheme.error,
            "onError" to MaterialTheme.colorScheme.onError,
            "errorContainer" to MaterialTheme.colorScheme.errorContainer,
            "onErrorContainer" to MaterialTheme.colorScheme.onErrorContainer,
            "outline" to MaterialTheme.colorScheme.outline,
            "outlineVariant" to MaterialTheme.colorScheme.outlineVariant,
            "scrim" to MaterialTheme.colorScheme.scrim,
            "surfaceBright" to MaterialTheme.colorScheme.surfaceBright,
            "surfaceDim" to MaterialTheme.colorScheme.surfaceDim,
            "surfaceContainer" to MaterialTheme.colorScheme.surfaceContainer,
            "surfaceContainerHigh" to MaterialTheme.colorScheme.surfaceContainerHigh,
            "surfaceContainerHighest" to MaterialTheme.colorScheme.surfaceContainerHighest,
            "surfaceContainerLow" to MaterialTheme.colorScheme.surfaceContainerLow,
            "surfaceContainerLowest" to MaterialTheme.colorScheme.surfaceContainerLowest,
            "primaryFixed" to MaterialTheme.colorScheme.primaryFixed,
            "primaryFixedDim" to MaterialTheme.colorScheme.primaryFixedDim,
            "onPrimaryFixed" to MaterialTheme.colorScheme.onPrimaryFixed,
            "onPrimaryFixedVariant" to MaterialTheme.colorScheme.onPrimaryFixedVariant,
            "secondaryFixed" to MaterialTheme.colorScheme.secondaryFixed,
            "secondaryFixedDim" to MaterialTheme.colorScheme.secondaryFixedDim,
            "onSecondaryFixed" to MaterialTheme.colorScheme.onSecondaryFixed,
            "onSecondaryFixedVariant" to MaterialTheme.colorScheme.onSecondaryFixedVariant,
            "tertiaryFixed" to MaterialTheme.colorScheme.tertiaryFixed,
            "tertiaryFixedDim" to MaterialTheme.colorScheme.tertiaryFixedDim,
            "onTertiaryFixed" to MaterialTheme.colorScheme.onTertiaryFixed,
            "onTertiaryFixedVariant" to MaterialTheme.colorScheme.onTertiaryFixedVariant,
        )
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_color_space_title))
                },
                navigationIcon = {
                    BackButton(onBack = onBack)
                },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier =
            Modifier
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) {
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(it)
                    .padding(horizontal = 16.dp),
            verticalArrangement =
                androidx.compose.foundation.layout.Arrangement
                    .spacedBy(2.dp),
        ) {
            colors.onEachIndexed { index, (name, color) ->
                ListItem(
                    modifier =
                        Modifier
                            .listCard(
                                index = index,
                                totalCount = colors.size, // Adjust this count base on the number of items
                            ),
                    overlineContent = {
                        Text(
                            text = "#${color.toArgb().toHexString().uppercase()}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    supportingContent = {
                        Box(
                            modifier =
                                Modifier
                                    .background(color)
                                    .fillMaxWidth()
                                    .height(36.dp),
                        )
                    },
                    elevation = ListItemDefaults.elevation(),
                    content = { Text(text = name) },
                )
            }
        }
    }
}
