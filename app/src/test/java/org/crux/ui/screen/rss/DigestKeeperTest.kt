package org.crux.ui.screen.rss

import android.content.Context
import org.crux.rss.DigestReason
import org.crux.rss.OfferedStories
import org.crux.rss.RssArticle
import org.crux.rss.RssDigestEntry
import org.crux.rss.RssDigestRanker
import org.crux.rss.RssFeedDisplayMode
import org.crux.rss.shownOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DigestKeeperTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val today = RssDigestRanker.currentDaySeed()

    private fun article(id: String) =
        RssArticle(
            id = id, feedId = 1, feedTitle = "Field Notes", feedIconUrl = null, feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
            title = "Title $id", link = "https://example.org/$id",
        )

    private fun entries(vararg ids: String) = ids.map { RssDigestEntry(article(it), 1.0, DigestReason()) }

    private fun keeperWith(vararg ids: String) =
        DigestKeeper(DigestDayStore(context)).apply { follow(entries(*ids), ids.map(::article), judged = emptySet()) }

    private fun shownToday() = OfferedStories(context).load().shownOn(today)

    @Test
    fun `picks count as shown only once they were on screen`() {
        val keeper = keeperWith("a", "b")
        assertTrue(shownToday().isEmpty())
        keeper.markShown()
        assertEquals(setOf("a", "b"), shownToday())
    }

    @Test
    fun `other stories take the place of the picks and count as shown at once`() {
        val keeper = keeperWith("a", "b")
        keeper.markShown()
        keeper.replaceWith(entries("c"))
        assertEquals(listOf("c"), keeper.day!!.picks.map { it.articleId })
        assertEquals(setOf("a", "b", "c"), shownToday())
        assertEquals("and stay after leaving the app", keeper.day, DigestKeeper(DigestDayStore(context)).day)
    }

    @Test
    fun `stories put aside at once do not come back with the next others`() {
        keeperWith("a", "b").replaceWith(entries("c"))
        assertEquals(setOf("a", "b", "c"), shownToday())
    }

    @Test
    fun `while the feeds are still being read the day of this morning stays`() {
        val keeper = keeperWith("a", "b")
        keeper.follow(fresh = emptyList(), articles = listOf(article("a"), article("b")), judged = emptySet())
        assertEquals(listOf("a", "b"), keeper.day!!.picks.map { it.articleId })
    }

    @Test
    fun `a day for which nothing was picked is stored, and never over picks`() {
        val empty = DigestKeeper(DigestDayStore(context))
        DigestDayStore(context).update { DigestDay(20_260_101L, listOf(DigestPick("old", reason = ""))) }
        empty.noteNothingPicked()
        assertEquals(DigestDay(today, emptyList()), DigestDayStore(context).load())
        empty.follow(entries("a"), listOf(article("a")), judged = emptySet())
        empty.noteNothingPicked()
        assertEquals(listOf("a"), DigestDayStore(context).load()!!.picks.map { it.articleId })
        assertEquals(DigestDayStore(context).load(), empty.day)
    }

    @Test
    fun `with no others the list stays and says so until it changes`() {
        val keeper = keeperWith("a")
        keeper.replaceWith(emptyList())
        assertTrue(keeper.hasNoOthers)
        assertEquals(listOf("a"), keeper.day!!.picks.map { it.articleId })
        keeper.replaceWith(entries("b"))
        assertFalse(keeper.hasNoOthers)
    }
}
