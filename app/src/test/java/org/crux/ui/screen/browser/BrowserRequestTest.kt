package org.crux.ui.screen.browser

import org.crux.data.adblock.RequestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a request is for, read from the little WebView tells about it. */
class BrowserRequestTest {
    private val page = "https://news.example.com/story"

    private fun kinds(
        url: String,
        method: String = "GET",
        vararg headers: Pair<String, String>,
    ): List<RequestKind> = readRequest(SeenRequest(url, method, false, mapOf(*headers)), page)!!.kinds

    @Test
    fun thePageItselfIsNeverAsked() {
        assertNull(readRequest(SeenRequest(page, "GET", isMainFrame = true), page))
    }

    @Test
    fun onlyWebAddressesAreAsked() {
        listOf("data:image/png;base64,AAAA", "blob:https://news.example.com/1", "about:blank", "")
            .forEach { assertNull(it, readRequest(SeenRequest(it), page)) }
    }

    @Test
    fun aFrameIsToldByWhatItAccepts() {
        val navigation = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8"
        assertEquals(listOf(RequestKind.Frame), kinds("https://ads.example.net/frame", headers = arrayOf("Accept" to navigation)))
        assertEquals(
            "a script that asks for a piece of a page is no frame",
            listOf(RequestKind.Fetch),
            kinds("https://news.example.com/part", headers = arrayOf("Accept" to "text/html, */*; q=0.01", "X-Requested-With" to "XMLHttpRequest")),
        )
    }

    @Test
    fun imagesAndStyleSheetsAreToldByWhatTheyAccept() {
        val image = "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"
        assertEquals(listOf(RequestKind.Image), kinds("https://t.example.net/collect?x=1", headers = arrayOf("accept" to image)))
        assertEquals(listOf(RequestKind.Style), kinds("https://cdn.example.net/a", headers = arrayOf("Accept" to "text/css,*/*;q=0.1")))
    }

    @Test
    fun anythingSentToASiteIsACallOrAPing() {
        assertEquals(listOf(RequestKind.Fetch, RequestKind.Ping), kinds("https://t.example.net/log", "POST"))
        assertEquals(
            listOf(RequestKind.Ping, RequestKind.Fetch),
            kinds("https://t.example.net/log", "POST", "Content-Type" to "text/ping"),
        )
        assertEquals(listOf(RequestKind.Ping, RequestKind.Fetch), kinds("https://t.example.net/log", "post", "Ping-To" to "https://x.example"))
    }

    @Test
    fun aRangeMeansSoundOrVideo() {
        assertEquals(listOf(RequestKind.Media, RequestKind.Fetch), kinds("https://cdn.example.net/v", headers = arrayOf("Range" to "bytes=0-")))
    }

    @Test
    fun theEndOfTheAddressTellsScriptsFontsAndMedia() {
        val any = "Accept" to "*/*"
        mapOf(
            "https://cdn.example.net/app.js?v=2" to listOf(RequestKind.Script),
            "https://cdn.example.net/app.MJS" to listOf(RequestKind.Script),
            "https://cdn.example.net/a.woff2#x" to listOf(RequestKind.Font),
            "https://cdn.example.net/clip.mp4" to listOf(RequestKind.Media, RequestKind.Fetch),
            "https://cdn.example.net/live.m3u8" to listOf(RequestKind.Fetch, RequestKind.Media),
            "https://cdn.example.net/more.css" to listOf(RequestKind.Style),
            "https://cdn.example.net/data.json" to listOf(RequestKind.Fetch),
        ).forEach { (url, expected) -> assertEquals(url, expected, kinds(url, headers = arrayOf(any))) }
    }

    @Test
    fun aNameInTheQueryIsNotTheEndOfTheAddress() {
        assertEquals(
            listOf(RequestKind.Script, RequestKind.Fetch),
            kinds("https://t.example.net/get?file=app.js", headers = arrayOf("Accept" to "*/*")),
        )
    }

    @Test
    fun aCallIsToldByItsHeaders() {
        val url = "https://api.example.net/items"
        assertEquals(listOf(RequestKind.Fetch), kinds(url, headers = arrayOf("X-Requested-With" to "XMLHttpRequest")))
        assertEquals(listOf(RequestKind.Fetch), kinds(url, headers = arrayOf("Accept" to "application/json, text/plain, */*")))
        assertEquals(listOf(RequestKind.Fetch, RequestKind.Script), kinds(url, headers = arrayOf("Accept" to "*/*", "Origin" to "https://news.example.com")))
    }

    @Test
    fun theNameOfTheAppInAHeaderSaysNothing() {
        // Older WebViews put the app's own name there on every request.
        assertEquals(
            listOf(RequestKind.Script, RequestKind.Fetch),
            kinds("https://t.example.net/x", headers = arrayOf("X-Requested-With" to "org.some.app")),
        )
    }

    @Test
    fun aRequestThatTellsNothingIsAskedAsScriptAndAsCall() {
        assertEquals(listOf(RequestKind.Script, RequestKind.Fetch), kinds("https://t.example.net/x"))
    }

    @Test
    fun theRequestBelongsToTheFrameThatMadeIt() {
        fun pageOf(vararg headers: Pair<String, String>) =
            readRequest(SeenRequest("https://t.example.net/x", headers = mapOf(*headers)), page)!!.pageUrl
        assertEquals("https://frame.example.org", pageOf("Origin" to "https://frame.example.org", "Referer" to "https://cdn.example.net/a.css"))
        assertEquals("https://frame.example.org/ad", pageOf("Origin" to "null", "referer" to "https://frame.example.org/ad"))
        assertEquals("without either it is the page's own", page, pageOf())
        assertEquals(page, pageOf("Origin" to "", "Referer" to "about:srcdoc"))
    }

    @Test
    fun theBlockerIsToldHowARequestIsSent() {
        listOf("GET", "POST", "PUT").forEach { method ->
            assertEquals(method, readRequest(SeenRequest("https://t.example.net/x", method), page)!!.method)
        }
    }

    @Test
    fun withoutAnyPageNothingIsAsked() {
        // The lists would take every request as one to a stranger.
        assertNull(readRequest(SeenRequest("https://t.example.net/x"), null))
        assertNull(readRequest(SeenRequest("https://t.example.net/x"), "about:blank"))
    }
}
