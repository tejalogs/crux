package org.crux.ui.screen.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.crux.data.model.tab.platformTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A site begins to load when its tab is drawn, so no other tab may be drawn on the way to the one asked for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w800dp-h600dp")
class HomeTabRequestsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val tabs = platformTabs().map { it.tab }
    private val drawn = mutableListOf<LiveWebSite?>()
    private val requests = HomeTabRequests()

    private fun showPager() =
        rule.setContent {
            val pager = rememberPagerState(initialPage = 1) { tabs.size }
            FollowTabRequests(requests, pager, tabs)
            HorizontalPager(state = pager) { page ->
                drawn += tabs[page].liveWebSite()
                Box(Modifier.fillMaxSize())
            }
        }

    @Test
    fun `at the start only the tab that was asked for is drawn`() {
        requests.ask(HomeTabWish.Site(LiveWebSite.Reddit))
        showPager()
        rule.waitForIdle()
        assertEquals(setOf<LiveWebSite?>(LiveWebSite.Reddit), drawn.toSet())
        assertNull("answered once", requests.wanted)
    }

    @Test
    fun `while Crux is open it goes straight there`() {
        showPager()
        rule.waitForIdle()
        assertEquals(setOf<LiveWebSite?>(LiveWebSite.X), drawn.toSet())
        rule.runOnUiThread { requests.ask(HomeTabWish.Site(LiveWebSite.Mastodon)) }
        rule.waitForIdle()
        assertEquals("passing none in between", setOf<LiveWebSite?>(LiveWebSite.X, LiveWebSite.Mastodon), drawn.toSet())
    }

    @Test
    fun `where the tabs stand side by side it comes into view`() {
        requests.ask(HomeTabWish.Site(LiveWebSite.Reddit))
        rule.setContent {
            val row = rememberLazyListState()
            FollowTabRequests(requests, row, tabs)
            LazyRow(state = row) {
                items(tabs) { tab ->
                    drawn += tab.liveWebSite()
                    Box(Modifier.width(360.dp).fillMaxHeight())
                }
            }
        }
        rule.waitForIdle()
        assertTrue(LiveWebSite.Reddit in drawn)
        assertFalse("X stands at the other end", LiveWebSite.X in drawn)
        assertNull(requests.wanted)
    }
}
