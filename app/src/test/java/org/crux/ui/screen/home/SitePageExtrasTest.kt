package org.crux.ui.screen.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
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
@Config(qualifiers = PICTURE_SMALL_PHONE, shadows = [AnsweringWebView::class])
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
        AnsweringWebView.holdsText = false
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
        rule.onNodeWithContentDescription(text(R.string.site_sheet_reloads)).assertExists()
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

        first.movesTo("https://www.instagram.com/")
        assertSame("the tap on Dismiss may still be on its way to Instagram", first, page)
        first.movesTo("https://www.instagram.com/p/DAbc123/")
        assertNotSame("one page further the page is Instagram's own", first, page)
        assertTrue(page.config.tweaks.isEmpty())
        rule.onNodeWithText(text(R.string.ux_instagram_care_title)).assertDoesNotExist()
    }

    /** Instagram shows its warning on the page of a tab that is open; the person has read Crux's note about it. */
    private fun showInstagramAfterItsWarning(): LiveWebPage {
        showTab(LiveWebSite.Instagram)
        val first = page
        first.movesTo(WARNING)
        waitUntilShown(R.string.ux_instagram_care_title)
        rule.onNodeWithText(text(R.string.ux_instagram_care_ok)).performClick()
        rule.waitForIdle()
        return first
    }

    @Test
    fun aMomentAfterTheWarningThePageIsInstagramsOwnWithoutAnyTap() {
        val first = showInstagramAfterItsWarning()
        letPass(seconds = 20)
        assertSame("never while the notice is open", first, page)
        first.movesTo("https://www.instagram.com/")
        letPass(seconds = 2)
        assertSame("the tap on Dismiss may still be on its way", first, page)
        letPass(seconds = 6)
        assertNotSame(first, page)
        assertTrue(page.config.leavesPageAlone)
    }

    @Test
    fun aLoadAfterTheWarningIsEnough() {
        val first = showInstagramAfterItsWarning()
        first.loads("https://www.instagram.com/")
        assertNotSame(first, page)
        assertTrue(page.config.leavesPageAlone)
    }

    @Test
    fun hidingTurnedOnAgainRightAfterTheWarningNeedsAFreshPage() {
        LiveWebPrivacyStore.get(context).update { it.withoutInstagramDataFilters() }
        val first = showInstagramAfterItsWarning()
        InstagramCareStore.get(context).endNow()
        rule.waitForIdle()
        first.movesTo("https://www.instagram.com/")
        first.movesTo("https://www.instagram.com/p/DAbc123/")
        assertNotSame("the old page has let its scripts go", first, page)
        assertTrue(page.config.tweaks.isNotEmpty())
    }

    @Test
    fun aNoteNobodyReadBeforeTheRestWasOverHoldsNothingUp() {
        showTab(LiveWebSite.Instagram)
        val first = page
        first.movesTo(WARNING)
        waitUntilShown(R.string.ux_instagram_care_title)
        goAwayAndComeBack { InstagramCareStore.get(context).endNow() }
        rule.onNodeWithText(text(R.string.ux_instagram_care_title)).assertDoesNotExist()
        assertEquals("there is nothing left to read", false, first.hasSteppedBack)
        first.loads("https://www.instagram.com/")
        assertNotSame(first, page)
        assertTrue(page.config.tweaks.isNotEmpty())
    }

    private fun LiveWebPage.movesTo(address: String) {
        rule.runOnIdle { shadowOf(webView).webViewClient.doUpdateVisitedHistory(webView, address, false) }
        rule.waitForIdle()
    }

    private fun LiveWebPage.loads(address: String) {
        rule.runOnIdle {
            shadowOf(webView).webViewClient.run {
                onPageStarted(webView, address, null)
                doUpdateVisitedHistory(webView, address, false)
                onPageFinished(webView, address)
            }
        }
        rule.waitForIdle()
    }

    /** Another app, or a dark screen, and back. */
    private fun goAwayAndComeBack(meanwhile: () -> Unit = {}) {
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        meanwhile()
        AppLock.markUnlockedWithoutPrompt()
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
    }

    /** "Show everything for 10 minutes" on [site], with the ten minutes over. */
    private fun showTabAfterItsMinutes(site: LiveWebSite): LiveWebPage {
        ShowForNow.start(site, SystemClock.elapsedRealtime())
        showTab(site)
        assertTrue(page.config.tweaks.isEmpty())
        ShadowSystemClock.advanceBy(Duration.ofMinutes(SHOW_FOR_NOW_MINUTES + 1L))
        return page
    }

    @Test
    fun whatWasShownForAWhileIsHiddenAgainAfterAWayAndBack() {
        val first = showTabAfterItsMinutes(LiveWebSite.Reddit)
        assertSame("never while someone reads", first, page)
        goAwayAndComeBack()
        assertNotSame(first, page)
        assertTrue(page.config.tweaks.isNotEmpty())
    }

    @Test
    fun aHalfWrittenReplyOutlivesAWayAndBack() {
        val first = showTabAfterItsMinutes(LiveWebSite.Reddit)
        AnsweringWebView.holdsText = true
        goAwayAndComeBack()
        assertSame("the reply is still there", first, page)

        AnsweringWebView.holdsText = false
        rule.waitForIdle()
        assertSame("sending it takes nobody's page away", first, page)
        first.movesTo("https://www.reddit.com/r/pottery/")
        assertNotSame("the next page brings the change", first, page)
        assertTrue(page.config.tweaks.isNotEmpty())
    }

    @Test
    fun aChatOutlivesAWayAndBack() {
        val first = showTabAfterItsMinutes(LiveWebSite.Instagram)
        first.movesTo("https://www.instagram.com/direct/t/110000000000/")
        goAwayAndComeBack()
        assertSame(first, page)
        first.movesTo("https://www.instagram.com/")
        assertSame("the last message may still be on its way", first, page)
        first.movesTo("https://www.instagram.com/some.potter_1/")
        assertNotSame(first, page)
    }

    @Test
    fun aPagePutTogetherWithAPhotoOutlivesThePhotoPicker() {
        val first = showTabAfterItsMinutes(LiveWebSite.Reddit)
        val given = mutableListOf<Array<Uri>?>()
        rule.runOnIdle { shadowOf(first.webView).webChromeClient.onShowFileChooser(first.webView, { given += it }, AnyFile()) }
        val picker = checkNotNull(shadowOf(rule.activity).nextStartedActivityForResult)
        goAwayAndComeBack {
            assertTrue("still waiting", given.isEmpty())
        }
        assertSame(first, page)
        val photo = "content://photos/1".toUri()
        rule.runOnUiThread { shadowOf(rule.activity).receiveResult(picker.intent, Activity.RESULT_OK, Intent().setData(photo)) }
        rule.waitForIdle()
        assertEquals("the page gets the photo", listOf(photo), given.single()?.toList())
        assertSame("and stays while the person goes on with it", first, page)
        goAwayAndComeBack()
        assertSame("also after another look at something else", first, page)
        first.movesTo("https://www.reddit.com/r/pottery/")
        assertNotSame(first, page)
    }

    @Test
    fun aSwitchChangedOverAHalfWrittenReplyWaitsAndTheSheetPromisesNoReload() {
        showTab(LiveWebSite.Reddit)
        val first = page
        AnsweringWebView.holdsText = true
        rule.runOnIdle { over.isSheetOpen = true }
        rule.waitForIdle()
        LiveWebPrivacyStore.get(context).update { all ->
            all.updateSite(LiveWebSite.Reddit) { it.withTweak(SiteTweak.RedditTrending, on = false) }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription(text(R.string.site_sheet_reloads)).assertDoesNotExist()
        rule.onNodeWithContentDescription(text(R.string.site_sheet_starts_later)).assertExists()
        rule.runOnIdle { over.isSheetOpen = false }
        rule.waitForIdle()
        assertSame(first, page)
        AnsweringWebView.holdsText = false
        goAwayAndComeBack()
        assertNotSame("the reply is sent and the tab opened again", first, page)
    }

    private fun setSheet(open: Boolean) {
        rule.runOnIdle { over.isSheetOpen = open }
        rule.waitForIdle()
    }

    private fun assertSheetSays(words: String) {
        rule.onNode(hasContentDescription(words, substring = true) and hasClickAction()).assertExists()
    }

    @Test
    fun askedForOverAHalfWrittenReplyEverythingShowsOnTheNextPageForAllItsMinutes() {
        showTab(LiveWebSite.Reddit)
        val first = page
        AnsweringWebView.holdsText = true
        setSheet(open = true)
        rule.onNode(hasText(text(R.string.site_sheet_show_all, SHOW_FOR_NOW_MINUTES)) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
        setSheet(open = false)
        assertSame(first, page)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(4))

        setSheet(open = true)
        assertSheetSays(text(R.string.site_sheet_all_shown_later))
        rule.onNodeWithContentDescription(text(R.string.site_sheet_starts_later)).assertExists()
        rule.savePicture("site-sheet-starts-later")
        setSheet(open = false)

        AnsweringWebView.holdsText = false
        first.movesTo("https://www.reddit.com/r/pottery/")
        assertNotSame(first, page)
        setSheet(open = true)
        assertSheetSays("Everything is shown for 10 more minutes.")
        rule.onNodeWithContentDescription(text(R.string.site_sheet_starts_later)).assertDoesNotExist()
    }

    @Test
    fun aPageThatStillHidesNeverSaysThatEverythingIsShownThoughAnotherOneShowsIt() {
        showTab(LiveWebSite.Reddit)
        val first = page
        AnsweringWebView.holdsText = true
        ShowForNow.start(LiveWebSite.Reddit, SystemClock.elapsedRealtime())
        rule.waitForIdle()
        assertSame(first, page)
        setSheet(open = true)
        assertSheetSays(text(R.string.site_sheet_all_shown_later))
    }

    private class AnyFile : WebChromeClient.FileChooserParams() {
        override fun getMode() = MODE_OPEN

        override fun getAcceptTypes(): Array<String> = arrayOf("image/*")

        override fun isCaptureEnabled() = false

        override fun getTitle(): CharSequence? = null

        override fun getFilenameHint(): String? = null

        override fun createIntent(): Intent = Intent(Intent.ACTION_GET_CONTENT)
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
