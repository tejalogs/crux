package org.crux.ui.screen.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Globe
import compose.icons.fontawesomeicons.solid.TrashCan
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.crux.hasSession
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.LocalLiveWebPages
import org.crux.ui.screen.home.clearSession
import org.crux.ui.screen.home.cookieManager
import org.crux.ui.screen.home.multiProfileSupported
import org.crux.ui.screen.home.openWebViewUpdate

@Composable
internal fun WebSessionsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth().settingsSearchTarget("web_sessions"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Globe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.privacy_web_sessions_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(id = webSessionsDescRes(multiProfileSupported)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!multiProfileSupported) {
                        TextButton(onClick = { openWebViewUpdate(context) }) {
                            Text(stringResource(R.string.live_web_shared_store_note_update))
                        }
                    }
                }
            }

            val resources = LocalResources.current
            var confirming by remember { mutableStateOf<Pair<LiveWebSite, Boolean>?>(null) }
            confirming?.let { (target, wasSignedIn) ->
                val pages = LocalLiveWebPages.current
                AlertDialog(
                    onDismissRequest = { confirming = null },
                    title = { Text(text = stringResource(R.string.web_tweaks_clear_title, target.name)) },
                    text = {
                        Text(
                            text =
                                stringResource(
                                    webSessionClearMessageRes(wasSignedIn, multiProfileSupported),
                                    target.name,
                                ),
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirming = null
                                target.clearSession(context)
                                pages?.clearAndReload(target)
                                refreshTick++
                                Toast
                                    .makeText(
                                        context,
                                        resources.getString(R.string.privacy_web_session_cleared, target.name),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.web_tweaks_clear_confirm),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirming = null }) {
                            Text(text = stringResource(R.string.web_tweaks_clear_cancel))
                        }
                    },
                )
            }
            LiveWebSite.entries.forEach { site ->
                val status =
                    remember(site, refreshTick) {
                        val hasStoredData =
                            runCatching {
                                !site.cookieManager().getCookie(site.homeUrl).isNullOrBlank()
                            }.getOrDefault(false)
                        webSessionStatus(signedIn = site.hasSession(), hasStoredData = hasStoredData)
                    }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = site.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text =
                                    stringResource(
                                        id =
                                            if (status.signedIn) {
                                                R.string.privacy_web_session_active
                                            } else {
                                                R.string.privacy_web_session_clean
                                            },
                                        site.homeUrl.removePrefix("https://"),
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color =
                                    if (status.signedIn) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        }
                        if (status.canClear) {
                            val clearCd = stringResource(webSessionActionCdRes(status.signedIn), site.name)
                            TextButton(
                                onClick = { confirming = site to status.signedIn },
                                modifier = Modifier.semantics { contentDescription = clearCd },
                            ) {
                                FAIcon(
                                    imageVector = FontAwesomeIcons.Solid.TrashCan,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = stringResource(id = webSessionActionLabelRes(status.signedIn)),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ClearAllSitesButton(onCleared = { refreshTick++ })
        }
    }
}

/** "Clear all sites' data": one confirm dialog, then every site's session is wiped and reloaded. */
@Composable
private fun ClearAllSitesButton(onCleared: () -> Unit) {
    val context = LocalContext.current
    val pages = LocalLiveWebPages.current
    var confirming by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { confirming = true },
        modifier = Modifier.fillMaxWidth().settingsSearchTarget("clear_all_sites"),
    ) {
        Text(
            text = stringResource(R.string.web_tweaks_clear_all_data),
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (confirming) {
        val clearedAllMsg = stringResource(R.string.web_tweaks_cleared_all)
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(text = stringResource(R.string.web_tweaks_clear_all_title)) },
            text = {
                val siteNames = joinSiteNames(LiveWebSite.entries.map { it.name })
                Text(text = stringResource(R.string.web_tweaks_clear_all_message, siteNames))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        LiveWebSite.entries.forEach { site ->
                            site.clearSession(context)
                            pages?.clearAndReload(site)
                        }
                        onCleared()
                        Toast.makeText(context, clearedAllMsg, Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text(text = stringResource(R.string.web_tweaks_clear_confirm), color = MaterialTheme.colorScheme.error)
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

/** Joins names as English prose: "A", "A and B", "A, B and C". */
internal fun joinSiteNames(names: List<String>): String =
    when (names.size) {
        0 -> ""
        1 -> names.first()
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }

/** Label on a site's row button: sign out when signed in, otherwise just clear stored data. */
internal fun webSessionActionLabelRes(signedIn: Boolean): Int =
    if (signedIn) R.string.privacy_web_session_sign_out else R.string.privacy_web_session_clear

/** Content description matching [webSessionActionLabelRes]; takes the site name. */
internal fun webSessionActionCdRes(signedIn: Boolean): Int =
    if (signedIn) R.string.privacy_web_session_sign_out_cd else R.string.privacy_web_session_clear_cd

/** Shared-store devices get a plain warning instead of the profile promise. */
internal fun webSessionsDescRes(multiProfileSupported: Boolean): Int =
    if (multiProfileSupported) R.string.privacy_web_sessions_desc else R.string.privacy_web_sessions_desc_shared

/** Dialog text for clearing a site: the sign-out sentence only applies when it is signed in. */
internal fun webSessionClearMessageRes(
    signedIn: Boolean,
    multiProfileSupported: Boolean,
): Int =
    when {
        !multiProfileSupported && signedIn -> R.string.privacy_web_session_clear_message_shared_signed_in
        !multiProfileSupported -> R.string.web_tweaks_clear_message_shared
        signedIn -> R.string.web_tweaks_clear_message
        else -> R.string.privacy_web_session_clear_message_signed_out
    }
