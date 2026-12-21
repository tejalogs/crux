package org.crux.data.readinglist

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path
import org.crux.common.SafeLog
import org.crux.data.io.FileStorage
import org.koin.core.annotation.Single
import java.io.IOException

/** Why a saved reading-list file could not be loaded normally. */
public enum class ReadingListLoadProblem {
    /** The unreadable file was moved aside; a fresh list is in use. */
    MovedAside,

    /** The unreadable file could not be moved aside; it is left untouched and saving is paused. */
    Blocked,
}

@Single
public class ReadingListRepository internal constructor(
    private val fileStorage: FileStorage,
) {
    private val mutex = Mutex()
    private val filePath by lazy { fileStorage.dataStoreFile("reading_list.json") }
    private val foldersFilePath by lazy { fileStorage.dataStoreFile("bookmark_folders.json") }
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = false
        }

    /** Paths we failed to set aside after a decode failure; never overwritten for the rest of the process. */
    private val blockedPaths = mutableSetOf<Path>()
    private val _loadProblem = MutableStateFlow<ReadingListLoadProblem?>(null)

    /**
     * Set when a saved file could not be read at load: [ReadingListLoadProblem.MovedAside] when it was set
     * aside, [ReadingListLoadProblem.Blocked] when it could not be and saving is paused (Blocked wins).
     * Stays set for the whole process.
     */
    public val loadProblem: StateFlow<ReadingListLoadProblem?> = _loadProblem.asStateFlow()

    private val _loadProblemNoticeShown = MutableStateFlow(false)

    /** True once the load problem has been shown to the user in this process. */
    public val loadProblemNoticeShown: StateFlow<Boolean> = _loadProblemNoticeShown.asStateFlow()

    /** Call after the load problem has been shown; the problem itself stays in [loadProblem]. */
    public fun markLoadProblemNoticeShown() {
        _loadProblemNoticeShown.value = true
    }

    private val _itemsLoadProblem = MutableStateFlow<ReadingListLoadProblem?>(null)

    /** Like [loadProblem], but only for the reading list items file (reading_list.json). */
    public val itemsLoadProblem: StateFlow<ReadingListLoadProblem?> = _itemsLoadProblem.asStateFlow()

    private val _foldersLoadProblem = MutableStateFlow<ReadingListLoadProblem?>(null)

    /** Like [loadProblem], but only for the custom folders file (bookmark_folders.json). */
    public val foldersLoadProblem: StateFlow<ReadingListLoadProblem?> = _foldersLoadProblem.asStateFlow()

    private fun reportLoadProblem(
        path: Path,
        problem: ReadingListLoadProblem,
    ) {
        val target = if (path == foldersFilePath) _foldersLoadProblem else _itemsLoadProblem
        target.value = mergeProblem(target.value, problem)
        _loadProblem.value = mergeProblem(_loadProblem.value, problem)
    }

    private fun mergeProblem(
        current: ReadingListLoadProblem?,
        problem: ReadingListLoadProblem,
    ): ReadingListLoadProblem = if (current == ReadingListLoadProblem.Blocked) ReadingListLoadProblem.Blocked else problem

    private val _items = MutableStateFlow<List<ReadingListItem>>(loadFromDisk())
    public val items: StateFlow<List<ReadingListItem>> = _items.asStateFlow()

    private val _folders = MutableStateFlow<List<BookmarkFolder>>(loadFoldersFromDisk())
    public val folders: StateFlow<List<BookmarkFolder>> = _folders.asStateFlow()

    private fun loadFromDisk(): List<ReadingListItem> =
        loadDecoded(
            path = filePath,
            corruptName = { "reading_list.corrupt-$it.json" },
            fallback = emptyList(),
        ) { text -> json.decodeFromString<List<ReadingListItem>>(text) }

    private fun loadFoldersFromDisk(): List<BookmarkFolder> =
        loadDecoded(
            path = foldersFilePath,
            corruptName = { "bookmark_folders.corrupt-$it.json" },
            fallback = defaultBookmarkFolders(),
        ) { text -> json.decodeFromString<List<BookmarkFolder>>(text).ifEmpty { defaultBookmarkFolders() } }

    /**
     * Reads and decodes [path]. A missing file yields [fallback]. A file that exists but cannot be
     * read or decoded is renamed aside (so a later save can never overwrite it) and [fallback] is returned.
     */
    private fun <T> loadDecoded(
        path: Path,
        corruptName: (Long) -> String,
        fallback: T,
        decode: (String) -> T,
    ): T {
        if (!fileStorage.exists(path)) return fallback
        return try {
            decode(fileStorage.read(path).decodeToString())
        } catch (e: Exception) {
            Log.e(TAG, "Could not decode ${path.name}; moving it aside (${SafeLog.describe(e)})", SafeLog.error(e))
            reportLoadProblem(path, ReadingListLoadProblem.MovedAside)
            setAside(path, fileStorage.dataStoreFile(corruptName(System.currentTimeMillis())))
            fallback
        }
    }

    /**
     * Moves [path] to [corruptPath]; if that fails, copies its raw bytes there; if that also fails,
     * [path] is blocked so it is never overwritten by a later save in this process.
     */
    private fun setAside(
        path: Path,
        corruptPath: Path,
    ) {
        val moved = runCatching { fileStorage.move(path, corruptPath) }
        if (moved.isSuccess) return
        Log.e(TAG, "Could not move corrupt ${path.name} aside (${SafeLog.describe(moved.exceptionOrNull())})", SafeLog.error(moved.exceptionOrNull()))
        val copied =
            runCatching { fileStorage.writeAtomically(corruptPath, fileStorage.read(path)) }
                .onFailure { Log.e(TAG, "Could not copy corrupt ${path.name} aside (${SafeLog.describe(it)})", SafeLog.error(it)) }
        if (copied.isFailure) {
            blockedPaths.add(path)
            reportLoadProblem(path, ReadingListLoadProblem.Blocked)
        }
    }

    /** Encodes and atomically writes on [Dispatchers.IO]. Returns false (after logging) if the write failed. */
    private suspend fun writeFile(
        path: Path,
        encode: () -> String,
    ): Boolean {
        if (path in blockedPaths) {
            Log.e(TAG, "Refusing to overwrite unreadable ${path.name} that could not be backed up")
            return false
        }
        return try {
            withContext(Dispatchers.IO) {
                fileStorage.writeAtomically(path, encode().encodeToByteArray())
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Could not write ${path.name} (${SafeLog.describe(e)})", SafeLog.error(e))
            false
        }
    }

    private suspend fun persistToDisk(list: List<ReadingListItem>): Boolean = writeFile(filePath) { json.encodeToString(list) }

    private suspend fun persistFoldersToDisk(list: List<BookmarkFolder>): Boolean = writeFile(foldersFilePath) { json.encodeToString(list) }

    /**
     * Writes [list] and, only if the write succeeded, publishes it. Non-cancellable so a finished
     * write always reaches the in-memory state even if the caller was cancelled meanwhile.
     */
    private suspend fun commitItems(list: List<ReadingListItem>): Boolean =
        withContext(NonCancellable) { persistToDisk(list).also { ok -> if (ok) _items.value = list } }

    private suspend fun commitFolders(list: List<BookmarkFolder>): Boolean =
        withContext(NonCancellable) { persistFoldersToDisk(list).also { ok -> if (ok) _folders.value = list } }

    /** Returns true when the item was written to disk. */
    public suspend fun save(item: ReadingListItem): Boolean =
        mutex.withLock {
            val current = _items.value.toMutableList()
            val existingIndex = current.indexOfFirst { it.id == item.id }
            if (existingIndex >= 0) {
                current[existingIndex] = mergeSavedItem(current[existingIndex], item)
            } else {
                current.add(0, item)
            }
            commitItems(current)
        }

    /**
     * Removes the item with [id]. Returns what was removed and where, so [restoreRemoved] can put it
     * back; null when there was no such item or the write failed.
     */
    public suspend fun remove(id: String): RemovedReadingListItem? =
        mutex.withLock {
            val current = _items.value.toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index < 0) return@withLock null
            val removed = current.removeAt(index)
            if (commitItems(current)) RemovedReadingListItem(removed, index) else null
        }

    /**
     * Puts a removed item back unchanged at its old position (clamped to the list size). Does nothing
     * when an item with the same id was saved again meanwhile. If its folder was deleted meanwhile,
     * it goes to the default folder. Returns true when the item is in the list afterwards.
     */
    public suspend fun restoreRemoved(removed: RemovedReadingListItem): Boolean =
        mutex.withLock {
            val current = _items.value.toMutableList()
            if (current.any { it.id == removed.item.id }) return@withLock true
            val folderKnown = _folders.value.any { it.id == removed.item.folderId }
            val item = if (folderKnown) removed.item else removed.item.copy(folderId = DEFAULT_BOOKMARK_FOLDER_ID)
            current.add(removed.index.coerceIn(0, current.size), item)
            commitItems(current)
        }

    public suspend fun markAsRead(
        id: String,
        isRead: Boolean,
    ) {
        mutex.withLock {
            val current = _items.value.toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) {
                current[index] = current[index].copy(isRead = isRead)
                commitItems(current)
            }
        }
    }

    public suspend fun clearAll() {
        mutex.withLock { commitItems(emptyList()) }
    }

    public fun isSaved(id: String): Flow<Boolean> = items.map { list -> list.any { it.id == id } }

    public fun getItem(id: String): ReadingListItem? = _items.value.firstOrNull { it.id == id }

    public suspend fun moveToFolder(
        id: String,
        folderId: String,
    ) {
        mutex.withLock {
            val current = _items.value.toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) {
                current[index] = current[index].copy(folderId = folderId)
                commitItems(current)
            }
        }
    }

    public suspend fun updateNote(
        id: String,
        note: String,
    ) {
        mutex.withLock {
            val current = _items.value.toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) {
                current[index] = current[index].copy(note = note.trim())
                commitItems(current)
            }
        }
    }

    /**
     * Creates a folder, or returns the existing one when the name is already used.
     * Returns null when the new folder could not be written to disk.
     */
    public suspend fun createFolder(
        name: String,
        iconName: String = "folder",
        colorHex: Long = 0xFF6366F1L,
        createdAtTimestamp: Long = 0L,
    ): BookmarkFolder? {
        val trimmed = name.trim().ifEmpty { "New Folder" }
        val slug =
            trimmed
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { "folder" }
        return mutex.withLock {
            val current = _folders.value.toMutableList()
            val existing = current.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
            if (existing != null) return@withLock existing
            var candidateId = slug
            var counter = 2
            while (current.any { it.id == candidateId }) {
                candidateId = "${slug}_$counter"
                counter++
            }
            val folder =
                BookmarkFolder(
                    id = candidateId,
                    name = trimmed,
                    iconName = iconName,
                    colorHex = colorHex,
                    createdAtTimestamp = createdAtTimestamp,
                    isDefault = false,
                )
            current.add(folder)
            if (commitFolders(current)) folder else null
        }
    }

    public suspend fun updateFolder(
        folderId: String,
        name: String,
        iconName: String,
        colorHex: Long,
    ): BookmarkFolder? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        return mutex.withLock {
            val current = _folders.value.toMutableList()
            val index = current.indexOfFirst { it.id == folderId }
            if (index < 0) return@withLock null
            val updated =
                current[index].copy(
                    name = trimmed,
                    iconName = iconName,
                    colorHex = colorHex,
                )
            current[index] = updated
            if (commitFolders(current)) updated else null
        }
    }

    public suspend fun deleteFolder(folderId: String) {
        if (folderId == DEFAULT_BOOKMARK_FOLDER_ID) return
        mutex.withLock {
            withContext(NonCancellable) {
                val currentItems = _items.value
                if (currentItems.any { it.folderId == folderId }) {
                    val reassigned =
                        currentItems.map { item ->
                            if (item.folderId == folderId) item.copy(folderId = DEFAULT_BOOKMARK_FOLDER_ID) else item
                        }
                    // Items first, so no item ever points at a folder that is already gone.
                    if (!commitItems(reassigned)) return@withContext
                }
                val updatedFolders = _folders.value.filterNot { it.id == folderId }
                if (updatedFolders.size != _folders.value.size) commitFolders(updatedFolders)
            }
        }
    }

    /**
     * Merges a backup in one write per file. Throws [IOException] when a write fails.
     *
     * Folders: a backup folder whose id already exists is skipped (the existing one wins); otherwise a
     * backup folder whose name matches an existing one (ignoring case) is skipped and its items are
     * pointed at the existing folder; otherwise it is added with its own id, icon and colour.
     * Items: an existing id is replaced in place but keeps its current read state; new ids are
     * collected in backup order and inserted at the top as one block, so the backup's order is kept.
     * If an id appears more than once inside the backup, the first copy wins and later copies are
     * skipped, whether the id is new or already exists. Items whose folder is unknown fall back to the default folder.
     */
    public suspend fun restore(
        folders: List<BookmarkFolder>,
        items: List<ReadingListItem>,
    ) {
        mutex.withLock {
            withContext(NonCancellable) {
                val mergedFolders = _folders.value.toMutableList()
                val folderIdRemap = mutableMapOf<String, String>()
                for (folder in folders) {
                    val byId = mergedFolders.firstOrNull { it.id == folder.id }
                    val existing = byId ?: mergedFolders.firstOrNull { it.name.equals(folder.name.trim(), ignoreCase = true) }
                    if (existing != null) {
                        folderIdRemap[folder.id] = existing.id
                    } else {
                        mergedFolders.add(folder.copy(isDefault = false))
                    }
                }
                if (mergedFolders.size != _folders.value.size) {
                    if (!commitFolders(mergedFolders)) throw IOException("Could not write bookmark folders")
                }
                if (items.isEmpty()) return@withContext
                val knownFolderIds = mergedFolders.map { it.id }.toSet()
                val mergedItems = _items.value.toMutableList()
                val newItems = mutableListOf<ReadingListItem>()
                val seenIds = mutableSetOf<String>()
                for (raw in items) {
                    if (!seenIds.add(raw.id)) continue
                    val folderId = folderIdRemap[raw.folderId] ?: raw.folderId
                    val item = raw.copy(folderId = if (folderId in knownFolderIds) folderId else DEFAULT_BOOKMARK_FOLDER_ID)
                    val index = mergedItems.indexOfFirst { it.id == item.id }
                    if (index >= 0) {
                        mergedItems[index] = item.copy(isRead = mergedItems[index].isRead)
                    } else {
                        newItems.add(item)
                    }
                }
                mergedItems.addAll(0, newItems)
                if (!commitItems(mergedItems)) throw IOException("Could not write reading list")
            }
        }
    }

    public companion object {
        private const val TAG = "ReadingListRepository"

        public fun defaultBookmarkFolders(): List<BookmarkFolder> =
            listOf(
                BookmarkFolder(
                    id = DEFAULT_BOOKMARK_FOLDER_ID,
                    name = "Quick Saves",
                    iconName = "bolt",
                    colorHex = 0xFF6366F1L,
                    isDefault = true,
                ),
                BookmarkFolder(
                    id = "inspiration",
                    name = "Inspiration",
                    iconName = "sparkles",
                    colorHex = 0xFFEC4899L,
                    isDefault = true,
                ),
                BookmarkFolder(
                    id = "tech_ai",
                    name = "Tech & AI",
                    iconName = "microchip",
                    colorHex = 0xFF10B981L,
                    isDefault = true,
                ),
                BookmarkFolder(
                    id = "threads",
                    name = "Threads & Reads",
                    iconName = "layer_group",
                    colorHex = 0xFFF59E0BL,
                    isDefault = true,
                ),
                BookmarkFolder(
                    id = "career",
                    name = "Career & Ideas",
                    iconName = "briefcase",
                    colorHex = 0xFF0A66C2L,
                    isDefault = true,
                ),
            )
    }
}

/**
 * Re-saving an item (to change its folder or note) must not shrink the copy already stored: the
 * caller may only have a snippet, a title, or no images. Folder and note come from [new]; the
 * saved date and read state stay with [old]. A longer body replaces the old one together with its
 * author and HTML, so the byline always matches the text kept. Only merges when [new] is plausibly
 * the same content (see [isSameContent]); different posts sharing a page-URL id are overwritten (keeping only the read state).
 */
internal fun mergeSavedItem(
    old: ReadingListItem,
    new: ReadingListItem,
): ReadingListItem {
    if (!isSameContent(old, new)) return new.copy(isRead = old.isRead)
    val keepNewBody = new.contentText.length > old.contentText.length
    return if (keepNewBody) {
        new.copy(
            title = new.title.ifBlank { old.title },
            contentHtml = new.contentHtml ?: old.contentHtml,
            authorAvatarUrl = new.authorAvatarUrl ?: old.authorAvatarUrl,
            mediaUrls = new.mediaUrls.ifEmpty { old.mediaUrls },
            savedAtTimestamp = old.savedAtTimestamp,
            isRead = old.isRead,
        )
    } else {
        new.copy(
            title = old.title.ifBlank { new.title },
            authorName = old.authorName,
            authorHandle = old.authorHandle.ifBlank { new.authorHandle },
            authorAvatarUrl = old.authorAvatarUrl ?: new.authorAvatarUrl,
            contentText = old.contentText,
            contentHtml = old.contentHtml ?: new.contentHtml,
            mediaUrls = old.mediaUrls.ifEmpty { new.mediaUrls },
            savedAtTimestamp = old.savedAtTimestamp,
            isRead = old.isRead,
        )
    }
}

private fun normalizeSnippet(text: String): String =
    text
        .trim()
        .removeSuffix("\u2026")
        .removeSuffix("...")
        .replace(Regex("\\s+"), " ")
        .trim()
        .lowercase()

/**
 * True when [new] looks like a re-save of [old]: equal text, one a prefix (snippet) of the other,
 * or [new] carries only a title/blank fallback body. Otherwise they are different posts that
 * merely share an id.
 */
internal fun isSameContent(
    old: ReadingListItem,
    new: ReadingListItem,
): Boolean {
    val newText = normalizeSnippet(new.contentText)
    val oldText = normalizeSnippet(old.contentText)
    return newText.isEmpty() ||
        oldText.isEmpty() ||
        newText == normalizeSnippet(new.title) ||
        newText.startsWith(oldText) ||
        oldText.startsWith(newText)
}
