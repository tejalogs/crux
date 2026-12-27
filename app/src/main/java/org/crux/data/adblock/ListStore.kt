package org.crux.data.adblock

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The lists as last fetched, what is known about each, and the engine built from them, in the app's
 * private storage. The texts are kept beside the built engine, because an update of the app or a
 * damaged file means building again, which must not need the network.
 */
internal class ListStore(
    private val directory: File,
    private val notes: SharedPreferences,
) {
    fun file(list: BrowserList): File = File(directory, "${list.id}.txt")

    fun has(list: BrowserList): Boolean = file(list).isFile

    /** Where a list is written while it arrives. */
    fun arriving(list: BrowserList): File {
        directory.mkdirs()
        return File(directory, "${list.id}.part")
    }

    /** The publisher's mark for the saved text, to ask whether it changed. None without the text. */
    fun etag(list: BrowserList): String? = notes.getString(ETAG + list.id, null)?.takeIf { has(list) }

    /** When the saved text was last known to be the publisher's current one; 0 for never. */
    fun confirmedAtMs(list: BrowserList): Long = if (has(list)) notes.getLong(CONFIRMED + list.id, 0L) else 0L

    fun failedAtMs(list: BrowserList): Long = notes.getLong(FAILED + list.id, 0L)

    /**
     * Puts the text that just arrived in place of the old one. The mark is noted after the text: if
     * the app ends in between, the old mark only means one more download, never an old text taken
     * for the new one.
     */
    fun keep(
        list: BrowserList,
        etag: String?,
        nowMs: Long,
    ) {
        Files.move(
            arriving(list).toPath(),
            file(list).toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
        notes.edit {
            if (etag != null) putString(ETAG + list.id, etag) else remove(ETAG + list.id)
        }
        confirm(list, nowMs)
    }

    fun confirm(
        list: BrowserList,
        nowMs: Long,
    ) = notes.edit {
        putLong(CONFIRMED + list.id, nowMs)
        remove(FAILED + list.id)
    }

    fun markFailed(
        list: BrowserList,
        nowMs: Long,
    ) = notes.edit { putLong(FAILED + list.id, nowMs) }

    /** The engine built for [key], whether or not it is there. */
    fun savedEngine(key: String): File = File(directory, "$ENGINE$key.dat")

    /** Deletes every saved engine but the one for [key]: they are large, and only one is of use. */
    fun deleteEnginesBut(key: String) {
        directory
            .listFiles { file -> file.name.startsWith(ENGINE) && file != savedEngine(key) }
            ?.forEach { it.delete() }
    }

    /**
     * Notes that work on the engine for [key] begins, and says how often in a row it began without
     * ending. Written to disk at once: if the native code ever took the app down, this is the only
     * trace of it, and without it every start would end the same way.
     */
    fun begin(key: String): Int {
        val before = if (notes.getString(BEGAN_KEY, null) == key) notes.getInt(BEGAN_COUNT, 0) else 0
        notes.edit(commit = true) {
            putString(BEGAN_KEY, key)
            putInt(BEGAN_COUNT, before + 1)
        }
        return before
    }

    fun end() = notes.edit { remove(BEGAN_KEY).remove(BEGAN_COUNT) }

    private companion object {
        const val ENGINE = "engine-"
        const val ETAG = "etag_"
        const val CONFIRMED = "confirmed_at_"
        const val FAILED = "failed_at_"
        const val BEGAN_KEY = "began_key"
        const val BEGAN_COUNT = "began_count"
    }
}

/**
 * Names a built engine by all it was made from: the engine's version, the app's, and the text of
 * every list. The engine itself accepts any file of its own format, so without this an engine made
 * from yesterday's lists, or by an older app, would pass for today's.
 */
internal fun engineKey(
    engineVersion: String,
    appVersion: Int,
    lists: List<Pair<BrowserList, File>>,
): String {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update("$engineVersion $appVersion".encodeToByteArray())
    val buffer = ByteArray(BUFFER_BYTES)
    for ((list, file) in lists.sortedBy { it.first.id }) {
        digest.update("\n${list.id} ${list.trusted} ${file.length()}\n".encodeToByteArray())
        file.inputStream().use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
    }
    return digest.digest().take(KEY_BYTES).joinToString("") { "%02x".format(it) }
}

private const val BUFFER_BYTES = 64 * 1024

/** Half a SHA-256 is plenty to tell lists apart, and keeps the file name short. */
private const val KEY_BYTES = 16
