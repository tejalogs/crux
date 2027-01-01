package org.crux.ui.screen.status.action

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.crux.data.ai.scribe.PostSource
import org.crux.data.readinglist.ReadingListItem
import org.crux.data.repository.DebugRepository
import org.crux.rss.FULL_BODY_MIN_WORDS
import org.crux.rss.RssDocument
import org.crux.rss.RssDocumentSource
import org.crux.rss.countWords
import org.crux.rss.countWordsInHtml
import org.crux.ui.screen.home.platformDisplayName
import java.net.URI
import java.net.URISyntaxException

private const val RSS = "rss"
private const val REDDIT = "reddit"
private const val SHORTEST_SITE_NAME = 4

/** After this the post is made from what was saved, rather than keeping somebody waiting. */
private const val LONGEST_WAIT_MILLIS = 15_000L

/** A discussion page is longer than a story too, but it is not the story. */
private val WHOLE_ARTICLES = setOf(RssDocumentSource.Full, RssDocumentSource.OfflineCache, RssDocumentSource.FeedFull)

/**
 * An article that is open in the reader.
 *
 * @param feedLink its address as the feed gave it.
 * @param shownLink the address as it goes into the post, without tracking.
 */
internal fun postRequestFor(
    document: RssDocument,
    feedLink: String,
    shownLink: String,
    listTitle: String?,
): PostRequest =
    PostRequest(
        source =
            PostSource(
                // Without a title it would be taken for somebody's post on a social site.
                title = document.title.ifBlank { listTitle.orEmpty() }.ifBlank { document.siteName.orEmpty() }.ifBlank { shownLink },
                text = document.textContent,
                html = document.contentHtml.takeIf { it.isNotBlank() },
                author = document.byline.orEmpty(),
                siteName = document.siteName.orEmpty(),
                url = shownLink,
            ),
        feedLink = feedLink,
    )

/** Something from the Reading List: an article from a feed, or a post from a social site. */
internal fun postRequestFor(
    item: ReadingListItem,
    shownLink: String,
): PostRequest {
    val platform = item.platformId.trim().lowercase()
    val html = item.contentHtml?.takeIf { textLength(it) > item.contentText.length }
    val author = item.authorName.ifBlank { item.authorHandle.takeIf { platform != RSS }.orEmpty() }
    if (platform != RSS) {
        // Only Reddit posts have a title; elsewhere the saved one is just the start of the text.
        val title = if (platform == REDDIT) item.title else ""
        return PostRequest(PostSource(title, item.contentText, html, author, platformDisplayName(platform), shownLink))
    }
    val isSiteName = isNameOfSite(author, shownLink)
    return PostRequest(
        source =
            PostSource(
                title = item.title.ifBlank { shownLink },
                // A story without a summary is saved with its title in place of a text.
                text = item.contentText.takeUnless { it.trim() == item.title.trim() }.orEmpty(),
                html = html,
                author = if (isSiteName) "" else author,
                siteName = if (isSiteName) author else "",
                url = shownLink,
            ),
        feedLink = item.sourceUrl,
        isTeaser = (countWordsInHtml(html) ?: countWords(item.contentText)) < FULL_BODY_MIN_WORDS,
    )
}

/**
 * A story saved from its card has only the feed's first lines. [load] gives the text the reader shows,
 * kept on this phone or fetched; without one, the post is made from what was saved.
 */
internal suspend fun PostRequest.withFullText(load: suspend (link: String) -> RssDocument): PostRequest {
    val link = feedLink?.takeIf { isTeaser } ?: return this
    val document =
        try {
            withTimeoutOrNull(LONGEST_WAIT_MILLIS) { load(link) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugRepository.error(e)
            null
        }
    val saved = countWordsInHtml(source.html) ?: countWords(source.text)
    val isFuller = document != null && document.source in WHOLE_ARTICLES && countWords(document.textContent) > saved
    return copy(isTeaser = false, source = if (document != null && isFuller) source.filledFrom(document) else source)
}

private fun PostSource.filledFrom(document: RssDocument): PostSource =
    copy(
        text = document.textContent,
        html = document.contentHtml.takeIf { it.isNotBlank() },
        author = document.byline?.takeUnless { it.isBlank() || isNameOfSite(it, url) } ?: author,
        siteName = document.siteName?.takeUnless { it.isBlank() } ?: siteName,
    )

/** A story without an author is saved under its feed's name, and a site must not be named as a writer. */
private fun isNameOfSite(
    name: String,
    url: String,
): Boolean {
    val letters = name.lowercase().filter { it.isLetterOrDigit() }
    val host =
        try {
            URI(url.trim()).host.orEmpty()
        } catch (_: URISyntaxException) {
            // An address that cannot be read names no site; the name then stays with the author.
            ""
        }
    return letters.length >= SHORTEST_SITE_NAME && letters in host.lowercase().filter { it.isLetterOrDigit() }
}

/** About how much there is to read in [html]; good enough to tell a summary from a whole article. */
private fun textLength(html: String): Int {
    var isInTag = false
    return html.count { char ->
        when (char) {
            '<' -> isInTag = true
            '>' -> isInTag = false
        }
        !isInTag && char != '>'
    }
}
