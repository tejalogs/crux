package org.crux.ui.screen.status.action

import androidx.compose.ui.platform.UriHandler
import org.crux.data.ai.scribe.PostSource
import org.crux.ui.route.DeeplinkRoute
import org.crux.ui.route.toUri

/** An article or a saved post on its way to the post sheet. */
internal data class PostRequest(
    val source: PostSource,
    /** The story's address as its feed gave it, so the Digest can learn that it was used. Null for the rest. */
    val feedLink: String? = null,
) {
    /** The same source has the same key, so a double tap opens one sheet and not two. */
    val key: String get() = Integer.toHexString(listOf(source.url, source.title, source.text).hashCode())
}

/**
 * Keeps the text of an article while its post sheet is open. A route is saved as part of the screen's
 * state, which has little room, so the route carries only the key.
 *
 * It lives as long as the app does. When Android ends the app the text is gone, and the sheet says so.
 */
internal object PostRequests {
    /** The open sheet and a few before it; a whole article each is too much to keep them all. */
    private const val KEPT = 3

    private var requests: List<PostRequest> = emptyList()

    @Synchronized
    fun put(request: PostRequest): String {
        requests = (requests.filter { it.key != request.key } + request).takeLast(KEPT)
        return request.key
    }

    @Synchronized
    fun get(key: String): PostRequest? = requests.firstOrNull { it.key == key }
}

/** Opens the post sheet for [request]. */
internal fun UriHandler.openPostSheet(request: PostRequest) {
    val key = PostRequests.put(request)
    openUri(DeeplinkRoute.Status.PostFromArticle(key = key, title = request.source.title, url = request.source.url).toUri())
}
