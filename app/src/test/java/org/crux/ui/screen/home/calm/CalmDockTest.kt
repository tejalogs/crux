package org.crux.ui.screen.home.calm

import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import org.crux.ui.component.BottomBarAccessory
import org.crux.ui.component.LocalBottomBarAccessory
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.screen.home.LiveWebPages
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.LiveWebTab
import org.crux.ui.screen.home.LocalLiveWebPages
import org.crux.ui.screen.home.SiteExits
import org.crux.ui.theme.CruxTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.time.LocalTime

private const val REEL = "https://www.instagram.com/reel/DAbc123/"
private const val MINUTES_PER_DAY = 24 * 60
private val DOCK_ROOM = 120.dp

/** A stop never leaves the person without the way to the other tabs: the dock on the real site tab. */
class CalmDockTest : ScreenPictureTest() {
    private val calm get() = CalmSettingsStore.get(rule.activity)
    private val dock = BottomBarAccessory()
    private var isInView by mutableStateOf(true)

    @Before
    fun openAReelWithEveryRuleOff() {
        AppLock.markUnlockedWithoutPrompt()
        listOf("https://www.instagram.com/", "https://instagram.com/").forEach {
            CookieManager.getInstance().setCookie(it, "sessionid=made-up")
        }
        calm.update { it.off() }
        rule.setContent {
            CompositionLocalProvider(LocalLiveWebPages provides LiveWebPages(), LocalBottomBarAccessory provides dock) {
                CruxTheme(darkTheme = false, dynamicColor = false) {
                    LiveWebTab(
                        site = LiveWebSite.Instagram,
                        isCurrentlyVisible = isInView,
                        contentPadding = PaddingValues(0.dp),
                        exits = SiteExits(leave = { false }, openRoute = {}),
                        dockRoom = DOCK_ROOM,
                    )
                }
            }
        }
        rule.waitForIdle()
        goTo(REEL)
        assertFalse("the dock steps aside for a Reel", dock.liveDockShown)
    }

    @Test
    fun aStopOverAReelBringsTheDockBack() {
        nightFalls()
        assertTrue(dock.liveDockShown)
    }

    @Test
    fun theDockStepsAsideAgainForTheNextReelAfterGoingOn() {
        nightFalls()
        rule.runOnIdle { calm.update { it.off() } }
        letPass()
        goTo("https://www.instagram.com/reel/DAbc124/")
        assertFalse(dock.liveDockShown)
    }

    @Test
    fun theDockIsStillThereWhenTheTabComesBackToItsStop() {
        nightFalls()
        isInView = false
        letPass()
        isInView = true
        letPass()
        rule.onAllNodesWithText("Not now").assertCountEquals(1)
        assertTrue(dock.liveDockShown)
    }

    @Test
    fun aStopOverAReelKeepsClearOfTheDock() {
        nightFalls()
        val dockTop = rule.onRoot().getUnclippedBoundsInRoot().bottom - DOCK_ROOM
        listOf("Not now", "Open for 15 minutes", "Go to messages", "Change or turn off").forEach {
            assertTrue(it, rule.onNodeWithText(it).getUnclippedBoundsInRoot().bottom <= dockTop)
        }
    }

    /** A quiet night from an hour ago to an hour from now, whenever the test runs. */
    private fun nightFalls() {
        val now = LocalTime.now().toSecondOfDay() / 60
        val (start, end) = listOf(now - 60, now + 60).map { it.mod(MINUTES_PER_DAY) }
        rule.runOnIdle { calm.update { it.copy(nightPause = true, nightStartMinute = start, nightEndMinute = end) } }
        letPass()
        rule.onAllNodesWithText("Not now").assertCountEquals(1)
    }

    private fun letPass() {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    /** The site goes on to [url] without a load of its own. */
    private fun goTo(url: String) {
        val page = rule.runOnIdle { rule.activity.window.decorView.webViews().first() }
        rule.runOnIdle { shadowOf(page).webViewClient.doUpdateVisitedHistory(page, url, false) }
        rule.waitForIdle()
    }

    private fun View.webViews(): List<WebView> =
        when (this) {
            is WebView -> listOf(this)
            is ViewGroup -> children.toList().flatMap { it.webViews() }
            else -> emptyList()
        }
}
