package org.crux.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.crux.MainActivity
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class WidgetTapTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `a tap survives the way through the system`() {
        val sites = LiveWebSite.entries.map(WidgetTap::Site)
        (sites + listOf(WidgetTap.Digest, WidgetTap.Story("https://example.org/a?b=c#d"), WidgetTap.ReadingList, WidgetTap.Write)).forEach { tap ->
            assertEquals(tap, widgetTapFrom(tap.toIntent(context)))
        }
    }

    @Test
    fun `it names Crux itself and carries an id and nothing else`() {
        val intent = WidgetTap.Story("a").toIntent(context)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertNull(intent.data)
        assertEquals(1, intent.extras?.size())
    }

    @Test
    fun `an intent without a usable id leads to the digest`() {
        val story = WidgetTap.Story("a").toIntent(context)
        val extra = story.extras!!.keySet().single()
        listOf(null, "", "  ", "x".repeat(5_000)).forEach { id ->
            assertEquals(WidgetTap.Digest, widgetTapFrom(Intent(story).putExtra(extra, id)))
        }
    }

    @Test
    fun `a site is known by its name only, and any other leads to the digest`() {
        val site = WidgetTap.Site(LiveWebSite.Reddit).toIntent(context)
        assertNull(site.data)
        val extra = site.extras!!.keySet().single()
        assertEquals("Reddit", site.getStringExtra(extra))
        listOf(null, "", "reddit", "Facebook", "https://www.reddit.com/", "https://example.org/").forEach { name ->
            assertEquals(WidgetTap.Digest, widgetTapFrom(Intent(site).putExtra(extra, name)))
        }
        val withAddress = Intent(site).setData(Uri.parse("https://example.org/elsewhere"))
        assertEquals(WidgetTap.Site(LiveWebSite.Reddit), widgetTapFrom(withAddress))
    }

    @Test
    fun `other intents are not taps, and an address is never read`() {
        assertNull(widgetTapFrom(null))
        assertNull(widgetTapFrom(Intent(Intent.ACTION_MAIN)))
        assertNull(widgetTapFrom(Intent(Intent.ACTION_VIEW, Uri.parse("crux://abc"))))
        val withAddress = WidgetTap.Digest.toIntent(context).setData(Uri.parse("https://example.org/elsewhere"))
        assertEquals(WidgetTap.Digest, widgetTapFrom(withAddress))
    }

    @Test
    fun `each tap keeps its own pending intent`() = checkPendingIntents()

    @Test
    @Config(sdk = [28])
    fun `and also before Android could tell intents apart by name`() = checkPendingIntents()

    private fun checkPendingIntents() {
        val taps = listOf(WidgetTap.Digest, WidgetTap.Story("a"), WidgetTap.Story("b"), WidgetTap.ReadingList, WidgetTap.Write) + LiveWebSite.entries.map(WidgetTap::Site)
        val pending = taps.map { it.toPendingIntent(context) }
        assertEquals("all at once", taps, pending.map { widgetTapFrom(shadowOf(it).savedIntent) })
        assertEquals("no two alike", taps.size, pending.toSet().size)
        assertEquals("the same story again is the same intent", pending[1], WidgetTap.Story("a").toPendingIntent(context))
        pending.forEach { assertTrue(shadowOf(it).flags and PendingIntent.FLAG_IMMUTABLE != 0) }
        pending.forEach { assertTrue(shadowOf(it).isActivity) }
    }
}
