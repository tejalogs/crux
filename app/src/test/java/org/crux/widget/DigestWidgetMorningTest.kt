package org.crux.widget

import android.app.job.JobScheduler
import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.crux.R
import org.crux.rss.FeedFetchResult
import org.crux.rss.OfferedStories
import org.crux.rss.ParsedFeed
import org.crux.rss.RssDatabase
import org.crux.rss.RssRepository
import org.crux.ui.screen.rss.DigestDayStore
import org.crux.ui.screen.rss.DigestKeeper
import org.crux.ui.screen.rss.dealtWith
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** The day's one quiet update, with a feed that answers when the test says so. */
@RunWith(RobolectricTestRunner::class)
class DigestWidgetMorningTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val db by lazy { RssDatabase(context) }
    private val fetches = AtomicInteger()
    private var answer: suspend () -> FeedFetchResult = { news("n1", "n2") }
    private val repository by lazy {
        RssRepository(appContext = context, db = db, fetchFeed = { _, _, _ ->
            fetches.incrementAndGet()
            answer()
        })
    }
    private val widget by lazy { DigestWidget(context, FakeLock()) }
    private val morning by lazy { DigestWidgetMorning(context, widget) { repository } }

    @After
    fun close() = db.close()

    private fun news(vararg ids: String) = FeedFetchResult.Updated(ParsedFeed("Field Notes", null, null, ids.map(::sampleArticle)), etag = null, lastModified = null)

    private fun followAFeed() = db.upsertFeed(url = "https://example.org/feed.xml", title = "Field Notes")

    private fun run() = runBlocking { withTimeout(20_000) { morning.run() } }

    private fun texts() = checkNotNull(widgetView(context)).visibleTexts()

    /** On an older phone, where Robolectric tells a widget its size. */
    @Test
    @Config(sdk = [28])
    fun `it fetches, picks the day and draws it`() {
        placeWidget(context)
        followAFeed()
        assertTrue(run())
        val day = checkNotNull(DigestDayStore(context).load())
        assertEquals(today, day.day)
        assertEquals(setOf("n1", "n2"), day.picks.map { it.articleId }.toSet())
        assertTrue(texts().containsAll(listOf("Title n1", "Title n2")))
        assertEquals("one look, also with the repository's own at its start", 1, fetches.get())
        assertEquals(today, widget.notes.fetchedDay)
    }

    @Test
    fun `it waits until a sync that is already running has ended`() =
        runBlocking {
            placeWidget(context)
            followAFeed()
            val gate = CompletableDeferred<Unit>()
            answer = {
                gate.await()
                news("late")
            }
            repository.requestSyncAll(force = false)
            while (fetches.get() == 0) kotlinx.coroutines.delay(10)
            val run = async(kotlinx.coroutines.Dispatchers.Default) { morning.run() }
            kotlinx.coroutines.delay(300)
            assertFalse("the feed has not answered yet", run.isCompleted)
            gate.complete(Unit)
            assertTrue(withTimeout(20_000) { run.await() })
            assertEquals(listOf("late"), DigestDayStore(context).load()?.picks?.map { it.articleId })
            assertEquals(1, fetches.get())
        }

    /** The open app shares the sync: it asked for one and was told that one is running. */
    @Test
    fun `when Android takes the job back the sync still ends`() =
        runBlocking {
            placeWidget(context)
            storeStories(context, "early")
            // Due again, but not so old that the repository starts a sync of its own.
            db.updateFeedSyncMeta(id = db.getAllFeeds().single().id, syncedAt = System.currentTimeMillis() - 6 * 60_000L, error = null)
            val gate = CompletableDeferred<Unit>()
            answer = {
                gate.await()
                news("late")
            }
            val run = async(kotlinx.coroutines.Dispatchers.Default) { morning.run() }
            withTimeout(20_000) { while (fetches.get() == 0) kotlinx.coroutines.delay(10) }
            run.cancelAndJoin()
            gate.complete(Unit)
            withTimeout(5_000) { while (repository.articleById("late") == null) kotlinx.coroutines.delay(10) }
            withTimeout(5_000) { while (repository.syncStatus.value.syncing) kotlinx.coroutines.delay(10) }
            assertEquals(1, fetches.get())
        }

    @Test
    fun `a morning that found nothing to pick is over all the same`() {
        placeWidget(context)
        followAFeed()
        answer = { news() }
        assertTrue(run())
        assertNotEquals(context.getString(R.string.widget_digest_not_picked), texts().last())
    }

    @Test
    fun `without a network it says so and asks for another try`() {
        placeWidget(context)
        followAFeed()
        pickDay(context, "old", day = 20_260_101L)
        answer = { throw IOException("offline") }
        assertFalse(run())
        assertEquals("yesterday's picks stay yesterday's", 20_260_101L, DigestDayStore(context).load()?.day)
        assertEquals(context.getString(R.string.widget_digest_not_picked), texts().last())
        assertEquals(0L, widget.notes.fetchedDay)
    }

    @Test
    fun `while the phone saves power nothing is fetched`() {
        placeWidget(context)
        followAFeed()
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsPowerSaveMode(true)
        assertFalse(run())
        assertEquals(0, fetches.get())
    }

    @Test
    fun `picks that were begun stay, and the open list agrees with the widget`() {
        placeWidget(context)
        followAFeed()
        assertTrue(run())
        val keeper = DigestKeeper(DigestDayStore(context))
        val chosen = keeper.day
        runBlocking { repository.markRead("n1") }
        answer = { news("n3") }
        val feed = db.getAllFeeds().single()
        db.updateFeedSyncMeta(id = feed.id, syncedAt = 1, error = null)
        assertTrue(run())
        assertEquals(2, fetches.get())
        assertEquals(chosen, DigestDayStore(context).load())
        keeper.follow(repository.dailyDigest.value, repository.digestArticles.value, repository.signals.value.dealtWith())
        assertEquals(chosen, keeper.day)
        assertEquals(chosen, DigestDayStore(context).load())
        assertTrue("Title n2" in texts() && "Title n1" !in texts())
    }

    @Test
    fun `what stood on the widget yesterday counts before the new day is picked`() {
        placeWidget(context)
        followAFeed()
        widget.notes.standing(setOf("n1"), 20_260_101L)
        assertTrue(run())
        assertNotNull(OfferedStories(context).load()["n1"])
    }

    @Test
    fun `the next morning is scheduled`() {
        placeWidget(context)
        followAFeed()
        assertTrue(run())
        val jobs = context.getSystemService(JobScheduler::class.java).allPendingJobs
        assertEquals(setOf(JOB_MORNING, JOB_DAY_TURN), jobs.map { it.id }.toSet())
    }
}
