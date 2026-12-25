package org.crux.ui.screen.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.Xmark
import org.crux.R
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.CruxTopAppBar
import org.crux.ui.component.FAIcon
import org.crux.ui.lock.AppLock
import org.crux.ui.screen.home.SiteShieldIcon
import org.crux.ui.screen.home.hasLargeText

/** Lower than Android's usual bar: the page is what matters. Everything in it is still 48 dp to touch. */
private val BAR_HEIGHT = 56.dp

/** More than this many stopped requests are not counted, so the bar does not claim to know. */
private const val MOST_COUNTED = 999

/** What the bar and its menu can do. An entry that is null is left out. */
internal class BrowserBarActions(
    val onClose: () -> Unit = {},
    val onShield: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onOpenOutside: () -> Unit = {},
    val onAlwaysOutside: (() -> Unit)? = {},
    val onReader: (() -> Unit)? = null,
    val onShare: () -> Unit = {},
    val onCopy: () -> Unit = {},
)

/**
 * The bar over a page: close, the site and whether its connection is secure, the shield, the menu.
 * [stopped] is read inside the shield alone, so a page that keeps being counted redraws nothing else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserBar(
    state: BrowserState,
    stopped: () -> Int,
    actions: BrowserBarActions,
    modifier: Modifier = Modifier,
) {
    CruxTopAppBar(
        modifier = modifier,
        expandedHeight = BAR_HEIGHT,
        navigationIcon = {
            BarIcon(FontAwesomeIcons.Solid.Xmark, stringResource(R.string.ux_browser_close), actions.onClose)
        },
        title = { SiteName(state) },
        actions = {
            if (state.site.isNotEmpty()) {
                if (state.pane == BrowserPane.Page) ShieldButton(state, stopped, actions.onShield)
                BrowserMenu(state, actions)
            }
        },
    )
}

/** Cut at the start if it is too long: the end of a host name says whose site it is. */
@Composable
private fun SiteName(state: BrowserState) {
    val site = state.site
    val unsafe = state.pane.isUnsafe
    val spoken =
        when {
            site.isEmpty() -> stringResource(R.string.ux_browser_title)
            unsafe -> stringResource(R.string.ux_browser_site_not_secure, site)
            state.isSecure -> stringResource(R.string.ux_browser_site_secure, site)
            else -> site
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier.clearAndSetSemantics {
                contentDescription = spoken
                heading()
            },
    ) {
        if (state.pane == BrowserPane.Page) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                // Its place is kept while the page is on its way, so the name does not jump.
                modifier = Modifier.size(12.dp).alpha(if (state.isSecure) 1f else 0f),
            )
        }
        Column {
            Text(
                text = site.ifEmpty { stringResource(R.string.ux_browser_title) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
            if (unsafe) {
                Text(
                    text = stringResource(R.string.ux_browser_not_secure),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The shield with the number stopped so far, quiet and without color: news, not an alarm. */
@Composable
private fun ShieldButton(
    state: BrowserState,
    stopped: () -> Int,
    onClick: () -> Unit,
) {
    val blocks = state.blocking == Blocking.On
    val count = if (blocks) stopped() else 0
    val label =
        when {
            !blocks -> stringResource(R.string.ux_browser_shield_off, state.site)
            count == 0 -> stringResource(R.string.ux_browser_stopped_none)
            else -> pluralStringResource(R.plurals.ux_browser_stopped, count, count)
        }
    val opens = stringResource(R.string.ux_browser_shield_open)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick(opens) {
                    onClick()
                    true
                }
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            modifier = Modifier.sizeIn(minWidth = 40.dp, minHeight = 36.dp).padding(horizontal = 12.dp),
        ) {
            SiteShieldIcon(crossedOut = !blocks, modifier = Modifier.size(16.dp))
            // With large text the room is needed for the site's name. The number is in the sheet.
            if (count > 0 && !hasLargeText()) {
                Text(
                    text = if (count < MOST_COUNTED) "$count" else "$MOST_COUNTED+",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BrowserMenu(
    state: BrowserState,
    actions: BrowserBarActions,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun item(
        label: String,
        onClick: () -> Unit,
    ) = DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        BarIcon(FontAwesomeIcons.Solid.EllipsisVertical, stringResource(R.string.web_overflow_menu)) { open = true }
        // A menu has a window of its own and would lie over the App Lock.
        CruxDropdownMenu(expanded = open && AppLock.isUnlocked, onDismissRequest = { open = false }) {
            item(stringResource(R.string.web_nav_reload), actions.onReload)
            item(stringResource(R.string.ux_browser_open_outside), actions.onOpenOutside)
            actions.onAlwaysOutside?.let { item(stringResource(R.string.ux_browser_always_outside, state.site), it) }
            actions.onReader?.let { item(stringResource(R.string.ux_browser_reader), it) }
            item(stringResource(R.string.ux_browser_share), actions.onShare)
            item(stringResource(R.string.media_menu_copy_link), actions.onCopy)
        }
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) = IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
    FAIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
}
