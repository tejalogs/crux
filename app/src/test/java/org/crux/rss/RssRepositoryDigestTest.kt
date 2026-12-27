package org.crux.rss

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The digest as the app gets it: from the phone's storage, with what was shown and done before. */
@RunWith(RobolectricTestRunner::class)
class RssRepositoryDigestTest {
    private lateinit var context: Context
    private lateinit var db: RssDatabase
    private lateinit var repository: RssRepository
    private val offered get() = OfferedStories(context)
    private val subjects = listOf("Lighthouse keepers", "Copper kettles", "Winter barley", "Paper bridges", "Quiet elevators", "Desert foxes", "Harbour cranes", "Violin glue", "Salt roads", "Moss gardens")

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = RssDatabase(context, dbName = "digest_${System.nanoTime()}.db")
        subjects.forEachIndexed { index, subject ->
            val feedId = db.upsertFeed(url = "https://blog$index.example/feed", title = "Blog $index")
            // Synced just now, so opening the repository fetches nothing.
            db.updateFeedSyncMeta(id = feedId, syncedAt = System.currentTimeMillis(), error = null)
            db.upsertArticles(feedId, listOf(post(index, subject)))
        }
        repository = RssRepository(appContext = context, db = db, fetchFeed = { _, _, _ -> FeedFetchResult.NotModified })
    }

    @After
    fun tearDown() = db.close()

    private fun post(
        index: Int,
        title: String,
    ) = ParsedArticle(
        externalId = "p$index", title = title, link = "https://blog$index.example/p", author = null, summaryHtml = "<p>$title</p>", snippet = "",
        imageUrl = null, publishedAt = System.currentTimeMillis() - 7_200_000L, wordCount = 900,
    )

    private fun inTime(block: suspend () -> Unit) = runBlocking { withTimeout(20_000) { block() } }

    @Test
    fun theDigestsStoriesComeWithTheirWholeText() =
        inTime {
            val picks = repository.dailyDigest.first { it.isNotEmpty() }
            assertEquals(7, picks.size)
            val rows = repository.digestArticles.value.associateBy { it.id }
            assertTrue(picks.all { rows.getValue(it.article.id).summaryHtml != null })
        }

    @Test
    fun otherStoriesAreOtherStoriesAndThenThereAreNone() =
        inTime {
            val today = RssDigestRanker.currentDaySeed()
            val first = repository.dailyDigest.first { it.isNotEmpty() }.map { it.article.id }.toSet()
            offered.remember(first, today)
            val second = repository.pickOtherStories(first).map { it.article.id }.toSet()
            assertEquals(subjects.size - first.size, second.size)
            assertTrue((first intersect second).isEmpty())
            assertTrue(repository.digestArticles.value.map { it.id }.containsAll(second))
            offered.remember(second, today)
            assertTrue(repository.pickOtherStories(second).isEmpty())
        }

    @Test
    fun aPostMadeFromAStoryIsRemembered() =
        inTime {
            repository.dailyDigest.first { it.isNotEmpty() }
            repository.recordPosted("https://blog3.example/p")
            assertEquals(listOf("p3" to RssSignalType.POSTED), repository.signals.value.map { it.articleId to it.type })
            repository.recordPosted("https://nowhere.example/")
            assertEquals(1, repository.signals.value.size)
        }
}
