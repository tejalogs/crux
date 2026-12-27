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
    /** Only its first lines were kept, so the whole text is looked for before the post is made. */
    val isTeaser: Boolean = false,
) {
    /** The same source has the same key, so a double tap opens one sheet and not two. */
    val key: String get() = Integer.toHexString(listOf(source.url, source.title, source.text).hashCode())
}

/**
 * Keeps the text of an article while its post sheet is open. A route is saved as part of the screen's
 * state, which has little room, so the route carries only the key.
 *
 * It lives as long as the app does, and so do the open screens. What somebody changed in a post outlives
 * both, in [PostDraftStore].
 */
internal object PostRequests {
    /** The open sheet and a few before it; a whole article each is too much to keep them all. */
    private const val KEPT = 3

    private var requests: List<Pair<String, PostRequest>> = emptyList()

    @Synchronized
    fun put(request: PostRequest): String {
        val key = request.key
        requests = (requests.filter { it.first != key } + (key to request)).takeLast(KEPT)
        return key
    }

    /** The same request with more text, so that coming back to its sheet does not look for it again. */
    @Synchronized
    fun replace(
        key: String,
        request: PostRequest,
    ) {
        requests = requests.map { if (it.first == key) key to request else it }
    }

    @Synchronized
    fun get(key: String): PostRequest? = requests.firstOrNull { it.first == key }?.second
}

/** Opens the post sheet for [request]. */
internal fun UriHandler.openPostSheet(request: PostRequest) {
    val key = PostRequests.put(request)
    openUri(DeeplinkRoute.Status.PostFromArticle(key = key, title = request.source.title, url = request.source.url).toUri())
}
