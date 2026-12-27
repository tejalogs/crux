package org.crux.widget

import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.crux.R
import org.crux.ui.screen.home.LiveWebSite
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SiteWidgetTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tabs = MutableStateFlow(listOf(LiveWebSite.Reddit, LiveWebSite.X))
    private var asked = 0
    private val widget by lazy {
        SiteWidget(context, sites = { tabs.also { asked++ } }, scope = scope)
    }

    @After
    fun stop() = scope.cancel()

    private fun place(id: Int = WIDGET) = placeWidget(context, id = id, provider = SiteWidgetProvider::class.java)

    private fun View.buttons(): List<View> =
        if (id == R.id.widget_site) listOf(this) else (this as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { group.getChildAt(it).buttons() } }.orEmpty()

    private fun names(id: Int = WIDGET) = checkNotNull(widgetView(context, id)).buttons().map { it.contentDescription.toString() }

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
        throw AssertionError("Did not happen: $what. It has ${runCatching { names() }.getOrNull()}")
    }

    @Test
    fun `a button for each tab, in the same order, and each opens its own`() {
        place()
        runBlocking { widget.draw() }
        assertEquals(listOf("Reddit", "X"), names().take(2))
        val taps =
            checkNotNull(widgetView(context)).buttons().map {
                it.performClick()
                widgetTapFrom(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
            }
        assertEquals(listOf(WidgetTap.Site(LiveWebSite.Reddit), WidgetTap.Site(LiveWebSite.X)), taps.take(2))
        assertEquals(listOf(WidgetTap.ReadingList, WidgetTap.Write).take(taps.size - 2), taps.drop(2))
    }

    @Test
    fun `it follows the tabs, on every widget`() {
        place()
        place(id = 8)
        widget.watch()
        waitFor("the first tabs") { names().take(2) == listOf("Reddit", "X") }
        tabs.value = listOf(LiveWebSite.Mastodon, LiveWebSite.Reddit)
        waitFor("the new tabs") { listOf(names(), names(8)).all { it.take(2) == listOf("Mastodon", "Reddit") } }
        tabs.value = emptyList()
        waitFor("no tabs") { "Mastodon" !in names() && names().isNotEmpty() }
    }

    @Test
    fun `without a widget the tabs are not even read`() {
        widget.watch()
        runBlocking { widget.draw() }
        assertEquals(0, asked)
    }

    private fun hears(action: String) = context.packageManager.queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0).isNotEmpty()

    @Test
    fun `it hears of another language also while Crux is not running, and not of the clock`() {
        assertFalse("without a widget", hears(Intent.ACTION_LOCALE_CHANGED))
        place()
        widget.watch()
        assertTrue(hears(Intent.ACTION_LOCALE_CHANGED))
        assertFalse(hears(Intent.ACTION_TIME_CHANGED))
    }

    @Test
    fun `without any widget it stops listening`() {
        context.switchReceiver(WidgetLanguageReceiver::class.java, isOn = true)
        assertTrue(hears(Intent.ACTION_LOCALE_CHANGED))
        widget.stop()
        assertFalse(hears(Intent.ACTION_LOCALE_CHANGED))
    }

    /** The words themselves come from the phone's language at that moment, see the pictures from right to left. */
    @Test
    fun `another language draws the buttons anew`() {
        val kept = SiteWidget::class.java.getDeclaredField("instance").apply { isAccessible = true }
        kept.set(null, widget)
        try {
            place()
            runBlocking { widget.draw() }
            val before = asked
            WidgetLanguageReceiver().onReceive(context, Intent(Intent.ACTION_LOCALE_CHANGED))
            waitFor("another drawing") { asked > before }
        } finally {
            kept.set(null, null)
        }
    }

    @Test
    fun `it never schedules anything`() {
        place()
        widget.watch()
        runBlocking { widget.draw() }
        assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
    }

    @Test
    fun `after the last one is gone the tabs are left alone, and a new one is followed again`() {
        place()
        widget.watch()
        waitFor("the first tabs") { "Reddit" in names() }
        widget.stop()
        tabs.value = listOf(LiveWebSite.LinkedIn)
        Thread.sleep(200)
        assertTrue("Reddit" in names())
        widget.watch()
        waitFor("the tabs of now") { "LinkedIn" in names() }
    }

    @Test
    fun `tabs that cannot be read do not stop Crux`() {
        place()
        val broken: Flow<List<LiveWebSite>> = flow { error("no storage") }
        var caught: Throwable? = null
        val watched = CoroutineScope(SupervisorJob() + Dispatchers.Default + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> caught = e })
        SiteWidget(context, sites = { broken }, scope = watched).watch()
        Thread.sleep(300)
        watched.cancel()
        assertNull(caught)
    }
}
