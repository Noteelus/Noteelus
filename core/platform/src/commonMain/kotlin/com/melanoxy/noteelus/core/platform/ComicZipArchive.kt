package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.ByteSink
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource

private const val COMIC_ZIP_MAX_ENTRIES = 10_000
private const val COMIC_ZIP_MAX_PAGE_BYTES = 64L shl 20 // 64 MiB per page image
private const val COMIC_ZIP_MAX_DIRECTORY_BYTES = 32L shl 20
private const val COMIC_ZIP_EOCD_SIG = 0x06054b50
private const val COMIC_ZIP64_LOCATOR_SIG = 0x07064b50
private const val COMIC_ZIP64_EOCD_SIG = 0x06064b50
private const val COMIC_ZIP_CD_SIG = 0x02014b50
private const val COMIC_ZIP_LOCAL_SIG = 0x04034b50
private const val COMIC_ZIP_EOCD_SIZE = 22
private const val COMIC_ZIP_CD_HEADER_SIZE = 46
private const val COMIC_ZIP_LOCAL_HEADER_SIZE = 30
private const val COMIC_ZIP_METHOD_STORED = 0
private const val COMIC_ZIP_METHOD_DEFLATED = 8
private const val COMIC_ZIP_FLAG_ENCRYPTED = 0x0001 or 0x0040
private const val COMIC_ZIP_FLAG_UTF8 = 0x0800
private const val COMIC_ZIP_CHUNK = 64 * 1024
private const val COMIC_ZIP_FIRST_BUF = 64 * 1024
private const val COMIC_ZIP_MAX_INFLATE_RATIO = 1032L

/**
 * Random-access comic book ZIP/CBZ reader backed by [RandomAccessByteSource].
 *
 * Unlike [ZipArchive] (which strictly validates Noteelus's own export format), real-world comic
 * `.cbz` archives routinely use ZIP64 extra fields, Windows backslash separators, non-standard
 * extra fields, archive comments, or trailing padding. This reader handles those safely while
 * enforcing strict zip-bomb and path-traversal guards, reading ONLY the central directory on open
 * so remote HTTP-Range sources (`DriveRangeSource`) and sealed encrypted vaults stay fast.
 */
class ComicZipArchive private constructor(
    private val source: RandomAccessByteSource,
    val entries: List<Entry>,
) : AutoCloseable {

    override fun close() = source.close()

    class Entry internal constructor(
        private val source: RandomAccessByteSource,
        val path: String,
        val size: Long,
        private val compressedSize: Long,
        private val method: Int,
        private val localHeaderOffset: Long,
    ) {
        fun readBytes(maxBytes: Long = COMIC_ZIP_MAX_PAGE_BYTES): ByteArray {
            if (size < 0L || size > maxBytes) {
                throw IllegalArgumentException("Comic entry '$path' exceeds max size ($size > $maxBytes)")
            }
            if (size == 0L) return ByteArray(0)
            val local = ByteArray(COMIC_ZIP_LOCAL_HEADER_SIZE)
            readFully(source, localHeaderOffset, local)
            if (local.i32(0) != COMIC_ZIP_LOCAL_SIG) {
                throw IllegalStateException("Corrupt local header for '$path'")
            }
            val localNameLen = local.u16(26)
            val localExtraLen = local.u16(28)
            val dataStart = localHeaderOffset + COMIC_ZIP_LOCAL_HEADER_SIZE + localNameLen + localExtraLen
            if (dataStart < 0L || dataStart + compressedSize > source.size) {
                throw IllegalStateException("Entry '$path' extends past end of archive")
            }

            val total = size.toInt()
            var out = ByteArray(minOf(total, COMIC_ZIP_FIRST_BUF))
            var written = 0
            val sink = ByteSink { buf, off, len ->
                if (written + len > total) {
                    throw IllegalStateException("Comic entry '$path' expanded past declared size")
                }
                if (written + len > out.size) {
                    out = out.copyOf(minOf(total, maxOf(written + len, out.size * 2)))
                }
                buf.copyInto(out, written, off, off + len)
                written += len
            }

            when (method) {
                COMIC_ZIP_METHOD_STORED -> {
                    val buf = ByteArray(minOf(COMIC_ZIP_CHUNK.toLong(), size).toInt())
                    var at = 0L
                    while (at < size) {
                        val take = minOf(buf.size.toLong(), size - at).toInt()
                        val n = source.readAt(dataStart + at, buf, 0, take)
                        if (n <= 0) throw IllegalStateException("Truncated stored entry '$path'")
                        sink.write(buf, 0, n)
                        at += n
                    }
                }
                COMIC_ZIP_METHOD_DEFLATED -> {
                    if (compressedSize > 0L && size > compressedSize * COMIC_ZIP_MAX_INFLATE_RATIO) {
                        throw IllegalStateException("Suspicious compression ratio on '$path'")
                    }
                    val made = inflate(source, dataStart, dataStart + compressedSize, size, sink)
                    if (made != size) {
                        throw IllegalStateException("Truncated deflated entry '$path' ($made != $size)")
                    }
                }
                else -> throw UnsupportedOperationException("Unsupported ZIP compression method $method for '$path'")
            }
            return if (written == out.size) out else out.copyOf(written)
        }
    }

    companion object {
        fun open(source: RandomAccessByteSource): ComicZipArchive {
            try {
                val eocdPos = findEocd(source)
                val eocd = ByteArray(COMIC_ZIP_EOCD_SIZE)
                readFully(source, eocdPos, eocd)

                var totalEntries = eocd.u16(10).toLong()
                var cdSize = eocd.u32(12)
                var cdOffset = eocd.u32(16)

                // Check ZIP64 locator immediately preceding EOCD when sentinel values are present
                val needsZip64 = totalEntries == 0xFFFFL || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL
                if (needsZip64 && eocdPos >= 20L) {
                    val locator = ByteArray(20)
                    readFully(source, eocdPos - 20L, locator)
                    if (locator.i32(0) == COMIC_ZIP64_LOCATOR_SIG) {
                        val zip64EocdOffset = locator.i64(8)
                        if (zip64EocdOffset in 0L..(source.size - 56L)) {
                            val z64 = ByteArray(56)
                            readFully(source, zip64EocdOffset, z64)
                            if (z64.i32(0) == COMIC_ZIP64_EOCD_SIG) {
                                totalEntries = z64.i64(32)
                                cdSize = z64.i64(40)
                                cdOffset = z64.i64(48)
                            }
                        }
                    }
                }

                if (totalEntries < 0L || totalEntries > COMIC_ZIP_MAX_ENTRIES) {
                    throw IllegalArgumentException("Comic ZIP has too many entries: $totalEntries")
                }
                if (cdSize < 0L || cdSize > COMIC_ZIP_MAX_DIRECTORY_BYTES) {
                    throw IllegalArgumentException("Comic ZIP central directory too large: $cdSize")
                }
                if (cdOffset < 0L || cdOffset + cdSize > source.size) {
                    throw IllegalStateException("Comic ZIP central directory out of bounds")
                }

                val cd = ByteArray(cdSize.toInt())
                readFully(source, cdOffset, cd)
                val entries = ArrayList<Entry>(totalEntries.toInt().coerceAtMost(512))
                var at = 0
                val cdEnd = cd.size
                for (i in 0 until totalEntries.toInt()) {
                    if (at + COMIC_ZIP_CD_HEADER_SIZE > cdEnd) break
                    if (cd.i32(at) != COMIC_ZIP_CD_SIG) break
                    val flags = cd.u16(at + 8)
                    val method = cd.u16(at + 10)
                    var compSize = cd.u32(at + 20)
                    var uncompSize = cd.u32(at + 24)
                    val nameLen = cd.u16(at + 28)
                    val extraLen = cd.u16(at + 30)
                    val commentLen = cd.u16(at + 32)
                    var localOffset = cd.u32(at + 42)
                    val next = at + COMIC_ZIP_CD_HEADER_SIZE + nameLen + extraLen + commentLen
                    if (next > cdEnd) break

                    // Parse ZIP64 extra field (tag 0x0001) if any 32-bit field saturated
                    if (uncompSize == 0xFFFFFFFFL || compSize == 0xFFFFFFFFL || localOffset == 0xFFFFFFFFL) {
                        val extraStart = at + COMIC_ZIP_CD_HEADER_SIZE + nameLen
                        val extraEnd = extraStart + extraLen
                        var ex = extraStart
                        while (ex + 4 <= extraEnd) {
                            val tag = cd.u16(ex)
                            val len = cd.u16(ex + 2)
                            ex += 4
                            if (ex + len > extraEnd) break
                            if (tag == 0x0001) {
                                var p = ex
                                if (uncompSize == 0xFFFFFFFFL && p + 8 <= ex + len) {
                                    uncompSize = cd.i64(p); p += 8
                                }
                                if (compSize == 0xFFFFFFFFL && p + 8 <= ex + len) {
                                    compSize = cd.i64(p); p += 8
                                }
                                if (localOffset == 0xFFFFFFFFL && p + 8 <= ex + len) {
                                    localOffset = cd.i64(p)
                                }
                                break
                            }
                            ex += len
                        }
                    }

                    val rawName = cd.copyOfRange(at + COMIC_ZIP_CD_HEADER_SIZE, at + COMIC_ZIP_CD_HEADER_SIZE + nameLen)
                    val name = decodeEntryName(rawName, isUtf8 = (flags and COMIC_ZIP_FLAG_UTF8) != 0)
                    val isDir = name.endsWith('/') || name.endsWith('\\')
                    val isEncrypted = (flags and COMIC_ZIP_FLAG_ENCRYPTED) != 0
                    val supportedMethod = method == COMIC_ZIP_METHOD_STORED || method == COMIC_ZIP_METHOD_DEFLATED

                    if (!isDir && !isEncrypted && supportedMethod) {
                        val safePath = sanitizeComicEntryPath(name)
                        if (safePath != null && uncompSize >= 0L && compSize >= 0L && localOffset >= 0L) {
                            entries += Entry(
                                source = source,
                                path = safePath,
                                size = uncompSize,
                                compressedSize = compSize,
                                method = method,
                                localHeaderOffset = localOffset,
                            )
                        }
                    }
                    at = next
                }
                return ComicZipArchive(source, entries)
            } catch (t: Throwable) {
                runCatching { source.close() }
                throw t
            }
        }

        private fun findEocd(source: RandomAccessByteSource): Long {
            val totalSize = source.size
            if (totalSize < COMIC_ZIP_EOCD_SIZE) throw IllegalArgumentException("File too small to be a ZIP")
            val tailStart = maxOf(0L, totalSize - COMIC_ZIP_EOCD_SIZE - 0xFFFFL)
            val tailLen = (totalSize - tailStart).toInt()
            val tail = ByteArray(tailLen)
            readFully(source, tailStart, tail)
            for (at in tailLen - COMIC_ZIP_EOCD_SIZE downTo 0) {
                if (tail.i32(at) == COMIC_ZIP_EOCD_SIG) {
                    val commentLen = tail.u16(at + 20)
                    if (at + COMIC_ZIP_EOCD_SIZE + commentLen <= tailLen) {
                        return tailStart + at
                    }
                }
            }
            throw IllegalArgumentException("ZIP End-Of-Central-Directory not found")
        }

        private fun readFully(source: RandomAccessByteSource, position: Long, out: ByteArray) {
            var got = 0
            while (got < out.size) {
                val n = source.readAt(position + got, out, got, out.size - got)
                if (n <= 0) throw IllegalStateException("Unexpected EOF at $position")
                got += n
            }
        }

        private fun decodeEntryName(raw: ByteArray, isUtf8: Boolean): String =
            try {
                raw.decodeToString(throwOnInvalidSequence = true)
            } catch (_: Exception) {
                if (isUtf8) raw.decodeToString()
                else buildString(raw.size) {
                    for (b in raw) {
                        val v = b.toInt() and 0xFF
                        append(if (v < 0x80) v.toChar() else COMIC_CP437_HIGH[v - 0x80])
                    }
                }
            }
    }
}

internal fun sanitizeComicEntryPath(rawName: String): String? {
    if (rawName.any { it == '\u0000' }) return null
    val slashed = rawName.replace('\\', '/')
    val parts = slashed.split('/').filter { it.isNotEmpty() && it != "." }
    if (parts.isEmpty() || parts.any { it == ".." }) return null
    return parts.joinToString("/")
}

private const val COMIC_CP437_HIGH =
    "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒáíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■\u00A0"

private fun ByteArray.u16(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)
private fun ByteArray.i32(at: Int): Int = u16(at) or (u16(at + 2) shl 16)
private fun ByteArray.u32(at: Int): Long = i32(at).toLong() and 0xFFFFFFFFL
private fun ByteArray.i64(at: Int): Long = u32(at) or (u32(at + 4) shl 32)
