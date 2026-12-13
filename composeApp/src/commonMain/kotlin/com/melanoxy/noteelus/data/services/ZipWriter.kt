package com.melanoxy.noteelus.data.services

import kotlin.time.Duration
import kotlin.time.Instant

private const val LOCAL_HEADER_SIZE = 30
private const val DIRECTORY_LINE_SIZE = 46
private const val END_RECORD_SIZE = 22
private const val VERSION_1_0 = 10 // all a reader needs for stored files
// Made on Unix: the Mac's unzip reads the names of a zip made on MS-DOS as DOS characters and
// cannot extract « Idées.md ». A Unix zip carries the rights of its files, rw-r--r--
private const val MADE_BY_UNIX = 3 shl 8 or VERSION_1_0
private const val FILE_RIGHTS = 0x81A4 shl 16 // a plain file, rw-r--r--
// A folder, rwxr-xr-x, with the MS-DOS bit for Windows: as a file, unzip makes a folder no one can open
private const val FOLDER_RIGHTS = 0x41ED shl 16 or 0x10
private const val UTF8_NAMES = 0x0800 // bit 11 of the flags
private const val STORED = 0 // no compression

// One file of a zip: where it goes inside it, what it holds and its date. A path that ends in
// « / » is an empty folder, with no bytes: a zip holds a folder only through its files otherwise
class ZipEntry(val path: String, val bytes: ByteArray, val modifiedAt: Instant)

// A zip that every system opens. Each file is stored as it is, without compression: a note is
// small and a picture is compressed already. The names are UTF-8 and flagged so, for « Idées.md »
// to keep its accents in Finder and on Windows. Without zip64, it holds 65 535 files at most
fun zipOf(entries: List<ZipEntry>): ByteArray {
    require(entries.size <= 0xFFFF) { "A zip holds 65 535 files at most" }
    val names = entries.map { it.path.encodeToByteArray() }
    val crcs = entries.map { crc32(it.bytes) }
    val filesSize = entries.indices.sumOf { LOCAL_HEADER_SIZE + names[it].size + entries[it].bytes.size }
    val directorySize = names.sumOf { DIRECTORY_LINE_SIZE + it.size }
    val zip = LittleEndianBytes(filesSize + directorySize + END_RECORD_SIZE)

    // Each file after its header
    val offsets = entries.indices.map { index ->
        val offset = zip.position
        zip.int(0x04034b50)
        zip.fileHeader(entries[index], names[index], crcs[index])
        zip.bytes(names[index])
        zip.bytes(entries[index].bytes)
        offset
    }

    // Then the directory, which readers such as Finder go by: one line per file
    entries.indices.forEach { index ->
        zip.int(0x02014b50)
        zip.short(MADE_BY_UNIX)
        zip.fileHeader(entries[index], names[index], crcs[index])
        zip.short(0) // comment length
        zip.short(0) // disk
        zip.short(0) // internal attributes
        zip.int(if (entries[index].path.endsWith('/')) FOLDER_RIGHTS else FILE_RIGHTS)
        zip.int(offsets[index])
        zip.bytes(names[index])
    }

    // And the record that says where the directory is
    zip.int(0x06054b50)
    zip.short(0) // this disk
    zip.short(0) // the directory's disk
    zip.short(entries.size) // files on this disk
    zip.short(entries.size) // files in all
    zip.int(directorySize)
    zip.int(filesSize) // where the directory starts
    zip.short(0) // comment length
    return zip.bytes
}

// What the header of a file and its line in the directory both say. The sizes are known before,
// so no descriptor follows the file: a reader that streams would refuse one on a stored file
private fun LittleEndianBytes.fileHeader(entry: ZipEntry, name: ByteArray, crc: Int) {
    short(VERSION_1_0) // needed to extract
    short(UTF8_NAMES)
    short(STORED)
    int(dosDateTime(entry.modifiedAt))
    int(crc)
    int(entry.bytes.size) // compressed
    int(entry.bytes.size) // and not
    short(name.size)
    short(0) // extra field length
}

// The format has the local time, then the date, with no time zone: Finder and Windows show them
// as they are. It counts the seconds two by two and starts in 1980. Instant writes itself in UTC,
// as 2026-11-04T09:30:47Z, so the instant is moved by the local offset first
private fun dosDateTime(instant: Instant): Int {
    val local = (instant + localOffsetAt(instant)).toString()
    val year = local.substring(0, 4).toInt()
    if (year < 1980) return (1 shl 5 or 1) shl 16 // 1 January 1980, at midnight
    val date = (year - 1980) shl 9 or (local.substring(5, 7).toInt() shl 5) or local.substring(8, 10).toInt()
    val time = local.substring(11, 13).toInt() shl 11 or (local.substring(14, 16).toInt() shl 5) or
            (local.substring(17, 19).toInt() / 2)
    return date shl 16 or time
}

// How far the local time is ahead of UTC at that instant, summer time included. Common Kotlin
// has no time zones
internal expect fun localOffsetAt(instant: Instant): Duration

internal expect fun localTimeZoneId(): String

// CRC-32 as zip computes it, one byte at a time through a table
internal val CRC_TABLE = IntArray(256) { index ->
    var crc = index
    repeat(8) { crc = if (crc and 1 == 1) (crc ushr 1) xor 0xEDB88320.toInt() else crc ushr 1 }
    crc
}

private fun crc32(bytes: ByteArray): Int {
    var crc = -1
    for (byte in bytes) crc = CRC_TABLE[(crc xor byte.toInt()) and 0xFF] xor (crc ushr 8)
    return crc.inv()
}

// Bytes written one after the other, each number with its lowest byte first, as zip wants
private class LittleEndianBytes(size: Int) {
    val bytes = ByteArray(size)
    var position = 0
        private set

    fun short(value: Int) {
        bytes[position++] = value.toByte()
        bytes[position++] = (value shr 8).toByte()
    }

    fun int(value: Int) {
        short(value)
        short(value ushr 16)
    }

    fun bytes(value: ByteArray) {
        value.copyInto(bytes, position)
        position += value.size
    }
}
