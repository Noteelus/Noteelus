package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.randomUUID
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.sink
import okio.source
import java.awt.Desktop
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import kotlin.io.path.isDirectory
import kotlin.io.path.isHidden
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.streams.asSequence
import kotlin.time.Clock

private const val MAX_EXTERNAL_SCAN_DEPTH = 12

class DesktopComicExternalFolderAccess : ComicExternalFolderAccess {
    override val isSupported: Boolean = true

    override suspend fun pickFolder(): ComicExternalSource? {
        val picked = runCatching { FileKit.pickDirectory() }.getOrNull() ?: return null
        val rawPath = picked.path?.takeIf { it.isNotBlank() } ?: return null
        val canonical = runCatching { File(rawPath).canonicalPath }.getOrDefault(rawPath)
        val dir = File(canonical)
        val display = dir.name.takeIf { it.isNotBlank() } ?: canonical
        return ComicExternalSource(
            id = externalComicSourceId(canonical),
            displayName = display,
            path = canonical,
            addedAtMillis = Clock.System.now().toEpochMilliseconds(),
        )
    }

    override suspend fun probeAccessible(source: ComicExternalSource): Boolean = withContext(Dispatchers.IO) {
        val path = runCatching { Paths.get(source.path) }.getOrNull() ?: return@withContext false
        Files.isDirectory(path) && Files.isReadable(path)
    }

    override suspend fun scanFolder(
        source: ComicExternalSource,
    ): ComicExternalScanResult = withContext(Dispatchers.IO) {
        val rootPath: Path = runCatching { Paths.get(source.path).toRealPath() }.getOrNull()
            ?: return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        if (!rootPath.isDirectory() || !Files.isReadable(rootPath)) {
            return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        }
        val entries = mutableListOf<ComicExternalFileEntry>()
        val macAddedScratch = ByteArray(32)
        val ok = runCatching {
            Files.walk(rootPath, MAX_EXTERNAL_SCAN_DEPTH).use { stream ->
                for (candidate in stream.asSequence()) {
                    if (candidate == rootPath) continue
                    val rel = runCatching { rootPath.relativize(candidate) }.getOrNull() ?: continue
                    // Skip hidden files or files inside hidden directories (e.g. .Trash, .DS_Store, .git)
                    if (rel.any { part -> part.name.startsWith('.') }) continue
                    if (runCatching { candidate.isHidden() }.getOrDefault(false)) continue
                    if (!candidate.isRegularFile()) continue
                    val format = ComicFormat.fromFileName(candidate.name) ?: continue
                    val attrs = runCatching { Files.readAttributes(candidate, java.nio.file.attribute.BasicFileAttributes::class.java) }.getOrNull()
                    val lastModifiedMillis = attrs?.lastModifiedTime()?.toMillis() ?: 0L
                    val macAddedMillis = MacAddedTimeReader.readAddedAtMillis(candidate.toString(), macAddedScratch)
                    val creationMillis = attrs?.creationTime()?.toMillis()?.takeIf { it > 0L } ?: 0L
                    val addedAtMillis = if (macAddedMillis > 0L) macAddedMillis else maxOf(creationMillis, lastModifiedMillis)
                    val relStr = rel.toString().replace('\\', '/')
                    entries += ComicExternalFileEntry(
                        sourceId = source.id,
                        relativePath = relStr,
                        uriOrPath = candidate.toString(),
                        fileName = candidate.name,
                        format = format,
                        sizeBytes = attrs?.size(),
                        lastModifiedMillis = lastModifiedMillis,
                        addedAtMillis = addedAtMillis,
                    )
                }
            }
            true
        }.getOrDefault(false)
        if (!ok) {
            return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        }
        entries.sortWith { a, b -> ComicEntryNaturalComparator.compare(a.relativePath, b.relativePath) }
        ComicExternalScanResult(
            entries = entries,
            isAccessible = true,
            resolvedDisplayName = rootPath.name.takeIf { it.isNotBlank() } ?: source.displayName,
        )
    }

    override suspend fun openRandomAccess(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        val path = runCatching { Paths.get(entry.uriOrPath) }.getOrNull() ?: return@withContext null
        val channel = runCatching { FileChannel.open(path, StandardOpenOption.READ) }.getOrNull() ?: return@withContext null
        runCatching { DesktopFileChannelByteSource(channel) }
            .onFailure { runCatching { channel.close() } }
            .getOrNull()
    }

    override suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession? = opener.open(entry.uriOrPath, entry.fileName)

    override suspend fun infoOf(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookInfo? = opener.infoOf(entry.uriOrPath, entry.fileName)

    override suspend fun renderCover(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
        maxWidthPx: Int,
    ): ComicPageImage? = opener.renderCover(entry.uriOrPath, maxWidthPx, entry.fileName)

    override fun formatDisplayPath(source: ComicExternalSource): String {
        val home = System.getProperty("user.home")?.trimEnd('/', '\\')
        if (!home.isNullOrBlank() && source.path.startsWith(home)) {
            val rest = source.path.removePrefix(home)
            return if (rest.isEmpty()) "~" else "~$rest"
        }
        return source.path
    }

    override suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = withContext(Dispatchers.IO) {
        val rootPath = runCatching { Paths.get(source.path).toRealPath() }.getOrNull() ?: return@withContext null
        val indexPath = rootPath.resolve(PORTABLE_COMIC_CACHE_DIR).resolve(PORTABLE_COMIC_INDEX_FILE)
        if (!indexPath.isRegularFile() || !Files.isReadable(indexPath)) return@withContext null
        val size = runCatching { Files.size(indexPath) }.getOrNull() ?: return@withContext null
        if (size <= 0L || size > MAX_PORTABLE_INDEX_BYTES) return@withContext null
        runCatching { Files.readAllBytes(indexPath) }.getOrNull()
    }

    override suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (bytes.size.toLong() > MAX_PORTABLE_INDEX_BYTES) return@withContext false
        val rootPath = runCatching { Paths.get(source.path).toRealPath() }.getOrNull() ?: return@withContext false
        val cacheDir = rootPath.resolve(PORTABLE_COMIC_CACHE_DIR)
        val partPath = cacheDir.resolve("$PORTABLE_COMIC_INDEX_FILE.$randomUUID.part")
        val targetPath = cacheDir.resolve(PORTABLE_COMIC_INDEX_FILE)
        runCatching {
            Files.createDirectories(cacheDir)
            Files.write(partPath, bytes)
            moveIntoPlace(partPath, targetPath)
            true
        }.onFailure {
            runCatching { Files.deleteIfExists(partPath) }
        }.getOrDefault(false)
    }

    override suspend fun streamPortableCovers(
        source: ComicExternalSource,
        shouldDecode: (key: String) -> Boolean,
        onCover: suspend (key: String, jpegBytes: ByteArray) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val rootPath = runCatching { Paths.get(source.path).toRealPath() }.getOrNull() ?: return@withContext 0
        val coversPath = rootPath.resolve(PORTABLE_COMIC_CACHE_DIR).resolve(PORTABLE_COMIC_COVERS_FILE)
        if (!coversPath.isRegularFile() || !Files.isReadable(coversPath)) return@withContext 0
        runCatching {
            Files.newInputStream(coversPath).source().buffer().use { buffered ->
                readPortableCoversStream(buffered, shouldDecode, onCover)
            }
        }.getOrDefault(0)
    }

    override suspend fun writePortableCovers(
        source: ComicExternalSource,
        keys: List<String>,
        readCoverBytes: suspend (key: String) -> ByteArray?,
    ): Boolean = withContext(Dispatchers.IO) {
        val rootPath = runCatching { Paths.get(source.path).toRealPath() }.getOrNull() ?: return@withContext false
        val cacheDir = rootPath.resolve(PORTABLE_COMIC_CACHE_DIR)
        val partPath = cacheDir.resolve("$PORTABLE_COMIC_COVERS_FILE.$randomUUID.part")
        val targetPath = cacheDir.resolve(PORTABLE_COMIC_COVERS_FILE)
        runCatching {
            Files.createDirectories(cacheDir)
            Files.newOutputStream(partPath).sink().buffer().use { buffered ->
                writePortableCoversStream(buffered, keys, readCoverBytes)
            }
            moveIntoPlace(partPath, targetPath)
            true
        }.onFailure {
            runCatching { Files.deleteIfExists(partPath) }
        }.getOrDefault(false)
    }

    override val canDeleteFiles: Boolean = true

    override suspend fun deleteFile(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): Boolean = withContext(Dispatchers.IO) {
        val rootPath = runCatching { Paths.get(source.path).toRealPath() }.getOrNull() ?: return@withContext false
        val targetPath = runCatching { Paths.get(entry.uriOrPath).toRealPath() }.getOrNull() ?: return@withContext false
        if (!targetPath.startsWith(rootPath) || targetPath == rootPath || !targetPath.isRegularFile()) {
            return@withContext false
        }
        val movedToTrash = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH)) {
                Desktop.getDesktop().moveToTrash(targetPath.toFile())
            } else {
                false
            }
        }.getOrDefault(false)
        if (!movedToTrash && Files.exists(targetPath)) {
            runCatching { Files.deleteIfExists(targetPath) }.getOrDefault(false)
        }
        if (Files.exists(targetPath)) return@withContext false
        pruneEmptyAncestors(targetPath.parent, rootPath)
        true
    }

    private fun pruneEmptyAncestors(startDir: Path?, rootPath: Path) {
        var cur = startDir
        while (cur != null && cur != rootPath && cur.startsWith(rootPath)) {
            val children = runCatching {
                Files.list(cur).use { stream -> stream.toList() }
            }.getOrNull() ?: break
            if (children.all { it.name == ".DS_Store" && it.isRegularFile() }) {
                runCatching {
                    for (child in children) {
                        Files.deleteIfExists(child)
                    }
                    Files.deleteIfExists(cur)
                }.onFailure { break }
                cur = cur.parent
            } else {
                break
            }
        }
    }
}

private object MacAddedTimeReader {
    private const val ATTR_BIT_MAP_COUNT: Short = 5
    private const val ATTR_CMN_ADDEDTIME: Int = 0x10000000
    private const val MIN_VALID_EPOCH_SECONDS: Long = 946_684_800L // 2000-01-01T00:00:00Z

    private interface LibSystem : Library {
        fun getattrlist(
            path: ByteArray,
            attrList: ByteArray,
            attrBuf: ByteArray,
            attrBufSize: NativeLong,
            options: NativeLong,
        ): Int
    }

    private val isMacOs: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
    private val lib: LibSystem? by lazy {
        if (!isMacOs) return@lazy null
        runCatching { Native.load("System", LibSystem::class.java) }.getOrNull()
    }
    private val attrListBytes: ByteArray = ByteBuffer.allocate(24)
        .order(ByteOrder.nativeOrder())
        .putShort(ATTR_BIT_MAP_COUNT)
        .putShort(0)
        .putInt(ATTR_CMN_ADDEDTIME)
        .putInt(0)
        .putInt(0)
        .putInt(0)
        .putInt(0)
        .array()
    private val zeroOptions: NativeLong = NativeLong(0L)
    private val bufSize: NativeLong = NativeLong(32L)

    fun readAddedAtMillis(path: String, scratchBuf: ByteArray): Long {
        val system = lib ?: return 0L
        val utf8 = path.encodeToByteArray()
        val cstr = ByteArray(utf8.size + 1)
        utf8.copyInto(cstr)
        val rc = runCatching {
            system.getattrlist(cstr, attrListBytes, scratchBuf, bufSize, zeroOptions)
        }.getOrDefault(-1)
        if (rc != 0) return 0L
        val bb = ByteBuffer.wrap(scratchBuf).order(ByteOrder.nativeOrder())
        val len = bb.int
        if (len < 20) return 0L
        val tvSec = bb.long
        val tvNsec = bb.long
        if (tvSec < MIN_VALID_EPOCH_SECONDS) return 0L
        return tvSec * 1_000L + (tvNsec.coerceIn(0L, 999_999_999L) / 1_000_000L)
    }
}

private class DesktopFileChannelByteSource(
    private val channel: FileChannel,
) : RandomAccessByteSource {
    override val size: Long = channel.size()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0 || position < 0L || position >= size) return 0
        val bb = ByteBuffer.wrap(buffer, offset, length)
        val n = channel.read(bb, position)
        return if (n < 0) 0 else n
    }

    override fun close() {
        runCatching { channel.close() }
    }
}
