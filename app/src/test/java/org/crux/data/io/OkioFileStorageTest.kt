package org.crux.data.io

import okio.FileSystem
import okio.Path.Companion.toOkioPath
import okio.SYSTEM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** On the real file system. The one kept in memory makes its folders by itself, which hid that this one did not. */
class OkioFileStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root by lazy { folder.root.toOkioPath().resolve("datastore") }
    private val storage by lazy { OkioFileStorage(FileSystem.SYSTEM, root) }

    @Test
    fun theFirstSaveMakesTheFolder() {
        val path = storage.dataStoreFile("reading_list.json")
        assertFalse(storage.exists(root))

        storage.writeAtomically(path, "first".encodeToByteArray())

        assertEquals("first", storage.read(path).decodeToString())
        assertEquals("nothing half-written is left", listOf(path), storage.list(root))
    }

    @Test
    fun aPlainWriteMakesTheFolderToo() {
        val path = storage.dataStoreFile("offline_cache_config.json")

        storage.write(path, "one".encodeToByteArray())
        storage.write(path, "two".encodeToByteArray())

        assertEquals("two", storage.read(path).decodeToString())
    }
}
