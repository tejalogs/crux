package org.crux.ui.screen.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.Sliders
import compose.icons.fontawesomeicons.solid.WandMagicSparkles
import kotlin.math.floor
import kotlin.math.roundToInt
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.component.LocalBottomBarAccessory

/** Whatever is drawn in the dock, a finger gets this much for each of its buttons and pills. */
internal val DOCK_TOUCH_SIZE = 48.dp

private val DOCK_ICON_SIZE = 16.dp

/**
 * The buttons at the end of the dock: save the open post (or the reading list), Smart Reply where a
 * site has it, and last the site's shield. On a tab that is no site, "Edit tabs" stands in its place;
 * on a site that is in the sheet the shield opens.
 */
@Composable
internal fun DockActions(
    site: LiveWebSite?,
    onEditTabs: () -> Unit,
    onOpenSiteSheet: (() -> Unit)?,
    siteAdCount: () -> Int,
    smartReplyAction: (() -> Unit)?,
    bookmarkAction: (() -> Unit)?,
    onOpenBookmarks: (() -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val readingListLabel = stringResource(R.string.live_web_open_reading_list)
        if (bookmarkAction != null) {
            SavePostButton(bookmarkAction, readingListLabel, onOpenBookmarks)
        } else if (onOpenBookmarks != null) {
            DockButton(FontAwesomeIcons.Solid.Bookmark, readingListLabel, onOpenBookmarks)
        }
        if (smartReplyAction != null) {
            DockButton(FontAwesomeIcons.Solid.WandMagicSparkles, stringResource(R.string.live_web_smart_reply), smartReplyAction)
        }
        if (site != null && onOpenSiteSheet != null) {
            SiteShieldButton(site = site, onClick = onOpenSiteSheet, adCount = siteAdCount)
        } else {
            DockButton(FontAwesomeIcons.Solid.Sliders, stringResource(R.string.edit_tab_title), onEditTabs)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DockButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(DOCK_TOUCH_SIZE), shapes = IconButtonDefaults.shapes()) {
        FAIcon(imageVector = icon, contentDescription = label, modifier = Modifier.size(DOCK_ICON_SIZE))
    }
}

/** A tap saves the open post; a long press opens the reading list it went to. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavePostButton(
    onSave: () -> Unit,
    readingListLabel: String,
    onOpenReadingList: (() -> Unit)?,
) {
    val hapticFeedback = LocalHapticFeedback.current
    Box(
        modifier =
            Modifier
                .size(DOCK_TOUCH_SIZE)
                .clip(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onSave,
                    onLongClickLabel = readingListLabel.takeIf { onOpenReadingList != null },
                    onLongClick = {
                        if (onOpenReadingList != null) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenReadingList()
                        }
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        FAIcon(
            imageVector = FontAwesomeIcons.Solid.Bookmark,
            contentDescription = stringResource(R.string.live_web_save_post),
            modifier = Modifier.size(DOCK_ICON_SIZE),
        )
    }
}

/**
 * Lets the dock's shield open the sheet of the live tab in front, and gives it the page's number of
 * ads. Call it from every live tab; only the one with [isVisible] is heard, and a tab that is left
 * takes back no more than its own.
 */
@Composable
internal fun SiteSheetDockReporter(
    isVisible: Boolean,
    adCount: Int,
    onOpen: () -> Unit,
) {
    val accessory = LocalBottomBarAccessory.current ?: return
    val latestOnOpen by rememberUpdatedState(onOpen)
    DisposableEffect(accessory, isVisible) {
        val open: () -> Unit = { latestOnOpen() }
        if (isVisible) accessory.openSiteSheet = open
        onDispose {
            if (accessory.openSiteSheet === open) {
                accessory.openSiteSheet = null
                accessory.siteAdCount = 0
            }
        }
    }
    LaunchedEffect(accessory, isVisible, adCount) {
        if (isVisible) accessory.siteAdCount = adCount
    }
}

/** At most three tabs leave room for the selected one's name, and only when the phone is wide enough. */
private const val MAX_TABS_WITH_LABEL = 3
private val SELECTED_LABEL_ROOM = 72.dp

internal fun dockShowsSelectedLabel(
    tabCount: Int,
    width: Dp,
    fontScale: Float,
): Boolean = tabCount <= MAX_TABS_WITH_LABEL && width >= DOCK_TOUCH_SIZE * tabCount + SELECTED_LABEL_ROOM * fontScale.coerceAtLeast(1f)

/**
 * How wide an icon-only pill is in a strip of [width] that scrolls: wide enough for a finger, and so
 * that the last one in sight is cut in half. A strip that ends between two pills looks like all there is.
 */
internal fun scrollingPillWidth(width: Dp): Dp {
    val whole = floor(width / DOCK_TOUCH_SIZE - 0.5f).coerceAtLeast(1f)
    return (width / (whole + 0.5f)).coerceAtLeast(DOCK_TOUCH_SIZE)
}

/** With fewer pills in sight than this, the one in the middle has a cut one on either side anyway. */
private const val PILLS_FOR_A_MIDDLE = 3f

/**
 * How many pills a strip of [count] is scrolled past to show [index] near its middle, with [inSight]
 * of them in view. It stops at a whole pill, which leaves the one at the other end cut in half.
 */
internal fun pillsScrolledPast(
    index: Int,
    count: Int,
    inSight: Float,
): Float {
    val centred = index + 0.5f - inSight / 2f
    val past = if (inSight < PILLS_FOR_A_MIDDLE) centred else centred.roundToInt().toFloat()
    return past.coerceIn(0f, (count - inSight).coerceAtLeast(0f))
}

/**
 * The room the handle of a hidden dock gets. [reserve] is the strip above the system's navigation
 * bar, [reach] how far a finger may also hit it lower down, inside that bar's own room.
 */
internal data class DockHandleRoom(
    val reserve: Dp,
    val reach: Dp,
)

/** The strip above the navigation bar the handle always has, also where it lies over a page. */
internal val HANDLE_MIN_RESERVE = 24.dp

/**
 * With gesture navigation the system's strip passes taps on, so the handle may use it and the page
 * loses little height. Three system buttons keep their taps ([tappableBottom] is not zero), so there
 * the handle needs all its room above them.
 */
internal fun dockHandleRoom(
    navigationBarBottom: Dp,
    tappableBottom: Dp,
): DockHandleRoom {
    val reach = if (tappableBottom > 0.dp) 0.dp else navigationBarBottom.coerceIn(0.dp, DOCK_TOUCH_SIZE - HANDLE_MIN_RESERVE)
    return DockHandleRoom(reserve = DOCK_TOUCH_SIZE - reach, reach = reach)
}

@Composable
internal fun rememberDockHandleRoom(): DockHandleRoom {
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tappableBottom = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
    return remember(navigationBarBottom, tappableBottom) { dockHandleRoom(navigationBarBottom, tappableBottom) }
}
