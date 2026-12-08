package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RssFeedParserDiscussionTest {
    private fun parse(
        xml: String,
        url: String = "https://example.org/feed",
    ) = RssFeedParser.parse(xml, url, nowMillis = 1_700_000_000_000L)

    @Test
    fun hackerNewsCommentsElementBecomesCommentsUrl() {
        val feed =
            parse(
                """
                <rss version="2.0"><channel><title>Hacker News</title><link>https://news.ycombinator.com/</link>
                <item><title>A story</title><link>https://example.com/story</link>
                <pubDate>Mon, 07 Dec 2026 10:00:00 GMT</pubDate>
                <comments>https://news.ycombinator.com/item?id=50783703</comments>
                <description><![CDATA[<a href="https://news.ycombinator.com/item?id=50783703">Comments</a>]]></description>
                </item></channel></rss>
                """.trimIndent(),
            )
        val a = feed.articles.single()
        assertEquals("https://news.ycombinator.com/item?id=50783703", a.commentsUrl)
        assertEquals("https://example.com/story", a.link)
        assertNull(a.commentCount)
    }

    @Test
    fun lobstersCommentsPlaceholderGivesEmptySnippetAndNullSummary() {
        val feed =
            parse(
                """
                <rss version="2.0"><channel><title>Lobsters</title><link>https://lobste.rs/</link>
                <item><title>Lobsters story</title><link>https://example.com/l</link>
                <guid isPermaLink="false">https://lobste.rs/s/ysw16u</guid>
                <comments>https://lobste.rs/s/ysw16u/lobsters_story</comments>
                <description>&lt;a href="https://lobste.rs/s/ysw16u/lobsters_story"&gt;Comments&lt;/a&gt;</description>
                </item></channel></rss>
                """.trimIndent(),
            )
        val a = feed.articles.single()
        assertEquals("", a.snippet)
        assertNull(a.summaryHtml)
        assertNull(a.wordCount)
        assertEquals("https://lobste.rs/s/ysw16u/lobsters_story", a.commentsUrl)
    }

    @Test
    fun realContentEncodedBodySurvivesBoilerplateDescription() {
        val feed =
            parse(
                """
                <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel><title>T</title>
                <item><title>Essay</title><link>https://example.org/e</link>
                <description>Comments</description>
                <content:encoded><![CDATA[<p>This is the real body of the essay</p>]]></content:encoded>
                </item></channel></rss>
                """.trimIndent(),
            )
        val a = feed.articles.single()
        assertNotNull(a.summaryHtml)
        assertTrue(a.snippet.startsWith("This is the real body"))
        assertEquals(8, a.wordCount)
    }

    @Test
    fun quantaSlashCommentsCountAndRespondUrlAreBothParsed() {
        val feed =
            parse(
                """
                <rss version="2.0" xmlns:slash="http://purl.org/rss/1.0/modules/slash/"><channel><title>Quanta</title>
                <link>https://www.quantamagazine.org</link>
                <item><title>Math</title><link>https://www.quantamagazine.org/math-20261207/</link>
                <comments>https://www.quantamagazine.org/math-20261207/#respond</comments>
                <slash:comments>0</slash:comments>
                <description>A short dek about math.</description>
                </item></channel></rss>
                """.trimIndent(),
                url = "https://www.quantamagazine.org/feed/",
            )
        val a = feed.articles.single()
        assertEquals(0, a.commentCount)
        assertEquals("https://www.quantamagazine.org/math-20261207/#respond", a.commentsUrl)
        assertNull(discussionSiteOf(a.commentsUrl))
        assertEquals(5, a.wordCount)
    }

    @Test
    fun nonHttpCommentsValueIsIgnored() {
        val feed =
            parse(
                """
                <rss version="2.0"><channel><title>T</title>
                <item><title>X</title><link>https://example.org/x</link>
                <comments>javascript:alert(1)</comments><description>Body here</description>
                </item></channel></rss>
                """.trimIndent(),
            )
        assertNull(feed.articles.single().commentsUrl)
    }

    @Test
    fun atomRepliesLinkAndThrCountAreParsed() {
        val feed =
            parse(
                """
                <feed xmlns="http://www.w3.org/2005/Atom" xmlns:thr="http://purl.org/syndication/thread/1.0">
                <title>Atom Blog</title><link href="https://example.org/"/>
                <entry><title>Post</title><id>tag:example.org,2026:1</id>
                <link rel="alternate" href="https://example.org/post"/>
                <link rel="replies" type="text/html" href="https://example.org/post#comments" thr:count="7"/>
                <link rel="replies" type="application/atom+xml" href="https://example.org/post/comments.atom"/>
                <updated>2026-12-07T10:00:00Z</updated>
                <summary>Short summary text</summary>
                </entry></feed>
                """.trimIndent(),
            )
        val a = feed.articles.single()
        assertEquals("https://example.org/post", a.link)
        assertEquals("https://example.org/post#comments", a.commentsUrl)
        assertEquals(7, a.commentCount)
        assertEquals(3, a.wordCount)
    }

    @Test
    fun atomRepliesLinkIsNotMistakenForTheArticleLink() {
        val feed =
            parse(
                """
                <feed xmlns="http://www.w3.org/2005/Atom"><title>A</title>
                <entry><title>Post</title><id>tag:x,1</id>
                <link rel="replies" href="https://example.org/post#comments"/>
                <link href="https://example.org/post"/>
                <summary>S</summary></entry></feed>
                """.trimIndent(),
            )
        assertEquals("https://example.org/post", feed.articles.single().link)
    }

    @Test
    fun wordCountComesFromTheContentEncodedBody() {
        val body = (1..650).joinToString(" ") { "word$it" }
        val feed =
            parse(
                """
                <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel><title>T</title>
                <item><title>Long</title><link>https://example.org/long</link>
                <description>Teaser sentence only.</description>
                <content:encoded><![CDATA[<p>$body</p><script>ignored words here</script>]]></content:encoded>
                </item></channel></rss>
                """.trimIndent(),
            )
        assertEquals(650, feed.articles.single().wordCount)
    }

    @Test
    fun itemsWithoutCommentsKeepNullDiscussionFields() {
        val feed =
            parse(
                """
                <rss version="2.0"><channel><title>T</title>
                <item><title>Plain</title><link>https://example.org/p</link><description>Hello world</description></item>
                <item><title>Other</title><link>https://example.org/o</link><description>Different</description></item>
                </channel></rss>
                """.trimIndent(),
            )
        assertEquals(2, feed.articles.size)
        feed.articles.forEach {
            assertNull(it.commentsUrl)
            assertNull(it.commentCount)
            assertNull(it.score)
        }
    }

    @Test
    fun jsonFeedItemsGetAWordCount() {
        val feed =
            parse(
                """{"version":"https://jsonfeed.org/version/1.1","title":"J","items":[
                {"id":"1","url":"https://example.org/j","title":"T","content_html":"<p>one two three</p>"}]}""",
            )
        assertEquals(3, feed.articles.single().wordCount)
    }
}
