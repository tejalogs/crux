package org.crux.ui.screen.home

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import org.crux.data.model.tab.UiTimelineTabItem
import org.crux.ui.common.isAnswered
import org.crux.ui.screen.rss.NativeRssTabTarget
import org.crux.ui.screen.rss.nativeRssTabTargetForId
import org.crux.widget.widgetTapFrom

/** A tab of Home that something outside asks for, by what it is: tabs can be moved, renamed and removed. */
internal sealed interface HomeTabWish {
    fun isMetBy(tabId: String): Boolean

    /** The tab with all feeds, which opens on the day's picks. */
    data object Digest : HomeTabWish {
        override fun isMetBy(tabId: String): Boolean = nativeRssTabTargetForId(tabId) == NativeRssTabTarget.AllFeeds
    }

    /** The tab of one site. */
    data class Site(
        val site: LiveWebSite,
    ) : HomeTabWish {
        override fun isMetBy(tabId: String): Boolean = liveWebSiteForTabId(tabId) == site
    }
}

/** Carries what a widget asks for to the tabs of Home, which are drawn elsewhere and may not be there yet. */
@Stable
internal class HomeTabRequests(
    isHeld: Boolean = false,
) {
    /**
     * Crux was started by a tap on a widget that is not answered yet. Home stays empty until it is: the tab left last
     * may be a site, and that would begin to load although the person asked for something else.
     */
    var isHeld by mutableStateOf(isHeld)
        private set

    var wanted: HomeTabWish? by mutableStateOf(null)
        private set

    /** The list with all feeds should show the day's picks, whatever it showed before. */
    var isDigestAsked by mutableStateOf(false)
        private set

    fun ask(wish: HomeTabWish) {
        wanted = wish
    }

    fun askDigestView() {
        isDigestAsked = true
    }

    /** What was tapped is open above Home, which is let go once the person comes back to it. */
    var waitsForReturn by mutableStateOf(false)
        private set

    fun release() {
        isHeld = false
        waitsForReturn = false
    }

    /** For when Home has nothing to show but a site: also behind a sheet, or on its way out, it would begin to load. */
    fun releaseOnReturn() {
        if (isHeld) waitsForReturn = true
    }

    fun tabShown() {
        wanted = null
    }

    fun digestShown() {
        isDigestAsked = false
    }
}

internal val LocalHomeTabRequests = staticCompositionLocalOf<HomeTabRequests?> { null }

/** Call once setup is over: during it another intent can take the place of the tap that started Crux. */
@Composable
internal fun rememberHomeTabRequests(): HomeTabRequests {
    val activity = LocalActivity.current
    return remember(activity) {
        val start = activity?.intent?.takeUnless { it.isAnswered }
        HomeTabRequests(isHeld = widgetTapFrom(start) != null)
    }
}

/** Lets Home go when it is on top again, see [HomeTabRequests.releaseOnReturn]. */
@Composable
internal fun ReleaseOnReturn(
    requests: HomeTabRequests,
    isHomeOnTop: Boolean,
) {
    // Read here and not in the effect, which may run only after the tap was answered and would know an older top.
    val waits = requests.waitsForReturn
    LaunchedEffect(requests, waits, isHomeOnTop) { if (waits && isHomeOnTop) requests.release() }
}

/**
 * Brings [pager] to the tab that was asked for. Call it before the pager is drawn: it moves at once and not in an
 * effect, or the tab left last would be drawn for a moment, and a site begins to load when it is.
 */
@Composable
internal fun FollowTabRequests(
    requests: HomeTabRequests?,
    pager: PagerState,
    tabs: List<UiTimelineTabItem>,
) = FollowTabRequests(requests, tabs, pager) { index -> if (index != pager.currentPage) pager.requestScrollToPage(index) }

/** The same where the tabs stand side by side: brings the one that was asked for to the start of [row]. */
@Composable
internal fun FollowTabRequests(
    requests: HomeTabRequests?,
    row: LazyListState,
    tabs: List<UiTimelineTabItem>,
) = FollowTabRequests(requests, tabs, row) { index -> row.requestScrollToItem(index) }

@Composable
private fun FollowTabRequests(
    requests: HomeTabRequests?,
    tabs: List<UiTimelineTabItem>,
    place: Any,
    moveTo: (Int) -> Unit,
) {
    val wish = requests?.wanted ?: return
    remember(wish, place, tabs) { tabs.indexOfFirst { wish.isMetBy(it.id) }.also { if (it >= 0) moveTo(it) } }
    LaunchedEffect(requests, wish) { requests.tabShown() }
}

/**
 * Switches the home pager to [index]. The slide animation composes every page it passes, which
 * would briefly wake a live site's WebView (its renderer and network) on the way, so it jumps
 * whenever a live web tab is at either end or in between, and slides only between other feeds.
 */
internal suspend fun PagerState.switchToTab(
    tabs: List<UiTimelineTabItem>,
    index: Int,
) {
    if (shouldJumpBetweenTabs(currentPage, index) { tabs.getOrNull(it)?.liveWebSite() != null }) {
        scrollToPage(index)
    } else {
        animateScrollToPage(index)
    }
}

/** True when moving from page [from] to [to] would show or pass a live web tab. */
internal fun shouldJumpBetweenTabs(
    from: Int,
    to: Int,
    isLiveWebTab: (Int) -> Boolean,
): Boolean = (minOf(from, to)..maxOf(from, to)).any(isLiveWebTab)
