package org.crux.ui.screen.browser

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.WebResourceRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

/** What taps in Crux's browser do, on the real screen with a WebView that loads nothing. */
class BrowserScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val story = "https://www.example.com/a-story/about-tides?utm_source=feed&page=2"
    private val cleanStory = "https://www.example.com/a-story/about-tides?page=2"
    private var closed by mutableIntStateOf(0)
    private lateinit var page: BrowserPage

    private class Request(
        private val address: String,
    ) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(address)

        override fun isForMainFrame() = false

        override fun isRedirect() = false

        override fun hasGesture() = false

        override fun getMethod() = "GET"

        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    /** The browser with [link] open and drawn. Once it is closed, the list of exceptions is on screen. */
    private fun open(
        link: String? = story,
        phoneSites: Set<String> = emptySet(),
    ) {
        page = BrowserPage(madeUpParts(context, { phoneSites }), link)
        rule.setContent {
            CruxTheme {
                if (closed == 0) BrowserPageScreen(page, onBack = { closed += 1 }) else StoredExceptions()
            }
        }
        rule.waitForIdle()
        if (link != null) onMain { arrive(link) }
    }

    private fun BrowserPage.arrive(url: String) {
        started(url)
        finished()
    }

    private fun onMain(does: BrowserPage.() -> Unit) {
        rule.runOnIdle { page.does() }
        rule.waitForIdle()
    }

    private fun tap(label: String) = rule.onNodeWithText(label).performClick()

    private fun tapIcon(label: String) = rule.onNodeWithContentDescription(label).performClick()

    private fun tapInMenu(label: String) {
        tapIcon("More options")
        tap(label)
        rule.waitForIdle()
    }

    private fun started(): Intent? = shadowOf(rule.activity).nextStartedActivity

    @Before
    fun unlock() = AppLock.markUnlockedWithoutPrompt()

    @After
    fun closePage() {
        AppLock.markUnlockedWithoutPrompt()
        if (::page.isInitialized) rule.runOnUiThread(page::close)
    }

    @Test
    fun theBarNamesTheSiteAndSaysThatItIsSecure() {
        open()
        rule.onNodeWithContentDescription("example.com, secure connection").assertIsDisplayed()
        rule.onNodeWithContentDescription("No ads or trackers stopped on this page so far").assertIsDisplayed()
        onMain { answer(Request("https://ads.example/a.js")) }
        rule.onNodeWithContentDescription("1 ad or tracker stopped on this page").assertIsDisplayed()
    }

    @Test
    fun aSecondTapWhileItClosesDoesNotCloseTheScreenUnderIt() {
        page = BrowserPage(madeUpParts(context), story)
        rule.setContent { CruxTheme { BrowserPageScreen(page, onBack = { closed += 1 }) } }
        tapIcon("Close this page")
        tapIcon("Close this page")
        assertEquals(1, closed)
    }

    @Test
    fun theWayToThePhonesBrowserClosesThisOne() {
        open()
        tapInMenu("Open in my browser")
        assertEquals(cleanStory, started()!!.dataString)
        assertEquals(1, closed)
    }

    @Test
    fun aSiteCanAlwaysOpenInThePhonesBrowser() {
        open()
        tapInMenu("Always open example.com in my browser")
        rule.waitForStored { closed == 1 }
        assertEquals(cleanStory, started()!!.dataString)
        val kept = "Remove example.com from the list"
        rule.waitForStored { rule.onAllNodesWithContentDescription(kept).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aSiteWithATabInCruxOffersNothingThatWouldNotWork() {
        open(link = null)
        rule.onNodeWithText("Web address").performTextInput("x.com/someone")
        tap("Open")
        rule.waitForIdle()
        onMain { arrive("https://x.com/someone") }
        tapIcon("More options")
        rule.onNodeWithText("Open in my browser").assertIsDisplayed()
        rule.onNodeWithText("Always open x.com in my browser").assertDoesNotExist()
    }

    @Test
    fun theReaderLiesOnTopAndThePageWaits() {
        open()
        tapInMenu("Reader view")
        assertEquals("crux", started()!!.data!!.scheme)
        assertEquals(0, closed)
    }

    @Test
    fun aPageThatIsNoArticleOffersNoReader() {
        open("https://example.com/")
        tapIcon("More options")
        rule.onNodeWithText("Reader view").assertDoesNotExist()
    }

    @Test
    fun copyAndShareLeaveTheTrackingPartOut() {
        open()
        tapInMenu("Copy link")
        val copied = context.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals(cleanStory, copied.getItemAt(0).text.toString())
        tapInMenu("Share")
        val chooser = started()!!
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(cleanStory, send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(0, closed)
    }

    @Test
    fun aRedirectToAnotherAppClosesTheEmptyBrowserOnce() {
        page = BrowserPage(madeUpParts(context, { setOf("bank.example.org") }), "https://short.example.com/x")
        rule.setContent { CruxTheme { BrowserPageScreen(page, onBack = { closed += 1 }) } }
        rule.waitForIdle()
        onMain { goesTo("https://bank.example.org/offer", tapped = false, redirect = true, mainFrame = true) }
        assertEquals("https://bank.example.org/offer", started()!!.dataString)
        assertNull("and it is opened only once", started())
        assertEquals(1, closed)
    }

    @Test
    fun aRedirectToAPostOnXOpensItAfterThisIsClosed() {
        page = BrowserPage(madeUpParts(context), "https://short.example.com/x")
        var startedWhenClosed: Intent? = null
        rule.setContent {
            CruxTheme {
                BrowserPageScreen(page, onBack = {
                    closed += 1
                    startedWhenClosed = started()
                })
            }
        }
        rule.waitForIdle()
        onMain { goesTo("https://x.com/someone/status/1", tapped = false, redirect = true, mainFrame = true) }
        assertEquals(1, closed)
        assertNull("not before", startedWhenClosed)
        assertEquals("crux", started()!!.data!!.scheme)
    }

    @Test
    fun theShieldsSheetTurnsBlockingOffAndOnForTheVisit() {
        open()
        onMain { answer(Request("https://ads.example/a.js")) }
        tapIcon("1 ad or tracker stopped on this page")
        rule.waitForIdle()
        switch().assertIsOn()
        switch().performClick()
        rule.waitForIdle()
        assertEquals(Blocking.Off, page.state.value.blocking)
        switch().assertIsOff()
        rule.onNodeWithContentDescription("Ads are let through here until you close this page.", substring = true).assertExists()
        rule.onNodeWithText("Reload without blocking").assertDoesNotExist()
        switch().performClick()
        rule.waitForIdle()
        assertEquals(Blocking.On, page.state.value.blocking)
        assertEquals(2, shadowOf(page.view.value!!).reloadInvocations)
    }

    private fun switch(): SemanticsNodeInteraction = rule.onNode(isToggleable())

    @Test
    fun aBrokenPageCanBeReloadedWithoutBlockingFromTheSheet() {
        open()
        tapIcon("No ads or trackers stopped on this page so far")
        rule.waitForIdle()
        tap("Reload without blocking")
        rule.waitForIdle()
        assertEquals(Blocking.Off, page.state.value.blocking)
        rule.onNodeWithText("Something looks broken?").assertDoesNotExist()
        rule.onNodeWithContentDescription("Ad blocking is off for example.com").assertIsDisplayed()
    }

    /** Both have windows of their own, which would lie over the lock. */
    @Test
    fun theSheetAndTheMenuGoWhenTheAppIsLocked() {
        open()
        tapIcon("No ads or trackers stopped on this page so far")
        rule.waitForIdle()
        rule.onNodeWithText("Something looks broken?").assertExists()
        rule.runOnIdle(::lockTheApp)
        rule.waitForIdle()
        rule.onNodeWithText("Something looks broken?").assertDoesNotExist()
        tapIcon("More options")
        rule.onNodeWithText("Copy link").assertDoesNotExist()
    }

    /** Crux left for longer than it stays open by itself, and then opened again. */
    private fun lockTheApp() {
        AppLock.onActivityStarted(lockEnabled = true)
        AppLock.onActivityStopped(changingConfigurations = false)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        AppLock.onActivityStarted(lockEnabled = true)
        assertFalse(AppLock.isUnlocked)
    }

    @Test
    fun backLeavesAVideoAndThenTheScreenGoesByItself() {
        open()
        val back = rule.activity.onBackPressedDispatcher
        assertFalse("nothing to go back to, so the app's navigation closes this screen", back.hasEnabledCallbacks())
        onMain { showVideo(View(context)) {} }
        assertTrue(back.hasEnabledCallbacks())
        rule.runOnUiThread(back::onBackPressed)
        rule.waitForIdle()
        assertNull(page.video.value)
        assertEquals(0, closed)
    }

    @Test
    fun anAddressIsTypedAndOpened() {
        open(link = null)
        rule.onNodeWithText("Web address").performTextInput("example.com/hello")
        tap("Open")
        rule.waitForIdle()
        assertNotNull(page.view.value)
        assertEquals("https://example.com/hello", page.state.value.address)
    }

    @Test
    fun aSignInPageOffersTheOtherBrowserUntilThatIsDismissed() {
        open("https://example.com/login")
        rule.onNodeWithText("Crux forgets sign-ins when you close this page.").assertIsDisplayed()
        tapIcon("Dismiss")
        rule.waitForIdle()
        rule.onNodeWithText("Crux forgets sign-ins when you close this page.").assertDoesNotExist()
        onMain { arrive("https://example.com/login/again") }
        rule.onNodeWithText("Crux forgets sign-ins when you close this page.").assertDoesNotExist()
    }

    @Test
    fun aPhoneWithoutSeparateStoresGetsAWayOutInsteadOfAPage() {
        rule.setContent { CruxTheme { BrowserScreen(story, onBack = { closed += 1 }) } }
        rule.onNodeWithText("Crux's browser can't open here").assertIsDisplayed()
        tap("Open in my browser")
        assertEquals(cleanStory, started()!!.dataString)
        assertEquals(1, closed)
    }
}
