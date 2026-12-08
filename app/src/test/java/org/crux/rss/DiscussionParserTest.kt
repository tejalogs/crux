package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscussionParserTest {
    private val pageUrl = "https://news.ycombinator.com/item?id=100"

    private fun commentRow(
        id: Int,
        indent: Int,
        user: String,
        body: String,
        cls: String = "c00",
    ) = """<tr class="athing comtr" id="$id"><td><table border="0"><tr><td class="ind" indent="$indent"><img src="s.gif" height="1" width="${indent * 40}"></td><td valign="top" class="votelinks"><center><a id='up_$id' href='vote?id=$id'><div class='votearrow'></div></a></center></td><td class="default"><div style="margin-top:2px"><span class="comhead"><a href="user?id=$user" class="hnuser">$user</a> <span class="age" title="2026-12-06T13:36:11 1796564171"><a href="item?id=$id">1 day ago</a></span></span></div><br><div class="comment"><div class="commtext $cls">$body</div><div class="reply"><p><font size="1"><u><a href="reply?id=$id">reply</a></u></font></div></div></td></tr></table></td></tr>"""

    private fun page(
        top: String = "",
        more: Boolean = false,
        comments: String =
            commentRow(1, 0, "alice", "First <i>comment</i><p>second para") +
                commentRow(2, 1, "bob", "A reply", "c5A") +
                commentRow(3, 0, "carol", "[deleted]"),
    ) = """<html><body><table><tr class="athing submission" id="100"><td class="title"><span class="titleline"><a href="https://example.com/story">Great story</a><span class="sitebit comhead"> (<a href="from?site=example.com"><span class="sitestr">example.com</span></a>)</span></span></td></tr><tr><td class="subtext"><span class="subline"><span class="score" id="score_100">1057 points</span> by <a href="user?id=x">x</a> | <a href="item?id=100">344&nbsp;comments</a></span></td></tr><tr><td><div class="toptext">$top</div></td></tr></table><table class="comment-tree">$comments</table>${if (more) "<a href=\"item?id=100&amp;p=2\" class=\"morelink\" rel=\"next\">More</a>" else ""}</body></html>"""

    @Test
    fun parsesHackerNewsStoryHeader() {
        val d = DiscussionParser.parseHackerNewsItemPage(page(), pageUrl)
        assertEquals(DiscussionSite.HACKER_NEWS, d.site)
        assertEquals("Great story", d.title)
        assertEquals("https://example.com/story", d.storyUrl)
        assertEquals(1057, d.score)
        assertEquals(344, d.commentCount)
        assertEquals("https://news.ycombinator.com/item?id=100", d.threadUrl)
        assertNull(d.storyTextHtml)
        assertFalse(d.hasMorePages)
    }

    @Test
    fun parsesCommentsDepthAuthorAndTimeAndSkipsDeleted() {
        val d = DiscussionParser.parseHackerNewsItemPage(page(), pageUrl)
        assertEquals(2, d.comments.size)
        val first = d.comments[0]
        assertEquals("alice", first.author)
        assertEquals(0, first.depth)
        assertTrue(first.html.contains("<i>comment</i>"))
        assertEquals(1796564171000L, first.createdAtMs)
        assertEquals(1, d.comments[1].depth)
        assertEquals("A reply", d.comments[1].html)
    }

    @Test
    fun fallsBackToTheIsoTitleWhenNoUnixTimeIsPresent() {
        assertEquals(1796564171000L, DiscussionParser.parseHackerNewsAge("2026-12-06T13:36:11"))
        assertNull(DiscussionParser.parseHackerNewsAge("garbage"))
        assertNull(DiscussionParser.parseHackerNewsAge(null))
    }

    @Test
    fun askHnTextAndMorelinkAreDetected() {
        val d = DiscussionParser.parseHackerNewsItemPage(page(top = "<p>Ask text</p>", more = true), pageUrl)
        assertEquals("<p>Ask text</p>", d.storyTextHtml)
        assertTrue(d.hasMorePages)
    }

    @Test
    fun selfPostLinkingToItsOwnItemPageHasNoStoryUrl() {
        val html = page().replace("https://example.com/story", "item?id=100")
        assertNull(DiscussionParser.parseHackerNewsItemPage(html, pageUrl).storyUrl)
    }

    @Test(expected = IllegalStateException::class)
    fun nonItemPageThrows() {
        DiscussionParser.parseHackerNewsItemPage("<html><body>nope</body></html>", pageUrl)
    }

    private val lobstersJson =
        """
        {"short_id":"ysw16u","title":"NSA advice","url":"https://nsa.gov/x","score":191,"comment_count":150,
         "description":"","comments_url":"https://lobste.rs/s/ysw16u/nsa_advice","submitter_user":"boramalper","tags":["security"],
         "comments":[
          {"created_at":"2026-12-02T13:40:51.285-06:00","is_deleted":false,"is_moderated":false,"score":100,"comment":"<p>top</p>","depth":0,"commenting_user":"chc4"},
          {"created_at":"2026-12-02T14:00:00.000-06:00","is_deleted":false,"is_moderated":false,"score":3,"comment":"<p>mid</p>","depth":1,"commenting_user":"bob"},
          {"created_at":"2026-12-02T14:10:00.000-06:00","is_deleted":false,"is_moderated":false,"score":1,"comment":"<p>deep</p>","depth":9,"commenting_user":{"username":"dan"}},
          {"created_at":"2026-12-02T14:20:00.000-06:00","is_deleted":true,"is_moderated":false,"score":0,"comment":"<p>gone</p>","depth":0,"commenting_user":"zed"},
          {"created_at":"2026-12-02T14:30:00.000-06:00","is_deleted":false,"is_moderated":true,"score":0,"comment":"<p>mod</p>","depth":0,"commenting_user":"eve"}
         ]}
        """.trimIndent()

    @Test
    fun parsesLobstersStoryAndComments() {
        val d = DiscussionParser.parseLobstersStoryJson(lobstersJson)
        assertEquals(DiscussionSite.LOBSTERS, d.site)
        assertEquals("NSA advice", d.title)
        assertEquals("https://nsa.gov/x", d.storyUrl)
        assertEquals(191, d.score)
        assertEquals(150, d.commentCount)
        assertNull(d.storyTextHtml)
        assertEquals("https://lobste.rs/s/ysw16u/nsa_advice", d.threadUrl)
        assertEquals(listOf(0, 1, 9), d.comments.map { it.depth })
        assertEquals(listOf("chc4", "bob", "dan"), d.comments.map { it.author })
        assertEquals(100, d.comments[0].score)
        assertEquals(1796240451285L, d.comments[0].createdAtMs)
    }

    @Test(expected = Exception::class)
    fun malformedLobstersJsonThrows() {
        DiscussionParser.parseLobstersStoryJson("<html>")
    }
}
