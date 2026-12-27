package org.crux.ui.screen.home

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.crux.common.SafeLog
import org.crux.data.model.tab.allRssTabItem
import org.crux.rss.RssArticle
import org.crux.rss.RssRepository
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.rss.DigestDayStore
import org.crux.ui.screen.rss.noteOpened
import org.crux.ui.screen.rss.readerRouteFor
import org.crux.widget.WidgetTap

/** The moves that a tap on a widget can lead to; Home makes them. */
internal interface HomeMoves {
    /** Everything that is open, Home first. */
    val openRoutes: List<Route>

    fun goHome()

    fun navigate(route: Route)

    /** Opens [route] over everything that is open, also a place of the side panel, which would close some of it. */
    fun openOnTop(route: Route)
}

/** Opens what was tapped on a widget, the way a tap in the app does. */
internal class WidgetTapOpener(
    private val context: Context,
    private val scope: CoroutineScope,
    private val moves: HomeMoves,
    private val requests: HomeTabRequests,
    private val homeTabIds: suspend () -> List<String>,
    private val feeds: () -> RssRepository = { RssRepository.get(context) },
) {
    fun open(tap: WidgetTap) {
        scope.launch {
            try {
                when (tap) {
                    WidgetTap.Digest -> openDigest()
                    is WidgetTap.Story -> openStory(tap.articleId)
                    is WidgetTap.Site -> openSite(tap.site)
                    WidgetTap.ReadingList -> openReadingList()
                    WidgetTap.Write -> openComposer()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                // Home is still there, which is the next best place.
                Log.w(TAG, "The place a widget asked for did not open: ${SafeLog.describe(e)}")
            } finally {
                letHomeGo()
            }
        }
    }

    private suspend fun openDigest() {
        requests.askDigestView()
        if (hasDigestTab() && canCloseWhatIsOpen()) {
            moves.goHome()
            requests.ask(HomeTabWish.Digest)
        } else {
            moves.navigate(Route.Timeline(allRssTabItem()))
        }
    }

    private suspend fun openStory(id: String) {
        val story = feeds().articleById(id) ?: return openDigest()
        standOnTheDigest()
        noteTap(story)
        val route = readerRouteFor(story)
        if (route != null) {
            moves.navigate(route)
        } else {
            // The person comes back from the browser to this and not to a site.
            if (requests.isHeld && !hasDigestTab()) openDigest()
            openInSystemBrowser(context, story.link)
        }
    }

    /** The site's tab, as a tap on that tab opens it: the page, its pause and all else happen there. */
    private suspend fun openSite(site: LiveWebSite) {
        val wish = HomeTabWish.Site(site)
        when {
            // The tab was taken away since the widget was drawn, so the site is not wanted any more.
            homeTabIds().none(wish::isMetBy) -> openDigest()
            canCloseWhatIsOpen() -> {
                moves.goHome()
                requests.ask(wish)
            }
            else -> moves.openOnTop(CruxPlatform.forSite(site).route)
        }
    }

    private suspend fun openReadingList() {
        standOnTheDigest()
        if (canCloseWhatIsOpen()) moves.navigate(Route.ReadingList) else moves.openOnTop(Route.ReadingList)
    }

    private suspend fun openComposer() {
        standOnTheDigest()
        moves.navigate(Route.CruxCompose())
    }

    /** When this tap started Crux, Back leads to the feeds and not to the tab left last, which may be a site. */
    private suspend fun standOnTheDigest() {
        if (requests.isHeld && hasDigestTab()) requests.ask(HomeTabWish.Digest)
    }

    /** Without a feeds tab Home could only show the site left last, so it waits below what was opened. */
    private fun letHomeGo() {
        val top = moves.openRoutes.lastOrNull()
        if (requests.wanted != null || top == null || top == Route.Home) requests.release() else requests.releaseOnReturn()
    }

    private fun canCloseWhatIsOpen(): Boolean = moves.openRoutes.all { it.canBeClosedUnasked() }

    /** Choosing one of the day's picks means that they were looked at, here as in the list. */
    private fun noteTap(story: RssArticle) {
        val days = DigestDayStore(context)
        days.load()?.takeIf { day -> day.picks.any { it.articleId == story.id } }?.let(days::rememberShown)
        scope.launch { feeds().noteOpened(story.id) }
    }

    private suspend fun hasDigestTab(): Boolean = homeTabIds().any(HomeTabWish.Digest::isMetBy)

    private companion object {
        const val TAG = "WidgetTapOpener"
    }
}

/**
 * Screens that can make way for the Digest: they hold nothing that was typed and open again as they were. Over any
 * other, such as a post being written or a site's own page, the Digest opens on top and Back leads to it again.
 */
internal fun Route.canBeClosedUnasked(): Boolean =
    when (this) {
        is Route.Home, is Route.Timeline, is Route.ReadingList, is Route.Rss.Detail, is Route.Rss.Timeline, is Route.Rss.Sources -> true
        else -> false
    }
