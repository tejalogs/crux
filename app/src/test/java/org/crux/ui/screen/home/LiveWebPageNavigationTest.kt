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

private const val FEED = "https://www.instagram.com/"
private const val SENT_REEL = "https://www.instagram.com/reel/ABC123/"
private const val WARNING = "https://www.instagram.com/accounts/scraping_warning/"

/** What the app itself does when Instagram's page moves: turn back from Reels, step back after a warning. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LiveWebPageNavigationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val said = mutableListOf<PageNote>()

    @After
    fun tidy() {
        scope.cancel()
        ShowForNow.reset()
        InstagramCareStore.get(context).endNow()
    }

    private fun instagram(
        tweaks: Set<SiteTweak> = setOf(SiteTweak.InstagramReels),
        startUrl: String = FEED,
    ): LiveWebPage {
        val config = WebPrivacySettings.Default.configFor(LiveWebSite.Instagram, care = null).copy(tweaks = tweaks)
        val page = LiveWebPage(LiveWebSite.Instagram, context, startUrl = startUrl, config = config)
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
    fun thePageStaysWhileTheSheetIsOpenOrInstagramWaitsForAnAnswer() {
        val page = instagram()
        val over = SiteOverPage()
        assertFalse(over.keepsPage)
        over.page = page
        page.movesTo("https://www.instagram.com/challenge/action/")
        assertTrue(over.keepsPage)
        page.movesTo(FEED)
        assertFalse(over.keepsPage)
        over.isSheetOpen = true
        assertTrue(over.keepsPage)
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
