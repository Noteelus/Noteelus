package com.melanoxy.noteelus.core.platform

import be.stef.rar.RarArchive
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException
import java.nio.channels.FileChannel
import java.nio.channels.NonWritableChannelException
import java.nio.channels.SeekableByteChannel
import java.nio.file.Paths
import java.nio.file.StandardOpenOption

private const val MAX_NATIVE_COMIC_PAGE_BYTES = 64L shl 20 // 64 MiB per page image safety cap
private const val MAX_NATIVE_COMIC_INFO_BYTES = 2L shl 20 // 2 MiB ComicInfo.xml safety cap
private const val MAX_RAR_DICTIONARY_BYTES = 128L shl 20 // 128 MiB RAR5 window safety cap

/**
 * Pure-JVM comic archive decoder shared by Desktop (macOS arm64/x64, Windows x64, Linux x64) and
 * Android (arm64/x86_64):
 * - `.cbr` (RAR15 / RAR20 / RAR4 / RAR5, including solid archives) via `unrar5j`
 * - `.cb7` (7-Zip LZMA / LZMA2 / Deflate / BZip2 / Copy) via Apache Commons Compress + Tukaani XZ
 *
 * Accepts [FileChannel], [SeekableInMemoryByteChannel], or [RandomAccessByteSourceChannel] so
 * encrypted vaults can stream directly from `SealedFileReader` without writing plaintext temp files.
 */
object JvmNativeComicArchiveDriver : NativeComicArchiveDriver {

    override fun supportsFormat(format: ComicFormat): Boolean =
        format == ComicFormat.CBR || format == ComicFormat.CB7

    override suspend fun openPath(path: String, format: ComicFormat): ComicBookSession? =
        withContext(Dispatchers.IO) {
            if (!supportsFormat(format) || path.isBlank()) return@withContext null
            val channel = runCatching {
                FileChannel.open(Paths.get(path), StandardOpenOption.READ)
            }.getOrNull() ?: return@withContext null
            openChannel(channel, format)
        }

    override suspend fun openBytes(bytes: ByteArray, format: ComicFormat): ComicBookSession? =
        withContext(Dispatchers.Default) {
            if (!supportsFormat(format) || bytes.isEmpty()) return@withContext null
            openChannel(SeekableInMemoryByteChannel(bytes), format)
        }

    override suspend fun openSource(
        source: RandomAccessByteSource,
        format: ComicFormat,
    ): ComicBookSession? = withContext(Dispatchers.IO) {
        if (!supportsFormat(format) || source.size <= 0L) return@withContext null
        openChannel(RandomAccessByteSourceChannel(source), format)
    }

    private fun openChannel(
        channel: SeekableByteChannel,
        format: ComicFormat,
    ): ComicBookSession? = when (format) {
        ComicFormat.CBR -> openRarChannel(channel)
        ComicFormat.CB7 -> openSevenZipChannel(channel)
        else -> {
            runCatching { channel.close() }
            null
        }
    }

    private fun openRarChannel(channel: SeekableByteChannel): ComicBookSession? {
        return try {
            val archive = RarArchive.open(channel, null)
            archive.maxDictionarySize = MAX_RAR_DICTIONARY_BYTES
            if (archive.areHeadersLocked()) {
                runCatching { channel.close() }
                return null
            }
            val rawEntries = archive.entries.filter { entry ->
                !entry.isDirectory && !entry.isEncrypted && entry.name != null
            }
            val infoEntry = rawEntries.firstOrNull { isComicInfoXmlEntry(it.name) }
            val metadata = infoEntry?.let { entry ->
                runCatching {
                    val xmlBytes = extractRarEntryBounded(archive, entry, MAX_NATIVE_COMIC_INFO_BYTES)
                    xmlBytes?.let { parseComicInfoXml(it) }
                }.getOrNull()
            }
            val imageEntries = rawEntries
                .filter { isComicImageEntry(it.name) }
                .sortedWith { a, b -> ComicEntryNaturalComparator.compare(a.name, b.name) }
            if (imageEntries.isEmpty()) {
                runCatching { channel.close() }
                return null
            }
            val pages = buildComicPageEntries(imageEntries.map { it.name }, metadata)
            EntryComicBookSession(
                format = ComicFormat.CBR,
                pages = pages,
                metadata = metadata,
                readEntryBytes = { idx ->
                    extractRarEntryBounded(archive, imageEntries[idx], MAX_NATIVE_COMIC_PAGE_BYTES)
                },
                closeArchive = {
                    runCatching { channel.close() }
                },
            )
        } catch (_: Throwable) {
            runCatching { channel.close() }
            null
        }
    }

    private fun extractRarEntryBounded(
        archive: RarArchive,
        entry: RarArchive.Entry,
        maxBytes: Long,
    ): ByteArray? {
        if (entry.unpackedSize > maxBytes) return null
        val initialCap = entry.unpackedSize.coerceIn(1024L, 1L shl 20).toInt()
        val out = BoundedByteArrayOutputStream(maxBytes, initialCap)
        return try {
            archive.extract(entry, out)
            out.toByteArray()
        } catch (_: Throwable) {
            null
        }
    }

    private fun openSevenZipChannel(channel: SeekableByteChannel): ComicBookSession? {
        var sevenZ: SevenZFile? = null
        return try {
            sevenZ = SevenZFile.builder()
                .setSeekableByteChannel(channel)
                .get()
            val allEntries = mutableListOf<SevenZArchiveEntry>()
            for (entry in sevenZ.entries) {
                if (!entry.isDirectory && entry.hasStream() && !entry.name.isNullOrBlank()) {
                    allEntries += entry
                }
            }
            val infoEntry = allEntries.firstOrNull { isComicInfoXmlEntry(it.name) }
            val metadata = infoEntry?.let { entry ->
                runCatching {
                    readSevenZipEntryBounded(sevenZ, entry, MAX_NATIVE_COMIC_INFO_BYTES)
                        ?.let { parseComicInfoXml(it) }
                }.getOrNull()
            }
            val imageEntries = allEntries
                .filter { isComicImageEntry(it.name) }
                .sortedWith { a, b -> ComicEntryNaturalComparator.compare(a.name, b.name) }
            if (imageEntries.isEmpty()) {
                runCatching { sevenZ.close() }
                return null
            }
            val pages = buildComicPageEntries(imageEntries.map { it.name }, metadata)
            val openedSevenZ = sevenZ
            EntryComicBookSession(
                format = ComicFormat.CB7,
                pages = pages,
                metadata = metadata,
                readEntryBytes = { idx ->
                    readSevenZipEntryBounded(openedSevenZ, imageEntries[idx], MAX_NATIVE_COMIC_PAGE_BYTES)
                },
                closeArchive = {
                    runCatching { openedSevenZ.close() }
                },
            )
        } catch (_: Throwable) {
            runCatching { sevenZ?.close() ?: channel.close() }
            null
        }
    }

    private fun readSevenZipEntryBounded(
        sevenZ: SevenZFile,
        entry: SevenZArchiveEntry,
        maxBytes: Long,
    ): ByteArray? {
        if (entry.size > maxBytes) return null
        return sevenZ.getInputStream(entry).use { stream ->
            readInputStreamBounded(stream, maxBytes, entry.size)
        }
    }
}

private fun readInputStreamBounded(
    stream: InputStream,
    maxBytes: Long,
    sizeHint: Long,
): ByteArray? {
    val initialCap = sizeHint.coerceIn(1024L, 1L shl 20).toInt()
    val out = ByteArrayOutputStream(initialCap)
    val buf = ByteArray(16 * 1024)
    var total = 0L
    while (true) {
        val n = stream.read(buf)
        if (n < 0) break
        total += n
        if (total > maxBytes) return null
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

private class BoundedByteArrayOutputStream(
    private val maxBytes: Long,
    initialCapacity: Int,
) : OutputStream() {
    private val delegate = ByteArrayOutputStream(initialCapacity)
    private var written = 0L

    override fun write(b: Int) {
        if (written + 1L > maxBytes) throw IOException("Archive entry exceeds $maxBytes byte safety cap")
        delegate.write(b)
        written++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len <= 0) return
        if (written + len.toLong() > maxBytes) throw IOException("Archive entry exceeds $maxBytes byte safety cap")
        delegate.write(b, off, len)
        written += len
    }

    fun toByteArray(): ByteArray = delegate.toByteArray()
}

/**
 * Adapts a read-only [RandomAccessByteSource] (such as an encrypted `SealedFileReader` or HTTP
 * Range `DriveRangeSource`) to a Java NIO [SeekableByteChannel].
 */
private class RandomAccessByteSourceChannel(
    private val source: RandomAccessByteSource,
) : SeekableByteChannel {
    private var pos: Long = 0L
    private var open: Boolean = true

    override fun isOpen(): Boolean = open

    override fun close() {
        if (open) {
            open = false
            source.close()
        }
    }

    override fun read(dst: ByteBuffer): Int {
        if (!open) throw ClosedChannelException()
        val remaining = dst.remaining()
        if (remaining == 0) return 0
        if (pos >= source.size) return -1
        val toRead = minOf(remaining.toLong(), source.size - pos).toInt()
        if (dst.hasArray()) {
            val n = source.readAt(pos, dst.array(), dst.arrayOffset() + dst.position(), toRead)
            if (n <= 0) return -1
            dst.position(dst.position() + n)
            pos += n
            return n
        }
        val tmp = ByteArray(minOf(toRead, 64 * 1024))
        val n = source.readAt(pos, tmp, 0, tmp.size)
        if (n <= 0) return -1
        dst.put(tmp, 0, n)
        pos += n
        return n
    }

    override fun write(src: ByteBuffer): Int = throw NonWritableChannelException()

    override fun position(): Long {
        if (!open) throw ClosedChannelException()
        return pos
    }

    override fun position(newPosition: Long): SeekableByteChannel {
        if (!open) throw ClosedChannelException()
        require(newPosition >= 0L) { "Negative channel position: $newPosition" }
        pos = newPosition
        return this
    }

    override fun size(): Long {
        if (!open) throw ClosedChannelException()
        return source.size
    }

    override fun truncate(size: Long): SeekableByteChannel = throw NonWritableChannelException()
}
