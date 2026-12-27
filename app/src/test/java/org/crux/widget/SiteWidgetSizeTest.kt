package org.crux.widget

import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteWidgetSizeTest {
    private val all = listOf(LiveWebSite.Reddit, LiveWebSite.X, LiveWebSite.Mastodon, LiveWebSite.LinkedIn, LiveWebSite.Instagram)
    private val buttons = all.map(WidgetTap::Site)
    private val both = listOf(WidgetTap.ReadingList, WidgetTap.Write)

    private fun fill(
        width: Int,
        height: Int = 60,
        sites: List<LiveWebSite> = all,
        fontScale: Float = 1f,
    ) = siteFillFor(sites, width.toFloat(), height.toFloat(), fontScale)

    @Test
    fun `the sites keep the order of the tabs and have their names`() {
        assertEquals(SiteWidgetFill(buttons, columns = 5, hasNames = true), fill(340))
    }

    @Test
    fun `room that is left goes to the reading list and then to writing`() {
        val two = all.take(2)
        assertEquals(buttons.take(2) + both, fill(340, sites = two).buttons)
        assertEquals(buttons.take(2) + both.take(1), fill(210, sites = two).buttons)
        assertEquals(buttons.take(2), fill(140, sites = two).buttons)
    }

    @Test
    fun `a narrow widget drops the names and never a site it could show`() {
        val narrow = fill(270)
        assertEquals(buttons, narrow.buttons)
        assertFalse(narrow.hasNames)
        assertEquals("only as many as a finger can tell apart", buttons.take(2), fill(110).buttons)
    }

    @Test
    fun `a taller widget uses more rows, equally full`() {
        assertEquals(SiteWidgetFill(buttons + both, columns = 4, hasNames = true), fill(340, height = 130))
        assertEquals(SiteWidgetFill(buttons + both, columns = 2, hasNames = true), fill(140, height = 260))
    }

    @Test
    fun `large text and low widgets have icons alone`() {
        assertFalse(fill(340, fontScale = 1.5f).hasNames)
        assertFalse(fill(340, height = 40).hasNames)
        assertTrue(fill(340, height = 130, sites = all.take(3), fontScale = 1.5f).hasNames)
    }

    @Test
    fun `without a site the other two stand alone`() {
        assertEquals(both, fill(340, sites = emptyList()).buttons)
        assertEquals("never empty", both.take(1), fill(10, height = 10, sites = emptyList()).buttons)
        assertEquals(1, fill(10, height = 10).buttons.size)
    }

    @Test
    fun `every button is wide enough for a finger`() {
        for (width in 110..600 step 7) {
            for (count in 0..5) {
                val fill = fill(width, sites = all.take(count))
                assertTrue("$width for $count", (width - 12f) / fill.columns >= 48f)
            }
        }
    }
}
