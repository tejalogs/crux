package org.crux.ui.screen.status.action

import androidx.compose.ui.platform.UriHandler
import kotlinx.coroutines.test.runTest
import org.crux.data.ai.scribe.PostSource
import org.crux.data.readinglist.ReadingListItem
import org.crux.rss.RssDocument
import org.crux.rss.RssDocumentSource
import org.crux.ui.route.DeeplinkRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PostRequestsTest {
    private val link = "https://www.coastletters.example/harbour"

    private fun article(at: Int) = PostRequest(PostSource("Story $at", "Text $at", url = "$link/$at"))

    @Test
    fun aTextIsFoundByItsKeyAndTheOldestOnesAreLetGo() {
        val keys = (1..5).map { PostRequests.put(article(it)) }
        assertEquals(article(5), PostRequests.get(keys[4]))
        assertNotNull(PostRequests.get(keys[2]))
        assertNull(PostRequests.get(keys[0]))
        assertNull(PostRequests.get("no such key"))
    }

    @Test
    fun aDoubleTapGivesTheSameRoute() {
        assertEquals(PostRequests.put(article(1)), PostRequests.put(article(1)))
    }

    @Test
    fun theRouteStaysSmallHoweverLongTheArticleIs() {
        var opened = ""
        val opener =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened = uri
                }
            }
        val request = PostRequest(PostSource("A long read", "word ".repeat(50_000), url = link))
        opener.openPostSheet(request)
        val route = DeeplinkRoute.parse(opened) as DeeplinkRoute.Status.PostFromArticle
        assertEquals("A long read" to link, route.title to route.url)
        assertEquals(request, PostRequests.get(route.key))
        assertTrue(opened.length < 1_000)
    }

    @Test
    fun theReadersArticleKeepsItsPartsApart() {
        val document = RssDocument("The harbour", "<p>Text</p>", "Text", byline = "Mira Holt", siteName = "Coast Letters")
        val request = postRequestFor(document, feedLink = "$link?utm_source=feed", shownLink = link, listTitle = "In the list")
        assertEquals(PostSource("The harbour", "Text", "<p>Text</p>", "Mira Holt", "Coast Letters", link), request.source)
        assertEquals("$link?utm_source=feed", request.feedLink)
    }

    @Test
    fun anArticleWithoutATitleIsNotTakenForASocialPost() {
        val document = RssDocument("", "", "Text", byline = "Mira Holt")
        assertEquals("In the list", postRequestFor(document, link, link, listTitle = "In the list").source.title)
        assertEquals(link, postRequestFor(document, link, link, listTitle = null).source.title)
    }

    private fun saved(
        platform: String,
        text: String,
        html: String? = null,
        title: String = "The harbour",
        author: String = "Mira Holt",
    ) = ReadingListItem(
        id = "1", title = title, authorName = author, authorHandle = "@mira", contentText = text, contentHtml = html,
        sourceUrl = link, platformId = platform, savedAtTimestamp = 0,
    )

    @Test
    fun aSavedArticleUsesItsWholeTextWhenThereIsMoreOfIt() {
        val whole = "<p>" + "The harbour closed after the storm. ".repeat(20) + "</p>"
        assertEquals(whole, postRequestFor(saved("rss", "A teaser.", whole), link).source.html)
        // Tags are no text: this has less to read than the plain version.
        val tags = "<p class=\"a very long class name for so little\">Little.</p>"
        assertNull(postRequestFor(saved("rss", "A teaser that is longer.", tags), link).source.html)
    }

    private val whole = RssDocument("The harbour", "<p>Whole.</p>", "The harbour closed. ".repeat(20), byline = "Ada Finch", siteName = "Coast Letters")

    @Test
    fun aStorySavedFromItsCardGetsTheTextTheReaderShows() =
        runTest {
            val saved = postRequestFor(saved("rss", "A teaser.", author = "Coast Letters"), link)
            var asked = emptyList<String>()
            val full = saved.withFullText { asked = asked + it; whole }
            assertEquals(listOf(link), asked)
            assertEquals(PostSource("The harbour", whole.textContent, "<p>Whole.</p>", "Ada Finch", "Coast Letters", link), full.source)
            assertEquals("looked for once", full, full.withFullText { error("again") })
        }

    @Test
    fun withoutAFullerTextTheSavedOneServes() =
        runTest {
            val saved = postRequestFor(saved("rss", "The harbour closed after the storm."), link)
            assertEquals(saved.source, saved.withFullText { error("no connection") }.source)
            assertEquals(saved.source, saved.withFullText { whole.copy(textContent = "Little.") }.source)
            assertEquals("comments are not the story", saved.source, saved.withFullText { whole.copy(source = RssDocumentSource.Discussion) }.source)
        }

    @Test
    fun wholeTextsAndSocialPostsAreNotLookedFor() =
        runTest {
            val long = postRequestFor(saved("rss", "A teaser.", "<p>" + "word ".repeat(700) + "</p>"), link)
            val social = postRequestFor(saved("mastodon", "I fixed it."), link)
            listOf(long, social).forEach { assertEquals(it, it.withFullText { error("not needed") }) }
        }

    @Test
    fun theFullerTextIsFoundUnderTheSameKey() {
        val key = PostRequests.put(article(7))
        PostRequests.replace(key, article(8))
        assertEquals(article(8), PostRequests.get(key))
    }

    @Test
    fun aStorySavedWithoutTextHasOnlyItsTitle() {
        assertEquals("", postRequestFor(saved("rss", "The harbour"), link).source.text)
    }

    @Test
    fun aFeedsNameIsTheSiteAndNotTheWriter() {
        val byFeed = postRequestFor(saved("rss", "Text.", author = "Coast Letters"), link).source
        assertEquals("" to "Coast Letters", byFeed.author to byFeed.siteName)
        val byPerson = postRequestFor(saved("rss", "Text."), link).source
        assertEquals("Mira Holt" to "", byPerson.author to byPerson.siteName)
        assertEquals("Mira Holt", postRequestFor(saved("rss", "Text."), "not an address").source.author)
    }

    @Test
    fun aSocialPostHasAWriterAndASiteButNoTitle() {
        val request = postRequestFor(saved("mastodon", "I fixed it.", title = "I fixed…"), link)
        assertEquals(PostSource("", "I fixed it.", null, "Mira Holt", "Mastodon", link), request.source)
        assertNull("only stories from feeds teach the Digest", request.feedLink)
        assertEquals("@mira", postRequestFor(saved("mastodon", "I fixed it.", author = ""), link).source.author)
    }

    @Test
    fun aRedditPostKeepsItsTitle() {
        assertEquals("The harbour", postRequestFor(saved("reddit", "Text."), link).source.title)
    }
}
