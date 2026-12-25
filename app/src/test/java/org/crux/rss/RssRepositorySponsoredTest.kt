package org.crux.rss

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Sponsored posts an older version stored: gone from the list and from the unread number, not deleted. */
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
        runBlocking {
            val repository = RssRepository(context, db, preferences = preferences)
            assertEquals(listOf("Rain tomorrow"), repository.articles.first { it.isNotEmpty() }.map { it.title })
            assertEquals(1, repository.feeds.value.single { it.title == "Blog" }.unreadCount)
        }

    @Test
    fun withTheChoiceOffEveryPostIsThere() =
        runBlocking {
            preferences.setHideSponsored(false)
            val repository = RssRepository(context, db, preferences = preferences)
            assertEquals(2, repository.articles.first { it.isNotEmpty() }.size)
            assertEquals(2, repository.feeds.value.single { it.title == "Blog" }.unreadCount)
        }

    private fun post(
        id: String,
        title: String,
    ) = ParsedArticle(
        externalId = id,
        title = title,
        link = "https://blog.example/$id",
        author = null,
        summaryHtml = "<p>$title</p>",
        snippet = title,
        imageUrl = null,
        publishedAt = 1_000L,
    )
}
