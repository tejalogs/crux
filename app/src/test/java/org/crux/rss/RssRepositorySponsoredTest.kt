package org.crux.rss

import android.content.Context
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Sponsored posts are stored like any other and only left out of the list and the numbers, so the choice can be undone. */
@RunWith(RobolectricTestRunner::class)
class RssRepositorySponsoredTest {
    private lateinit var context: Context
    private lateinit var db: RssDatabase
    private lateinit var preferences: RssPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = RssDatabase(context, dbName = "sponsored_${System.nanoTime()}.db")
        preferences = RssPreferences(context.getSharedPreferences("sponsored_${System.nanoTime()}", Context.MODE_PRIVATE))
        val feedId = db.upsertFeed(url = "https://blog.example/feed", title = "Blog", siteUrl = "https://blog.example", category = null)
        // Synced just now, so opening the repository fetches nothing.
        db.updateFeedSyncMeta(id = feedId, syncedAt = System.currentTimeMillis(), error = null)
        db.upsertArticles(feedId, listOf(post("1", "Rain tomorrow"), post("2", "[Sponsor] Five tools for your garden")))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun storedSponsoredPostsAreLeftOutAndNotCountedAsUnread() =
        inTime {
            val repository = repositoryAnswering { FeedFetchResult.NotModified }
            assertEquals(listOf("Rain tomorrow"), repository.articles.first { it.isNotEmpty() }.map { it.title })
            assertEquals(1, repository.feeds.value.single { it.title == "Blog" }.unreadCount)
        }

    @Test
    fun withTheChoiceOffEveryPostIsThere() =
        inTime {
            preferences.setHideSponsored(false)
            val repository = repositoryAnswering { FeedFetchResult.NotModified }
            assertEquals(2, repository.articles.first { it.isNotEmpty() }.size)
            assertEquals(2, repository.feeds.value.single { it.title == "Blog" }.unreadCount)
        }

    @Test
    fun switchingToAndFroChangesNoReadMark() =
        inTime {
            val repository = repositoryAnswering { FeedFetchResult.NotModified }
            assertEquals(1, repository.articles.first { it.isNotEmpty() }.size)
            repository.setHideSponsored(false)
            val all = repository.articles.first { it.size == 2 }
            assertEquals(listOf(false, false), all.map { it.isRead })
            assertEquals(2, unread(repository))
            repository.setHideSponsored(true)
            assertEquals(listOf("Rain tomorrow"), repository.articles.first { it.size == 1 }.map { it.title })
        }

    @Test
    fun markingEverythingReadLeavesThePostsNobodySeesAsTheyAre() =
        inTime {
            val repository = repositoryAnswering { FeedFetchResult.NotModified }
            repository.articles.first { it.isNotEmpty() }
            assertEquals(1L, repository.countUnread())
            repository.markAllRead()
            assertEquals(0L, repository.countUnread())
            assertEquals(0, unread(repository))
            repository.setHideSponsored(false)
            val all = repository.articles.first { it.size == 2 }
            assertEquals(mapOf("1" to true, "2" to false), all.associate { it.id to it.isRead })
        }

    /** The feed's own category is all that marks this one, and it is only there while the feed is being read. */
    @Test
    fun aPostMarkedOnlyByItsCategoryIsStoredWithItsMark() =
        inTime {
            val fetched = listOf(post("1", "Rain tomorrow"), post("3", "Winter boots", categories = listOf("Sponsored")))
            val repository = repositoryAnswering { updated(fetched) }
            repository.articles.first { it.isNotEmpty() }
            repository.syncAll(force = true)
            assertEquals(listOf("Rain tomorrow"), repository.articles.value.map { it.title })
            repository.setHideSponsored(false)
            repository.articles.first { list -> list.any { it.title == "Winter boots" } }
            repository.setHideSponsored(true)
            assertEquals(listOf("Rain tomorrow"), repository.articles.first { it.size == 1 }.map { it.title })
        }

    @Test
    fun turningItOffWaitsForARunningSyncAndThenFetchesOnceMore() =
        inTime {
            val letFirstEnd = CompletableDeferred<Unit>()
            val calls = AtomicInteger(0)
            val repository =
                repositoryAnswering {
                    if (calls.incrementAndGet() == 1) letFirstEnd.await()
                    updated(listOf(post("1", "Rain tomorrow"), post("4", "Call ${calls.get()}")))
                }
            repository.articles.first { it.isNotEmpty() }
            repository.requestSyncAll()
            repository.syncStatus.first { it.syncing }
            repository.setHideSponsored(false)
            repository.setHideSponsored(false)
            repository.articles.first { it.size == 2 }
            assertEquals("nothing is fetched beside the running sync", 1, calls.get())
            letFirstEnd.complete(Unit)
            repository.articles.first { list -> list.any { it.title == "Call 2" } }
            repository.syncStatus.first { !it.syncing }
            delay(200)
            assertEquals("two taps ask for one more round", 2, calls.get())
        }

    /** Adverts nobody sees must not cost the person real posts. */
    @Test
    fun sponsoredPostsTakeNoPlaceFromRealOnes() {
        val feedId = db.upsertFeed(url = "https://busy.example/feed", title = "Busy")
        val real = (1..150).map { post("r$it", "Story $it") }
        val adverts = (1..170).map { post("s$it", "[Sponsor] Offer $it").copy(publishedAt = 5_000L + it) }
        db.upsertArticles(feedId, real + adverts)
        assertEquals(150, db.getRecentArticles(feedId = feedId, hideSponsored = true).size)
        val kept = db.getRecentArticles(feedId = feedId)
        assertEquals("and they do not pile up either", 300, kept.size)
        assertEquals("the newest stay", 5_170L, kept.first().publishedAt)
    }

    @Test
    fun hiddenSponsoredPostsGoWithAgeLikeReadOnes() =
        inTime {
            val repository = repositoryAnswering { FeedFetchResult.NotModified }
            repository.articles.first { it.isNotEmpty() }
            val later = System.currentTimeMillis() + 60_000
            assertEquals("only the one nobody sees", 1, repository.pruneArticlesOlderThan(later))
            assertEquals(listOf("Rain tomorrow"), db.getRecentArticles().map { it.title })
        }

    @Test
    fun shownSponsoredPostsStayUntilTheyAreRead() =
        inTime {
            preferences.setHideSponsored(false)
            val repository = repositoryAnswering { FeedFetchResult.NotModified }
            repository.articles.first { it.isNotEmpty() }
            assertEquals(0, repository.pruneArticlesOlderThan(System.currentTimeMillis() + 60_000))
        }

    /** A sync that never comes fails the test instead of holding up all the others. */
    private fun inTime(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(20_000, block) }

    private fun unread(repository: RssRepository): Int = repository.feeds.value.single { it.title == "Blog" }.unreadCount

    private fun repositoryAnswering(answer: suspend () -> FeedFetchResult): RssRepository =
        RssRepository(context, db, preferences = preferences, fetchFeed = { _, _, _ -> answer() })

    private fun updated(articles: List<ParsedArticle>): FeedFetchResult =
        FeedFetchResult.Updated(ParsedFeed("Blog", "https://blog.example", null, articles), etag = "e1", lastModified = null)

    private fun post(
        id: String,
        title: String,
        categories: List<String> = emptyList(),
    ) = ParsedArticle(
        externalId = id,
        title = title,
        link = "https://blog.example/$id",
        author = null,
        summaryHtml = "<p>$title</p>",
        snippet = title,
        imageUrl = null,
        publishedAt = 1_000L,
        categories = categories,
    )
}
