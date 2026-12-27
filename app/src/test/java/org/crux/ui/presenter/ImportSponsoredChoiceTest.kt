package org.crux.ui.presenter

import android.content.Context
import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.crux.common.JSON
import org.crux.rss.ParsedArticle
import org.crux.rss.RssDatabase
import org.crux.rss.RssPreferences
import org.crux.rss.RssRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A backup without feeds can still change whether sponsored posts are left out, and the open list has to follow. */
@RunWith(RobolectricTestRunner::class)
class ImportSponsoredChoiceTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        stopKoin()
        val app = context
        startKoin { modules(module { single<Context> { app } }) }
        forgetStores()
        RssPreferences.get(app).setHideSponsored(false)
        RssDatabase(app).use { db ->
            val feedId = db.upsertFeed(url = "https://blog.example/feed", title = "Blog")
            // Read just now, so nothing is fetched.
            db.updateFeedSyncMeta(id = feedId, syncedAt = System.currentTimeMillis())
            db.upsertArticles(feedId, listOf(post("1", "Rain tomorrow"), post("2", "[Sponsor] Five tools")))
        }
    }

    @After
    fun tearDown() {
        stopKoin()
        forgetStores()
    }

    @Test
    fun anOpenListFollowsTheChoiceInTheBackup() =
        runBlocking {
            withTimeout(20_000) {
                val repository = RssRepository.get(context)
                assertEquals(2, repository.articles.first { it.isNotEmpty() }.size)
                val backup = JSON.encodeToString(CruxBackupPayload.serializer(), CruxBackupPayload(hideSponsoredFeedPosts = true))
                val state = moleculeFlow(RecompositionMode.Immediate) { ImportDataPresenter(backup).body() }.first()
                state.import()
                assertEquals(listOf("Rain tomorrow"), repository.articles.first { it.size == 1 }.map { it.title })
                assertEquals(1, repository.feeds.value.single { it.url == "https://blog.example/feed" }.unreadCount)
            }
        }

    /** Both are kept for the whole app, and each test has an app of its own. */
    private fun forgetStores() =
        listOf(RssRepository::class, RssPreferences::class).forEach { store ->
            store.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }

    private fun post(
        id: String,
        title: String,
    ) = ParsedArticle(
        externalId = id,
        title = title,
        link = "https://blog.example/$id",
        author = null,
        summaryHtml = null,
        snippet = title,
        imageUrl = null,
        publishedAt = 1_000L,
    )
}
