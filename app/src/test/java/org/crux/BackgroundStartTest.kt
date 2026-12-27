package org.crux

import org.crux.rss.RssRepository
import org.crux.widget.SiteWidgetProvider
import org.crux.widget.placeWidget
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Android starts Crux without a screen for a widget. The cleaning of old stories opens the feeds, and feeds that are
 * opened are fetched, so it has to wait for a screen. In a new install the cleaning is always due.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = App::class)
class BackgroundStartTest {
    private val opened = RssRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }

    /** Once more, because the first start came before the widget and before an earlier test's feeds were forgotten. */
    @Before
    fun startForAWidget() {
        val app = RuntimeEnvironment.getApplication() as App
        placeWidget(app, provider = SiteWidgetProvider::class.java)
        stopKoin()
        opened.set(null, null)
        app.onCreate()
    }

    @After
    fun stopApp() {
        stopKoin()
        opened.set(null, null)
    }

    private fun areFeedsOpenedWithin(millis: Long): Boolean {
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) {
            if (opened.get(null) != null) return true
            Thread.sleep(20)
        }
        return false
    }

    @Test
    fun `a start for a widget leaves the feeds alone`() = assertFalse(areFeedsOpenedWithin(3_000))

    @Test
    fun `opening Crux cleans up when that is due`() {
        Robolectric.buildActivity(MainActivity::class.java).create().start()
        assertTrue(areFeedsOpenedWithin(15_000))
    }
}
