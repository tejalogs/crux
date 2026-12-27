package org.crux.data.adblock

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.TimeZone

/** The one blocker of the app, in a build that has no library: as on a developer's own phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PageBlockersTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun script(url: String) = PageRequest(url, "https://news.example/", listOf(RequestKind.Script))

    @Test
    fun `without the library the built-in host list is at work and nothing is fetched`() {
        // With the library updateNow below would really go to the network, which no test may.
        assertFalse(AdblockNative.ready)
        val blocker = PageBlockers.get(context)
        assertSame(blocker, PageBlockers.get(context))
        PageBlockers.warmUp(context)
        assertTrue(blocker.blocks(script("https://securepubads.g.doubleclick.net/tag/js/gpt.js")))
        assertFalse(blocker.blocks(script("https://news.example/app.js")))
        assertNull(PageBlockers.standIns(context).answerFor(script("https://doubleclick.net/a.js")))
        assertEquals(BlockerKind.HostList, blocker.status.value.kind)
        assertFalse(runBlocking { PageBlockers.updateNow(context) })
        assertEquals(BlockerStatus(BlockerKind.HostList, engineMissing = true), blocker.status.value)
    }

    @Test
    fun `the lists have their own names`() {
        assertEquals("EasyList", context.getString(BrowserList.EasyList.title))
        assertEquals(BrowserList.entries.size, BrowserList.entries.distinctBy { context.getString(it.title) }.size)
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun `the country comes from the languages and the time zone`() {
        val before = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            assertEquals(setOf("US", "IN"), regionsOf(context))
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals(setOf("US"), regionsOf(context))
        } finally {
            TimeZone.setDefault(before)
        }
        assertEquals("US", Locale.getDefault().country)
    }
}
