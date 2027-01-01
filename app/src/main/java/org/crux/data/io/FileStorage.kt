package org.crux.data.io

import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

internal interface FileStorage {
    fun dataStoreFile(fileName: String): Path

    fun exists(path: Path): Boolean

    fun createDirectories(path: Path)

    fun write(
        path: Path,
        bytes: ByteArray,
    )

    /** Writes to `<path>.tmp` and then atomically moves it onto [path], so a cut-off write never truncates [path]. */
    fun writeAtomically(
        path: Path,
        bytes: ByteArray,
    )

    /** Moves [from] to [to], replacing [to] if it exists. */
    fun move(
        from: Path,
        to: Path,
    )

    fun read(path: Path): ByteArray

    fun delete(path: Path)

    fun list(path: Path): List<Path>
}

/** Makes the folder before it writes: on a new install nothing else may have made it yet, and the save would fail. */
internal open class OkioFileStorage(
    val fileSystem: FileSystem,
    private val root: Path,
) : FileStorage {
    override fun dataStoreFile(fileName: String): Path = root.resolve(fileName)

    override fun exists(path: Path): Boolean = fileSystem.exists(path)

    override fun createDirectories(path: Path) {
        fileSystem.createDirectories(path)
    }

    override fun write(
        path: Path,
        bytes: ByteArray,
    ) {
        path.parent?.let(::createDirectories)
        fileSystem.write(path) {
            write(bytes)
        }
    }

    override fun writeAtomically(
        path: Path,
        bytes: ByteArray,
    ) {
        val tmp = tempPathFor(path)
        path.parent?.let(::createDirectories)
        fileSystem.write(tmp) {
            write(bytes)
        }
        fileSystem.atomicMove(tmp, path)
    }

    override fun move(
        from: Path,
        to: Path,
    ) {
        fileSystem.atomicMove(from, to)
    }

    override fun read(path: Path): ByteArray =
        fileSystem.read(path) {
            readByteArray()
        }

    override fun delete(path: Path) {
        fileSystem.delete(path)
    }

    override fun list(path: Path): List<Path> = fileSystem.list(path)
}

internal class InMemoryFileStorage(
    private val root: Path = "/crux".toPath(),
) : FileStorage {
    private val directories = mutableSetOf<Path>()
    private val files = mutableMapOf<Path, ByteArray>()

    override fun dataStoreFile(fileName: String): Path = root.resolve(fileName)

    override fun exists(path: Path): Boolean = path in files || path in directories

    override fun createDirectories(path: Path) {
        generateSequence(path) { it.parent }
            .forEach { directories += it }
    }

    override fun write(
        path: Path,
        bytes: ByteArray,
    ) {
        path.parent?.let(::createDirectories)
        files[path] = bytes.copyOf()
    }

    override fun writeAtomically(
        path: Path,
        bytes: ByteArray,
    ) {
        write(path, bytes)
    }

    override fun move(
        from: Path,
        to: Path,
    ) {
        files[to] = checkNotNull(files.remove(from)) { "File not found: $from" }
    }

    override fun read(path: Path): ByteArray =
        checkNotNull(files[path]) { "File not found: $path" }
            .copyOf()

    override fun delete(path: Path) {
        files -= path
        directories -= path
    }

    override fun list(path: Path): List<Path> =
        (files.keys.asSequence() + directories.asSequence())
            .filter { it.parent == path }
            .distinct()
            .toList()
            .sorted()
}

internal fun tempPathFor(path: Path): Path = path.parent?.resolve("${path.name}.tmp") ?: "${path.name}.tmp".toPath()
