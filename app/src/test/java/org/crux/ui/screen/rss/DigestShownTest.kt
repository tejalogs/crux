package org.crux.ui.screen.rss

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import org.crux.rss.DigestReason
import org.crux.rss.OfferedStories
import org.crux.rss.ParsedArticle
import org.crux.rss.RssArticle
import org.crux.rss.RssDatabase
import org.crux.rss.RssDigestEntry
import org.crux.rss.RssDigestRanker
import org.crux.rss.RssFeedDisplayMode
import org.crux.rss.RssRepository
import org.crux.rss.shownOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What the list of stories counts as shown, and where its rows come from. */
@RunWith(RobolectricTestRunner::class)
class DigestShownTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()

    private fun article(id: String) =
        RssArticle(
            id = id, feedId = 1, feedTitle = "Field Notes", feedIconUrl = null, feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
            title = "Title $id", link = "https://example.org/$id",
        )

    private fun DigestKeeper.choose(id: String) = follow(listOf(RssDigestEntry(article(id), 1.0, DigestReason())), listOf(article(id)), emptySet())

    private fun shown() = OfferedStories(context).load().shownOn(RssDigestRanker.currentDaySeed())

    /** Lets the list take over a change before the clock goes on. */
    private fun change(block: () -> Unit) {
        rule.runOnIdle(block)
        rule.waitForIdle()
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }

    @Test
    fun picksCountAsShownOnlyAfterALookAtThem() {
        val keeper = DigestKeeper(DigestDayStore(context))
        var isSyncing by mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent { CountAsShown(keeper, isOnScreen = true, isSyncing = isSyncing) }
        change { keeper.choose("early") }
        rule.mainClock.advanceTimeBy(2 * LOOKED_AT_AFTER_MS)
        rule.runOnIdle { assertTrue("feeds were still arriving", shown().isEmpty()) }

        change { isSyncing = false }
        rule.mainClock.advanceTimeBy(LOOKED_AT_AFTER_MS / 2)
        change { keeper.choose("late") }
        rule.mainClock.advanceTimeBy(LOOKED_AT_AFTER_MS - 1_000)
        rule.runOnIdle { assertTrue("the first ones made way", shown().isEmpty()) }
        rule.mainClock.advanceTimeBy(2_000)
        rule.runOnIdle { assertEquals(setOf("late"), shown()) }
    }

    @Test
    fun aRareFeedAndASearchShowStoriesTheNewestListLacks() {
        val db = RssDatabase(context, dbName = "rows_${System.nanoTime()}.db")
        val now = System.currentTimeMillis()
        val feedId = db.upsertFeed(url = "https://slow.example/feed", title = "Slow")
        db.updateFeedSyncMeta(id = feedId, syncedAt = now, error = null)
        val essay =
            ParsedArticle(
                externalId = "essay", title = "Salt roads", link = "https://slow.example/essay", author = null, summaryHtml = "<p>Text</p>", snippet = "",
                imageUrl = null, publishedAt = now - 1_000_000_000L,
            )
        db.upsertArticles(feedId, listOf(essay), fetchedAt = now)
        val repo = RssRepository(appContext = context, db = db)
        var query by mutableStateOf("")
        var ofFeed = emptyList<RssArticle>()
        var found = FoundRows(emptyList())
        rule.setContent {
            // As if busier feeds filled the list of the newest.
            ofFeed = rememberFeedRows(repo, newest = emptyList(), feedId = feedId, revision = 1L)
            found = rememberFoundRows(repo, listed = emptyList(), query = query, feedId = null, revision = 1L)
        }
        rule.waitUntil(10_000) { ofFeed.map { it.id } == listOf("essay") }
        assertTrue(found.articles.isEmpty() && !found.isSearching)
        change { query = "salt" }
        rule.waitUntil(10_000) { found.articles.map { it.id } == listOf("essay") && !found.isSearching }
        change { query = "pepper" }
        rule.waitUntil(10_000) { found.articles.isEmpty() && !found.isSearching }
        db.close()
    }
}
