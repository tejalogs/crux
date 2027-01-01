package org.crux.ui.picture

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.crux.R
import org.crux.data.readinglist.DEFAULT_BOOKMARK_FOLDER_ID
import org.crux.data.readinglist.ReadingListItem
import org.crux.data.readinglist.ReadingListRepository
import org.crux.ui.screen.readinglist.ReadingListScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

private const val INSPIRATION = "inspiration"
private const val TIMEOUT_MS = 10_000L

/** The bookmarks with something in them, and what its buttons and menus do. */
class BookmarksPicturesTest : ScreenPictureTest() {
    private val repository by lazy { fromApp(ReadingListRepository::class) }

    private fun item(
        id: String,
        platform: String,
        folder: String = DEFAULT_BOOKMARK_FOLDER_ID,
        note: String = "",
        isRead: Boolean = false,
    ) = ReadingListItem(
        id = id,
        title = id,
        authorName = if (platform == "rss") "Harbour News" else "Ada Example",
        authorHandle = if (platform == "rss") "" else "@ada",
        contentText = "A short made-up text about $id, long enough to take two lines on a phone.",
        sourceUrl = "https://example.org/$id",
        platformId = platform,
        savedAtTimestamp = System.currentTimeMillis(),
        isRead = isRead,
        folderId = folder,
        note = note,
    )

    private fun saveSome() =
        save(
            item("Salt roads", "rss", isRead = true),
            item("Night ferries", "mastodon", folder = INSPIRATION, note = "For the talk in March"),
            item("Old lighthouses", "rss"),
        )

    private fun save(vararg items: ReadingListItem) =
        runBlocking { items.forEach { assertTrue("${it.id} was saved", repository.save(it)) } }

    private fun draw(
        name: String,
        dark: Boolean = false,
    ) = picture(name, dark) { ReadingListScreen(onBack = {}, toStorageSettings = {}) }

    private fun words(
        @StringRes id: Int,
        vararg values: Any,
    ) = rule.activity.getString(id, *values)

    private fun button(text: String): SemanticsNodeInteraction = rule.onAllNodes(hasText(text) and hasClickAction()).onFirst()

    private fun tap(text: String) {
        button(text).performClick()
        rule.waitForIdle()
    }

    private fun tapIcon(description: String) {
        rule.onNode(hasContentDescription(description) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private fun shows(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun bookmarks() {
        saveSome()
        draw("bookmarks")
        assertSays(R.string.home_tab_bookmarks_title)
        assertSays(R.string.bookmarks_count, 3)
        assertSays(R.string.bookmarks_note_shown, "For the talk in March")
    }

    @Test
    fun bookmarksDark() {
        saveSome()
        draw("bookmarks-dark", dark = true)
        assertSays("Salt roads")
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE, fontScale = 1.5f)
    fun bookmarksSmallLargeText() {
        saveSome()
        draw("bookmarks-small-large")
        assertSays("Old lighthouses")
    }

    @Test
    fun nothingSaved() {
        draw("bookmarks-none")
        assertSays(R.string.bookmarks_empty)
        assertTrue("nothing to search", !shows(words(R.string.bookmarks_search_hint)))
    }

    @Test
    fun aFilterKeepsOnlyItsSite() {
        saveSome()
        draw("bookmarks-filter-before")
        tap("Mastodon")
        rule.savePicture("bookmarks-filter")
        assertTrue(shows("Night ferries"))
        assertTrue(!shows("Salt roads"))
    }

    @Test
    fun anEmptyFolderSaysSoAndLeadsBack() {
        save(item("Salt roads", "rss"))
        draw("bookmarks-folder-before")
        tap("Inspiration")
        rule.savePicture("bookmarks-folder-empty")
        assertSays(R.string.bookmarks_empty_folder)

        tap(words(R.string.bookmarks_show_all))
        assertTrue(shows("Salt roads"))
    }

    /** The folders Crux starts with could not be changed at all. */
    @Test
    fun aFolderIsDeletedFromItsMenuAndItsBookmarksStay() {
        saveSome()
        draw("bookmarks-menu-before")
        tap("Inspiration")
        rule.savePicture("bookmarks-folder-open")
        tapIcon(words(R.string.bookmarks_folder_options, "Inspiration"))
        rule.savePicture("bookmarks-folder-menu")
        tap(words(R.string.bookmarks_folder_delete))
        rule.savePicture("bookmarks-folder-delete")
        assertSays(R.string.bookmarks_folder_delete_text, "Quick Saves")
        assertTrue("nothing goes before the answer", repository.folders.value.any { it.id == INSPIRATION })

        tap(words(R.string.bookmarks_folder_delete))
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { repository.folders.value.none { it.id == INSPIRATION } }
        assertEquals(3, repository.items.value.size)
        assertTrue(repository.items.value.all { it.folderId == DEFAULT_BOOKMARK_FOLDER_ID })
    }

    @Test
    fun theFolderDialogNamesItsColorsAndIcons() {
        saveSome()
        draw("bookmarks-dialog-before")
        tap("Inspiration")
        tapIcon(words(R.string.bookmarks_folder_options, "Inspiration"))
        tap(words(R.string.bookmarks_folder_edit))
        rule.savePicture("bookmarks-folder-edit")
        tapIcon(words(R.string.bookmarks_color_teal))
        tapIcon(words(R.string.bookmarks_icon_heart))
        tap(words(R.string.bookmarks_folder_save))

        rule.waitWhileTheAppWorks(TIMEOUT_MS) {
            repository.folders.value.any { it.id == INSPIRATION && it.iconName == "heart" && it.colorHex == 0xFF14B8A6L }
        }
    }

    /** Folder that everything lands in: it has no menu, because it has to stay. */
    @Test
    fun theFirstFolderHasNoMenu() {
        saveSome()
        draw("bookmarks-first-folder-before")
        tap("Quick Saves")
        rule.onNode(hasContentDescription(words(R.string.bookmarks_folder_options, "Quick Saves"))).assertDoesNotExist()
    }

    @Test
    fun deletingEverythingIsInTheMenuAndAsksFirst() {
        saveSome()
        draw("bookmarks-all-before")
        tapIcon(words(R.string.web_overflow_menu))
        rule.savePicture("bookmarks-menu")
        tap(words(R.string.bookmarks_delete_all))
        rule.savePicture("bookmarks-delete-all")
        assertEquals(3, repository.items.value.size)

        tap(words(R.string.bookmarks_delete_all_confirm))
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { repository.items.value.isEmpty() }
    }

    @Test
    fun aBookmarkOpensItsSheet() {
        saveSome()
        draw("bookmarks-sheet-before")
        tap("Night ferries")
        rule.savePicture("bookmarks-sheet")
        assertSays(R.string.bookmarks_note)
        assertSays(R.string.bookmarks_open_in, "Mastodon")
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun everythingToTapIsBigEnough() {
        saveSome()
        draw("bookmarks-targets")
        val density = rule.activity.resources.displayMetrics.density
        val edge = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().size.width
        val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("found the controls: ${nodes.size}", nodes.size > 12)
        nodes.forEach { node ->
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription) ?: node.config.getOrNull(SemanticsProperties.Text)
            val area = node.touchBoundsInRoot
            assertTrue("$name is ${area.height / density} high", (area.height / density).dp >= 47.9.dp)
            // What is cut off at the edge scrolls into view.
            if (area.right < edge) assertTrue("$name is ${area.width / density} wide", (area.width / density).dp >= 47.9.dp)
        }
    }

    /** US English had old words of its own, so the menu there led to a place by another name. */
    @Test
    @Config(qualifiers = "en-rUS-$PICTURE_PHONE")
    fun theMenuAndTheScreenUseOneName() {
        val name = words(R.string.home_tab_bookmarks_title)
        assertEquals("Bookmarks", name)
        assertEquals(name, words(R.string.drawer_reading_list))
    }
}
