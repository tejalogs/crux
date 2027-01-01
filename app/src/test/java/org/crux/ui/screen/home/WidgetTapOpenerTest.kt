package org.crux.ui.screen.home

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.crux.data.model.tab.allRssTabItem
import org.crux.data.model.tab.platformTabs
import org.crux.rss.OfferedStories
import org.crux.rss.RssDatabase
import org.crux.rss.RssFeedDisplayMode
import org.crux.rss.RssRepository
import org.crux.rss.RssSignalType
import org.crux.rss.shownOn
import org.crux.ui.route.Route
import org.crux.widget.WidgetTap
import org.crux.widget.pickDay
import org.crux.widget.storeStories
import org.crux.widget.today
import org.crux.widget.withDb
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WidgetTapOpenerTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: RssDatabase
    private lateinit var feeds: RssRepository
    private val feedsTab = allRssTabItem().id

    private class Moves(
        var routes: List<Route> = listOf(Route.Home),
    ) : HomeMoves {
        override val openRoutes get() = routes

        override fun goHome() {
            routes = listOf(Route.Home)
        }

        override fun navigate(route: Route) {
            routes = routes + route
        }

        override fun openOnTop(route: Route) {
            onTop = route
            navigate(route)
        }

        var onTop: Route? = null
    }

    @Before
    fun setUp() {
        storeStories(context, "a", "b")
        pickDay(context, "a", "b")
        db = RssDatabase(context)
        feeds = RssRepository(appContext = context, db = db, fetchFeed = { _, _, _ -> error("a tap fetches nothing") })
    }

    @After
    fun tearDown() = db.close()

    private fun tap(
        tap: WidgetTap,
        moves: Moves = Moves(),
        requests: HomeTabRequests = HomeTabRequests(),
        tabs: List<String> = listOf("web.x:x", feedsTab, "web.reddit:reddit"),
    ): Moves {
        runBlocking {
            val work = Job()
            WidgetTapOpener(context, kotlinx.coroutines.CoroutineScope(coroutineContext + work), moves, requests, { tabs }, { feeds }).open(tap)
            withTimeout(20_000) { while (work.children.any { it.isActive }) kotlinx.coroutines.delay(10) }
        }
        return moves
    }

    @Test
    fun `a story opens in the reader and counts like a tap in the list`() {
        val moves = tap(WidgetTap.Story("a"))
        assertEquals("https://example.org/a", (moves.routes.last() as Route.Rss.Detail).url)
        runBlocking {
            assertTrue(feeds.articleById("a")!!.isRead)
            assertFalse(feeds.articleById("b")!!.isRead)
            assertEquals(listOf("a" to RssSignalType.OPENED), feeds.signals.first().map { it.articleId to it.type })
        }
        assertEquals("the picks were looked at", setOf("a", "b"), OfferedStories(context).load().shownOn(today))
    }

    @Test
    fun `an unknown story leads to the digest and marks nothing`() {
        val requests = HomeTabRequests()
        val moves = tap(WidgetTap.Story("https://example.org/not-stored"), requests = requests)
        assertEquals(listOf<Route>(Route.Home), moves.routes)
        assertEquals(HomeTabWish.Digest, requests.wanted)
        assertTrue(requests.isDigestAsked)
        assertTrue(OfferedStories(context).load().isEmpty())
        assertTrue(runBlocking { feeds.signals.first() }.isEmpty())
    }

    @Test
    fun `a feed that opens in the browser does so from here too`() {
        withDb(context) { it.upsertFeed(url = "https://example.org/feed.xml", title = "Field Notes", displayMode = RssFeedDisplayMode.OPEN_IN_BROWSER) }
        val moves = tap(WidgetTap.Story("a"))
        assertEquals(listOf<Route>(Route.Home), moves.routes)
        val opened = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("https://example.org/a", opened.dataString)
    }

    @Test
    fun `the digest closes what can be opened again`() {
        val requests = HomeTabRequests()
        val moves = tap(WidgetTap.Digest, Moves(listOf(Route.Home, Route.Rss.Detail(url = "https://example.org/b"))), requests)
        assertEquals(listOf<Route>(Route.Home), moves.routes)
        assertEquals(HomeTabWish.Digest, requests.wanted)
    }

    @Test
    fun `it never throws away a post being written`() {
        val requests = HomeTabRequests()
        val moves = tap(WidgetTap.Digest, Moves(listOf(Route.Home, Route.CruxCompose())), requests)
        assertEquals(Route.CruxCompose(), moves.routes[1])
        assertEquals(feedsTab, (moves.routes.last() as Route.Timeline).tabItem.id)
        assertNull(requests.wanted)
    }

    @Test
    fun `without a feeds tab the digest has a page of its own`() {
        val moves = tap(WidgetTap.Digest, tabs = listOf("live.x:all"))
        assertEquals(feedsTab, (moves.routes.last() as Route.Timeline).tabItem.id)
    }

    @Test
    fun `when a story started Crux, Home waits and then stands on the feeds`() {
        val requests = HomeTabRequests(isHeld = true)
        tap(WidgetTap.Story("a"), requests = requests)
        assertFalse(requests.isHeld)
        assertEquals(HomeTabWish.Digest, requests.wanted)
        val running = HomeTabRequests()
        tap(WidgetTap.Story("b"), requests = running)
        assertNull("an app that is open stays where it was", running.wanted)
    }

    @Test
    fun `without a feeds tab Home waits below what was opened`() {
        listOf(WidgetTap.Story("a"), WidgetTap.ReadingList, WidgetTap.Write, WidgetTap.Digest).forEach { tap ->
            val requests = HomeTabRequests(isHeld = true)
            tap(tap, requests = requests, tabs = listOf("web.x:x"))
            assertTrue("$tap", requests.isHeld && requests.waitsForReturn)
            requests.release()
            assertFalse(requests.isHeld || requests.waitsForReturn)
        }
        val site = HomeTabRequests(isHeld = true)
        tap(WidgetTap.Site(LiveWebSite.X), requests = site, tabs = listOf("web.x:x"))
        assertFalse("the tab itself was tapped", site.isHeld)
        val running = HomeTabRequests()
        tap(WidgetTap.Write, requests = running, tabs = listOf("web.x:x"))
        assertFalse("an app that is open stays as it is", running.isHeld || running.waitsForReturn)
    }

    @Test
    fun `without a feeds tab the browser leads back to the digest`() {
        withDb(context) { it.upsertFeed(url = "https://example.org/feed.xml", title = "Field Notes", displayMode = RssFeedDisplayMode.OPEN_IN_BROWSER) }
        val requests = HomeTabRequests(isHeld = true)
        val moves = tap(WidgetTap.Story("a"), requests = requests, tabs = listOf("web.x:x"))
        assertEquals(feedsTab, (moves.routes.last() as Route.Timeline).tabItem.id)
        assertTrue(requests.waitsForReturn)
        assertEquals(Intent.ACTION_VIEW, shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.action)
    }

    @Test
    fun `Home is let go also when something goes wrong`() {
        val requests = HomeTabRequests(isHeld = true)
        db.close()
        feeds = RssRepository(appContext = context, db = db, fetchFeed = { _, _, _ -> error("unused") })
        runBlocking {
            val work = Job()
            WidgetTapOpener(context, kotlinx.coroutines.CoroutineScope(coroutineContext + work), Moves(), requests, { error("no tabs") }, { feeds }).open(WidgetTap.Digest)
            withTimeout(20_000) { while (work.children.any { it.isActive }) kotlinx.coroutines.delay(10) }
        }
        assertFalse(requests.isHeld)
    }

    @Test
    fun `a site opens as its own tab`() {
        val requests = HomeTabRequests(isHeld = true)
        val moves = tap(WidgetTap.Site(LiveWebSite.Reddit), Moves(listOf(Route.Home, Route.ReadingList)), requests)
        assertEquals("not on a page beside it", listOf<Route>(Route.Home), moves.routes)
        assertEquals(HomeTabWish.Site(LiveWebSite.Reddit), requests.wanted)
        assertFalse(requests.isHeld)
        assertFalse(requests.isDigestAsked)
    }

    @Test
    fun `a site whose tab was taken away is not opened`() {
        val requests = HomeTabRequests()
        val moves = tap(WidgetTap.Site(LiveWebSite.LinkedIn), requests = requests)
        assertEquals(listOf<Route>(Route.Home), moves.routes)
        assertEquals(HomeTabWish.Digest, requests.wanted)
    }

    @Test
    fun `over a post being written a site and the reading list open on top`() {
        val writing = listOf(Route.Home, Route.ReadingList, Route.CruxCompose())
        val requests = HomeTabRequests()
        val site = tap(WidgetTap.Site(LiveWebSite.X), Moves(writing), requests)
        assertEquals(writing + Route.LiveWeb("X"), site.routes)
        assertEquals("the side panel's way would close the post", Route.LiveWeb("X"), site.onTop)
        assertNull(requests.wanted)
        assertEquals(Route.ReadingList, tap(WidgetTap.ReadingList, Moves(writing)).onTop)
    }

    @Test
    fun `the reading list and writing open, and Back does not lead to the site left last`() {
        listOf(WidgetTap.ReadingList to Route.ReadingList, WidgetTap.Write to Route.CruxCompose()).forEach { (tap, route) ->
            val requests = HomeTabRequests(isHeld = true)
            assertEquals(listOf(Route.Home, route), tap(tap, requests = requests).routes)
            assertEquals(HomeTabWish.Digest, requests.wanted)
            val running = HomeTabRequests()
            tap(tap, requests = running)
            assertNull("an app that is open stays where it was", running.wanted)
        }
    }

    @Test
    fun `each site is met by its own tab only`() {
        val ids = platformTabs().map { it.tab.id }
        LiveWebSite.entries.forEach { site -> assertEquals(site.name, 1, ids.count(HomeTabWish.Site(site)::isMetBy)) }
        assertTrue("an older install", HomeTabWish.Site(LiveWebSite.Instagram).isMetBy("common.home:abc@instagram.com"))
        assertFalse(HomeTabWish.Site(LiveWebSite.X).isMetBy(feedsTab))
    }

    @Test
    fun `only the tab with all feeds holds the digest`() {
        assertTrue(HomeTabWish.Digest.isMetBy(feedsTab))
        assertFalse(HomeTabWish.Digest.isMetBy("rss.feed:https://example.org/feed.xml"))
        assertFalse(HomeTabWish.Digest.isMetBy("live.x:all"))
    }
}
