package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.cipher.ByteSink

// A zip someone else made, read for Importer (docs/design/encrypted-containers.md, « Decided while
// building K6 »). A zip is untrusted: it is read from its central directory, every offset and length
// is checked against the bytes held, and what it may claim is limited before one byte of it is
// inflated. Nothing here writes a file: the names of its entries are keys, never paths
//
// Refused whole, before anything is read from it (ZipProblem): a zip that is not one or is cut
// (Unreadable), one that holds zip64, an encrypted entry, several disks or a name that differs
// between its two headers (Unreadable), a name that climbs out of its folder, is absolute or names a
// drive, a link or a device (Unsafe), more entries or bytes than the limits below, as it says them
// (TooBig). The bytes an entry then makes are counted as they come and refused at the size it
// said, whatever it holds (a bomb inflating to more than it declared), and checked by its CRC-32

enum class ZipProblemKind { Unreadable, Unsafe, TooBig }

// The bytes this app may still take in memory now (the heap's room on the JVM and Android, a share of
// the memory on iOS): a zip is read whole, so Importer refuses one this device cannot hold rather
// than be killed by it (the check of K6)
internal expect fun memoryForAnImport(): Long

class ZipProblem(val kind: ZipProblemKind, message: String) : Exception(message)

// What Importer accepts of a zip. Noteelus's own writes at most 65 535 entries (no zip64) and keeps
// its attachments stored; a container's sealed file can be a video
const val ZIP_MAX_ENTRIES = 0xFFFF
const val ZIP_MAX_ENTRY_BYTES = 1L shl 30
const val ZIP_MAX_TOTAL_BYTES = 2L shl 30
// An entry read whole into memory (a note, a key file, an index): a text, never a video
const val ZIP_MAX_WHOLE_ENTRY_BYTES = 64L shl 20

private const val END_RECORD_SIGNATURE = 0x06054b50
private const val ZIP64_LOCATOR_SIGNATURE = 0x07064b50
private const val DIRECTORY_SIGNATURE = 0x02014b50
private const val LOCAL_SIGNATURE = 0x04034b50
private const val END_RECORD_BYTES = 22
private const val DIRECTORY_LINE_BYTES = 46
private const val LOCAL_HEADER_BYTES = 30
private const val ENCRYPTED = 0x0001 or 0x0040 // the flags: encrypted, strongly encrypted
private const val STORED = 0
private const val DEFLATED = 8
private const val MADE_ON_UNIX = 3
private const val MADE_ON_MAC = 19 // « OS X »: a Unix mode in its attributes, as a Unix zip
private const val UTF8_NAME = 0x0800
private const val CHUNK = 64 * 1024
// Deflate makes at most 1032 bytes of one (258 bytes for a length and a distance of one bit each):
// a size said beyond that is a lie, refused before anything is read or allocated
private const val MOST_INFLATED_PER_BYTE = 1032L
// The first piece of an entry read whole: grown as its bytes come, never allocated from its size
private const val FIRST_WHOLE_BYTES = 64 * 1024

// The files of a zip, each as the zip says it: its path cleaned of « . » and empty parts, whether it
// is a folder, and the size its bytes must have
class ZipArchive private constructor(val entries: List<Entry>) {

    class Entry internal constructor(
        private val zip: ByteArray,
        val path: String,
        val isDirectory: Boolean,
        val size: Long,
        private val compressedSize: Long,
        private val method: Int,
        private val crc: Int,
        private val dataStart: Int,
    ) {
        // Its bytes whole, in memory, once their CRC-32 holds: for a text, never for a big file
        fun bytes(): ByteArray {
            if (size > ZIP_MAX_WHOLE_ENTRY_BYTES) throw ZipProblem(ZipProblemKind.TooBig, "an entry too big to be read whole")
            // Grown as its bytes come, to the size said at the most: what it says costs nothing until
            // its bytes are there (copyTo refuses a byte beyond the size, and one short of it)
            val total = size.toInt()
            var bytes = ByteArray(minOf(total, FIRST_WHOLE_BYTES))
            var at = 0
            copyTo { buffer, offset, length ->
                if (at + length > bytes.size) bytes = bytes.copyOf(minOf(total, maxOf(at + length, bytes.size * 2)))
                buffer.copyInto(bytes, at, offset, offset + length)
                at += length
            }
            return bytes
        }

        // Its bytes in pieces, as they are made. The CRC-32 is checked once the last is given: a caller
        // that keeps them must throw them away when this throws
        fun copyTo(sink: ByteSink) {
            val sum = Crc32()
            val counted = ByteSink { buffer, offset, length ->
                sum.update(buffer, offset, length)
                sink.write(buffer, offset, length)
            }
            when (method) {
                STORED -> {
                    var at = 0L
                    while (at < size) {
                        val length = minOf(CHUNK.toLong(), size - at).toInt()
                        counted.write(zip, dataStart + at.toInt(), length)
                        at += length
                    }
                }
                DEFLATED -> {
                    val made = try {
                        inflate(zip, dataStart, dataStart + compressedSize.toInt(), size, counted)
                    } catch (e: InflateException) {
                        throw ZipProblem(ZipProblemKind.Unreadable, "an entry that does not inflate")
                    }
                    if (made != size) throw ZipProblem(ZipProblemKind.Unreadable, "an entry shorter than it said")
                }
                else -> throw ZipProblem(ZipProblemKind.Unreadable, "a compression method this version does not read")
            }
            if (sum.value() != crc) throw ZipProblem(ZipProblemKind.Unreadable, "an entry whose CRC-32 does not hold")
        }

        override fun toString() = "ZipArchive.Entry($path)"
    }

    companion object {
        fun of(zip: ByteArray): ZipArchive {
            val end = endRecordOf(zip)
            val count = zip.u16(end + 10)
            if (zip.u16(end + 4) != 0 || zip.u16(end + 6) != 0 || zip.u16(end + 8) != count) unreadable("a zip on several disks")
            val directorySize = zip.u32(end + 12)
            val directoryStart = zip.u32(end + 16)
            if (count == 0xFFFF && end >= 20 && zip.i32(end - 20) == ZIP64_LOCATOR_SIGNATURE) unreadable("zip64")
            if (directorySize == 0xFFFFFFFFL || directoryStart == 0xFFFFFFFFL) unreadable("zip64")
            // The directory ends where the end record starts: a reader that goes by the end record's
            // place (the JDK's, for a zip after other bytes) and this one would otherwise see two zips
            if (directoryStart + directorySize != end.toLong()) unreadable("a directory that is not where the end record says")
            if (count > ZIP_MAX_ENTRIES) throw ZipProblem(ZipProblemKind.TooBig, "too many entries")
            val entries = mutableListOf<Pair<String, ArchiveEntryData>>()
            var at = directoryStart.toInt()
            val directoryEnd = (directoryStart + directorySize).toInt()
            var total = 0L
            // Where each entry's header and bytes are, to refuse two entries on the same bytes
            val spans = mutableListOf<LongRange>()
            // A size that its bytes cannot make: said once every size was held to the limits
            var isALie = false
            repeat(count) {
                if (at + DIRECTORY_LINE_BYTES > directoryEnd || zip.i32(at) != DIRECTORY_SIGNATURE) unreadable("a cut directory")
                val madeBy = zip.u16(at + 4)
                val flags = zip.u16(at + 8)
                val method = zip.u16(at + 10)
                val crc = zip.i32(at + 16)
                val compressedSize = zip.u32(at + 20)
                val size = zip.u32(at + 24)
                val nameLength = zip.u16(at + 28)
                val extraLength = zip.u16(at + 30)
                val commentLength = zip.u16(at + 32)
                val disk = zip.u16(at + 34)
                val attributes = zip.i32(at + 38)
                val localStart = zip.u32(at + 42)
                val next = at + DIRECTORY_LINE_BYTES + nameLength + extraLength + commentLength
                if (next > directoryEnd) unreadable("a cut directory")
                if (flags and ENCRYPTED != 0) unreadable("an encrypted entry")
                if (disk != 0) unreadable("a zip on several disks")
                if (compressedSize == 0xFFFFFFFFL || size == 0xFFFFFFFFL || localStart == 0xFFFFFFFFL) unreadable("zip64")
                // As the JDK reads a directory: any other method, extra fields that do not fill their
                // place, a comment flagged UTF-8 that is not, refuse the whole zip, not only that entry
                if (method != STORED && method != DEFLATED) unreadable("a compression method this version does not read")
                checkExtraFields(zip, at + DIRECTORY_LINE_BYTES + nameLength, extraLength)
                if (flags and UTF8_NAME != 0 && commentLength > 0) {
                    val commentStart = at + DIRECTORY_LINE_BYTES + nameLength + extraLength
                    nameOf(zip.copyOfRange(commentStart, commentStart + commentLength), isFlaggedUtf8 = true)
                }
                val rawName = zip.copyOfRange(at + DIRECTORY_LINE_BYTES, at + DIRECTORY_LINE_BYTES + nameLength)
                val name = nameOf(rawName, flags and UTF8_NAME != 0)
                val hasUnixMode = madeBy shr 8 == MADE_ON_UNIX || madeBy shr 8 == MADE_ON_MAC
                // Links and devices are never entries to read: the zip is refused, not the entry skipped
                if (hasUnixMode) {
                    when ((attributes ushr 16) and 0xF000) {
                        0xA000 -> throw ZipProblem(ZipProblemKind.Unsafe, "a link")
                        0x1000, 0x2000, 0x6000, 0xC000 -> throw ZipProblem(ZipProblemKind.Unsafe, "a device")
                    }
                }
                val path = cleanPath(name)
                val isDirectory = name.endsWith('/') || name.endsWith('\\') || (hasUnixMode && (attributes ushr 16) and 0xF000 == 0x4000)
                if (path.isNotEmpty()) {
                    if (!isDirectory) {
                        if (size > ZIP_MAX_ENTRY_BYTES) throw ZipProblem(ZipProblemKind.TooBig, "an entry too big")
                        total += size
                        if (total > ZIP_MAX_TOTAL_BYTES) throw ZipProblem(ZipProblemKind.TooBig, "too many bytes in all")
                    }
                    // The local header must say the same name: a reader that goes by it and one that
                    // goes by the directory would see two zips
                    if (localStart + LOCAL_HEADER_BYTES > directoryStart || zip.i32(localStart.toInt()) != LOCAL_SIGNATURE) unreadable("a cut entry")
                    val localName = zip.u16(localStart.toInt() + 26)
                    val localExtra = zip.u16(localStart.toInt() + 28)
                    val dataStart = localStart + LOCAL_HEADER_BYTES + localName + localExtra
                    if (dataStart + (if (isDirectory) 0L else compressedSize) > directoryStart) unreadable("an entry outside the zip")
                    if (localName != nameLength || !zip.copyOfRange(localStart.toInt() + LOCAL_HEADER_BYTES, localStart.toInt() + LOCAL_HEADER_BYTES + localName).contentEquals(rawName)) {
                        unreadable("two names for one entry")
                    }
                    if (!isDirectory && method == STORED && compressedSize != size) unreadable("a stored entry of two sizes")
                    if (!isDirectory && method == DEFLATED && size > compressedSize * MOST_INFLATED_PER_BYTE) isALie = true
                    spans += localStart until dataStart + (if (isDirectory) 0L else compressedSize)
                    entries += path to ArchiveEntryData(isDirectory, if (isDirectory) 0L else size, compressedSize, method, crc, dataStart.toInt())
                }
                at = next
            }
            if (at != directoryEnd) unreadable("a directory longer than its entries")
            if (isALie) unreadable("a size its bytes cannot make")
            val sorted = spans.sortedBy { it.first }
            for (i in 1 until sorted.size) if (sorted[i].first <= sorted[i - 1].last) unreadable("two entries on the same bytes")
            val paths = entries.filter { !it.second.isDirectory }.map { it.first }
            if (paths.toSet().size != paths.size) unreadable("two entries of one path")
            return ZipArchive(entries.map { (path, data) ->
                Entry(zip, path, data.isDirectory, data.size, data.compressedSize, data.method, data.crc, data.dataStart)
            })
        }

        private fun unreadable(what: String): Nothing = throw ZipProblem(ZipProblemKind.Unreadable, what)

        // Each extra field: its tag, its length, its bytes, filling the place exactly
        private fun checkExtraFields(zip: ByteArray, from: Int, length: Int) {
            var at = from
            val end = from + length
            while (at < end) {
                if (at + 4 > end) unreadable("extra fields that do not fill their place")
                at += 4 + zip.u16(at + 2)
                if (at > end) unreadable("extra fields that do not fill their place")
            }
        }

        // The end record that closes the zip: the last one whose comment reaches the end of the bytes
        private fun endRecordOf(zip: ByteArray): Int {
            if (zip.size < END_RECORD_BYTES) unreadable("not a zip")
            val earliest = maxOf(0, zip.size - END_RECORD_BYTES - 0xFFFF)
            for (at in zip.size - END_RECORD_BYTES downTo earliest) {
                if (zip.i32(at) == END_RECORD_SIGNATURE && at + END_RECORD_BYTES + zip.u16(at + 20) == zip.size) return at
            }
            unreadable("not a zip")
        }

        // UTF-8 as Noteelus, Finder and most make them, flagged or not; otherwise the old DOS letters
        // (CP437), one byte each, as Windows and old zip programs write them. A name flagged UTF-8
        // that is not is refused, as the JDK refuses it
        private fun nameOf(raw: ByteArray, isFlaggedUtf8: Boolean): String =
            try {
                raw.decodeToString(throwOnInvalidSequence = true)
            } catch (e: Exception) {
                if (isFlaggedUtf8) unreadable("a name that is not the UTF-8 it says")
                buildString { raw.forEach { val byte = it.toInt() and 0xFF; append(if (byte < 0x80) byte.toChar() else CP437_HIGH[byte - 0x80]) } }
            }

        // « a/./b », « a//b » and « a\b » read as « a/b ». What leaves its folder, is absolute, names a
        // drive or holds a NUL is refused for the whole zip
        private fun cleanPath(name: String): String {
            if (name.any { it == '\u0000' }) throw ZipProblem(ZipProblemKind.Unsafe, "a name with a NUL")
            val slashed = name.replace('\\', '/')
            if (slashed.startsWith('/') || (slashed.length >= 2 && slashed[1] == ':' && slashed[0].isLetter())) {
                throw ZipProblem(ZipProblemKind.Unsafe, "an absolute path")
            }
            val parts = slashed.split('/').filter { it.isNotEmpty() && it != "." }
            if (parts.any { it == ".." }) throw ZipProblem(ZipProblemKind.Unsafe, "a path that climbs out")
            return parts.joinToString("/")
        }
    }
}

// The letters of CP437 from 0x80 to 0xFF
private const val CP437_HIGH =
    "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒáíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■\u00A0"

private class ArchiveEntryData(
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long,
    val method: Int,
    val crc: Int,
    val dataStart: Int,
)

private fun ByteArray.u16(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.i32(at: Int): Int = u16(at) or (u16(at + 2) shl 16)

private fun ByteArray.u32(at: Int): Long = i32(at).toLong() and 0xFFFFFFFFL

// CRC-32 as zip writes it, fed in pieces
internal class Crc32 {
    private var crc = -1

    fun update(bytes: ByteArray, offset: Int, length: Int) {
        for (i in offset until offset + length) crc = CRC_TABLE[(crc xor bytes[i].toInt()) and 0xFF] xor (crc ushr 8)
    }

    fun value(): Int = crc.inv()
}
