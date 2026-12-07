package org.crux.data.readinglist

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.Path
import org.crux.data.io.FileStorage
import org.crux.data.io.InMemoryFileStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class ReadingListRepositoryTest {
    private fun item(
        id: String,
        folderId: String = DEFAULT_BOOKMARK_FOLDER_ID,
        isRead: Boolean = false,
    ) = ReadingListItem(
        id = id,
        title = "Title $id",
        authorName = "Author",
        contentText = "Body",
        sourceUrl = "https://example.com/$id",
        platformId = "rss",
        savedAtTimestamp = 1L,
        folderId = folderId,
        isRead = isRead,
    )

    @Test
    fun corruptFileIsRenamedAndNotOverwritten() =
        runBlocking {
            val storage = InMemoryFileStorage()
            val path = storage.dataStoreFile("reading_list.json")
            storage.write(path, "{not json".encodeToByteArray())

            val repository = ReadingListRepository(storage)
            assertTrue(repository.items.value.isEmpty())
            assertFalse(storage.exists(path))
            val corrupt = storage.list(path.parent!!).single { it.name.startsWith("reading_list.corrupt-") }
            assertEquals("{not json", storage.read(corrupt).decodeToString())

            repository.save(item("a"))
            assertEquals("{not json", storage.read(corrupt).decodeToString())
            assertEquals(listOf("a"), ReadingListRepository(storage).items.value.map { it.id })
        }

    @Test
    fun failedWriteLeavesStateUnchanged() =
        runBlocking {
            val storage = FailingStorage(InMemoryFileStorage())
            val repository = ReadingListRepository(storage)
            assertTrue(repository.save(item("a")))

            storage.failWrites = true
            assertFalse(repository.save(item("b")))
            repository.markAsRead("a", true)

            assertEquals(listOf("a"), repository.items.value.map { it.id })
            assertFalse(repository.items.value.single().isRead)
        }

    @Test
    fun restoreKeepsFolderIdsAndMergesInOnePass() =
        runBlocking {
            val storage = CountingStorage(InMemoryFileStorage())
            val repository = ReadingListRepository(storage)
            repository.save(item("existing", isRead = true))
            val custom = BookmarkFolder(id = "reading_2", name = "Reading", iconName = "book", colorHex = 0xFF112233L)
            val sameNameAsDefault = BookmarkFolder(id = "old_id", name = "tech & ai")
            val writesBefore = storage.writes

            repository.restore(
                folders = listOf(custom, sameNameAsDefault),
                items =
                    listOf(
                        item("existing", folderId = "reading_2"),
                        item("n1", folderId = "reading_2"),
                        item("n2", folderId = "old_id"),
                        item("n3", folderId = "missing"),
                    ),
            )

            assertEquals(writesBefore + 2, storage.writes)
            assertEquals(custom, repository.folders.value.single { it.id == "reading_2" })
            assertEquals(1, repository.folders.value.count { it.name.equals("Tech & AI", ignoreCase = true) })
            val byId = repository.items.value.associateBy { it.id }
            assertEquals("reading_2", byId.getValue("n1").folderId)
            assertEquals("tech_ai", byId.getValue("n2").folderId)
            assertEquals(DEFAULT_BOOKMARK_FOLDER_ID, byId.getValue("n3").folderId)
            assertEquals("reading_2", byId.getValue("existing").folderId)
            assertTrue(byId.getValue("existing").isRead)
            assertEquals(4, byId.size)
        }

    @Test
    fun restoreKeepsBackupOrderIntoEmptyList() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())

            repository.restore(
                folders = emptyList(),
                items = listOf(item("n1"), item("n2"), item("n1"), item("n3")),
            )

            assertEquals(listOf("n1", "n2", "n3"), repository.items.value.map { it.id })
        }

    @Test
    fun restoreThrowsWhenWriteFails() {
        val storage = FailingStorage(InMemoryFileStorage())
        val repository = ReadingListRepository(storage)
        storage.failWrites = true

        val result = runCatching { runBlocking { repository.restore(emptyList(), listOf(item("a"))) } }

        assertTrue(result.exceptionOrNull() is java.io.IOException)
        assertTrue(repository.items.value.isEmpty())
    }

    @Test
    fun blockedPathRefusesOverwriteWhenMoveAsideFails() =
        runBlocking {
            val inner = InMemoryFileStorage()
            val path = inner.dataStoreFile("reading_list.json")
            inner.write(path, "{not json".encodeToByteArray())
            val storage = CorruptPathFailingStorage(inner)

            val repository = ReadingListRepository(storage)

            assertEquals(ReadingListLoadProblem.Blocked, repository.loadProblem.value)
            assertFalse(repository.save(item("a")))
            assertTrue(repository.items.value.isEmpty())
            assertEquals("{not json", inner.read(path).decodeToString())

            assertFalse(repository.loadProblemNoticeShown.value)
            repository.markLoadProblemNoticeShown()
            assertTrue(repository.loadProblemNoticeShown.value)
            assertEquals(ReadingListLoadProblem.Blocked, repository.loadProblem.value)
        }

    @Test
    fun movedAsideReportsMovedAsideProblem() {
        val storage = InMemoryFileStorage()
        storage.write(storage.dataStoreFile("reading_list.json"), "{not json".encodeToByteArray())

        val repository = ReadingListRepository(storage)

        assertEquals(ReadingListLoadProblem.MovedAside, repository.loadProblem.value)
        assertEquals(ReadingListLoadProblem.MovedAside, repository.itemsLoadProblem.value)
        assertNull(repository.foldersLoadProblem.value)
    }

    @Test
    fun foldersOnlyCorruptionSetsFoldersProblemNotItemsProblem() {
        val storage = InMemoryFileStorage()
        storage.write(storage.dataStoreFile("bookmark_folders.json"), "{not json".encodeToByteArray())

        val repository = ReadingListRepository(storage)

        assertEquals(ReadingListLoadProblem.MovedAside, repository.foldersLoadProblem.value)
        assertNull(repository.itemsLoadProblem.value)
        assertEquals(ReadingListLoadProblem.MovedAside, repository.loadProblem.value)
    }

    @Test
    fun restoreRepeatedExistingIdFirstCopyWins() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            repository.save(item("a"))

            repository.restore(
                folders = emptyList(),
                items = listOf(item("a").copy(title = "first"), item("a").copy(title = "second")),
            )

            assertEquals("first", repository.items.value.single().title)
        }

    @Test
    fun cancellingSaveDuringWriteStillPublishesAndPersists() =
        runBlocking {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val storage = BlockingStorage(InMemoryFileStorage(), started, release)
            val repository = ReadingListRepository(storage)

            val job = launch(Dispatchers.Default) { repository.save(item("a")) }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            job.cancel()
            release.countDown()
            job.join()

            assertEquals(listOf("a"), repository.items.value.map { it.id })
            assertTrue(repository.save(item("b")))
            assertEquals(setOf("a", "b"), ReadingListRepository(storage).items.value.map { it.id }.toSet())
        }

    private class BlockingStorage(
        private val delegate: FileStorage,
        private val started: CountDownLatch,
        private val release: CountDownLatch,
    ) : FileStorage by delegate {
        private var first = true

        override fun writeAtomically(
            path: Path,
            bytes: ByteArray,
        ) {
            if (first) {
                first = false
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
            }
            delegate.writeAtomically(path, bytes)
        }
    }

    private class CorruptPathFailingStorage(
        private val delegate: FileStorage,
    ) : FileStorage by delegate {
        override fun move(
            from: Path,
            to: Path,
        ) {
            if (to.name.contains(".corrupt-")) throw java.io.IOException("move failed")
            delegate.move(from, to)
        }

        override fun writeAtomically(
            path: Path,
            bytes: ByteArray,
        ) {
            if (path.name.contains(".corrupt-")) throw java.io.IOException("write failed")
            delegate.writeAtomically(path, bytes)
        }
    }

    private class FailingStorage(
        private val delegate: FileStorage,
    ) : FileStorage by delegate {
        var failWrites = false

        override fun writeAtomically(
            path: Path,
            bytes: ByteArray,
        ) {
            if (failWrites) throw java.io.IOException("disk full")
            delegate.writeAtomically(path, bytes)
        }
    }

    private class CountingStorage(
        private val delegate: FileStorage,
    ) : FileStorage by delegate {
        var writes = 0

        override fun writeAtomically(
            path: Path,
            bytes: ByteArray,
        ) {
            writes++
            delegate.writeAtomically(path, bytes)
        }
    }

    @Test
    fun resavingKeepsFullTextImagesAndSavedDate() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            val full =
                item("a").copy(
                    contentText = "Full article body that is long",
                    authorName = "Real Author",
                    mediaUrls = listOf("https://img/1.jpg"),
                    savedAtTimestamp = 5L,
                    isRead = true,
                )
            repository.save(full)
            repository.save(
                item("a", folderId = "reading_2")
                    .copy(contentText = "Full article body", note = "n", savedAtTimestamp = 99L),
            )

            val saved = repository.items.value.single()
            assertEquals("Full article body that is long", saved.contentText)
            assertEquals("Real Author", saved.authorName)
            assertEquals(listOf("https://img/1.jpg"), saved.mediaUrls)
            assertEquals(5L, saved.savedAtTimestamp)
            assertTrue(saved.isRead)
            assertEquals("reading_2", saved.folderId)
            assertEquals("n", saved.note)
        }

    @Test
    fun resavingWithLongerTextUpgradesSnippet() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            repository.save(item("a").copy(contentText = "the full"))
            repository.save(item("a").copy(contentText = "the full readability text", authorName = "Byline"))

            val saved = repository.items.value.single()
            assertEquals("the full readability text", saved.contentText)
            assertEquals("Byline", saved.authorName)
        }

    @Test
    fun resavingWhitespaceDifferingSnippetKeepsFullText() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            repository.save(item("a").copy(contentText = "Line one\n\nLine two and more", savedAtTimestamp = 5L))
            repository.save(item("a").copy(contentText = "line one   line two\u2026"))

            val saved = repository.items.value.single()
            assertEquals("Line one\n\nLine two and more", saved.contentText)
            assertEquals(5L, saved.savedAtTimestamp)
        }

    @Test
    fun differentPostWithSameIdOverwritesButKeepsReadState() =
        runBlocking {
            val repository = ReadingListRepository(InMemoryFileStorage())
            repository.save(item("a", isRead = true).copy(contentText = "first post"))
            repository.save(item("a").copy(contentText = "something else entirely", savedAtTimestamp = 7L))

            val saved = repository.items.value.single()
            assertEquals("something else entirely", saved.contentText)
            assertEquals(7L, saved.savedAtTimestamp)
            assertTrue(saved.isRead)
        }
}
