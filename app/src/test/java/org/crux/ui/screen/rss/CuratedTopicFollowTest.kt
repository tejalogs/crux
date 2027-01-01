package org.crux.ui.screen.rss

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.crux.rss.CuratedRssDirectory
import org.crux.rss.RssFeed
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CuratedTopicFollowTest {
    private val topic = CuratedRssDirectory.categories.first { it.feeds.size == 4 }.feeds
    private val urls = topic.map { it.url }

    @Test
    fun onlyFeedsNotFollowedYetAreAdded() =
        runBlocking {
            val asked = mutableListOf<String>()
            val result =
                followTopic(topic, { listOf(urls[1]) }) {
                    asked += it.url
                    asked.size.toLong()
                }
            assertEquals(urls - urls[1], asked)
            assertEquals(TopicFollowResult((urls - urls[1]).toSet(), failed = 0), result)
        }

    @Test
    fun aFeedFollowedWithoutItsLastSlashIsTheSameFeed() {
        val followed = urls.map { " " + it.trimEnd('/') }
        assertEquals(emptyList(), feedsToFollow(topic, followed))
    }

    @Test
    fun aSecondTapAddsNothing() =
        runBlocking {
            val result = followTopic(topic, { urls }) { error("must not be added again") }
            assertEquals(TopicFollowResult(emptySet(), failed = 0), result)
        }

    @Test
    fun oneFeedThatCannotBeSavedDoesNotStopTheOthers() =
        runBlocking {
            val result = followTopic(topic, { emptyList() }) { if (it.url == urls[0]) throw IOException("disk full") else 7L }
            assertEquals(TopicFollowResult(urls.drop(1).toSet(), failed = 1), result)
        }

    @Test
    fun aFeedTheDatabaseTurnedDownIsNotCountedAsAdded() =
        runBlocking {
            assertEquals(TopicFollowResult(emptySet(), failed = 4), followTopic(topic, { emptyList() }) { -1L })
        }

    @Test
    fun anUnreadableLibraryIsAFailureAndNotACrash() =
        runBlocking {
            assertEquals(TopicFollowResult(emptySet(), failed = 4), followTopic(topic, { throw IOException("locked") }) { 1L })
        }

    @Test
    fun beingCancelledIsPassedOn() {
        assertFailsWith<CancellationException> {
            runBlocking { followTopic(topic, { emptyList() }) { throw CancellationException("closed") } }
        }
    }

    @Test
    fun onlyFeedsFromThisTapCountAsNotUpdated() {
        val feeds =
            listOf(
                RssFeed(id = 1, url = urls[0], title = "a", lastError = "unreachable"),
                RssFeed(id = 2, url = urls[1], title = "b"),
                RssFeed(id = 3, url = "https://example.org/feed", title = "c", lastError = "unreachable"),
            )
        assertEquals(1, notUpdatedYet(setOf(urls[0], urls[1]), feeds))
    }
}
