package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource

private const val TAR_BLOCK_SIZE = 512L
private const val TAR_MAX_ENTRIES = 10_000
private const val TAR_MAX_PAGE_BYTES = 64L shl 20
private const val TAR_MAX_META_BYTES = 64 * 1024

/**
 * Pure-Kotlin random-access TAR/CBT reader backed by [RandomAccessByteSource].
 * Scans only 512-byte headers on open (seeking past payloads) so images are loaded lazily on demand.
 * Supports USTAR, PAX extended headers (`path=`), and GNU LongLink (`L`) long paths.
 */
class ComicTarArchive private constructor(
    private val source: RandomAccessByteSource,
    val entries: List<Entry>,
) : AutoCloseable {

    override fun close() = source.close()

    class Entry internal constructor(
        private val source: RandomAccessByteSource,
        val path: String,
        val size: Long,
        private val dataOffset: Long,
    ) {
        fun readBytes(maxBytes: Long = TAR_MAX_PAGE_BYTES): ByteArray {
            if (size < 0L || size > maxBytes) {
                throw IllegalArgumentException("TAR entry '$path' exceeds max size ($size > $maxBytes)")
            }
            if (size == 0L) return ByteArray(0)
            if (dataOffset + size > source.size) {
                throw IllegalStateException("TAR entry '$path' truncated")
            }
            val out = ByteArray(size.toInt())
            var got = 0
            while (got < out.size) {
                val n = source.readAt(dataOffset + got, out, got, out.size - got)
                if (n <= 0) throw IllegalStateException("Unexpected EOF reading TAR entry '$path'")
                got += n
            }
            return out
        }
    }

    companion object {
        fun open(source: RandomAccessByteSource): ComicTarArchive {
            try {
                val totalSize = source.size
                if (totalSize < TAR_BLOCK_SIZE) {
                    throw IllegalArgumentException("File too small to be a TAR archive")
                }
                val header = ByteArray(TAR_BLOCK_SIZE.toInt())
                val entries = mutableListOf<Entry>()
                var offset = 0L
                var nextLongPath: String? = null
                var nextPaxPath: String? = null
                var scannedHeaders = 0

                while (offset + TAR_BLOCK_SIZE <= totalSize && scannedHeaders < TAR_MAX_ENTRIES * 2) {
                    if (!readExact(source, offset, header)) break
                    if (isZeroBlock(header)) break
                    if (!verifyTarChecksum(header)) {
                        throw IllegalArgumentException("Invalid TAR header checksum at offset $offset")
                    }
                    scannedHeaders++

                    val rawName = readAsciiZ(header, 0, 100)
                    val entrySize = parseTarSize(header, 124, 12)
                    val typeFlag = header[156].toInt().toChar()
                    val ustarPrefix = readAsciiZ(header, 345, 155)
                    val dataOffset = offset + TAR_BLOCK_SIZE
                    val paddedSize = ((entrySize + TAR_BLOCK_SIZE - 1L) / TAR_BLOCK_SIZE) * TAR_BLOCK_SIZE

                    if (entrySize < 0L || dataOffset + entrySize > totalSize) {
                        throw IllegalStateException("TAR entry extends beyond archive size")
                    }

                    when (typeFlag) {
                        'L' -> {
                            // GNU LongLink filename
                            if (entrySize in 1L..TAR_MAX_META_BYTES.toLong()) {
                                val buf = ByteArray(entrySize.toInt())
                                if (readExact(source, dataOffset, buf)) {
                                    nextLongPath = buf.decodeToString().trimEnd('\u0000')
                                }
                            }
                        }
                        'x' -> {
                            // PAX extended header for next entry
                            if (entrySize in 1L..TAR_MAX_META_BYTES.toLong()) {
                                val buf = ByteArray(entrySize.toInt())
                                if (readExact(source, dataOffset, buf)) {
                                    nextPaxPath = parsePaxPath(buf.decodeToString())
                                }
                            }
                        }
                        'g', 'K', 'V' -> {
                            // Global PAX header, GNU long link target, volume header -> ignore
                        }
                        '0', '\u0000' -> {
                            val combined = nextPaxPath
                                ?: nextLongPath
                                ?: if (ustarPrefix.isNotEmpty()) "$ustarPrefix/$rawName" else rawName
                            nextPaxPath = null
                            nextLongPath = null
                            val safePath = sanitizeComicEntryPath(combined)
                            if (safePath != null && entries.size < TAR_MAX_ENTRIES) {
                                entries += Entry(source, safePath, entrySize, dataOffset)
                            }
                        }
                        else -> {
                            nextPaxPath = null
                            nextLongPath = null
                        }
                    }
                    offset = dataOffset + paddedSize
                }
                return ComicTarArchive(source, entries)
            } catch (t: Throwable) {
                runCatching { source.close() }
                throw t
            }
        }

        private fun readExact(source: RandomAccessByteSource, position: Long, out: ByteArray): Boolean {
            var got = 0
            while (got < out.size) {
                val n = source.readAt(position + got, out, got, out.size - got)
                if (n <= 0) return false
                got += n
            }
            return true
        }

        private fun isZeroBlock(block: ByteArray): Boolean = block.all { it == 0.toByte() }

        private fun verifyTarChecksum(header: ByteArray): Boolean {
            val stored = parseOctal(header, 148, 8) ?: return false
            var unsignedSum = 0L
            var signedSum = 0L
            for (i in 0 until 512) {
                val b = if (i in 148 until 156) 32 else (header[i].toInt() and 0xFF)
                unsignedSum += b
                signedSum += if (i in 148 until 156) 32 else header[i].toInt()
            }
            return stored == unsignedSum || stored == signedSum
        }

        private fun parseTarSize(header: ByteArray, start: Int, len: Int): Long {
            val first = header[start].toInt() and 0xFF
            if ((first and 0x80) != 0) {
                // GNU base-256 size
                var v = (first and 0x7F).toLong()
                for (i in 1 until len) {
                    v = (v shl 8) or (header[start + i].toInt() and 0xFF).toLong()
                }
                return v
            }
            return parseOctal(header, start, len) ?: -1L
        }

        private fun parseOctal(buf: ByteArray, start: Int, len: Int): Long? {
            var i = start
            val end = start + len
            while (i < end && (buf[i] == ' '.code.toByte() || buf[i] == 0.toByte())) i++
            if (i >= end) return 0L
            var value = 0L
            var hasDigit = false
            while (i < end) {
                val c = buf[i].toInt() and 0xFF
                if (c == 0 || c == ' '.code) break
                if (c !in '0'.code..'7'.code) return null
                value = (value shl 3) or (c - '0'.code).toLong()
                hasDigit = true
                i++
            }
            return if (hasDigit) value else 0L
        }

        private fun readAsciiZ(buf: ByteArray, start: Int, maxLen: Int): String {
            var end = start
            val limit = minOf(buf.size, start + maxLen)
            while (end < limit && buf[end] != 0.toByte()) end++
            return buf.copyOfRange(start, end).decodeToString()
        }

        private fun parsePaxPath(pax: String): String? {
            var i = 0
            while (i < pax.length) {
                val sp = pax.indexOf(' ', i)
                if (sp <= i) break
                val recLen = pax.substring(i, sp).toIntOrNull() ?: break
                if (recLen <= 0 || i + recLen > pax.length) break
                val body = pax.substring(sp + 1, i + recLen).trimEnd('\n')
                if (body.startsWith("path=")) {
                    return body.removePrefix("path=")
                }
                i += recLen
            }
            return null
        }
    }
}
