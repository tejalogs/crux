package org.crux.data.readinglist

import kotlinx.coroutines.runBlocking
import org.crux.data.io.InMemoryFileStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class ReadingListRemoveRestoreTest {
    private fun item(
        id: String,
        folderId: String = DEFAULT_BOOKMARK_FOLDER_ID,
    ) = ReadingListItem(
        id = id,
        title = "Title $id",
        authorName = "Author",
        contentText = "Body $id",
        contentHtml = "<p>Body $id</p>",
        sourceUrl = "https://example.com/$id",
        platformId = "rss",
        savedAtTimestamp = 1_000L + id.length,
        isRead = true,
        mediaUrls = listOf("https://example.com/$id.jpg"),
        folderId = folderId,
        note = "note $id",
    )

    @Test
    fun undoPutsTheSameItemBackAtItsOldPosition() =
        runBlocking {
            val storage = InMemoryFileStorage()
            val repository = ReadingListRepository(storage)
            val folder = repository.createFolder("Reading")!!
            repository.save(item("c"))
            repository.save(item("b", folderId = folder.id))
            repository.save(item("a"))
            val original = repository.items.value.first { it.id == "b" }

            val removed = repository.remove("b")!!
            assertEquals(listOf("a", "c"), repository.items.value.map { it.id })

            assertTrue(repository.restoreRemoved(removed))
            assertEquals(listOf("a", "b", "c"), repository.items.value.map { it.id })
            assertEquals(original, repository.items.value[1])
            // And it is on disk, not only in memory.
            assertEquals(original, ReadingListRepository(storage).items.value[1])
        }

    @Test
    fun removingAnUnknownIdReturnsNull() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            repository.save(item("a"))
            assertNull(repository.remove("missing"))
            assertEquals(listOf("a"), repository.items.value.map { it.id })
        }

    @Test
    fun restoreDoesNotDuplicateAnItemSavedAgain() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            repository.save(item("a"))
            val removed = repository.remove("a")!!
            repository.save(item("a").copy(note = "newer"))

            assertTrue(repository.restoreRemoved(removed))
            assertEquals(listOf("newer"), repository.items.value.map { it.note })
        }

    @Test
    fun restoreMovesItemToDefaultFolderWhenItsFolderWasDeleted() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            val folder = repository.createFolder("Gone")!!
            repository.save(item("a", folderId = folder.id))
            val removed = repository.remove("a")!!
            repository.deleteFolder(folder.id)

            repository.restoreRemoved(removed)
            assertEquals(DEFAULT_BOOKMARK_FOLDER_ID, repository.items.value.single().folderId)
        }
}
