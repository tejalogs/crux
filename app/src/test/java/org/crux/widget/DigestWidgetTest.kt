package org.crux.widget

import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.crux.R
import org.crux.rss.OfferedStories
import org.crux.rss.RssDatabase
import org.crux.rss.shownOn
import org.crux.rss.timesBefore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DigestWidgetTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val lock = FakeLock()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var reads = 0
    private val widget by lazy {
        val desk =
            DigestWidgetDesk(context, lock) {
                reads++
                RssDatabase(context)
            }
        DigestWidget(context, lock, desk, scope = scope)
    }

    @After
    fun stop() = scope.cancel()

    private fun draw() = runBlocking { widget.draw() }

    private fun texts() = checkNotNull(widgetView(context)).visibleTexts()

    private fun jobs() = context.getSystemService(JobScheduler::class.java).allPendingJobs

    private fun threeStories() {
        storeStories(context, "a", "b", "c", "d")
        pickDay(context, "b", "a", "c", "d")
    }

    /** Waits for what the widget does by itself, and lets the main thread pass on what was stored. */
    private fun waitFor(
        what: String,
        isTrue: () -> Boolean,
    ) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(context.mainLooper).idle()
            if (runCatching(isTrue).getOrDefault(false)) return
            Thread.sleep(20)
        }
        throw AssertionError("Did not happen: $what. It says ${widgetView(context)?.visibleTexts()}")
    }

    /** Robolectric does not tell a widget its size on newer phones; the pictures do. */
    @Test
    @Config(sdk = [28])
    fun `it shows the picks of the list`() {
        placeWidget(context)
        threeStories()
        draw()
        assertEquals(listOf("Title b", "Field Notes", "Title a", "Field Notes", "Title c", "Field Notes"), texts().filterNot { it == context.getString(R.string.feed_digest_title) })
    }

    @Test
    @Config(sdk = [28])
    fun `and on an older phone as many as fit`() {
        placeWidget(context, height = 150)
        threeStories()
        draw()
        assertEquals(listOf(context.getString(R.string.feed_digest_title), "Title b", "Field Notes"), texts())
    }

    @Test
    @Config(sdk = [28])
    fun `each row opens its own story and the title row the digest`() {
        placeWidget(context)
        threeStories()
        draw()
        val view = checkNotNull(widgetView(context))
        val opened = {
            widgetTapFrom(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
        }
        view.findViewById<View>(R.id.widget_title_row).performClick()
        assertEquals(WidgetTap.Digest, opened())
        val rows = view.findViewById<android.view.ViewGroup>(R.id.widget_stories)
        val taps = (0 until rows.childCount).map { rows.getChildAt(it).performClick().let { opened() } }
        assertEquals(listOf("b", "a", "c").map(WidgetTap::Story), taps)
    }

    @Test
    fun `without a widget nothing is read, scheduled or watched`() {
        threeStories()
        draw()
        widget.watch()
        runBlocking { widget.startOver() }
        assertEquals(0, reads)
        assertTrue(jobs().isEmpty())
        assertFalse(isClockHeard())
    }

    @Test
    fun `the lock hides the titles at once and gives them back`() {
        placeWidget(context)
        threeStories()
        widget.watch()
        waitFor("the stories") { "Title b" in texts() }
        lock.state.value = true
        waitFor("the lock") { context.getString(R.string.widget_digest_locked) in texts() }
        assertTrue(texts().none { "Title" in it || "Field Notes" in it })
        lock.state.value = false
        waitFor("the stories again") { "Title b" in texts() }
    }

    @Test
    fun `while locked the stories are not even read`() {
        placeWidget(context)
        threeStories()
        lock.state.value = true
        draw()
        assertEquals(0, reads)
    }

    @Test
    fun `new picks from the app show up by themselves`() {
        placeWidget(context)
        threeStories()
        widget.watch()
        waitFor("the first picks") { "Title b" in texts() }
        pickDay(context, "d")
        waitFor("the other pick") { "Title d" in texts() && "Title b" !in texts() }
    }

    @Test
    fun `the last word is an end`() {
        placeWidget(context)
        threeStories()
        withDb(context) { it.markArticlesRead(listOf("a", "b", "c", "d"), true) }
        draw()
        assertEquals(context.getString(R.string.widget_digest_all_read), texts().last())
    }

    @Test
    fun `a story on the widget counts as shown once, for the day that is over`() {
        val yesterday = 20_260_101L
        placeWidget(context)
        threeStories()
        widget.notes.standing(setOf("a", "b"), yesterday)
        draw()
        draw()
        val offered = OfferedStories(context).load()
        assertEquals(setOf("a", "b"), offered.shownOn(yesterday))
        assertEquals(mapOf("a" to 1, "b" to 1), offered.timesBefore(20_260_102L))
        assertTrue("today is not over", offered.shownOn(today).isEmpty())
    }

    @Test
    fun `only the stories that had room count`() {
        placeWidget(context, height = 150)
        threeStories()
        draw()
        widget.notes.settle(20_990_101L)
        assertEquals(setOf("b"), OfferedStories(context).load().shownOn(today))
    }

    @Test
    fun `taking the widget away ends everything`() {
        placeWidget(context)
        threeStories()
        widget.watch()
        waitFor("the jobs") { jobs().size == 2 }
        assertTrue(isClockHeard())
        widget.notes.fetchedDay = today
        widget.stop()
        assertTrue(jobs().isEmpty())
        assertFalse(isClockHeard())
        assertEquals(0L, widget.notes.fetchedDay)
    }

    @Test
    fun `a day for which nothing can be picked is not asked for again`() {
        placeWidget(context)
        storeStories(context, "a")
        widget.notes.fetchedDay = today
        draw()
        val morning = jobs().single { it.id == JOB_MORNING }
        assertTrue("tomorrow", morning.minLatencyMillis > 0)
    }

    @Test
    fun `it is offered once`() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).setRequestPinAppWidgetSupported(false)
        assertFalse(canAddWidget(context, DigestWidgetProvider::class.java))
        shadowOf(manager).setRequestPinAppWidgetSupported(true)
        assertTrue(canAddWidget(context, DigestWidgetProvider::class.java))
        placeWidget(context)
        assertFalse(canAddWidget(context, DigestWidgetProvider::class.java))
    }

    @Test
    fun `with no app settings behind it the lock counts as on`() {
        assertTrue(runBlocking { AppLockSwitch.isOn() })
    }

    private fun isClockHeard() =
        context.packageManager.getComponentEnabledSetting(ComponentName(context, WidgetClockReceiver::class.java)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
}
