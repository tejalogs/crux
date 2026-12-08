package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HackerNewsApiParserTest {
    private fun story(
        score: Int = 200,
        descendants: Int = 30,
        extra: String = "",
        type: String = "story",
        url: String? = "https://example.com/post",
    ): HnItem {
        val urlField = url?.let { ""","url":"$it"""" }.orEmpty()
        val json =
            """{"by":"pg","id":42,"type":"$type","time":1796529836,"title":"A &amp; B","score":$score,"descendants":$descendants$urlField$extra}"""
        return requireNotNull(HackerNewsApiParser.parseItem(json))
    }

    @Test
    fun mapsAStoryToAnArticle() {
        val a = requireNotNull(HackerNewsApiParser.toParsedArticle(story()))
        assertEquals("https://news.ycombinator.com/item?id=42", a.externalId)
        assertEquals("https://news.ycombinator.com/item?id=42", a.commentsUrl)
        assertEquals("https://example.com/post", a.link)
        assertEquals("A & B", a.title)
        assertEquals("pg", a.author)
        assertEquals(30, a.commentCount)
        assertEquals(200, a.score)
        assertEquals(1796529836000L, a.publishedAt)
        assertNull(a.wordCount)
    }

    @Test
    fun scoreAndCommentFloorsAreInclusive() {
        assertNotNull(HackerNewsApiParser.toParsedArticle(story(score = 150, descendants = 20)))
        assertNull(HackerNewsApiParser.toParsedArticle(story(score = 149)))
        assertNull(HackerNewsApiParser.toParsedArticle(story(descendants = 19)))
    }

    @Test
    fun rejectsDeadDeletedAndNonStoryItems() {
        assertNull(HackerNewsApiParser.toParsedArticle(story(extra = ""","dead":true""")))
        assertNull(HackerNewsApiParser.toParsedArticle(story(extra = ""","deleted":true""")))
        assertNull(HackerNewsApiParser.toParsedArticle(story(type = "job")))
    }

    @Test
    fun askHnWithoutUrlLinksToItsOwnDiscussionAndKeepsTheText() {
        val item = story(url = null, extra = ""","text":"<p>What do you read?</p>"""")
        val a = requireNotNull(HackerNewsApiParser.toParsedArticle(item))
        assertEquals("https://news.ycombinator.com/item?id=42", a.link)
        assertEquals("<p>What do you read?</p>", a.summaryHtml)
        assertEquals("What do you read?", a.snippet)
        assertEquals(4, a.wordCount)
    }

    @Test
    fun nonHttpUrlFallsBackToTheItemUrl() {
        val a = requireNotNull(HackerNewsApiParser.toParsedArticle(story(url = "javascript:alert(1)")))
        assertEquals("https://news.ycombinator.com/item?id=42", a.link)
    }

    @Test
    fun customThresholdsApply() {
        assertNull(HackerNewsApiParser.toParsedArticle(story(score = 200), minScore = 300))
        assertNotNull(HackerNewsApiParser.toParsedArticle(story(score = 10, descendants = 1), 5, 1))
    }

    @Test
    fun parseIdListKeepsOrderAndHonoursLimit() {
        assertEquals(listOf(3L, 1L, 2L), HackerNewsApiParser.parseIdList("[3,1,2,9]", 3))
        assertEquals(listOf(3L, 1L), HackerNewsApiParser.parseIdList("[3,\"x\",1]", 10))
    }

    @Test
    fun malformedJsonGivesNullOrEmpty() {
        assertNull(HackerNewsApiParser.parseItem("not json"))
        assertNull(HackerNewsApiParser.parseItem("null"))
        assertNull(HackerNewsApiParser.parseItem("""{"title":"no id"}"""))
        assertTrue(HackerNewsApiParser.parseIdList("{\"a\":1}", 5).isEmpty())
        assertTrue(HackerNewsApiParser.parseIdList("", 5).isEmpty())
    }
}
