package com.melanoxy.noteelus.data.services

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry as JavaZipEntry
import java.util.zip.ZipOutputStream

// Zips made the way the tests of Importer need them: by hand, byte by byte, so that a name, a size, a
// flag or an attribute can say what no honest program writes (lot K6: a zip is untrusted), and with
// the JDK's own writer, which deflates as Finder and Windows do

// What the central directory and the local header of one entry hold. data is what follows the header
// as it is: already deflated when method is 8
internal class RawEntry(
    val name: String,
    val data: ByteArray,
    val method: Int = 0,
    val size: Long = data.size.toLong(),
    val crc: Long = crcOf(data),
    val madeBy: Int = 20,
    val attributes: Long = 0,
    val flags: Int = 0x0800,
    val localName: String = name,
    val compressedSize: Long = data.size.toLong(),
)

internal fun crcOf(bytes: ByteArray): Long = CRC32().also { it.update(bytes) }.value

internal fun deflated(bytes: ByteArray, level: Int = Deflater.DEFAULT_COMPRESSION, strategy: Int = Deflater.DEFAULT_STRATEGY): ByteArray {
    val deflater = Deflater(level, true).also { it.setStrategy(strategy) }
    deflater.setInput(bytes)
    deflater.finish()
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
    deflater.end()
    return out.toByteArray()
}

// A stored entry with an honest header
internal fun stored(name: String, bytes: ByteArray) = RawEntry(name, bytes)

// A deflated entry with an honest header
internal fun deflatedEntry(name: String, bytes: ByteArray, level: Int = Deflater.DEFAULT_COMPRESSION) =
    deflated(bytes, level).let { RawEntry(name, it, method = 8, size = bytes.size.toLong(), crc = crcOf(bytes)) }

internal fun rawZip(entries: List<RawEntry>, comment: ByteArray = ByteArray(0), endRecord: (ByteArray) -> ByteArray = { it }): ByteArray {
    val out = ByteArrayOutputStream()
    val offsets = mutableListOf<Int>()
    fun short(value: Int) { out.write(value and 0xFF); out.write((value shr 8) and 0xFF) }
    fun int(value: Long) { short((value and 0xFFFF).toInt()); short(((value shr 16) and 0xFFFF).toInt()) }
    for (entry in entries) {
        offsets += out.size()
        val name = entry.localName.encodeToByteArray()
        int(0x04034b50); short(20); short(entry.flags); short(entry.method); int(0); int(entry.crc)
        int(entry.compressedSize); int(entry.size); short(name.size); short(0)
        out.write(name); out.write(entry.data)
    }
    val directoryStart = out.size()
    for ((index, entry) in entries.withIndex()) {
        val name = entry.name.encodeToByteArray()
        int(0x02014b50); short(entry.madeBy); short(20); short(entry.flags); short(entry.method); int(0); int(entry.crc)
        int(entry.compressedSize); int(entry.size); short(name.size); short(0); short(0); short(0); short(0)
        int(entry.attributes); int(offsets[index].toLong())
        out.write(name)
    }
    val directorySize = out.size() - directoryStart
    val end = ByteArrayOutputStream()
    fun endShort(value: Int) { end.write(value and 0xFF); end.write((value shr 8) and 0xFF) }
    fun endInt(value: Long) { endShort((value and 0xFFFF).toInt()); endShort(((value shr 16) and 0xFFFF).toInt()) }
    endInt(0x06054b50); endShort(0); endShort(0); endShort(entries.size); endShort(entries.size)
    endInt(directorySize.toLong()); endInt(directoryStart.toLong()); endShort(comment.size)
    end.write(comment)
    out.write(endRecord(end.toByteArray()))
    return out.toByteArray()
}

// What a Unix zip carries for a symbolic link: its mode in the high half of the external attributes
internal const val SYMLINK_ATTRIBUTES = 0xA1FFL shl 16
internal const val FILE_ATTRIBUTES = 0x81A4L shl 16
internal const val FROM_UNIX = 3 shl 8 or 20

// Written as the JDK writes them, deflated, with a data descriptor after each entry (what Finder's
// Compress and `zip -r` produce)
internal fun javaZip(entries: List<Pair<String, ByteArray>>, level: Int = Deflater.DEFAULT_COMPRESSION): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        zip.setLevel(level)
        for ((name, bytes) in entries) {
            zip.putNextEntry(JavaZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
