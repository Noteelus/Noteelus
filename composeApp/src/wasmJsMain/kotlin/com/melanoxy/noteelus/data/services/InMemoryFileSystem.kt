package com.melanoxy.noteelus.data.services

import okio.Buffer
import okio.FileHandle
import okio.FileMetadata
import okio.FileNotFoundException
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import okio.Source
import okio.Timeout
import kotlin.time.Clock

/**
 * Pure-RAM Okio [FileSystem] for Noteelus Web so zero files ever touch the disk of a shared PC.
 * Supports atomic moves, random-access reads/writes, timestamps, and instant full wipe on sign-out.
 */
class InMemoryFileSystem : FileSystem() {

    private sealed interface Node {
        var lastModifiedMillis: Long

        class Directory(override var lastModifiedMillis: Long) : Node

        class RegularFile(
            var bytes: ByteArray,
            override var lastModifiedMillis: Long,
        ) : Node
    }

    private val nodes = linkedMapOf<Path, Node>(
        "/".toPath() to Node.Directory(nowMillis()),
    )

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    private fun normalize(path: Path): Path {
        val raw = path.toString()
        val rooted = if (raw.startsWith("/")) path else "/$raw".toPath()
        return rooted.normalized()
    }

    fun clearAll() {
        nodes.values.forEach { node ->
            if (node is Node.RegularFile) node.bytes.fill(0)
        }
        nodes.clear()
        nodes["/".toPath()] = Node.Directory(nowMillis())
    }

    fun readBytesOrNull(path: Path): ByteArray? =
        (nodes[normalize(path)] as? Node.RegularFile)?.bytes?.copyOf()

    fun totalFileBytes(): Long =
        nodes.values.sumOf { (it as? Node.RegularFile)?.bytes?.size?.toLong() ?: 0L }

    override fun canonicalize(path: Path): Path {
        val normalized = normalize(path)
        if (normalized !in nodes) throw FileNotFoundException("no such file: $path")
        return normalized
    }

    override fun metadataOrNull(path: Path): FileMetadata? {
        val normalized = normalize(path)
        val node = nodes[normalized] ?: return null
        return when (node) {
            is Node.Directory -> FileMetadata(
                isRegularFile = false,
                isDirectory = true,
                symlinkTarget = null,
                size = null,
                createdAtMillis = node.lastModifiedMillis,
                lastModifiedAtMillis = node.lastModifiedMillis,
                lastAccessedAtMillis = node.lastModifiedMillis,
            )
            is Node.RegularFile -> FileMetadata(
                isRegularFile = true,
                isDirectory = false,
                symlinkTarget = null,
                size = node.bytes.size.toLong(),
                createdAtMillis = node.lastModifiedMillis,
                lastModifiedAtMillis = node.lastModifiedMillis,
                lastAccessedAtMillis = node.lastModifiedMillis,
            )
        }
    }

    override fun list(dir: Path): List<Path> =
        listOrNull(dir) ?: throw FileNotFoundException("no such directory: $dir")

    override fun listOrNull(dir: Path): List<Path>? {
        val normalized = normalize(dir)
        val node = nodes[normalized]
        if (node !is Node.Directory) return null
        return nodes.keys
            .filter { it != normalized && it.parent == normalized }
            .sorted()
    }

    override fun openReadOnly(file: Path): FileHandle {
        val normalized = normalize(file)
        val node = nodes[normalized] as? Node.RegularFile
            ?: throw FileNotFoundException("no such file: $file")
        return InMemoryFileHandle(readWrite = false, node = node)
    }

    override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
        val normalized = normalize(file)
        val existing = nodes[normalized]
        if (mustCreate && existing != null) throw IOException("file already exists: $file")
        if (mustExist && existing == null) throw FileNotFoundException("no such file: $file")
        if (existing is Node.Directory) throw IOException("is a directory: $file")
        val node = (existing as? Node.RegularFile) ?: run {
            ensureParentDirectoryExists(normalized)
            Node.RegularFile(ByteArray(0), nowMillis()).also { nodes[normalized] = it }
        }
        return InMemoryFileHandle(readWrite = true, node = node)
    }

    override fun source(file: Path): Source {
        val normalized = normalize(file)
        val node = nodes[normalized] as? Node.RegularFile
            ?: throw FileNotFoundException("no such file: $file")
        return Buffer().write(node.bytes)
    }

    override fun sink(file: Path, mustCreate: Boolean): Sink {
        val normalized = normalize(file)
        val existing = nodes[normalized]
        if (mustCreate && existing != null) throw IOException("file already exists: $file")
        if (existing is Node.Directory) throw IOException("is a directory: $file")
        ensureParentDirectoryExists(normalized)
        val node = Node.RegularFile(ByteArray(0), nowMillis())
        nodes[normalized] = node
        return InMemorySink(node, initial = null)
    }

    override fun appendingSink(file: Path, mustExist: Boolean): Sink {
        val normalized = normalize(file)
        val existing = nodes[normalized]
        if (mustExist && existing == null) throw FileNotFoundException("no such file: $file")
        if (existing is Node.Directory) throw IOException("is a directory: $file")
        val node = (existing as? Node.RegularFile) ?: run {
            ensureParentDirectoryExists(normalized)
            Node.RegularFile(ByteArray(0), nowMillis()).also { nodes[normalized] = it }
        }
        return InMemorySink(node, initial = node.bytes)
    }

    override fun createDirectory(dir: Path, mustCreate: Boolean) {
        val normalized = normalize(dir)
        val existing = nodes[normalized]
        if (existing != null) {
            if (mustCreate || existing !is Node.Directory) {
                throw IOException("cannot create directory: $dir")
            }
            return
        }
        val parent = normalized.parent
        if (parent != null && nodes[parent] !is Node.Directory) {
            throw IOException("parent directory does not exist: $parent")
        }
        nodes[normalized] = Node.Directory(nowMillis())
    }

    override fun atomicMove(source: Path, target: Path) {
        val normSrc = normalize(source)
        val normDst = normalize(target)
        val srcNode = nodes[normSrc] ?: throw FileNotFoundException("no such file: $source")
        if (normSrc == normDst) return
        ensureParentDirectoryExists(normDst)
        if (srcNode is Node.Directory) {
            val prefix = "$normSrc/"
            val toMove = nodes.entries
                .filter { it.key == normSrc || it.key.toString().startsWith(prefix) }
                .toList()
            toMove.forEach { nodes.remove(it.key) }
            toMove.forEach { (oldPath, node) ->
                val suffix = oldPath.toString().removePrefix(normSrc.toString())
                nodes[normalize("$normDst$suffix".toPath())] = node
            }
        } else {
            val oldTarget = nodes.remove(normDst)
            if (oldTarget is Node.RegularFile) oldTarget.bytes.fill(0)
            nodes.remove(normSrc)
            nodes[normDst] = srcNode
        }
    }

    override fun delete(path: Path, mustExist: Boolean) {
        val normalized = normalize(path)
        val existing = nodes[normalized]
        if (existing == null) {
            if (mustExist) throw FileNotFoundException("no such file: $path")
            return
        }
        if (existing is Node.Directory) {
            val hasChildren = nodes.keys.any { it != normalized && it.parent == normalized }
            if (hasChildren) throw IOException("directory not empty: $path")
        } else if (existing is Node.RegularFile) {
            existing.bytes.fill(0)
        }
        nodes.remove(normalized)
    }

    override fun createSymlink(source: Path, target: Path) {
        throw IOException("symlinks are not supported in InMemoryFileSystem")
    }

    private fun ensureParentDirectoryExists(path: Path) {
        val parent = path.parent ?: return
        if (nodes[parent] is Node.Directory) return
        // Auto-create parents for convenience in virtual web storage
        val chain = mutableListOf<Path>()
        var cur: Path? = parent
        while (cur != null && cur !in nodes) {
            chain += cur
            cur = cur.parent
        }
        val ts = nowMillis()
        chain.asReversed().forEach { nodes[it] = Node.Directory(ts) }
    }

    private inner class InMemorySink(
        private val node: Node.RegularFile,
        initial: ByteArray?,
    ) : Sink {
        private val buffer = Buffer().apply {
            if (initial != null && initial.isNotEmpty()) write(initial)
        }
        private var closed = false

        override fun write(source: Buffer, byteCount: Long) {
            check(!closed) { "closed" }
            buffer.write(source, byteCount)
            flush()
        }

        override fun flush() {
            node.bytes = buffer.snapshot().toByteArray()
            node.lastModifiedMillis = nowMillis()
        }

        override fun timeout(): Timeout = Timeout.NONE

        override fun close() {
            if (closed) return
            closed = true
            flush()
            buffer.clear()
        }
    }

    private inner class InMemoryFileHandle(
        readWrite: Boolean,
        private val node: Node.RegularFile,
    ) : FileHandle(readWrite) {
        override fun protectedRead(
            fileOffset: Long,
            array: ByteArray,
            arrayOffset: Int,
            byteCount: Int,
        ): Int {
            val data = node.bytes
            if (fileOffset >= data.size) return -1
            val toCopy = minOf(byteCount.toLong(), data.size.toLong() - fileOffset).toInt()
            data.copyInto(array, arrayOffset, fileOffset.toInt(), fileOffset.toInt() + toCopy)
            return toCopy
        }

        override fun protectedWrite(
            fileOffset: Long,
            array: ByteArray,
            arrayOffset: Int,
            byteCount: Int,
        ) {
            val end = (fileOffset + byteCount).toInt()
            if (end > node.bytes.size) {
                node.bytes = node.bytes.copyOf(end)
            }
            array.copyInto(node.bytes, fileOffset.toInt(), arrayOffset, arrayOffset + byteCount)
            node.lastModifiedMillis = nowMillis()
        }

        override fun protectedFlush() {}

        override fun protectedResize(size: Long) {
            node.bytes = node.bytes.copyOf(size.toInt())
            node.lastModifiedMillis = nowMillis()
        }

        override fun protectedSize(): Long = node.bytes.size.toLong()

        override fun protectedClose() {}
    }
}
