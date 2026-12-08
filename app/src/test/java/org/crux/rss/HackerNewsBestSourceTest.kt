package org.crux.rss

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class HackerNewsBestSourceTest {
    private val ids = (1L..40L).toList()
    private val listJson = ids.joinToString(prefix = "[", postfix = "]")

    private fun itemJson(
        id: Long,
        score: Int = 300,
    ) = """{"id":$id,"type":"story","by":"u$id","time":1796529836,"title":"Story $id","url":"https://e.com/$id","score":$score,"descendants":40}"""

    private fun idOf(url: String) = url.substringAfterLast('/').removeSuffix(".json").toLong()

    @Test
    fun makesOneListRequestAndThirtyItemRequestsAndKeepsOrder() =
        runBlocking {
            val calls = AtomicInteger()
            val source =
                HackerNewsBestSource({ url ->
                    calls.incrementAndGet()
                    if (url == HackerNewsBestSource.FEED_URL) listJson else itemJson(idOf(url))
                })
            val feed = source.fetch(nowMs = 1L)
            assertEquals(31, calls.get())
            assertEquals((1L..30L).map { "https://news.ycombinator.com/item?id=$it" }, feed.articles.map { it.externalId })
            assertEquals(HackerNewsBestSource.FEED_TITLE, feed.title)
            assertEquals("https://news.ycombinator.com/best", feed.siteUrl)
        }

    @Test
    fun aFailingItemIsSkipped() =
        runBlocking {
            val source =
                HackerNewsBestSource({ url ->
                    when {
                        url == HackerNewsBestSource.FEED_URL -> listJson
                        idOf(url) == 5L -> throw IOException("boom")
                        else -> itemJson(idOf(url))
                    }
                })
            val feed = source.fetch(nowMs = 1L)
            assertEquals(29, feed.articles.size)
            assertFalse(feed.articles.any { it.externalId.endsWith("id=5") })
        }

    @Test
    fun throwsWhenEveryItemFails() {
        val source =
            HackerNewsBestSource({ url ->
                if (url == HackerNewsBestSource.FEED_URL) listJson else throw IOException("down")
            })
        try {
            runBlocking { source.fetch(nowMs = 1L) }
            fail("expected an IOException")
        } catch (_: IOException) {
        }
    }

    @Test
    fun lowScoringItemsAreFilteredOut() =
        runBlocking {
            val source =
                HackerNewsBestSource({ url ->
                    if (url == HackerNewsBestSource.FEED_URL) listJson else itemJson(idOf(url), score = if (idOf(url) % 2 == 0L) 100 else 300)
                })
            assertEquals(15, source.fetch(nowMs = 1L).articles.size)
        }

    @Test
    fun neverRunsMoreThanFourItemRequestsAtOnce() =
        runBlocking {
            val inFlight = AtomicInteger()
            val peak = AtomicInteger()
            val source =
                HackerNewsBestSource({ url ->
                    if (url == HackerNewsBestSource.FEED_URL) {
                        listJson
                    } else {
                        val now = inFlight.incrementAndGet()
                        peak.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                        delay(5)
                        inFlight.decrementAndGet()
                        itemJson(idOf(url))
                    }
                })
            source.fetch(nowMs = 1L)
            assertTrue("peak was ${peak.get()}", peak.get() in 1..4)
        }

    @Test
    fun handlesOnlyTheFirebaseBestListUrl() {
        assertTrue(HackerNewsBestSource.handles("https://hacker-news.firebaseio.com/v0/beststories.json"))
        assertTrue(HackerNewsBestSource.handles(" https://hacker-news.firebaseio.com/v0/beststories.json/ "))
        assertFalse(HackerNewsBestSource.handles("https://news.ycombinator.com/rss"))
    }
}
