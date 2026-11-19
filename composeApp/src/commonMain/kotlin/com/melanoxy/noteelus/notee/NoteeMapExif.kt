package com.melanoxy.noteelus.notee

// Pure commonMain JPEG EXIF reader extracting GPS coordinates (latitude/longitude) and capture date
// (YYYY-MM-DD) when a photo is imported into a NoteeMap step. Works identically on Desktop, Android,
// and iOS with zero native dependencies.

data class MapPhotoExif(
    val lat: Double? = null,
    val lon: Double? = null,
    val date: String? = null, // YYYY-MM-DD when present
) {
    val hasCoordinates: Boolean get() = lat != null && lon != null
}

fun readMapPhotoExif(bytes: ByteArray): MapPhotoExif {
    if (bytes.size < 16) return MapPhotoExif()
    // JPEG SOI marker: FF D8
    if (bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return MapPhotoExif()

    var pos = 2
    while (pos + 4 <= bytes.size) {
        if (bytes[pos] != 0xFF.toByte()) break
        while (pos < bytes.size && bytes[pos] == 0xFF.toByte()) pos++
        if (pos >= bytes.size) break
        val marker = bytes[pos++].toInt() and 0xFF
        // SOS (Start of Scan) or EOI: stop scanning headers
        if (marker == 0xDA || marker == 0xD9) break
        // Standalone markers with no length
        if (marker == 0x01 || marker in 0xD0..0xD8) continue
        if (pos + 2 > bytes.size) break
        val segLen = u16be(bytes, pos)
        if (segLen < 2 || pos + segLen > bytes.size) break
        // APP1 (0xE1) starting with "Exif\0\0"
        if (marker == 0xE1 && segLen >= 16 &&
            bytes[pos + 2] == 'E'.code.toByte() &&
            bytes[pos + 3] == 'x'.code.toByte() &&
            bytes[pos + 4] == 'i'.code.toByte() &&
            bytes[pos + 5] == 'f'.code.toByte() &&
            bytes[pos + 6] == 0.toByte() &&
            bytes[pos + 7] == 0.toByte()
        ) {
            return parseTiffExif(bytes, tiffStart = pos + 8, tiffEnd = pos + segLen)
        }
        pos += segLen
    }
    return MapPhotoExif()
}

private fun parseTiffExif(bytes: ByteArray, tiffStart: Int, tiffEnd: Int): MapPhotoExif {
    if (tiffStart + 8 > tiffEnd) return MapPhotoExif()
    val littleEndian = when {
        bytes[tiffStart] == 'I'.code.toByte() && bytes[tiffStart + 1] == 'I'.code.toByte() -> true
        bytes[tiffStart] == 'M'.code.toByte() && bytes[tiffStart + 1] == 'M'.code.toByte() -> false
        else -> return MapPhotoExif()
    }
    if (u16(bytes, tiffStart + 2, littleEndian) != 42) return MapPhotoExif()
    val ifd0Rel = u32(bytes, tiffStart + 4, littleEndian)
    val ifd0 = tiffStart + ifd0Rel
    if (ifd0 < tiffStart || ifd0 + 2 > tiffEnd) return MapPhotoExif()

    var exifIfdOffset = -1
    var gpsIfdOffset = -1
    var dateTime: String? = null

    readIfdEntries(bytes, ifd0, tiffStart, tiffEnd, littleEndian) { tag, type, count, valueOffset ->
        when (tag) {
            0x8769 -> exifIfdOffset = tiffStart + u32(bytes, valueOffset, littleEndian)
            0x8825 -> gpsIfdOffset = tiffStart + u32(bytes, valueOffset, littleEndian)
            0x0132 -> if (dateTime == null) dateTime = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
        }
    }

    var dateOriginal: String? = null
    if (exifIfdOffset in tiffStart until tiffEnd) {
        readIfdEntries(bytes, exifIfdOffset, tiffStart, tiffEnd, littleEndian) { tag, type, count, valueOffset ->
            when (tag) {
                0x9003 -> dateOriginal = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x9004 -> if (dateOriginal == null) dateOriginal = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
            }
        }
    }

    var latRef: String? = null
    var lonRef: String? = null
    var latDms: Double? = null
    var lonDms: Double? = null
    if (gpsIfdOffset in tiffStart until tiffEnd) {
        readIfdEntries(bytes, gpsIfdOffset, tiffStart, tiffEnd, littleEndian) { tag, type, count, valueOffset ->
            when (tag) {
                0x0001 -> latRef = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x0002 -> latDms = readGpsDms(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x0003 -> lonRef = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x0004 -> lonDms = readGpsDms(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
            }
        }
    }

    val lat = latDms?.let { v -> if (latRef.equals("S", ignoreCase = true)) -v else v }
        ?.takeIf { it.isFinite() && it in -90.0..90.0 }
    val lon = lonDms?.let { v -> if (lonRef.equals("W", ignoreCase = true)) -v else v }
        ?.takeIf { it.isFinite() && it in -180.0..180.0 }
    val date = formatExifDate(dateOriginal ?: dateTime)
    return MapPhotoExif(lat = lat, lon = lon, date = date)
}

private inline fun readIfdEntries(
    bytes: ByteArray,
    ifdOffset: Int,
    tiffStart: Int,
    tiffEnd: Int,
    le: Boolean,
    onEntry: (tag: Int, type: Int, count: Int, valueFieldOffset: Int) -> Unit,
) {
    if (ifdOffset < tiffStart || ifdOffset + 2 > tiffEnd) return
    val count = u16(bytes, ifdOffset, le)
    var at = ifdOffset + 2
    repeat(count) {
        if (at + 12 > tiffEnd) return
        val tag = u16(bytes, at, le)
        val type = u16(bytes, at + 2, le)
        val valueCount = u32(bytes, at + 4, le)
        onEntry(tag, type, valueCount, at + 8)
        at += 12
    }
}

private fun readAsciiTag(
    bytes: ByteArray,
    tiffStart: Int,
    tiffEnd: Int,
    type: Int,
    count: Int,
    valueFieldOffset: Int,
    le: Boolean,
): String? {
    if (type != 2 || count <= 0 || count > 256) return null
    val dataStart = if (count <= 4) valueFieldOffset else tiffStart + u32(bytes, valueFieldOffset, le)
    if (dataStart < tiffStart || dataStart + count > tiffEnd) return null
    var len = count
    while (len > 0 && bytes[dataStart + len - 1] == 0.toByte()) len--
    if (len <= 0) return null
    return bytes.decodeToString(dataStart, dataStart + len).trim()
}

private fun readGpsDms(
    bytes: ByteArray,
    tiffStart: Int,
    tiffEnd: Int,
    type: Int,
    count: Int,
    valueFieldOffset: Int,
    le: Boolean,
): Double? {
    // Type 5 = RATIONAL (2x uint32), count = 3 (degrees, minutes, seconds)
    if (type != 5 || count < 3) return null
    val dataStart = tiffStart + u32(bytes, valueFieldOffset, le)
    if (dataStart < tiffStart || dataStart + 24 > tiffEnd) return null
    val deg = readRational(bytes, dataStart, le) ?: return null
    val min = readRational(bytes, dataStart + 8, le) ?: return null
    val sec = readRational(bytes, dataStart + 16, le) ?: return null
    return deg + min / 60.0 + sec / 3600.0
}

private fun readRational(bytes: ByteArray, offset: Int, le: Boolean): Double? {
    val num = u32Long(bytes, offset, le)
    val den = u32Long(bytes, offset + 4, le)
    if (den == 0L) return null
    return num.toDouble() / den.toDouble()
}

// EXIF timestamps use "YYYY:MM:DD HH:MM:SS" -> convert cleanly to "YYYY-MM-DD"
private fun formatExifDate(raw: String?): String? {
    if (raw == null || raw.length < 10) return null
    val y = raw.substring(0, 4).toIntOrNull() ?: return null
    val m = raw.substring(5, 7).toIntOrNull() ?: return null
    val d = raw.substring(8, 10).toIntOrNull() ?: return null
    if (y !in 1900..2200 || m !in 1..12 || d !in 1..31) return null
    return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

private fun u16be(b: ByteArray, off: Int): Int =
    ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

private fun u16(b: ByteArray, off: Int, le: Boolean): Int =
    if (le) (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
    else u16be(b, off)

private fun u32(b: ByteArray, off: Int, le: Boolean): Int = u32Long(b, off, le).toInt()

private fun u32Long(b: ByteArray, off: Int, le: Boolean): Long = if (le) {
    (b[off].toLong() and 0xFF) or
        ((b[off + 1].toLong() and 0xFF) shl 8) or
        ((b[off + 2].toLong() and 0xFF) shl 16) or
        ((b[off + 3].toLong() and 0xFF) shl 24)
} else {
    ((b[off].toLong() and 0xFF) shl 24) or
        ((b[off + 1].toLong() and 0xFF) shl 16) or
        ((b[off + 2].toLong() and 0xFF) shl 8) or
        (b[off + 3].toLong() and 0xFF)
}
