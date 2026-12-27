package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.CruxTopAppBar
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge

/** The bar over a site's separate screen: which site, where in it, and what can be done here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiteScreenBar(
    site: LiveWebSite,
    title: String,
    subtitle: String?,
    onArrow: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    CruxTopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlatformBadge(platform = CruxPlatform.forSite(site), size = 28.dp)
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        navigationIcon = { BackButton(onBack = onArrow) },
        actions = actions,
    )
}

/** One icon in the bar. */
@Composable
internal fun SiteScreenAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        FAIcon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
    }
}

/** What the menu of a separate site screen offers; a null entry is left out. */
internal class SiteScreenMenuActions(
    val onSmartReply: (() -> Unit)?,
    val onReload: () -> Unit,
    val onOpenInBrowser: () -> Unit,
    val onSignOut: (() -> Unit)?,
    val onClose: (() -> Unit)?,
)

@Composable
internal fun SiteScreenMenu(
    site: LiveWebSite,
    menu: SiteScreenMenuActions,
) {
    var open by remember { mutableStateOf(false) }
    var asksToSignOut by remember { mutableStateOf(false) }

    @Composable
    fun item(
        label: String,
        warns: Boolean = false,
        onClick: () -> Unit,
    ) = DropdownMenuItem(
        text = { Text(label, color = if (warns) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        SiteScreenAction(FontAwesomeIcons.Solid.EllipsisVertical, stringResource(R.string.web_overflow_menu)) { open = true }
        CruxDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            menu.onClose?.let { close -> item(stringResource(R.string.site_screen_close, site.label), onClick = close) }
            menu.onSmartReply?.let { reply -> item(stringResource(R.string.live_web_smart_reply), onClick = reply) }
            item(stringResource(R.string.web_nav_reload), onClick = menu.onReload)
            item(stringResource(R.string.site_screen_open_in_browser), onClick = menu.onOpenInBrowser)
            if (menu.onSignOut != null) {
                item(stringResource(R.string.site_screen_sign_out, site.label), warns = true) { asksToSignOut = true }
            }
        }
    }
    if (asksToSignOut && menu.onSignOut != null) {
        SignOutDialog(site, onCancel = { asksToSignOut = false }) {
            asksToSignOut = false
            menu.onSignOut.invoke()
        }
    }
}

@Composable
private fun SignOutDialog(
    site: LiveWebSite,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.crux_sign_out_confirm_title, site.label)) },
    text = { Text(stringResource(R.string.crux_sign_out_confirm_body)) },
    confirmButton = {
        TextButton(onClick = onConfirm) {
            Text(stringResource(R.string.crux_action_sign_out), color = MaterialTheme.colorScheme.error)
        }
    },
    dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
)
