package org.crux.ui.screen.browser

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale
import org.crux.data.adblock.PageRequest
import org.crux.data.adblock.RequestKind
import org.crux.data.adblock.StandIn
import org.crux.ui.screen.home.blockedTrackerResponse

/** One request as WebView shows it: where it goes, how, and its headers. What it is for is not said. */
internal data class SeenRequest(
    val url: String,
    val method: String = "GET",
    val isMainFrame: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
) {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

internal fun WebResourceRequest.seen(): SeenRequest =
    SeenRequest(
        url = url.toString(),
        method = method.orEmpty(),
        isMainFrame = isForMainFrame,
        headers = requestHeaders.orEmpty(),
    )

/** What a navigation inside a frame accepts. A script that wants a piece of HTML asks for less. */
private const val NAVIGATION_ACCEPT = "text/html,application/xhtml+xml"

/** The value page code gives this header. Older WebViews put the app's own name there instead. */
private const val SCRIPT_CALL = "XMLHttpRequest"

private val KINDS_BY_ENDING: Map<String, List<RequestKind>> =
    buildMap {
        listOf("js", "mjs").forEach { put(it, listOf(RequestKind.Script)) }
        put("css", listOf(RequestKind.Style))
        listOf("woff2", "woff", "ttf", "otf", "eot").forEach { put(it, listOf(RequestKind.Font)) }
        listOf("mp4", "webm", "m4v", "mov", "mp3", "m4a", "aac", "ogg", "oga", "ogv", "wav")
            .forEach { put(it, listOf(RequestKind.Media, RequestKind.Fetch)) }
        // Pieces of a stream are fetched by the player's script.
        listOf("m3u8", "mpd", "ts", "m4s").forEach { put(it, listOf(RequestKind.Fetch, RequestKind.Media)) }
        put("json", listOf(RequestKind.Fetch))
    }

/**
 * [request] in the words of the filter lists, or null when the blocker must not be asked: for the
 * page itself, for anything that is not a web address, and when nobody can say which page asked
 * (the lists would then take every request as one to a stranger).
 */
internal fun readRequest(
    request: SeenRequest,
    currentPage: String?,
): PageRequest? {
    if (request.isMainFrame || hostOf(request.url) == null) return null
    // A frame's own requests belong to the frame. A style sheet names itself as the referrer of
    // the pictures and fonts it loads, so the origin counts first where there is one.
    val page =
        sequenceOf(request.header("Origin"), request.header("Referer"), currentPage)
            .firstOrNull { hostOf(it) != null } ?: return null
    return PageRequest(url = request.url, pageUrl = page, kinds = kindsOf(request), method = request.method)
}

/**
 * The likely kinds of [request], best guess first. Only headers that Chromium really sets before
 * the app is asked are read; the Sec-Fetch ones come later. What still tells nothing is asked both
 * as a script and as a call from a script.
 */
private fun kindsOf(request: SeenRequest): List<RequestKind> {
    val accept = request.header("Accept").orEmpty().trim().lowercase(Locale.ROOT)
    val fromScript = request.header("X-Requested-With").equals(SCRIPT_CALL, ignoreCase = true)
    val sends = !request.method.equals("GET", ignoreCase = true) && !request.method.equals("HEAD", ignoreCase = true)
    return when {
        fromScript -> listOf(RequestKind.Fetch)
        accept.startsWith(NAVIGATION_ACCEPT) -> listOf(RequestKind.Frame)
        accept.startsWith("image/") -> listOf(RequestKind.Image)
        accept.startsWith("text/css") -> listOf(RequestKind.Style)
        sends && isPing(request) -> listOf(RequestKind.Ping, RequestKind.Fetch)
        sends -> listOf(RequestKind.Fetch, RequestKind.Ping)
        request.header("Range") != null -> listOf(RequestKind.Media, RequestKind.Fetch)
        else -> KINDS_BY_ENDING[endingOf(request.url)] ?: guess(accept, request)
    }
}

private fun guess(
    accept: String,
    request: SeenRequest,
): List<RequestKind> =
    when {
        accept.startsWith("text/html") || "application/json" in accept -> listOf(RequestKind.Fetch)
        request.header("Origin") != null -> listOf(RequestKind.Fetch, RequestKind.Script)
        else -> listOf(RequestKind.Script, RequestKind.Fetch)
    }

private fun isPing(request: SeenRequest): Boolean =
    request.header("Ping-To") != null ||
        request.header("Content-Type").orEmpty().startsWith("text/ping", ignoreCase = true)

/** `js` for `https://a.example/b/app.js?v=2`; empty when the path has no such ending. */
private fun endingOf(url: String): String {
    val path = url.substringBefore('#').substringBefore('?').substringAfter("://").substringAfter('/', "")
    return path.substringAfterLast('/').substringAfterLast('.', "").lowercase(Locale.ROOT)
}

private const val OK = 200
private const val FORBIDDEN = 403

/** A frame left without any content would show WebView's own "page not available" text. */
private const val EMPTY_FRAME = "<!doctype html><title></title>"

/**
 * What a stopped request gets. A call from a script gets an empty "all right", because scripts wait
 * for one ([origin] is the asking page, which must be named for the answer to count). Everything
 * else is refused plainly, as any server may, so the page's own handling of a missing script or
 * picture runs. An answer without a body stream can crash WebView, so there always is one.
 */
internal fun stoppedAnswer(
    kinds: List<RequestKind>,
    origin: String?,
): WebResourceResponse =
    when (kinds.firstOrNull()) {
        RequestKind.Fetch, RequestKind.Ping, null -> blockedTrackerResponse(origin)
        RequestKind.Frame -> refused("text/html", EMPTY_FRAME)
        else -> refused("text/plain", "")
    }

/** The harmless thing the lists name for a request: an empty script, a clear picture. It must be readable for [origin]. */
internal fun standInAnswer(
    standIn: StandIn,
    origin: String?,
): WebResourceResponse {
    val asker = origin?.takeIf { hostOf(it) != null }
    val whoMayRead =
        if (asker == null) emptyMap() else mapOf("Access-Control-Allow-Origin" to asker, "Access-Control-Allow-Credentials" to "true")
    val encoding = if (standIn.mimeType.startsWith("image/") || standIn.mimeType.startsWith("audio/")) null else "utf-8"
    return WebResourceResponse(standIn.mimeType, encoding, OK, "OK", whoMayRead, ByteArrayInputStream(standIn.body))
}

private fun refused(
    type: String,
    body: String,
): WebResourceResponse =
    WebResourceResponse(type, "utf-8", FORBIDDEN, "Forbidden", emptyMap(), ByteArrayInputStream(body.toByteArray()))
