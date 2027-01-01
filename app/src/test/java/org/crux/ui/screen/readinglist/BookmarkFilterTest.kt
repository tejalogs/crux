package org.crux.ui.screen.readinglist

import org.crux.data.readinglist.ReadingListItem
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class BookmarkFilterTest {
    private fun item(
        platform: String,
        isRead: Boolean = false,
        folder: String = "quick_saves",
        note: String = "",
    ) = ReadingListItem(
        id = platform + folder,
        title = "Title",
        authorName = "Author",
        contentText = "Body",
        sourceUrl = "https://example.org",
        platformId = platform,
        savedAtTimestamp = 0L,
        isRead = isRead,
        folderId = folder,
        note = note,
    )

    /** Mastodon had none, so its posts could not be picked out. */
    @Test
    fun everySiteHasAFilterThatFindsItsPosts() {
        LiveWebSite.entries.forEach { site ->
            val post = item(site.name.lowercase())
            val own = BookmarkFilter.entries.filter { it !in listOf(BookmarkFilter.All, BookmarkFilter.Unread) && it.matches(post) }
            assertEquals(listOf(BookmarkFilter.valueOf(site.name)), own)
        }
        assertTrue("posts saved before the site was renamed", BookmarkFilter.X.matches(item("Twitter")))
        assertTrue(BookmarkFilter.Articles.matches(item("rss")))
    }

    @Test
    fun onlyFiltersThatFindSomethingAreOffered() {
        val items = listOf(item("rss", isRead = true), item("mastodon", isRead = true))

        assertEquals(
            listOf(BookmarkFilter.All, BookmarkFilter.Articles, BookmarkFilter.Mastodon),
            bookmarkFiltersFor(items, BookmarkFilter.All),
        )
        assertTrue("the one in use stays, or it could not be turned off", BookmarkFilter.X in bookmarkFiltersFor(items, BookmarkFilter.X))
        assertEquals(listOf(BookmarkFilter.All), bookmarkFiltersFor(emptyList(), BookmarkFilter.All))
    }

    @Test
    fun aFolderAndASearchNarrowTheList() {
        val items = listOf(item("x"), item("x", folder = "work", note = "For the harbour talk"))

        assertEquals(items, items.inFolder(null))
        assertEquals(listOf(items[1]), items.inFolder("work"))
        assertEquals(listOf(items[1]), items.filter { it.matchesSearch(" HARBOUR ") })
        assertEquals(items, items.filter { it.matchesSearch("  ") })
        assertFalse(items[0].matchesSearch("harbour"))
    }

    @Test
    fun theDateNamesTheYearOnceItIsAnotherOne() {
        val zone = ZoneId.of("Asia/Kolkata")
        val saved = LocalDate.of(2026, 12, 16).atStartOfDay(zone).toInstant().toEpochMilli()

        fun text(today: LocalDate) = bookmarkDateText(saved, today, Locale.UK, zone)
        assertFalse("2026" in text(LocalDate.of(2026, 12, 31)))
        assertTrue("2026" in text(LocalDate.of(2027, 1, 1)))
        assertTrue("16" in text(LocalDate.of(2027, 1, 1)))
    }
}
