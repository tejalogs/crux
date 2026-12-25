package org.crux.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.crux.R
import org.crux.data.model.tab.UiTimelineTabItem
import org.crux.ui.component.BottomBarAccessory
import org.crux.ui.component.LocalBottomBarAccessory
import org.crux.ui.component.TabIcon
import org.crux.ui.component.Text as CruxText

/**
 * Material 3 Expressive tab strip for the home timeline: each tab is a ToggleButton whose
 * shape morphs from a pill to a rounded square when selected. Purely presentational —
 * selection state and navigation stay with the caller's pager.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveHomeTabStrip(
    tabs: List<UiTimelineTabItem>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedLabelOnly: Boolean = false,
    iconOnly: Boolean = false,
    uncheckedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    trailing: (@Composable () -> Unit)? = null,
    unreadFor: (UiTimelineTabItem) -> Int = rememberDockUnreadFor(),
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (trailing == null && fitsWithoutScrolling(iconOnly, tabs.size, maxWidth)) {
            // Few enough pills to share the width equally, so none can end up behind a neighbouring button.
            Row(modifier = Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { index, tab ->
                    HomeTabPill(
                        tab = tab,
                        isSelected = index == selectedTabIndex,
                        showLabel = false,
                        uncheckedContainerColor = uncheckedContainerColor,
                        onClick = { onTabSelected(index) },
                        modifier = Modifier.weight(1f),
                        horizontalPadding = 2.dp,
                        minWidth = 0.dp,
                        unread = unreadFor(tab),
                    )
                }
            }
        } else {
            ScrollingTabPills(
                tabs = tabs,
                selectedTabIndex = selectedTabIndex,
                onTabSelected = onTabSelected,
                selectedLabelOnly = selectedLabelOnly,
                iconOnly = iconOnly,
                uncheckedContainerColor = uncheckedContainerColor,
                width = maxWidth,
                trailing = trailing,
                unreadFor = unreadFor,
            )
        }
    }
}

/** More pills than fit: the strip scrolls, fades out where it goes on, and keeps the selected pill in its middle. */
@Composable
private fun ScrollingTabPills(
    tabs: List<UiTimelineTabItem>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    selectedLabelOnly: Boolean,
    iconOnly: Boolean,
    uncheckedContainerColor: Color,
    width: Dp,
    trailing: (@Composable () -> Unit)?,
    unreadFor: (UiTimelineTabItem) -> Int,
) {
    val listState = rememberLazyListState()
    // The width too: when a site brings its own button along, the strip next to it gets narrower.
    LaunchedEffect(selectedTabIndex, iconOnly, tabs.size, width) {
        if (iconOnly) {
            listState.showPill(selectedTabIndex, tabs.size, width)
        } else {
            listState.bringToMiddle(selectedTabIndex)
        }
    }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth().selectableGroup().fadingEdges(listState),
        contentPadding = PaddingValues(horizontal = if (iconOnly) 0.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (iconOnly) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
            val isSelected = index == selectedTabIndex
            HomeTabPill(
                modifier = if (iconOnly) Modifier.width(scrollingPillWidth(width)) else Modifier,
                tab = tab,
                isSelected = isSelected,
                showLabel = !iconOnly && (isSelected || (!selectedLabelOnly && tabs.size <= COMPACT_LABEL_THRESHOLD)),
                uncheckedContainerColor = uncheckedContainerColor,
                onClick = { onTabSelected(index) },
                horizontalPadding = if (iconOnly) 2.dp else 12.dp,
                minWidth = MIN_PILL_WIDTH,
                unread = unreadFor(tab),
            )
        }
        if (trailing != null) {
            item(key = "trailing") {
                trailing()
            }
        }
    }
}

/** The same for a strip of equal pills, which also knows where to stop so that one is cut in half ([pillsScrolledPast]). */
private suspend fun LazyListState.showPill(
    index: Int,
    count: Int,
    width: Dp,
) {
    withFrameNanos { }
    val pill = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return
    val past = pillsScrolledPast(index, count, inSight = width / scrollingPillWidth(width))
    animateScrollToItem(index = past.toInt(), scrollOffset = ((past - past.toInt()) * pill).roundToInt())
}

/**
 * Scrolls until [index] is in the middle, or as near to it as the ends allow, so the tabs on both
 * sides of the selected one stay one tap away.
 */
private suspend fun LazyListState.bringToMiddle(index: Int) {
    // The pill that was just selected may have grown by its label; measure it first.
    withFrameNanos { }
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    val pill = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val middle = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    animateScrollBy((pill.offset + pill.size / 2 - middle).toFloat())
}

private val FADING_EDGE = 16.dp

/** Lets the strip fade out on a side where more pills follow, so a cut-off row never looks like the whole one. */
private fun Modifier.fadingEdges(state: LazyListState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val leftToRight = layoutDirection == LayoutDirection.Ltr
            val edge = Size(FADING_EDGE.toPx(), size.height)
            if (if (leftToRight) state.canScrollBackward else state.canScrollForward) {
                val fade = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = edge.width)
                drawRect(fade, size = edge, blendMode = BlendMode.DstIn)
            }
            if (if (leftToRight) state.canScrollForward else state.canScrollBackward) {
                val start = size.width - edge.width
                val fade = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = start, endX = size.width)
                drawRect(fade, topLeft = Offset(start, 0f), size = edge, blendMode = BlendMode.DstIn)
            }
        }

/** The most pills that share the dock width equally; beyond this, or when they would get too narrow, the strip scrolls. */
internal const val MAX_EQUAL_WIDTH_PILLS = 7

/** Narrower than this and a finger takes the neighbour as well. */
private val MIN_PILL_WIDTH = DOCK_TOUCH_SIZE

internal fun fitsWithoutScrolling(
    iconOnly: Boolean,
    tabCount: Int,
    width: Dp = Dp.Infinity,
): Boolean = iconOnly && tabCount in 1..MAX_EQUAL_WIDTH_PILLS && width >= MIN_PILL_WIDTH * tabCount

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeTabPill(
    tab: UiTimelineTabItem,
    isSelected: Boolean,
    showLabel: Boolean,
    uncheckedContainerColor: Color,
    onClick: () -> Unit,
    horizontalPadding: Dp,
    minWidth: Dp,
    modifier: Modifier = Modifier,
    unread: Int = 0,
) {
    ToggleButton(
        checked = isSelected,
        onCheckedChange = { onClick() },
        // Drawn 44 dp high; the button itself adds what a finger needs around that.
        modifier =
            modifier
                .defaultMinSize(minWidth = minWidth, minHeight = 44.dp)
                .semantics {
                    role = Role.Tab
                    selected = isSelected
                },
        colors =
            ToggleButtonDefaults.colors(
                containerColor = uncheckedContainerColor,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
    ) {
        val badgeLabel = unreadBadgeLabel(unread)
        if (badgeLabel == null) {
            TabIcon(tabItem = tab, size = 18.dp, color = LocalContentColor.current)
        } else {
            val unreadDescription = pluralStringResource(R.plurals.home_tab_unread_count, unread, unread)
            BadgedBox(
                badge = {
                    // A quiet color, not the usual red: it is news, not an alarm.
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = unreadDescription },
                    ) {
                        Text(text = badgeLabel)
                    }
                },
            ) {
                TabIcon(tabItem = tab, size = 18.dp, color = LocalContentColor.current)
            }
        }
        if (showLabel) {
            CruxText(
                text = tab.title,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/**
 * Material 3 Expressive filter chip strip for topic strings (e.g. in the Daily Brief).
 * Sibling to [ExpressiveHomeTabStrip], using ToggleButton for shape morphing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTopicFilterChipStrip(
    topics: List<String>,
    selectedTopic: String?,
    onTopicSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
    allLabel: String = "All",
) {
    val listState = rememberLazyListState()
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all_topics") {
            val isSelected = selectedTopic == null
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onTopicSelected(null) },
                colors =
                    ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Text(
                    text = allLabel,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                )
            }
        }
        items(topics.size, key = { topics[it] }) { index ->
            val topic = topics[index]
            val isSelected = selectedTopic.equals(topic, ignoreCase = true)
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onTopicSelected(if (isSelected) null else topic) },
                colors =
                    ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Text(
                    text = topic,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                )
            }
        }
    }
}

/**
 * Avatar framed in an expressive "cookie" shape, used as the home top bar's drawer button.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveAvatarFrame(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    content: @Composable () -> Unit,
) {
    val shape = MaterialShapes.Cookie9Sided.toShape()
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(modifier = Modifier.size(size - 8.dp).clip(shape)) {
                content()
            }
        }
    }
}

/**
 * Content of the expanded Home item in the bottom dock: [drawer avatar] [feed pills … actions].
 * Tapping the already-selected pill calls [onReselect] (scroll to top / refresh), matching the
 * old "tap Home again" behaviour. Purely presentational — every action is a caller callback.
 *
 * On a site's tab [onOpenSiteSheet] puts the site's shield last, with [siteAdCount] as its number.
 * Without it (no page is there to tell about) "Edit tabs" stays in that place.
 */
@Composable
internal fun ExpressiveHomeDockTabs(
    tabs: List<UiTimelineTabItem>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    onReselect: () -> Unit,
    onEditTabs: () -> Unit,
    drawerButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    loginButton: (@Composable () -> Unit)? = null,
    smartReplyAction: (() -> Unit)? = null,
    bookmarkAction: (() -> Unit)? = null,
    onOpenBookmarks: (() -> Unit)? = null,
    onCollapseDock: (() -> Unit)? = null,
    onOpenSiteSheet: (() -> Unit)? = null,
    siteAdCount: () -> Int = { 0 },
    unreadFor: (UiTimelineTabItem) -> Int = rememberDockUnreadFor(),
) {
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 20.dp.toPx() }
    val latestCollapse by rememberUpdatedState(onCollapseDock)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (onCollapseDock != null) {
                        Modifier.pointerInput(collapseThresholdPx) {
                            var dragged = 0f
                            detectVerticalDragGestures(
                                onDragStart = { dragged = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    dragged += dragAmount
                                    if (dragged > 0f) change.consume()
                                    if (dragged >= collapseThresholdPx) {
                                        dragged = 0f
                                        latestCollapse?.invoke()
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        drawerButton()
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            ExpressiveHomeTabStrip(
                tabs = tabs,
                selectedTabIndex = selectedTabIndex,
                onTabSelected = { index ->
                    if (index == selectedTabIndex) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        onReselect()
                    } else {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onTabSelected(index)
                    }
                },
                selectedLabelOnly = true,
                iconOnly = !dockShowsSelectedLabel(tabs.size, maxWidth, density.fontScale),
                uncheckedContainerColor = Color.Transparent,
                unreadFor = unreadFor,
            )
        }
        // Outside the scrolling strip so it stays reachable however many feeds there are.
        loginButton?.invoke()
        Box(
            modifier =
                Modifier
                    .padding(horizontal = 3.dp)
                    .width(1.dp)
                    .height(18.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        )
        DockActions(
            site = tabs.getOrNull(selectedTabIndex)?.liveWebSite(),
            onEditTabs = onEditTabs,
            onOpenSiteSheet = onOpenSiteSheet,
            siteAdCount = siteAdCount,
            smartReplyAction = smartReplyAction,
            bookmarkAction = bookmarkAction,
            onOpenBookmarks = onOpenBookmarks,
        )
    }
}

// Above this many tabs, unselected tabs collapse to icon-only so the strip stays scannable.
private const val COMPACT_LABEL_THRESHOLD = 4

/**
 * How a page the dock steps aside on is laid out. [Media] (Reels, Stories) keeps one WebView size
 * and a brought-back dock floats over it; [Messages] moves the page back above a brought-back
 * dock, so the site's reply field is never under it for as long as the thread is open.
 */
internal enum class DockImmersiveKind { Media, Messages }

/**
 * Pages where the dock steps aside: Instagram Reels, Stories and DMs, and X and LinkedIn messages.
 * Those sites draw their own bottom bar or reply field there, and a pinned dock would stack a
 * second bar under it and take height from the video. Other sites keep the dock. Paths are
 * matched per site, so a profile named chat, direct or shorts keeps the dock.
 */
internal fun dockImmersiveKind(url: String?): DockImmersiveKind? {
    val uri = url?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { java.net.URI(it) }.getOrNull() } ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "https" && scheme != "http") return null
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
    val path = uri.path.orEmpty()
    return when {
        host.isOnDomain("instagram.com") ->
            when {
                INSTAGRAM_DOCK_MESSAGES.containsMatchIn(path) -> DockImmersiveKind.Messages
                INSTAGRAM_DOCK_MEDIA.containsMatchIn(path) -> DockImmersiveKind.Media
                else -> null
            }
        host.isOnDomain("x.com") || host.isOnDomain("twitter.com") ->
            when {
                X_DOCK_MESSAGES.containsMatchIn(path) -> DockImmersiveKind.Messages
                X_DOCK_MEDIA.containsMatchIn(path) -> DockImmersiveKind.Media
                else -> null
            }
        host.isOnDomain("linkedin.com") ->
            DockImmersiveKind.Messages.takeIf { LINKEDIN_DOCK_MESSAGES.containsMatchIn(path) }
        host.isOnDomain("reddit.com") ->
            DockImmersiveKind.Messages.takeIf { host == "chat.reddit.com" || REDDIT_DOCK_MESSAGES.containsMatchIn(path) }
        else -> null
    }
}

/** True on a page where the dock steps aside ([dockImmersiveKind]). */
internal fun isDockImmersiveUrl(url: String?): Boolean = dockImmersiveKind(url) != null

private val INSTAGRAM_DOCK_MEDIA = Regex("^/(?:(?:reels?|stories)(?:/|$)|[^/]+/reel(?:/|$))", RegexOption.IGNORE_CASE)
private val INSTAGRAM_DOCK_MESSAGES = Regex("^/direct(?:/|$)", RegexOption.IGNORE_CASE)
private val X_DOCK_MESSAGES = Regex("^/(?:messages|i/chat|i/messages)(?:/|$)", RegexOption.IGNORE_CASE)
private val X_DOCK_MEDIA =
    Regex(
        "^/(?:(?:[^/]+|i(?:/web)?)/status/\\d+/(?:(?:photo|video)/\\d+|mediaviewer)|i/mediaviewer)(?:/|$)",
        RegexOption.IGNORE_CASE,
    )
private val LINKEDIN_DOCK_MESSAGES = Regex("^/messaging(?:/|$)", RegexOption.IGNORE_CASE)
private val REDDIT_DOCK_MESSAGES = Regex("^/chat(?:/|$)", RegexOption.IGNORE_CASE)

private fun String.isOnDomain(domain: String): Boolean = this == domain || endsWith(".$domain")

/**
 * The bottom padding of the visible live tab on a page the dock steps aside on ([kind]; null is
 * any other page, which keeps [scaffoldBottom]).
 *
 * - Hidden dock: the system navigation bar plus [handleReserve], the strip the reveal handle sits
 *   in, so the handle is below the page and never takes a tap meant for the site.
 * - Brought back on [DockImmersiveKind.Media]: the same, so the WebView keeps its size and the
 *   dock floats over the video.
 * - Brought back on [DockImmersiveKind.Messages]: [scaffoldBottom], so the reply field moves
 *   above the dock.
 */
internal fun liveTabBottomPadding(
    scaffoldBottom: Dp,
    navigationBarBottom: Dp,
    kind: DockImmersiveKind?,
    dockPeeked: Boolean,
    handleReserve: Dp,
): Dp =
    when {
        kind == null -> scaffoldBottom
        kind == DockImmersiveKind.Messages && dockPeeked -> scaffoldBottom
        else -> immersiveBaseBottomPadding(scaffoldBottom, navigationBarBottom) + handleReserve
    }

/** The bottom inset the page and the reveal handle share on an immersive page: never more than the scaffold's. */
internal fun immersiveBaseBottomPadding(
    scaffoldBottom: Dp,
    navigationBarBottom: Dp,
): Dp = minOf(scaffoldBottom, navigationBarBottom)

/**
 * Tells the home dock which page the visible live tab shows, so it can step aside on an
 * immersive page ([isDockImmersiveUrl]) and come back when the tab leaves it, is hidden or
 * goes away. Call it from the live tab with its own [owner] (its site) and current URL.
 *
 * Keyed on the URL: a new address disposes (clearing this owner's claim and any brought-back
 * dock) and then reports again, so the next Reel or Story hides the dock again.
 */
@Composable
internal fun LiveWebDockImmersiveReporter(
    owner: Any,
    isVisible: Boolean,
    url: String?,
) {
    val accessory = LocalBottomBarAccessory.current ?: return
    val immersiveUrl = url?.takeIf { isVisible && isDockImmersiveUrl(it) }
    DisposableEffect(accessory, owner, immersiveUrl) {
        reportImmersivePage(accessory, owner, immersiveUrl)
        onDispose { accessory.clearWebPage(owner) }
    }
}

/** The effect body of [LiveWebDockImmersiveReporter], kept plain so tests run the same sequence. */
internal fun reportImmersivePage(
    accessory: BottomBarAccessory,
    owner: Any,
    immersiveUrl: String?,
) {
    if (immersiveUrl != null) {
        accessory.reportWebPage(owner, immersiveUrl)
    } else {
        accessory.clearWebPage(owner)
    }
}

/**
 * A small handle shown where the dock was while it is hidden. A tap or an upward swipe brings the
 * dock back, so it is never out of reach.
 *
 * It takes [DockHandleRoom.reserve] above the navigation bar and lets a finger hit it a little lower
 * too, 48 dp in all. [overPage] is for a page that makes no room for it, where it lies over the
 * site's own bottom bar: there it stays low, so it never takes the button in the bar's middle.
 */
@Composable
internal fun ImmersiveDockHandle(
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    overPage: Boolean = true,
) {
    val label = stringResource(R.string.live_web_show_dock)
    val room = rememberDockHandleRoom()
    val reserve = if (overPage) HANDLE_MIN_RESERVE else room.reserve
    val density = LocalDensity.current
    val revealDistancePx = with(density) { IMMERSIVE_HANDLE_SWIPE_DISTANCE.toPx() }
    val latestOnReveal by rememberUpdatedState(onReveal)
    Box(
        modifier =
            modifier
                .reachingBelow(room.reach)
                .size(width = IMMERSIVE_HANDLE_TOUCH_WIDTH, height = reserve + room.reach)
                .pointerInput(revealDistancePx) {
                    var dragged = 0f
                    var revealed = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragged = 0f
                            revealed = false
                        },
                        onVerticalDrag = { change, dragAmount ->
                            dragged += dragAmount
                            if (dragged < 0f) change.consume()
                            // Once per swipe, however long it is.
                            if (!revealed && -dragged >= revealDistancePx) {
                                revealed = true
                                latestOnReveal()
                            }
                        },
                    )
                }.clickable(
                    interactionSource = null,
                    indication = ripple(bounded = false, radius = IMMERSIVE_HANDLE_PILL_WIDTH),
                    onClickLabel = label,
                    role = Role.Button,
                ) { latestOnReveal() }
                .semantics { contentDescription = label },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier =
                Modifier
                    // As far above the navigation bar everywhere, however much room there is.
                    .padding(top = reserve - (HANDLE_MIN_RESERVE + IMMERSIVE_HANDLE_PILL_HEIGHT) / 2)
                    .size(width = IMMERSIVE_HANDLE_PILL_WIDTH, height = IMMERSIVE_HANDLE_PILL_HEIGHT)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)),
        )
    }
}

/** Reports a height without the last [reach], which then lies below its own bottom edge and still takes taps. */
private fun Modifier.reachingBelow(reach: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, (placeable.height - reach.roundToPx()).coerceAtLeast(0)) { placeable.place(0, 0) }
    }

// Wide enough to find by thumb. On an immersive page the live tab reserves room below the page
// (liveTabBottomPadding), so the handle sits under the site's own bar and reply field, not on them.
private val IMMERSIVE_HANDLE_TOUCH_WIDTH = 72.dp
private val IMMERSIVE_HANDLE_PILL_WIDTH = 36.dp
private val IMMERSIVE_HANDLE_PILL_HEIGHT = 4.dp

// An upward swipe this long on the handle brings the dock back.
private val IMMERSIVE_HANDLE_SWIPE_DISTANCE = 16.dp
