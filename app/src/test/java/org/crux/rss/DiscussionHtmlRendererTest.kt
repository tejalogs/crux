package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscussionHtmlRendererTest {
    private val labels =
        DiscussionLabels(
            siteLine = { "Discussion on $it" },
            points = { "$it points" },
            empty = "No comments yet",
            truncated = { "Showing the first $it comments." },
            continueOn = { "Continue on $it" },
            readArticle = "Read the article",
        )

    private fun comment(
        depth: Int = 0,
        html: String = "<p>hi</p>",
        author: String? = "alice",
    ) = DiscussionComment(author = author, depth = depth, html = html)

    private fun discussion(
        comments: List<DiscussionComment>,
        more: Boolean = false,
    ) = ParsedDiscussion(
        site = DiscussionSite.HACKER_NEWS,
        title = "T",
        storyUrl = "https://example.com/a",
        storyTextHtml = null,
        score = 12,
        commentCount = comments.size,
        comments = comments,
        hasMorePages = more,
        threadUrl = "https://news.ycombinator.com/item?id=1",
    )

    private fun render(
        d: ParsedDiscussion,
        max: Int = 300,
    ) = DiscussionHtmlRenderer.render(d, labels, nowMs = 1_796_564_171_000L + 3 * 3_600_000L, maxComments = max)

    @Test
    fun indentDepthIsCappedAtFour() {
        val html = render(discussion(listOf(comment(depth = 9))))
        assertEquals(4, "<blockquote>".toRegex().findAll(html).count())
        assertEquals(4, "</blockquote>".toRegex().findAll(html).count())
    }

    @Test
    fun truncatesAtMaxCommentsWithContinueLink() {
        val html = render(discussion((1..5).map { comment(html = "<p>c$it</p>") }), max = 3)
        assertTrue(html.contains("c3"))
        assertFalse(html.contains("c4"))
        assertTrue(html.contains("Showing the first 3 comments."))
        assertTrue(html.contains("Continue on Hacker News"))
        assertTrue(html.contains("href=\"https://news.ycombinator.com/item?id=1\""))
    }

    @Test
    fun noContinueLinkWhenEverythingIsShown() {
        val html = render(discussion(listOf(comment())))
        assertFalse(html.contains("Continue on"))
    }

    @Test
    fun morePagesAloneAddsTheContinueLink() {
        val html = render(discussion(listOf(comment()), more = true))
        assertTrue(html.contains("Continue on Hacker News"))
        assertFalse(html.contains("Showing the first"))
    }

    @Test
    fun emptyThreadShowsTheEmptyText() {
        assertTrue(render(discussion(emptyList())).contains("No comments yet"))
    }

    @Test
    fun headerHasPointsAndReadArticleLink() {
        val html = render(discussion(listOf(comment())))
        assertTrue(html.contains("12 points"))
        assertTrue(html.contains("Read the article"))
        assertTrue(html.contains("href=\"https://example.com/a\""))
    }

    @Test
    fun metaLineShowsAuthorAndAge() {
        val html = render(discussion(listOf(comment().copy(createdAtMs = 1_796_564_171_000L))))
        assertTrue(html.contains("<strong>alice</strong> · 3h"))
    }

    @Test
    fun sanitizerRemovesScriptStyleFramesImagesFormsAndHandlers() {
        val dirty =
            """<p onclick="x()">a<script>alert(1)</script><style>p{}</style><iframe src="https://e.com"></iframe>""" +
                """<img src="https://e.com/i.png" onerror="x()"><form action="/x"><input></form><object data="x"></object>""" +
                """<a href="javascript:alert(1)">bad</a><a href="https://ok.example/x" onmouseover="y()">ok</a></p>"""
        val html = render(discussion(listOf(comment(html = dirty))))
        listOf("<script", "alert(1)", "<style", "<iframe", "<img", "<form", "<input", "<object", "onclick", "onerror", "onmouseover", "javascript:")
            .forEach { assertFalse("leaked $it in $html", html.contains(it)) }
        assertTrue(html.contains("href=\"https://ok.example/x\""))
        assertTrue(html.contains("rel=\"nofollow noopener\""))
    }

    @Test
    fun sanitizerDropsRelativeAndNonHttpLinksButKeepsText() {
        val out = DiscussionHtmlRenderer.sanitize("""<a href="item?id=5">rel</a> <a href="ftp://x/y">ftp</a> <a href="mailto:a@b.c">mail</a>""")
        assertFalse(out.contains("href"))
        assertTrue(out.contains("rel"))
    }

    @Test
    fun escapesAuthorNames() {
        val html = render(discussion(listOf(comment(author = "<b>x</b>"))))
        assertTrue(html.contains("&lt;b&gt;x&lt;/b&gt;"))
    }

    @Test
    fun ageLabelBuckets() {
        val now = 10_000_000_000L
        assertEquals("1m", DiscussionHtmlRenderer.ageLabel(now - 5_000, now))
        assertEquals("5m", DiscussionHtmlRenderer.ageLabel(now - 5 * 60_000, now))
        assertEquals("2d", DiscussionHtmlRenderer.ageLabel(now - 2 * 86_400_000L, now))
        assertEquals("2mo", DiscussionHtmlRenderer.ageLabel(now - 65 * 86_400_000L, now))
        assertEquals("1y", DiscussionHtmlRenderer.ageLabel(now - 400 * 86_400_000L, now))
        assertNull(DiscussionHtmlRenderer.ageLabel(now + 1, now))
    }
}
