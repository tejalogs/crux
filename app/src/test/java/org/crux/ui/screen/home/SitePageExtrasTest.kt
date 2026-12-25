package org.crux.ui.screen.home

import android.content.Context
import android.net.Uri
import android.webkit.PermissionRequest
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.component.BottomBarAccessory
import org.crux.ui.component.LocalBottomBarAccessory
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.crux.ui.route.Route
import org.crux.ui.screen.home.calm.CalmHold
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

private const val WARNING = "https://www.instagram.com/accounts/scraping_warning/"

/** A real site tab with everything Crux puts over its page: the pause, the sheet, notes and the step back. */
@Config(qualifiers = PICTURE_SMALL_PHONE)
class SitePageExtrasTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val accessory = BottomBarAccessory()
    private val over = SiteOverPage()
    private val opened = mutableListOf<Route>()
    private var left = 0

    @Before
    fun start() {
        AppLock.markUnlockedWithoutPrompt()
        forgetInstagramCare(context)
    }

    @After
    fun tidy() {
        forgetInstagramCare(context)
        ShowForNow.reset()
    }

    private fun text(
        id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun showTab(site: LiveWebSite) {
        val exits =
            SiteExits(
                leave = {
                    left++
                    true
                },
                openRoute = { opened += it },
            )
        rule.setContent {
            CompositionLocalProvider(LocalLiveWebPages provides LiveWebPages(), LocalBottomBarAccessory provides accessory) {
                CruxTheme(darkTheme = false, dynamicColor = false) {
                    LiveWebTab(site, isCurrentlyVisible = true, contentPadding = PaddingValues(), exits = exits, over = over)
                }
            }
        }
        rule.waitForIdle()
    }

    private val page: LiveWebPage get() = checkNotNull(over.page)

    /** Time passes for the phone and for what moves on the screen, second by second: a jump would be time away. */
    private fun letPass(seconds: Int) {
        repeat(seconds) {
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            rule.mainClock.advanceTimeBy(1_000)
        }
        rule.waitForIdle()
    }

    /** A dialog has a window of its own, which can be a moment behind. */
    private fun waitUntilShown(id: Int) {
        rule.waitUntil(timeoutMillis = 5_000) { runCatching { rule.onNodeWithText(text(id)).assertIsDisplayed() }.isSuccess }
    }

    private fun goOnToTheFeed(site: LiveWebSite) {
        letPass(seconds = 10)
        rule.onNodeWithText(text(R.string.calm_open_site, site.label)).performClick()
        rule.waitForIdle()
        assertEquals("the feed is open", CalmHold.None, over.hold)
    }

    @Test
    fun aFeedOpensBehindAPauseAndTheWayOutWorksAtOnce() {
        showTab(LiveWebSite.Reddit)
        assertEquals("the page waits quietly", CalmHold.Quiet, over.hold)
        rule.onNodeWithText(text(R.string.calm_not_now)).assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test
    fun theRulesAreOneTapAwayFromThePause() {
        showTab(LiveWebSite.Reddit)
        letPass(seconds = 1)
        rule.onNodeWithText(text(R.string.calm_change)).performClick()
        assertEquals(listOf<Route>(Route.Settings.Calm), opened)
    }

    @Test
    fun thePageIsBuiltAgainOnceWhenTheSheetCloses() {
        showTab(LiveWebSite.Reddit)
        assertNotNull("the dock's shield has something to open", accessory.openSiteSheet)
        val first = page
        rule.runOnIdle { accessory.openSiteSheet?.invoke() }
        rule.waitForIdle()
        assertTrue(over.isSheetOpen)

        LiveWebPrivacyStore.get(context).update { all ->
            all.updateSite(LiveWebSite.Reddit) { it.withTweak(SiteTweak.RedditTrending, on = false) }
        }
        rule.waitForIdle()
        assertSame("a switch in the sheet does not reload the page under it", first, page)

        rule.runOnIdle { over.isSheetOpen = false }
        rule.waitForIdle()
        assertNotSame("closing the sheet brings the change", first, page)
        assertTrue(SiteTweak.RedditTrending !in page.config.tweaks)
    }

    @Test
    fun aPageThatAsksForTheCameraIsRefusedAndThePersonIsTold() {
        showTab(LiveWebSite.Reddit)
        goOnToTheFeed(LiveWebSite.Reddit)
        val ask = CameraAsk()
        rule.runOnIdle { shadowOf(page.webView).webChromeClient.onPermissionRequest(ask) }
        rule.waitForIdle()
        assertEquals("refused", ask.answer)
        rule.onNodeWithText(text(R.string.site_page_camera_refused, "Reddit")).assertIsDisplayed()
    }

    @Test
    fun instagramsWarningIsExplainedOnceAndItsPageStays() {
        showTab(LiveWebSite.Instagram)
        val first = page
        rule.runOnIdle { shadowOf(first.webView).webViewClient.doUpdateVisitedHistory(first.webView, WARNING, false) }
        rule.waitForIdle()
        waitUntilShown(R.string.ux_instagram_care_title)
        rule.savePicture("site-step-back-note")
        assertSame("nobody is taken away from Instagram's notice", first, page)

        rule.onNodeWithText(text(R.string.ux_instagram_care_ok)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(text(R.string.ux_instagram_care_title)).assertDoesNotExist()

        rule.runOnIdle { page.webView.let { shadowOf(it).webViewClient.doUpdateVisitedHistory(it, "https://www.instagram.com/", false) } }
        rule.waitForIdle()
        assertNotSame("back on the feed the page is Instagram's own", first, page)
        assertTrue(page.config.tweaks.isEmpty())
        rule.onNodeWithText(text(R.string.ux_instagram_care_title)).assertDoesNotExist()
    }

    /** What a page's request for the camera looks like to the app. */
    private class CameraAsk : PermissionRequest() {
        var answer: String? = null
            private set

        override fun getOrigin(): Uri = "https://www.reddit.com".toUri()

        override fun getResources(): Array<String> = arrayOf(RESOURCE_VIDEO_CAPTURE)

        override fun grant(resources: Array<out String>?) {
            answer = "granted"
        }

        override fun deny() {
            assertNull("answered once", answer)
            answer = "refused"
        }
    }
}
