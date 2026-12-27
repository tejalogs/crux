package org.crux.ui.screen.browser

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.os.TransactionTooLargeException
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.time.Duration
import org.crux.R
import org.crux.ui.lock.AppLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** One page of Crux's browser from the first load to the last, with a WebView that loads nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BrowserPageTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val story = "https://news.example.com/story"
    private var made: List<Pair<WebView, String>> = emptyList()
    private var opened: List<BrowserPage> = emptyList()
    private var phoneSites = emptySet<String>()

    private class Request(
        private val address: String,
        private val mainFrame: Boolean = false,
    ) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(address)

        override fun isForMainFrame() = mainFrame

        override fun isRedirect() = false

        override fun hasGesture() = false

        override fun getMethod() = "GET"

        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    private object NoFiles : WebChromeClient.FileChooserParams() {
        override fun getMode() = MODE_OPEN

        override fun getAcceptTypes(): Array<String> = emptyArray()

        override fun isCaptureEnabled() = false

        override fun getTitle(): CharSequence? = null

        override fun getFilenameHint(): String? = null

        override fun createIntent() = Intent(Intent.ACTION_GET_CONTENT)
    }

    private fun page(
        link: String?,
        makeWebView: (Context, String) -> WebView = { context, store -> WebView(context).also { made = made + (it to store) } },
    ): BrowserPage = BrowserPage(madeUpParts(app, { phoneSites }, makeWebView), link).also { opened = opened + it }

    /** Opened by a link and on screen, with the WebView asked for the address. */
    private fun shownPage(link: String?): BrowserPage =
        page(link).apply {
            appear(app)
            settle()
        }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))

    private val BrowserPage.pane get() = state.value.pane
    private val BrowserPage.asked get() = shadowOf(view.value!!).lastLoadedUrl

    /** A finger on the page: what it does, and how far down it is then. */
    private fun WebView.finger(vararg steps: Pair<Int, Float>) =
        steps.forEach { (action, y) -> dispatchTouchEvent(MotionEvent.obtain(0, 0, action, 5f, y, 0)) }

    private fun nextStarted(): Intent? = shadowOf(app).nextStartedActivity

    @After
    fun closeAll() {
        opened.forEach(BrowserPage::close)
        settle()
    }

    @Test
    fun nothingHappensBeforeTheScreenIsThere() {
        val page = page(story)
        settle()
        assertNull(page.view.value)
        assertEquals("but the bar can already say where it goes", story, page.state.value.address)
        page.appear(app)
        settle()
        assertEquals(story, page.asked)
    }

    @Test
    fun anHttpLinkIsAskedForOverHttps() {
        val page = shownPage("http://old.example.com/a")
        assertEquals("https://old.example.com/a", page.asked)
        assertEquals("old.example.com", page.state.value.site)
    }

    @Test
    fun aSiteThatOnlyAnswersOnHttpIsSaidSo() {
        val page = shownPage("http://old.example.com")
        // WebView begins its own error page first, with the slash it adds to every address.
        page.started("https://old.example.com/")
        page.failed("https://old.example.com/", WebViewClient.ERROR_CONNECT)
        assertEquals(BrowserPane.NotEncrypted, page.pane)
        assertEquals("the person's browser gets the link as it was", "http://old.example.com", page.state.value.outsideAddress)
        assertNull(page.state.value.progress)
    }

    @Test
    fun withoutAConnectionNobodyBlamesTheSite() {
        val page = shownPage("http://old.example.com")
        page.failed("https://old.example.com/", WebViewClient.ERROR_HOST_LOOKUP)
        assertEquals(BrowserPane.NoAnswer, page.pane)
        page.reload()
        settle()
        assertEquals(BrowserPane.Page, page.pane)
        assertEquals("https://old.example.com", page.asked.trimEnd('/'))
    }

    @Test
    fun reloadingBeforeAnythingHasComeStartsAfreshWithTheLink() {
        val page = shownPage(story)
        page.reload()
        settle()
        assertEquals("there is no page yet that could be loaded again", 0, shadowOf(page.view.value!!).reloadInvocations)
        assertEquals(story, page.asked)
        page.started(story)
        page.reload()
        assertEquals(1, shadowOf(page.view.value!!).reloadInvocations)
    }

    @Test
    fun aRedirectBackToHttpEndsInsteadOfGoingRoundForEver() {
        val page = shownPage(story)
        val http = story.replace("https", "http")
        assertTrue(page.goesTo(http, tapped = false, redirect = true, mainFrame = true))
        settle()
        assertEquals(BrowserPane.NotEncrypted, page.pane)
        assertEquals(http, page.state.value.outsideAddress)
    }

    @Test
    fun aCertificateThatIsNotValidIsNeverWavedThrough() {
        val page = shownPage(story)
        page.certificateRefused("https://pictures.example.net/a.png")
        assertEquals("a part of the page is only left out", BrowserPane.Page, page.pane)
        page.certificateRefused(story)
        assertEquals(BrowserPane.BadCertificate, page.pane)
        // What WebView reports about it afterwards changes nothing.
        page.started(story)
        page.failed(story, WebViewClient.ERROR_FAILED_SSL_HANDSHAKE)
        assertEquals(BrowserPane.BadCertificate, page.pane)
        page.reload()
        settle()
        assertEquals("the person may try again", BrowserPane.Page, page.pane)
    }

    /** A hotel's network answers with its own certificate, and the page was there before. */
    @Test
    fun aCertificateIsNamedAfterReloadToo() {
        val page = shownPage(story)
        page.started(story)
        page.reload()
        page.certificateRefused(story)
        assertEquals(BrowserPane.BadCertificate, page.pane)
    }

    /** WebView announces neither: it only asks for the page. */
    @Test
    fun aCertificateIsNamedOnTheWayBackAndAfterAForm() {
        val other = "https://shop.example.org/order"
        val page = shownPage(story)
        page.started(story)
        page.answer(Request(other, mainFrame = true))
        page.certificateRefused("https://pictures.example.net/a.png")
        assertEquals("a part of the page is only left out", BrowserPane.Page, page.pane)
        page.certificateRefused(other)
        assertEquals(BrowserPane.BadCertificate, page.pane)
        // WebView's own error page is not that page.
        page.started(other)
        assertEquals(BrowserPane.BadCertificate, page.pane)

        page.answer(Request(other, mainFrame = true))
        page.started(other)
        assertEquals("asked for again, and this time it is who it says", BrowserPane.Page, page.pane)
        page.certificateRefused(other)
        assertEquals("that request is over", BrowserPane.Page, page.pane)
    }

    @Test
    fun linksOnTheSiteStayAndAMailAddressLeaves() {
        val page = shownPage(story)
        page.started(story)
        assertFalse(page.goesTo("https://news.example.com/other", tapped = true, redirect = false, mainFrame = true))
        assertTrue(page.goesTo("mailto:someone@example.com", tapped = true, redirect = false, mainFrame = true))
        assertEquals("mailto:someone@example.com", nextStarted()!!.dataString)
        assertNull("the page is still there", page.state.value.leaving)
        assertTrue(page.goesTo("mailto:someone@example.com", tapped = false, redirect = false, mainFrame = true))
        assertNull("never without a tap", nextStarted())
    }

    @Test
    fun aShortLinkToAnotherAppLeavesNoEmptyBrowserBehind() {
        phoneSites = setOf("bank.example.org")
        val page = shownPage("https://short.example.com/x")
        assertTrue(page.goesTo("https://bank.example.org/offer", tapped = false, redirect = true, mainFrame = true))
        assertEquals("https://bank.example.org/offer", nextStarted()!!.dataString)
        assertEquals("another app has it already", emptyList<LinkWay>(), page.state.value.leaving)
    }

    @Test
    fun aShortLinkToAPostOnXClosesThisBrowserBeforeThePostOpens() {
        val post = "https://x.com/someone/status/1"
        val page = shownPage("https://short.example.com/x")
        assertTrue(page.goesTo(post, tapped = false, redirect = true, mainFrame = true))
        assertNull("opened now it would lie on top and be the one that is closed", nextStarted())
        assertEquals(listOf(LinkWay.SiteScreen(post)), page.state.value.leaving)

        val article = shownPage(story)
        article.started(story)
        assertTrue(article.goesTo(post, tapped = true, redirect = false, mainFrame = true))
        assertEquals("crux", nextStarted()!!.data!!.scheme)
        assertNull("the article waits underneath", article.state.value.leaving)
    }

    @Test
    fun aLinkToAnAppThePhoneDoesNotHaveOpensThePageItNames() {
        val page = shownPage(story)
        page.started(story)
        shadowOf(app).checkActivities(true)
        val shop = "intent://shop.example.org/1#Intent;scheme=shop;package=org.example.shop;S.browser_fallback_url=https%3A%2F%2Fshop.example.org%2F1;end"
        assertTrue(page.goesTo(shop, tapped = true, redirect = false, mainFrame = true))
        settle()
        assertEquals("https://shop.example.org/1", page.asked)
        // Its page sends everybody to the same app again. Once is enough.
        assertTrue(page.goesTo(shop, tapped = false, redirect = true, mainFrame = true))
        settle()
        assertNull(nextStarted())
        assertEquals("https://shop.example.org/1", page.asked)
    }

    @Test
    fun aFirstLinkThatOnlyWantsAMissingAppIsSaidSo() {
        shadowOf(app).checkActivities(true)
        val page = shownPage("https://short.example.com/x")
        assertTrue(page.goesTo("shop://1", tapped = false, redirect = true, mainFrame = true))
        assertEquals(BrowserPane.NoAnswer, page.pane)
        assertEquals("https://short.example.com/x", page.state.value.outsideAddress)
    }

    @Test
    fun aLinkThatLeadsNowhereSaysSoInsteadOfStayingEmpty() {
        val page = shownPage("https://short.example.com/x")
        assertTrue(page.goesTo("crux://0a0b", tapped = false, redirect = true, mainFrame = true))
        assertNull(nextStarted())
        assertEquals(BrowserPane.NoAnswer, page.pane)
    }

    @Test
    fun aFileGoesToThePhonesBrowser() {
        val fresh = shownPage("https://files.example.com/a")
        fresh.download("https://files.example.com/a.bin")
        assertEquals("https://files.example.com/a.bin", nextStarted()!!.dataString)
        assertNotNull("there was nothing else to show", fresh.state.value.leaving)

        val page = shownPage(story)
        page.started(story)
        assertNotNull(page.answer(Request("https://ads.example/a.js")))
        assertNull(page.answer(Request("https://files.example.com/b.bin", mainFrame = true)))
        page.touched()
        page.download("https://files.example.com/b.bin")
        assertNull(page.state.value.leaving)
        assertEquals(story, page.state.value.address)
        assertEquals("the old page and its number are still there", 1, page.stopped.value.count)
    }

    /** A page can make an address as long as it likes, and Android passes on only so much at once. */
    @Test
    fun anAddressTooLongToPassOnIsNoReasonToCrash() {
        val full =
            object : ContextWrapper(app) {
                override fun startActivity(intent: Intent?): Unit = throw RuntimeException("Failure from system", TransactionTooLargeException())
            }
        val page = BrowserPage(madeUpParts(full), story).also { opened = opened + it }
        page.appear(full)
        settle()
        page.started(story)
        assertTrue(page.goesTo("mailto:someone@example.com", tapped = true, redirect = false, mainFrame = true))
        page.touched()
        page.download("https://files.example.com/a.bin")
        assertEquals(BrowserPane.Page, page.pane)
        assertNull("nobody has taken the link, so this page stays", page.state.value.leaving)
    }

    /** Fake warnings do this: every answer brings the same question again, over the way out. */
    @Test
    fun aPageCannotHoldAnyoneWithQuestions() {
        AppLock.markUnlockedWithoutPrompt()
        val page = shownPage(story)
        page.started(story)
        val web = page.view.value!!
        val client = shadowOf(web).webChromeClient!!
        val heard = (1..10).count { !client.onJsAlert(web, story, "Your phone is in danger", null) }
        assertEquals(PageManners.QUESTIONS_IN_A_ROW, heard)
        assertTrue(client.onJsConfirm(web, story, "Really?", null))
        assertTrue(client.onJsPrompt(web, story, "Name?", "", null))

        web.finger(MotionEvent.ACTION_DOWN to 5f, MotionEvent.ACTION_UP to 5f)
        assertFalse("somebody tapped something, so the page may ask", client.onJsConfirm(web, story, "Really?", null))
    }

    @Test
    fun aFileFieldSaysThatThisBrowserSendsNone() {
        val page = shownPage(story)
        page.started(story)
        val web = page.view.value!!
        var answers = 0
        assertTrue(shadowOf(web).webChromeClient!!.onShowFileChooser(web, { files -> if (files == null) answers += 1 }, NoFiles))
        assertEquals("the page's button must work again", 1, answers)
        assertEquals(app.getString(R.string.ux_browser_cannot_send), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun turningBlockingOffReloadsAndLastsForTheVisit() {
        val page = shownPage(story)
        page.started(story)
        assertEquals(403, page.answer(Request("https://ads.example/a.js"))!!.statusCode)
        page.setBlocking(false)
        assertEquals(Blocking.Off, page.state.value.blocking)
        assertEquals(1, shadowOf(page.view.value!!).reloadInvocations)
        page.answer(Request(story, mainFrame = true))
        assertNull(page.answer(Request("https://ads.example/a.js")))
        assertEquals(0, page.stopped.value.count)
        page.started("https://news.example.com/other")
        assertEquals("the whole site", Blocking.Off, page.state.value.blocking)
        page.started("https://other.org/")
        assertEquals("and only that one", Blocking.On, page.state.value.blocking)
        assertEquals("the next page starts afresh", Blocking.On, shownPage(story).state.value.blocking)
    }

    @Test
    fun aPageAndroidEndedWaitsForThePerson() {
        val page = shownPage(story)
        page.started(story)
        val dead = page.view.value!!
        page.ended(dead)
        settle()
        assertEquals(BrowserPane.Ended, page.pane)
        assertNull(page.view.value)
        assertTrue(shadowOf(dead).wasDestroyCalled())
        assertFalse("a view without a process takes no more orders", shadowOf(dead).wasClearCacheCalled() && shadowOf(dead).wasClearHistoryCalled())
        page.reload()
        settle()
        assertNotSame(dead, page.view.value)
        assertEquals(story, page.asked)
        assertEquals("in the store it had", made.first().second, made.last().second)
    }

    @Test
    fun backLeavesANoticeForThePageUnderIt() {
        val page = shownPage(story)
        page.started(story)
        assertFalse(page.state.value.canGoBack)
        assertTrue(page.goesTo("http://old.example.net/a", tapped = false, redirect = true, mainFrame = true))
        page.failed("http://old.example.net/a", WebViewClient.ERROR_UNKNOWN)
        assertEquals(BrowserPane.NotEncrypted, page.pane)
        assertTrue(page.state.value.canGoBack)
        page.goBack()
        assertEquals(BrowserPane.Page, page.pane)
        assertEquals(story, page.state.value.address)
    }

    @Test
    fun backLeavesAVideoFirst() {
        val page = shownPage(story)
        page.started(story)
        var closed = 0
        page.showVideo(View(app)) { closed += 1 }
        assertTrue(page.state.value.canGoBack)
        page.showVideo(View(app)) { closed += 10 }
        assertEquals("one video at a time", 10, closed)
        page.goBack()
        assertNull(page.video.value)
        assertEquals(11, closed)
        assertFalse(page.state.value.canGoBack)
    }

    /** WebView answers "the video is closed" with "then close the video", perhaps before the first word is spoken. */
    @Test
    fun closingAVideoEndsEvenWhenWebViewAsksForItAgain() {
        val page = shownPage(story)
        page.started(story)
        var closed = 0
        page.showVideo(View(app)) {
            closed += 1
            if (closed < 5) page.closeVideo()
        }
        page.closeVideo()
        assertEquals(1, closed)
        assertNull(page.video.value)
    }

    @Test
    fun aFileNobodyAskedForSendsNobodyAway() {
        val page = shownPage(story)
        page.started(story)
        page.download("https://files.example.com/app.apk")
        assertNull("a page must not push people out of Crux by itself", nextStarted())
        assertEquals(1, ShadowToast.shownToastCount())
        page.download("https://files.example.com/app.apk")
        assertEquals("said once", 1, ShadowToast.shownToastCount())

        page.touched()
        page.download("https://files.example.com/app.apk")
        assertEquals("https://files.example.com/app.apk", nextStarted()!!.dataString)
        page.download("https://files.example.com/app.apk")
        assertNull("one touch, one file", nextStarted())

        // What a screen reader taps is a link that was tapped, without a finger on the page.
        page.goesTo("https://news.example.com/files", tapped = true, redirect = false, mainFrame = true)
        page.download("https://files.example.com/b.pdf")
        assertEquals("https://files.example.com/b.pdf", nextStarted()!!.dataString)
    }

    /** A download button a script made is no link, so WebView names no tap: the key itself has to count. */
    @Test
    fun aKeyThatPressesAButtonIsATap() {
        // Robolectric's WebView takes no keys; the real one shows each to this listener first.
        var keys: View.OnKeyListener? = null
        val page =
            page(story) { context, _ ->
                object : WebView(context) {
                    override fun setOnKeyListener(listener: OnKeyListener?) {
                        keys = listener
                    }
                }
            }
        page.appear(app)
        settle()
        page.started(story)
        fun press(key: Int) = keys!!.onKey(page.view.value, key, KeyEvent(KeyEvent.ACTION_DOWN, key))
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_A)
        page.download("https://files.example.com/app.apk")
        assertNull("moving about and writing are no taps", nextStarted())
        assertFalse("the key stays the page's own", press(KeyEvent.KEYCODE_ENTER))
        page.download("https://files.example.com/app.apk")
        assertEquals("https://files.example.com/app.apk", nextStarted()!!.dataString)
    }

    /** The server answered with nothing (204), or a short link led into another app: the page in sight is still the one that asks. */
    @Test
    fun aRequestThatBringsNoPageGivesTheOldOneItsPlaceBack() {
        val page = shownPage(story)
        page.started(story)
        page.answer(Request("https://ads.example/a.js"))
        val web = page.view.value!!
        page.answer(Request("https://other.org/ping", mainFrame = true))
        assertEquals(0, page.stopped.value.count)
        shadowOf(web).webViewClient.onPageFinished(web, "https://other.org/ping")
        assertEquals(1, page.stopped.value.count)

        page.answer(Request("https://short.example.com/x", mainFrame = true))
        assertTrue(page.goesTo("mailto:someone@example.com", tapped = true, redirect = true, mainFrame = true))
        assertEquals(1, page.stopped.value.count)
        page.answer(Request("https://other.org/", mainFrame = true))
        assertTrue(page.goesTo("mailto:someone@example.com", tapped = true, redirect = false, mainFrame = false))
        assertEquals("a frame decides nothing", 0, page.stopped.value.count)
    }

    @Test
    fun aScrollIsNoTapThatLetsAFileLeave() {
        val page = shownPage(story)
        page.started(story)
        val web = page.view.value!!
        web.finger(MotionEvent.ACTION_DOWN to 400f, MotionEvent.ACTION_MOVE to 100f, MotionEvent.ACTION_UP to 100f)
        page.download("https://files.example.com/app.apk")
        assertNull("reading on is not asking for a file", nextStarted())
        web.finger(MotionEvent.ACTION_DOWN to 400f, MotionEvent.ACTION_MOVE to 100f, MotionEvent.ACTION_MOVE to 400f, MotionEvent.ACTION_UP to 400f)
        page.download("https://files.example.com/app.apk")
        assertNull("nor is going down and back again", nextStarted())

        web.finger(MotionEvent.ACTION_DOWN to 400f, MotionEvent.ACTION_MOVE to 402f, MotionEvent.ACTION_UP to 402f)
        page.download("https://files.example.com/app.apk")
        assertEquals("no finger is quite still", "https://files.example.com/app.apk", nextStarted()!!.dataString)
    }

    @Test
    fun aPageCanOnlyBeSeenOnceItIsDrawn() {
        val page = shownPage(story)
        assertFalse(page.state.value.visible)
        page.started(story)
        assertFalse("begun, but nothing is drawn yet", page.state.value.visible)
        page.painted()
        assertTrue(page.state.value.visible)
        page.open("https://news.example.com/other")
        assertTrue("the old page stays in sight until the new one comes", page.state.value.visible)
        page.started("https://news.example.com/other")
        page.failed("https://news.example.com/other", WebViewClient.ERROR_CONNECT)
        page.titled("Webpage not available")
        assertEquals("WebView's own error page is not the page", "", page.state.value.title)
        page.painted()
        page.reload()
        assertFalse("nor does it show through while the page is tried again", page.state.value.visible)
        page.started("https://news.example.com/other")
        page.finished()
        assertTrue("some WebViews only say that they are done", page.state.value.visible)
    }

    @Test
    fun onlyAPageWithAnAddressHasALock() {
        val page = shownPage(story)
        assertFalse("still on its way", page.state.value.isSecure)
        page.started(story)
        page.painted()
        assertTrue(page.state.value.isSecure)
        page.started("about:blank")
        page.finished()
        assertFalse("a page that emptied itself is nobody's", page.state.value.isSecure)
    }

    /** With an address that never answers, a page could otherwise put a bank's name over its own password field. */
    @Test
    fun theBarNamesThePageInSightUntilTheNextOneBegins() {
        val page = shownPage(story)
        page.started(story)
        assertTrue(page.goesTo("http://bank.example.org:81/", tapped = false, redirect = false, mainFrame = true))
        settle()
        assertEquals("https://bank.example.org:81/", page.asked)
        page.painted()
        assertTrue(page.state.value.visible)
        assertEquals(story, page.state.value.address)
        assertEquals("but something is on its way", 0, page.state.value.progress)
        page.started("https://bank.example.org:81/")
        assertEquals("bank.example.org", page.state.value.site)
    }

    @Test
    fun anAppLinkCannotLendThePageAnotherNameEither() {
        shadowOf(app).checkActivities(true)
        val page = shownPage(story)
        page.started(story)
        page.painted()
        val link = "intent://bank#Intent;scheme=nosuchapp;S.browser_fallback_url=https%3A%2F%2Fbank.example.org%3A81%2F;end"
        assertTrue(page.goesTo(link, tapped = true, redirect = false, mainFrame = true))
        settle()
        assertEquals("https://bank.example.org:81/", page.asked)
        assertEquals(story, page.state.value.address)
    }

    @Test
    fun aNoticeTriedAgainDoesNotShowThePageUnderItAsItsOwn() {
        val bank = "http://bank.example.org/"
        val page = shownPage(story)
        page.started(story)
        page.painted()
        page.goesTo(bank, tapped = false, redirect = false, mainFrame = true)
        settle()
        page.goesTo(bank, tapped = false, redirect = true, mainFrame = true)
        settle()
        assertEquals(BrowserPane.NotEncrypted, page.pane)
        page.reload()
        settle()
        assertEquals("bank.example.org", page.state.value.site)
        page.finished()
        assertFalse("the old page is done, not the bank's", page.state.value.visible)
        page.started("https://bank.example.org/")
        page.painted()
        assertTrue(page.state.value.isSecure)
    }

    @Test
    fun aPageShownInTwoPlacesForAMomentKeepsItsScreen() {
        val page = shownPage(null)
        // The same link again on top: the new place appears before the old one is gone.
        page.appear(app)
        page.disappear()
        page.openTyped("https://example.com")
        settle()
        assertNotNull(page.view.value)
        page.disappear()
    }

    @Test
    fun signInPagesAreNoticed() {
        val page = shownPage(story)
        page.started("https://news.example.com/login")
        assertTrue(page.state.value.looksLikeSignIn)
        page.started(story)
        assertFalse(page.state.value.looksLikeSignIn)
    }

    @Test
    fun theOldestOfManyPagesSleepsAndWakesWhereItWas() {
        val first = shownPage(story)
        first.started("https://news.example.com/second-page")
        val rest = (1..3).map { shownPage("https://example.com/$it") }
        assertNull("only three pages have a store", first.view.value)
        assertEquals("https://news.example.com/second-page", first.state.value.address)
        val stores = made.drop(1).map { it.second }
        assertEquals("no two pages share one", 3, stores.toSet().size)
        first.appear(app)
        settle()
        assertEquals("https://news.example.com/second-page", first.asked)
        assertNull(rest.first().view.value)
        assertNotNull(rest.last().view.value)
    }

    @Test
    fun closingLeavesNothingBehindAndLaterCallsDoNoHarm() {
        val page = shownPage(story)
        page.started(story)
        val view = page.view.value!!
        page.close()
        assertNull(page.view.value)
        assertTrue(shadowOf(view).wasDestroyCalled())
        assertTrue(shadowOf(view).wasClearCacheCalled())
        page.answer(Request("https://news.example.com/late.js"))
        page.settled()
        page.finished()
        page.reload()
        page.goBack()
        settle()
        assertNull(page.view.value)
    }

    @Test
    fun aMissingWebViewIsSaidSo() {
        val page = page(story) { _, _ -> error("No WebView installed") }
        page.appear(app)
        settle()
        assertEquals(BrowserPane.Unavailable, page.pane)
        assertEquals("the way to the person's browser stays", story, page.state.value.outsideAddress)
    }

    @Test
    fun openedEmptyItWaitsForAnAddress() {
        val page = shownPage(null)
        assertEquals(BrowserPane.Start, page.pane)
        assertNull(page.view.value)
        page.openTyped("https://example.com")
        settle()
        assertEquals("https://example.com", page.asked)
        assertFalse("a typed address is no tap in a feed", page.goesTo("https://x.com/someone", tapped = false, redirect = true, mainFrame = true))
    }
}
