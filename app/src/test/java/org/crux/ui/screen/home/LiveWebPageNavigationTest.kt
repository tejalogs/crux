package org.crux.ui.screen.home

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Looper
import android.webkit.PermissionRequest
import android.webkit.WebResourceRequest
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

private const val FEED = "https://www.instagram.com/"
private const val SENT_REEL = "https://www.instagram.com/reel/ABC123/"
private const val WARNING = "https://www.instagram.com/accounts/scraping_warning/"

/** What the app itself does when Instagram's page moves: turn back from Reels, step back after a warning. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [AnsweringWebView::class])
class LiveWebPageNavigationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val said = mutableListOf<PageNote>()

    @After
    fun tidy() {
        scope.cancel()
        ShowForNow.reset()
        forgetInstagramCare(context)
    }

    private fun instagram(
        tweaks: Set<SiteTweak> = setOf(SiteTweak.InstagramReels),
        startUrl: String = FEED,
        steppedBack: Boolean = false,
        initialScrollY: Int = 0,
    ): LiveWebPage {
        val usual = WebPrivacySettings.Default.configFor(LiveWebSite.Instagram, care = null).copy(tweaks = tweaks)
        val config = if (steppedBack) usual.steppedBack() else usual
        val page =
            LiveWebPage(
                LiveWebSite.Instagram,
                context,
                startUrl = startUrl,
                initialScrollY = initialScrollY,
                persistSession = true,
                config = config,
            )
        // On a screen, because a view that is on none keeps what is posted to it until it is.
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(page.webView)
        scope.launch { page.notes.collect { said += it } }
        return page
    }

    private fun request(
        address: String,
        isMainFrame: Boolean = true,
    ): WebResourceRequest =
        object : WebResourceRequest {
            override fun getUrl(): Uri = address.toUri()

            override fun isForMainFrame() = isMainFrame

            override fun isRedirect() = false

            override fun hasGesture() = true

            override fun getMethod() = "GET"

            override fun getRequestHeaders() = emptyMap<String, String>()
        }

    private fun LiveWebPage.isAskedFor(address: String): Boolean =
        shadowOf(webView).webViewClient.shouldOverrideUrlLoading(webView, request(address)).also { settle() }

    private fun LiveWebPage.movesTo(address: String) {
        shadowOf(webView).webViewClient.doUpdateVisitedHistory(webView, address, false)
        settle()
    }

    /** The whole of a page's load, as WebView tells of it. */
    private fun LiveWebPage.loads(address: String) {
        shadowOf(webView).webViewClient.run {
            onPageStarted(webView, address, null)
            doUpdateVisitedHistory(webView, address, false)
            onPageFinished(webView, address)
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    private val LiveWebPage.scripts: MutableList<String> get() = AnsweringWebView.of(webView).scripts

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun instagramsOwnReelsPageGoesBackToTheFeedAndSaysSoOnce() {
        val page = instagram()
        shadowOf(page.webView).setCanGoBack(true)
        page.movesTo(INSTAGRAM_REELS_URL)
        assertEquals(1, shadowOf(page.webView).goBackInvocations)
        assertEquals(listOf(PageNote.ReelsOff), said)
        assertEquals("nothing is loaded again", FEED, shadowOf(page.webView).lastLoadedUrl)
    }

    @Test
    fun withNothingToGoBackToTheFeedOpens() {
        val page = instagram(startUrl = SENT_REEL)
        shadowOf(page.webView).setCanGoBack(false)
        page.movesTo(INSTAGRAM_REELS_URL)
        assertEquals(0, shadowOf(page.webView).goBackInvocations)
        assertEquals(LiveWebSite.Instagram.startUrlFor(page.config.tweaks), shadowOf(page.webView).lastLoadedUrl)
        assertEquals(listOf(PageNote.ReelsOff), said)
    }

    @Test
    fun aReelSomeoneSentOpens() {
        val page = instagram()
        assertFalse(page.isAskedFor(SENT_REEL))
        page.movesTo(SENT_REEL)
        assertEquals(0, shadowOf(page.webView).goBackInvocations)
        assertEquals(SENT_REEL, page.currentUrl)
        assertTrue(said.isEmpty())
    }

    @Test
    fun withReelsOnNothingTurnsBack() {
        val page = instagram(tweaks = emptySet())
        shadowOf(page.webView).setCanGoBack(true)
        assertFalse(page.isAskedFor(INSTAGRAM_REELS_URL))
        page.movesTo(INSTAGRAM_REELS_URL)
        assertEquals(0, shadowOf(page.webView).goBackInvocations)
        assertTrue(said.isEmpty())
    }

    @Test
    fun aWarningFromInstagramMakesCruxStepBackAndStaysOnTheScreen() {
        val page = instagram()
        // Signed out here, and only a check needs an account to count.
        page.movesTo(WARNING)
        assertTrue(page.hasSteppedBack)
        assertEquals(WARNING, page.currentUrl)
        assertEquals("the notice is not loaded again", FEED, shadowOf(page.webView).lastLoadedUrl)
        val config = LiveWebPrivacyStore.get(context).configFor(LiveWebSite.Instagram)
        assertTrue("no rule runs on Instagram now", config.tweaks.isEmpty())
        assertTrue("other sites go on as they were", LiveWebPrivacyStore.get(context).configFor(LiveWebSite.X).tweaks.isNotEmpty())
        page.onStepBackRead()
        assertFalse(page.hasSteppedBack)
    }

    @Test
    fun aLinkToTheWarningIsNoWarning() {
        val page = instagram(startUrl = WARNING)
        page.loads(WARNING)
        assertFalse("somebody sent the address; Instagram said nothing", page.hasSteppedBack)
        assertNull(InstagramCareStore.get(context).state.value)

        page.loads(FEED)
        page.loads(WARNING)
        assertTrue("now Instagram itself brings the person there", page.hasSteppedBack)
    }

    @Test
    fun aLinkThatInstagramTurnsIntoAWarningCounts() {
        val page = instagram(startUrl = SENT_REEL)
        page.loads(WARNING)
        assertTrue(page.hasSteppedBack)
    }

    @Test
    fun nothingIsWrittenIntoAPageWhereInstagramWantsAnAnswer() {
        val page = instagram(initialScrollY = 900)
        page.applyDockLift(200)
        assertEquals("the feed's own bar is lifted", listOf(dockLiftScript(200)), page.scripts)
        page.loads("https://www.instagram.com/accounts/login/")
        page.scripts.clear()
        page.loads("https://www.instagram.com/accounts/password/reset/")
        page.applyDockLift(180)
        page.saveSessionState()
        // This WebView runs the page rules after the load instead of before it. They step aside by themselves.
        val rules = page.config.documentStartScripts(LiveWebSite.Instagram, "t").size
        assertEquals("no lift, no scrolling and no reading of the place", rules, page.scripts.size)
        assertEquals(0, page.webView.scrollY)
        page.loads(FEED)
        assertTrue("back on the feed the bar is lifted again", page.scripts.any { it == dockLiftScript(180) })
    }

    @Test
    fun afterAWarningNoLaterDocumentIsTouchedThoughThePageIsStillTheOldOne() {
        val page = instagram(tweaks = setOf(SiteTweak.InstagramReels, SiteTweak.InstagramAds))
        page.applyDockLift(200)
        shadowOf(page.webView).setCanGoBack(true)
        page.movesTo(WARNING)
        page.scripts.clear()
        page.loads(FEED)
        page.applyDockLift(180)
        assertEquals(emptyList<String>(), page.scripts)
        page.movesTo(INSTAGRAM_REELS_URL)
        assertEquals("Reels show again, as the note says", 0, shadowOf(page.webView).goBackInvocations)
        assertTrue("so a fresh page follows, whatever is set then", page.config != page.config.steppedBack())
    }

    @Test
    fun nothingIsWrittenIntoInstagramWhileCruxStepsBack() {
        val page = instagram(steppedBack = true, initialScrollY = 900)
        page.applyDockLift(200)
        page.loads(FEED)
        page.applyDockLift(0)
        page.saveSessionState()
        assertEquals(emptyList<String>(), page.scripts)
        assertEquals(0, page.webView.scrollY)
    }

    @Test
    fun aPageKnowsWhatItHasJustBeenThrough() {
        val page = instagram()
        page.movesTo("https://www.instagram.com/challenge/action/")
        page.movesTo("https://www.instagram.com/accounts/password/reset/")
        assertEquals("the next step of the same check", PageAfter.Notice, page.changeWait.after)
        page.movesTo(FEED)
        assertEquals("nothing was loaded, so the answer may still be on its way", PageAfter.Notice, page.changeWait.after)
        page.loads(FEED)
        assertEquals(PageAfter.Nothing, page.changeWait.after)
    }

    @Test
    fun onlyAskingForCameraOrMicrophoneIsAnswered() {
        assertEquals(
            PageNote.CameraRefused,
            refusedAskOf(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE, PermissionRequest.RESOURCE_VIDEO_CAPTURE)),
        )
        assertEquals(PageNote.MicrophoneRefused, refusedAskOf(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)))
        assertNull(refusedAskOf(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)))
        assertNull(refusedAskOf(null))
    }

    @Test
    fun instagramReopensOnFollowingButARebuiltPageKeepsItsAddress() {
        val following = setOf(SiteTweak.InstagramOpenOnFollowing)
        // Signed out there is nothing to follow, so the saved place is where it opens.
        assertEquals(FEED, LiveWebSite.Instagram.reopenUrl(FEED, following, isOpening = true))
        assertEquals(FEED, LiveWebSite.Instagram.reopenUrl(FEED, following, isOpening = false))
        assertEquals(LiveWebSite.Reddit.homeUrl, LiveWebSite.Reddit.reopenUrl(null, emptySet(), isOpening = true))
        assertEquals("https://x.com/a/status/1", LiveWebSite.X.reopenUrl("https://x.com/a/status/1", emptySet(), isOpening = true))
        assertEquals(INSTAGRAM_FOLLOWING_URL, reselectHomeUrl(LiveWebSite.Instagram, signedIn = true, following))
        assertEquals(LiveWebSite.Instagram.homeUrl, reselectHomeUrl(LiveWebSite.Instagram, signedIn = true))
    }
}
