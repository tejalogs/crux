package org.crux.ui.screen.browser

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.crux.data.adblock.BlockerKind
import org.crux.data.adblock.BlockerStatus
import org.crux.data.adblock.PageBlocker
import org.crux.data.adblock.PageCosmetics
import org.crux.data.adblock.PageRequest
import org.crux.data.adblock.StandIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What happens to the requests of a page: stopped, counted, answered, or let through. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class RequestGuardTest {
    private val page = "https://news.example.com/story"
    private val image = mapOf("Accept" to "image/avif,image/webp,*/*;q=0.8")
    private val frame = mapOf("Accept" to "text/html,application/xhtml+xml,*/*;q=0.8")

    private class Lists(
        val stops: (PageRequest) -> Boolean,
    ) : PageBlocker {
        override val status = MutableStateFlow(BlockerStatus(BlockerKind.HostList))

        override fun blocks(request: PageRequest) = stops(request)

        override fun cosmetics(pageUrl: String) = PageCosmetics.None

        override fun moreCss(
            classes: Collection<String>,
            ids: Collection<String>,
            exceptions: Set<String>,
        ) = ""
    }

    private fun guard(standIn: (PageRequest) -> StandIn? = { null }) =
        RequestGuard(Lists { "ads.example" in it.url }, standIn).apply { pageIs(page) }

    @Test
    fun aStoppedAdIsRefusedAndCountedOnce() {
        val guard = guard()
        val reply = guard.answer(SeenRequest("https://ads.example/a.js?x=1"))!!
        assertEquals(403, reply.statusCode)
        assertEquals("", reply.data.readBytes().decodeToString())
        guard.answer(SeenRequest("https://ads.example/a.js?x=2#y"))
        guard.answer(SeenRequest("https://ads.example/b.js"))
        assertEquals(2, guard.stopped.value.count)
        assertNull("everything else goes through", guard.answer(SeenRequest("https://news.example.com/app.js")))
        assertEquals(2, guard.stopped.value.count)
    }

    @Test
    fun aCallFromAScriptGetsAnEmptyAnswerItMayRead() {
        val reply = guard().answer(SeenRequest("https://ads.example/log", "POST", headers = mapOf("Origin" to "https://news.example.com")))!!
        assertEquals(204, reply.statusCode)
        assertEquals("https://news.example.com", reply.responseHeaders["Access-Control-Allow-Origin"])
        assertEquals("true", reply.responseHeaders["Access-Control-Allow-Credentials"])
    }

    @Test
    fun aStoppedFrameIsAnEmptyPageAndNotAnErrorPage() {
        val reply = guard().answer(SeenRequest("https://ads.example/f", headers = frame))!!
        assertEquals("text/html", reply.mimeType)
        assertTrue(reply.data.readBytes().isNotEmpty())
    }

    @Test
    fun whatTheListsNameInsteadIsUsed() {
        val guard = guard(standIn = { StandIn("application/javascript", "/**/".toByteArray()) })
        val reply = guard.answer(SeenRequest("https://ads.example/a.js", headers = mapOf("Origin" to "https://news.example.com")))!!
        assertEquals(200, reply.statusCode)
        assertEquals("/**/", reply.data.readBytes().decodeToString())
        assertEquals("https://news.example.com", reply.responseHeaders["Access-Control-Allow-Origin"])
        assertEquals("it was stopped all the same", 1, guard.stopped.value.count)
    }

    @Test
    fun onlyFramesAndPicturesLeaveAHoleToFoldUp() {
        val guard = guard()
        guard.answer(SeenRequest("https://ads.example/f?x=1#slot", headers = frame))
        guard.answer(SeenRequest("https://ads.example/p.gif?y", headers = image))
        guard.answer(SeenRequest("https://ads.example/a.js"))
        assertEquals(setOf("https://ads.example/f?x=1", "https://ads.example/p.gif?y"), guard.stopped.value.empties.toSet())
    }

    @Test
    fun thePageItselfIsNeverStopped() {
        assertNull(guard().answer(SeenRequest("https://ads.example/", isMainFrame = true)))
    }

    @Test
    fun aSiteTheAdsWereLetThroughOnIsLeftAloneUntilItIsTurnedOnAgain() {
        val guard = guard()
        guard.setBlocking(page, on = false)
        assertEquals(Blocking.Off, guard.blockingOn("https://shop.example.com/"))
        assertNull(guard.answer(SeenRequest("https://ads.example/a.js")))
        assertEquals(0, guard.stopped.value.count)
        guard.pageIs("https://other.org/")
        assertNotNull("another site is not affected", guard.answer(SeenRequest("https://ads.example/a.js")))
        guard.pageIs(page)
        guard.setBlocking("https://example.com/", on = true)
        assertNotNull(guard.answer(SeenRequest("https://ads.example/a.js")))
    }

    @Test
    fun theSitesPeopleSignInToAreNeverTouched() {
        val guard = guard()
        guard.pageIs("https://help.instagram.com/1")
        assertEquals(Blocking.LeftAlone, guard.blockingOn("https://help.instagram.com/1"))
        assertNull(guard.answer(SeenRequest("https://ads.example/a.js", headers = mapOf("Referer" to "https://frame.example.org/"))))
    }

    @Test
    fun aNewPageStartsAtZeroAndADownloadLeavesTheOldNumber() {
        val guard = guard()
        guard.answer(SeenRequest("https://ads.example/a.js"))
        guard.pageAskedFor("https://news.example.com/next")
        assertEquals(0, guard.stopped.value.count)
        guard.oldPageStays()
        assertEquals(1, guard.stopped.value.count)
        guard.pageAskedFor("https://news.example.com/next")
        guard.pageIs("https://other.org/")
        guard.oldPageStays()
        assertEquals("the new page is there, so nothing comes back", 0, guard.stopped.value.count)
    }

    /** A site's service worker can hand over a page that was never asked for on the way we watch. */
    @Test
    fun aPageOutOfAServiceWorkerStartsAtZeroToo() {
        val guard = guard()
        guard.answer(SeenRequest("https://ads.example/a.js"))
        guard.pageStarts("https://news.example.com/next")
        assertEquals(0, guard.stopped.value.count)
        guard.pageAskedFor("https://news.example.com/next")
        guard.answer(SeenRequest("https://ads.example/b.js"))
        guard.pageIs("https://news.example.com/third")
        guard.pageStarts("https://news.example.com/third")
        assertEquals("what an ordinary page asked for before it began counts", 1, guard.stopped.value.count)
        guard.pageAskedFor("https://news.example.com/next")
        guard.oldPageStays()
        guard.pageStarts("https://news.example.com/fourth")
        assertEquals("a file in between changes nothing", 0, guard.stopped.value.count)
    }

    /** The first requests of a page can come before WebView says that the page has begun. */
    @Test
    fun whatTheNextSiteAsksForEarlyIsNotLetThroughBecauseOfTheLastOne() {
        val guard = guard()
        guard.setBlocking(page, on = false)
        guard.pageAskedFor("https://other.org/")
        assertNotNull(guard.answer(SeenRequest("https://ads.example/a.js")))
        val fromTheOldPage = mapOf("Referer" to page)
        assertNull("the last page is still there until then", guard.answer(SeenRequest("https://ads.example/a.js", headers = fromTheOldPage)))
        guard.oldPageStays()
        assertNull("it was a file", guard.answer(SeenRequest("https://ads.example/a.js")))
    }

    /** An empty answer (204) or a stopped load: WebView says it is done with an address that never began. */
    @Test
    fun anAddressThatBringsNoPageLeavesTheOldOneInPlace() {
        val guard = guard()
        guard.answer(SeenRequest("https://ads.example/a.js"))
        guard.setBlocking(page, on = false)
        guard.pageAskedFor("https://other.org/ping")
        guard.doneWith(page)
        assertNotNull("the old page being done says nothing about the next", guard.answer(SeenRequest("https://ads.example/b.js")))
        guard.doneWith("https://other.org/ping")
        assertNull("the old page asks again", guard.answer(SeenRequest("https://ads.example/b.js")))
        assertEquals(1, guard.stopped.value.count)
        guard.pageAskedFor("https://other.org/")
        guard.pageStarts("https://other.org/")
        guard.answer(SeenRequest("https://ads.example/c.js"))
        guard.doneWith("https://other.org/")
        assertEquals("a page that did begin is not taken back", 1, guard.stopped.value.count)
        assertNotNull(guard.answer(SeenRequest("https://ads.example/d.js")))
    }

    /** Two quick taps: the first address is given up for the second, and that one is a file. */
    @Test
    fun theOldNumberOutlastsAnAddressThatWasGivenUp() {
        val guard = guard()
        guard.answer(SeenRequest("https://ads.example/a.js"))
        guard.pageAskedFor("https://news.example.com/one")
        guard.pageAskedFor("https://news.example.com/two.pdf")
        guard.oldPageStays()
        assertEquals(1, guard.stopped.value.count)
    }

    @Test
    fun aSiteTheAdsWereLetThroughOnGetsThemFromTheStart() {
        val guard = guard()
        guard.setBlocking("https://other.org/", on = false)
        guard.pageAskedFor("https://short.example/x")
        guard.pageGoesOnTo("https://www.other.org/")
        assertNull(guard.answer(SeenRequest("https://ads.example/a.js")))
        assertNotNull(guard.answer(SeenRequest("https://ads.example/a.js", headers = mapOf("Referer" to page))))
    }

    @Test
    fun betweenTwoPagesASitePeopleSignInToIsNotTouchedEither() {
        val help = "https://help.instagram.com/1"
        val coming = guard()
        coming.pageAskedFor(help)
        assertNull(coming.answer(SeenRequest("https://ads.example/a.js")))
        val leaving = guard().apply { pageIs(help) }
        leaving.pageAskedFor(page)
        assertNull("nobody says which of the two asks", leaving.answer(SeenRequest("https://ads.example/a.js")))
        leaving.pageStarts(page)
        assertNotNull(leaving.answer(SeenRequest("https://ads.example/a.js")))
    }

    @Test
    fun aMistakeInTheBlockerLetsTheRequestThrough() {
        val guard = RequestGuard(Lists { error("broken") }).apply { pageIs(page) }
        assertNull(guard.answer(SeenRequest("https://ads.example/a.js")))
        assertNull(guard(standIn = { error("broken") }).answer(SeenRequest("https://ads.example/a.js")))
    }

    @Test
    fun manyThreadsAtOnceLoseNoCount() {
        val guard = guard()
        val pool = Executors.newFixedThreadPool(8)
        val done = CountDownLatch(400)
        repeat(400) { n -> pool.execute { guard.answer(SeenRequest("https://ads.example/$n.js")); done.countDown() } }
        assertTrue(done.await(20, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(400, guard.stopped.value.count)
        repeat(1200) { n -> guard.answer(SeenRequest("https://ads.example/more/$n.js")) }
        assertEquals("a page that never stops asking", 999, guard.stopped.value.count)
    }
}
