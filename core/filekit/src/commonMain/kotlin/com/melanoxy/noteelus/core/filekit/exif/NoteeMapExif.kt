package com.melanoxy.noteelus.core.filekit.exif

// Pure commonMain EXIF & XMP metadata reader extracting GPS coordinates (latitude/longitude) and
// capture date (YYYY-MM-DD) from JPEG, HEIC/HEIF/AVIF, PNG, WebP, and TIFF photos. Works
// identically across Desktop, Android, and iOS with zero native dependencies.

import kotlin.math.abs

data class MapPhotoExif(
    val lat: Double? = null,
    val lon: Double? = null,
    val date: String? = null, // YYYY-MM-DD when present
) {
    val hasCoordinates: Boolean get() = lat != null && lon != null

    fun merge(other: MapPhotoExif): MapPhotoExif {
        val nextLat = if (hasCoordinates) lat else other.lat
        val nextLon = if (hasCoordinates) lon else other.lon
        return MapPhotoExif(
            lat = nextLat,
            lon = nextLon,
            date = date ?: other.date,
        )
    }
}

private val HEIF_BRANDS = setOf(
    "heic", "heix", "hevc", "hevx", "mif1", "msf1", "heim", "heis", "hevm", "hevs", "avif", "avis",
)

private val XMP_APP1_HEADER = "http://ns.adobe.com/xap/1.0/\u0000".encodeToByteArray()
private val TIFF_LE_MAGIC = byteArrayOf('I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00)
private val TIFF_BE_MAGIC = byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0x00, 0x2A)
private val EXIF_PREFIX = byteArrayOf(
    'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0x00, 0x00,
)

fun isHeifContainer(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    if (!matchesAscii(bytes, 4, "ftyp")) return false
    val major = asciiFourCc(bytes, 8)
    if (major in HEIF_BRANDS) return true
    val boxEnd = u32(bytes, 0, false).coerceIn(12, bytes.size)
    var at = 16
    while (at + 4 <= boxEnd) {
        if (asciiFourCc(bytes, at) in HEIF_BRANDS) return true
        at += 4
    }
    return false
}

fun readMapPhotoExif(bytes: ByteArray): MapPhotoExif {
    if (bytes.size < 8) return MapPhotoExif()
    val parsed = when {
        isJpeg(bytes) -> readJpegExif(bytes)
        isPng(bytes) -> readPngExif(bytes)
        isWebp(bytes) -> readWebpExif(bytes)
        isIsobmff(bytes) -> readHeifExif(bytes)
        hasTiffHeaderAt(bytes, 0, bytes.size) -> parseTiffExif(bytes, 0, bytes.size)
        else -> MapPhotoExif()
    }
    return if (!parsed.hasCoordinates || parsed.date == null) {
        parsed.merge(readPlatformPhotoExif(bytes))
    } else {
        parsed
    }
}

private fun isJpeg(b: ByteArray): Boolean = b.size >= 16 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()

private fun isPng(b: ByteArray): Boolean = b.size >= 16 &&
    b[0] == 0x89.toByte() && b[1] == 0x50.toByte() && b[2] == 0x4E.toByte() && b[3] == 0x47.toByte() &&
    b[4] == 0x0D.toByte() && b[5] == 0x0A.toByte() && b[6] == 0x1A.toByte() && b[7] == 0x0A.toByte()

private fun isWebp(b: ByteArray): Boolean = b.size >= 16 &&
    matchesAscii(b, 0, "RIFF") && matchesAscii(b, 8, "WEBP")

private fun isIsobmff(b: ByteArray): Boolean = b.size >= 12 && matchesAscii(b, 4, "ftyp")

// ---- JPEG ----

private fun readJpegExif(bytes: ByteArray): MapPhotoExif {
    var result = MapPhotoExif()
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
        val payloadStart = pos + 2
        val payloadEnd = pos + segLen
        if (marker == 0xE1) {
            if (matchesBytes(bytes, payloadStart, payloadEnd, EXIF_PREFIX)) {
                result = result.merge(parseTiffExif(bytes, payloadStart + EXIF_PREFIX.size, payloadEnd))
            } else if (matchesBytes(bytes, payloadStart, payloadEnd, XMP_APP1_HEADER)) {
                val xmpStart = payloadStart + XMP_APP1_HEADER.size
                if (xmpStart < payloadEnd) {
                    result = result.merge(parseXmpExif(bytes.decodeToString(xmpStart, payloadEnd)))
                }
            }
        }
        pos += segLen
    }
    if (!result.hasCoordinates) {
        result = result.merge(scanEmbeddedExifAndXmp(bytes))
    }
    return result
}

// ---- PNG ----

private fun readPngExif(bytes: ByteArray): MapPhotoExif {
    var result = MapPhotoExif()
    var pos = 8
    while (pos + 12 <= bytes.size) {
        val lenLong = u32Long(bytes, pos, le = false)
        val type = asciiFourCc(bytes, pos + 4)
        val dataStart = pos + 8
        if (lenLong < 0 || dataStart + lenLong + 4 > bytes.size) break
        val dataEnd = dataStart + lenLong.toInt()
        when (type) {
            "eXIf" -> {
                val tiffStart = stripOptionalExifPrefix(bytes, dataStart, dataEnd)
                result = result.merge(parseTiffExif(bytes, tiffStart, dataEnd))
            }
            "iTXt" -> {
                parsePngITxtXmp(bytes, dataStart, dataEnd)?.let { xmp ->
                    result = result.merge(parseXmpExif(xmp))
                }
            }
            "tEXt" -> {
                val nul = indexOfByte(bytes, 0, dataStart, dataEnd)
                if (nul > dataStart) {
                    val key = bytes.decodeToString(dataStart, nul)
                    if (key.startsWith("XML:com.adobe.xmp")) {
                        result = result.merge(parseXmpExif(bytes.decodeToString(nul + 1, dataEnd)))
                    }
                }
            }
            "IEND" -> break
        }
        pos = dataEnd + 4 // skip 4-byte CRC
    }
    return result
}

private fun parsePngITxtXmp(bytes: ByteArray, start: Int, end: Int): String? {
    val keyEnd = indexOfByte(bytes, 0, start, end)
    if (keyEnd < 0 || keyEnd + 3 > end) return null
    val keyword = bytes.decodeToString(start, keyEnd)
    if (!keyword.startsWith("XML:com.adobe.xmp")) return null
    val compressionFlag = bytes[keyEnd + 1].toInt() and 0xFF
    if (compressionFlag != 0) return null
    val langEnd = indexOfByte(bytes, 0, keyEnd + 3, end)
    if (langEnd < 0) return null
    val translatedEnd = indexOfByte(bytes, 0, langEnd + 1, end)
    if (translatedEnd < 0 || translatedEnd + 1 > end) return null
    return bytes.decodeToString(translatedEnd + 1, end)
}

// ---- WebP (RIFF....WEBP) ----

private fun readWebpExif(bytes: ByteArray): MapPhotoExif {
    var result = MapPhotoExif()
    val riffEnd = (8L + u32Long(bytes, 4, le = true)).coerceAtMost(bytes.size.toLong()).toInt()
    var pos = 12
    while (pos + 8 <= riffEnd) {
        val type = asciiFourCc(bytes, pos)
        val lenLong = u32Long(bytes, pos + 4, le = true)
        val dataStart = pos + 8
        if (lenLong < 0 || dataStart + lenLong > bytes.size) break
        val dataEnd = dataStart + lenLong.toInt()
        when (type) {
            "EXIF" -> {
                val tiffStart = stripOptionalExifPrefix(bytes, dataStart, dataEnd)
                result = result.merge(parseTiffExif(bytes, tiffStart, dataEnd))
            }
            "XMP " -> {
                result = result.merge(parseXmpExif(bytes.decodeToString(dataStart, dataEnd)))
            }
        }
        // RIFF chunks are padded to an even byte boundary
        pos = dataEnd + (dataEnd and 1)
    }
    return result
}

// ---- HEIC / HEIF / AVIF (ISOBMFF) ----

private data class IsoBox(val type: String, val payloadStart: Int, val end: Int)
private data class IlocExtent(val offset: Long, val length: Long)
private data class IlocItem(val constructionMethod: Int, val baseOffset: Long, val extents: List<IlocExtent>)

private fun readHeifExif(bytes: ByteArray): MapPhotoExif {
    var result = MapPhotoExif()
    var at = 0
    while (at + 8 <= bytes.size) {
        val box = nextIsoBox(bytes, at, bytes.size) ?: break
        if (box.type == "meta") {
            result = result.merge(parseHeifMetaBox(bytes, box.payloadStart, box.end))
        }
        if (box.end <= at) break
        at = box.end
    }
    if (!result.hasCoordinates) {
        result = result.merge(scanEmbeddedExifAndXmp(bytes))
    }
    return result
}

private fun parseHeifMetaBox(bytes: ByteArray, start: Int, end: Int): MapPhotoExif {
    // ISOBMFF "meta" is normally a FullBox (+4 version/flags), though some writers omit FullBox
    val childStart = if (start + 12 <= end && looksLikeMetaChildBox(bytes, start + 4, end)) start + 4 else start
    val exifIds = mutableSetOf<Int>()
    val xmpIds = mutableSetOf<Int>()
    val ilocItems = mutableMapOf<Int, IlocItem>()
    var idatPayloadStart = -1

    var at = childStart
    while (at + 8 <= end) {
        val box = nextIsoBox(bytes, at, end) ?: break
        when (box.type) {
            "iinf" -> parseIinfBox(bytes, box.payloadStart, box.end, exifIds, xmpIds)
            "iloc" -> parseIlocBox(bytes, box.payloadStart, box.end, ilocItems)
            "idat" -> idatPayloadStart = box.payloadStart
        }
        if (box.end <= at) break
        at = box.end
    }

    var result = MapPhotoExif()
    for (itemId in exifIds) {
        val payload = readIlocItemBytes(bytes, ilocItems[itemId], idatPayloadStart) ?: continue
        val tiffStart = findExifTiffStartInHeifItem(payload) ?: continue
        result = result.merge(parseTiffExif(payload, tiffStart, payload.size))
    }
    for (itemId in xmpIds) {
        val payload = readIlocItemBytes(bytes, ilocItems[itemId], idatPayloadStart) ?: continue
        result = result.merge(parseXmpExif(payload.decodeToString()))
    }
    return result
}

private fun looksLikeMetaChildBox(bytes: ByteArray, offset: Int, end: Int): Boolean {
    val first = nextIsoBox(bytes, offset, end) ?: return false
    return first.type in setOf("hdlr", "pitm", "iinf", "iloc", "idat", "iprp", "iref", "dinf", "free", "skip", "uuid")
}

private fun parseIinfBox(
    bytes: ByteArray,
    start: Int,
    end: Int,
    exifIds: MutableSet<Int>,
    xmpIds: MutableSet<Int>,
) {
    if (start + 6 > end) return
    val version = bytes[start].toInt() and 0xFF
    var pos = start + 4
    val count = if (version == 0) {
        if (pos + 2 > end) return
        u16be(bytes, pos).also { pos += 2 }
    } else {
        if (pos + 4 > end) return
        u32(bytes, pos, le = false).coerceAtLeast(0).also { pos += 4 }
    }
    var seen = 0
    while (seen < count && pos + 8 <= end) {
        val box = nextIsoBox(bytes, pos, end) ?: break
        if (box.type == "infe") {
            parseInfeBox(bytes, box.payloadStart, box.end, exifIds, xmpIds)
        }
        if (box.end <= pos) break
        pos = box.end
        seen++
    }
}

private fun parseInfeBox(
    bytes: ByteArray,
    start: Int,
    end: Int,
    exifIds: MutableSet<Int>,
    xmpIds: MutableSet<Int>,
) {
    if (start + 4 > end) return
    val version = bytes[start].toInt() and 0xFF
    var pos = start + 4
    val itemId: Int
    when (version) {
        2 -> {
            if (pos + 8 > end) return
            itemId = u16be(bytes, pos)
            pos += 4 // itemId (2) + protectionIndex (2)
        }
        3 -> {
            if (pos + 10 > end) return
            itemId = u32(bytes, pos, le = false)
            pos += 6 // itemId (4) + protectionIndex (2)
        }
        else -> return
    }
    val itemType = asciiFourCc(bytes, pos)
    pos += 4
    when (itemType) {
        "Exif" -> exifIds += itemId
        "mime" -> {
            val rest = if (pos < end) bytes.decodeToString(pos, end).lowercase() else ""
            if ("rdf+xml" in rest || "xmp" in rest) xmpIds += itemId
        }
    }
}

private fun parseIlocBox(
    bytes: ByteArray,
    start: Int,
    end: Int,
    out: MutableMap<Int, IlocItem>,
) {
    if (start + 8 > end) return
    val version = bytes[start].toInt() and 0xFF
    var pos = start + 4
    val b0 = bytes[pos++].toInt() and 0xFF
    val offsetSize = (b0 ushr 4) and 0x0F
    val lengthSize = b0 and 0x0F
    val b1 = bytes[pos++].toInt() and 0xFF
    val baseOffsetSize = (b1 ushr 4) and 0x0F
    val indexSize = if (version == 1 || version == 2) b1 and 0x0F else 0

    val itemCount = if (version < 2) {
        if (pos + 2 > end) return
        u16be(bytes, pos).also { pos += 2 }
    } else {
        if (pos + 4 > end) return
        u32(bytes, pos, le = false).coerceAtLeast(0).also { pos += 4 }
    }

    repeat(itemCount) {
        val itemId = if (version < 2) {
            if (pos + 2 > end) return
            u16be(bytes, pos).also { pos += 2 }
        } else {
            if (pos + 4 > end) return
            u32(bytes, pos, le = false).also { pos += 4 }
        }
        val constructionMethod = if (version == 1 || version == 2) {
            if (pos + 2 > end) return
            (u16be(bytes, pos) and 0x0F).also { pos += 2 }
        } else 0
        if (pos + 2 > end) return
        pos += 2 // dataReferenceIndex
        val baseOffset = readUintN(bytes, pos, baseOffsetSize, end) ?: return
        pos += baseOffsetSize
        if (pos + 2 > end) return
        val extentCount = u16be(bytes, pos)
        pos += 2
        val extents = ArrayList<IlocExtent>(extentCount.coerceAtMost(64))
        repeat(extentCount) {
            if (indexSize > 0) {
                if (pos + indexSize > end) return
                pos += indexSize
            }
            val off = readUintN(bytes, pos, offsetSize, end) ?: return
            pos += offsetSize
            val len = readUintN(bytes, pos, lengthSize, end) ?: return
            pos += lengthSize
            extents += IlocExtent(off, len)
        }
        out[itemId] = IlocItem(constructionMethod, baseOffset, extents)
    }
}

private fun readIlocItemBytes(bytes: ByteArray, item: IlocItem?, idatStart: Int): ByteArray? {
    if (item == null || item.extents.isEmpty()) return null
    if (item.constructionMethod != 0 && (item.constructionMethod != 1 || idatStart < 0)) return null
    val base = item.baseOffset + if (item.constructionMethod == 1) idatStart.toLong() else 0L
    val totalLenLong = item.extents.sumOf { it.length }
    if (totalLenLong <= 0 || totalLenLong > 2_000_000L) return null
    val out = ByteArray(totalLenLong.toInt())
    var cursor = 0
    for (ext in item.extents) {
        val srcStart = base + ext.offset
        if (srcStart < 0 || ext.length < 0 || srcStart + ext.length > bytes.size) return null
        val len = ext.length.toInt()
        bytes.copyInto(out, destinationOffset = cursor, startIndex = srcStart.toInt(), endIndex = srcStart.toInt() + len)
        cursor += len
    }
    return out
}

private fun findExifTiffStartInHeifItem(payload: ByteArray): Int? {
    if (payload.size < 8) return null
    // Standard ISOBMFF Exif item starts with 4-byte BE exif_tiff_header_offset
    val offsetAfter = u32Long(payload, 0, le = false)
    if (offsetAfter in 0..(payload.size - 12).toLong()) {
        val candidate = 4 + offsetAfter.toInt()
        if (hasTiffHeaderAt(payload, candidate, payload.size)) return candidate
        if (matchesBytes(payload, candidate, payload.size, EXIF_PREFIX) &&
            hasTiffHeaderAt(payload, candidate + EXIF_PREFIX.size, payload.size)
        ) {
            return candidate + EXIF_PREFIX.size
        }
    }
    if (matchesBytes(payload, 0, payload.size, EXIF_PREFIX) &&
        hasTiffHeaderAt(payload, EXIF_PREFIX.size, payload.size)
    ) {
        return EXIF_PREFIX.size
    }
    if (hasTiffHeaderAt(payload, 0, payload.size)) return 0
    return null
}

private fun scanEmbeddedExifAndXmp(bytes: ByteArray): MapPhotoExif {
    var result = MapPhotoExif()
    // Fallback scan for "Exif\0\0II*" / "Exif\0\0MM*"
    var i = 0
    val limit = (bytes.size - 14).coerceAtLeast(0)
    while (i < limit) {
        if (matchesBytes(bytes, i, bytes.size, EXIF_PREFIX) &&
            hasTiffHeaderAt(bytes, i + EXIF_PREFIX.size, bytes.size)
        ) {
            result = result.merge(parseTiffExif(bytes, i + EXIF_PREFIX.size, bytes.size))
            if (result.hasCoordinates) return result
            i += 14
            continue
        }
        i++
    }
    // Fallback scan for bare TIFF headers ("II*\0" / "MM\0*") without an "Exif\0\0" prefix
    var j = 0
    val tiffLimit = (bytes.size - 16).coerceAtLeast(0)
    while (j < tiffLimit) {
        if (hasTiffHeaderAt(bytes, j, bytes.size)) {
            val littleEndian = bytes[j] == 'I'.code.toByte()
            val ifd0Rel = u32(bytes, j + 4, littleEndian)
            if (ifd0Rel in 8..65536 && j + ifd0Rel + 2 <= bytes.size) {
                val entryCount = u16(bytes, j + ifd0Rel, littleEndian)
                if (entryCount in 1..256) {
                    val candidate = parseTiffExif(bytes, j, bytes.size)
                    if (candidate.hasCoordinates) {
                        return result.merge(candidate)
                    }
                }
            }
        }
        j++
    }
    // Fallback scan for <x:xmpmeta ... </x:xmpmeta>
    val xmpStartTag = "<x:xmpmeta".encodeToByteArray()
    val xmpEndTag = "</x:xmpmeta>".encodeToByteArray()
    val startIdx = indexOfSequence(bytes, xmpStartTag, 0, bytes.size)
    if (startIdx >= 0) {
        val endIdx = indexOfSequence(bytes, xmpEndTag, startIdx, bytes.size)
        if (endIdx > startIdx) {
            result = result.merge(parseXmpExif(bytes.decodeToString(startIdx, endIdx + xmpEndTag.size)))
        }
    }
    return result
}

private fun nextIsoBox(bytes: ByteArray, at: Int, limit: Int): IsoBox? {
    if (at + 8 > limit) return null
    val size32 = u32Long(bytes, at, le = false)
    val type = asciiFourCc(bytes, at + 4)
    val payloadStart: Int
    val boxEnd: Long
    when (size32) {
        0L -> {
            payloadStart = at + 8
            boxEnd = limit.toLong()
        }
        1L -> {
            if (at + 16 > limit) return null
            payloadStart = at + 16
            boxEnd = at.toLong() + u64be(bytes, at + 8)
        }
        else -> {
            payloadStart = at + 8
            boxEnd = at.toLong() + size32
        }
    }
    if (boxEnd < payloadStart || boxEnd > limit) return null
    return IsoBox(type = type, payloadStart = payloadStart, end = boxEnd.toInt())
}

// ---- TIFF EXIF Parser ----

private fun hasTiffHeaderAt(bytes: ByteArray, start: Int, end: Int): Boolean =
    start + 8 <= end && (matchesBytes(bytes, start, end, TIFF_LE_MAGIC) || matchesBytes(bytes, start, end, TIFF_BE_MAGIC))

private fun stripOptionalExifPrefix(bytes: ByteArray, start: Int, end: Int): Int =
    if (matchesBytes(bytes, start, end, EXIF_PREFIX)) start + EXIF_PREFIX.size else start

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
            0x8769 -> exifIfdOffset = tiffStart + readIfdPointer(bytes, type, valueOffset, littleEndian)
            0x8825 -> gpsIfdOffset = tiffStart + readIfdPointer(bytes, type, valueOffset, littleEndian)
            0x0132 -> if (dateTime == null) dateTime = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
        }
    }

    var dateOriginal: String? = null
    if (exifIfdOffset in tiffStart until tiffEnd) {
        readIfdEntries(bytes, exifIfdOffset, tiffStart, tiffEnd, littleEndian) { tag, type, count, valueOffset ->
            when (tag) {
                0x8825 -> if (gpsIfdOffset < 0) gpsIfdOffset = tiffStart + readIfdPointer(bytes, type, valueOffset, littleEndian)
                0x9003 -> dateOriginal = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x9004 -> if (dateOriginal == null) dateOriginal = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
            }
        }
    }

    var latRef: String? = null
    var lonRef: String? = null
    var latDms: Double? = null
    var lonDms: Double? = null
    var gpsDateStamp: String? = null
    if (gpsIfdOffset in tiffStart until tiffEnd) {
        readIfdEntries(bytes, gpsIfdOffset, tiffStart, tiffEnd, littleEndian) { tag, type, count, valueOffset ->
            when (tag) {
                0x0001 -> latRef = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x0002 -> latDms = readGpsDms(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x0003 -> lonRef = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x0004 -> lonDms = readGpsDms(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
                0x001D -> gpsDateStamp = readAsciiTag(bytes, tiffStart, tiffEnd, type, count, valueOffset, littleEndian)
            }
        }
    }

    val latRefChar = latRef?.firstOrNull()?.uppercaseChar()
    val lonRefChar = lonRef?.firstOrNull()?.uppercaseChar()
    var lat = latDms?.let { v ->
        when (latRefChar) {
            'S' -> -abs(v)
            'N' -> abs(v)
            else -> v
        }
    }?.takeIf { it.isFinite() && it in -90.0..90.0 }
    var lon = lonDms?.let { v ->
        when (lonRefChar) {
            'W' -> -abs(v)
            'E' -> abs(v)
            else -> v
        }
    }?.takeIf { it.isFinite() && it in -180.0..180.0 }

    // Some cameras write empty GPS tags with (0, 0) and blank refs
    if (lat == 0.0 && lon == 0.0 && latRefChar == null && lonRefChar == null) {
        lat = null
        lon = null
    }
    val date = formatExifDate(dateOriginal ?: dateTime ?: gpsDateStamp)
    return MapPhotoExif(lat = lat, lon = lon, date = date)
}

private fun readIfdPointer(bytes: ByteArray, type: Int, valueFieldOffset: Int, le: Boolean): Int =
    if (type == 3) u16(bytes, valueFieldOffset, le) else u32(bytes, valueFieldOffset, le)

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
    if ((type != 2 && type != 1 && type != 7) || count <= 0 || count > 256) return null
    val dataStart = if (count <= 4) valueFieldOffset else tiffStart + u32(bytes, valueFieldOffset, le)
    if (dataStart < tiffStart || dataStart + count > tiffEnd) return null
    // Stop at first NUL terminator (padding bytes after \0 in 4-byte inline values can be dirty)
    var len = 0
    while (len < count && bytes[dataStart + len] != 0.toByte()) len++
    if (len <= 0) return null
    return bytes.decodeToString(dataStart, dataStart + len).trim().ifEmpty { null }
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
    // Type 5 = RATIONAL (unsigned), Type 10 = SRATIONAL (signed)
    if ((type != 5 && type != 10) || count < 1) return null
    val signed = type == 10
    val dataStart = tiffStart + u32(bytes, valueFieldOffset, le)
    if (dataStart < tiffStart || dataStart + count * 8 > tiffEnd) return null
    val deg = readRational(bytes, dataStart, le, signed, zeroIfZeroOverZero = false) ?: return null
    val min = if (count >= 2) readRational(bytes, dataStart + 8, le, signed, zeroIfZeroOverZero = true) ?: return null else 0.0
    val sec = if (count >= 3) readRational(bytes, dataStart + 16, le, signed, zeroIfZeroOverZero = true) ?: return null else 0.0
    val frac = abs(min) / 60.0 + abs(sec) / 3600.0
    return if (deg < 0.0) deg - frac else deg + frac
}

private fun readRational(
    bytes: ByteArray,
    offset: Int,
    le: Boolean,
    signed: Boolean,
    zeroIfZeroOverZero: Boolean,
): Double? {
    val num = if (signed) i32(bytes, offset, le).toLong() else u32Long(bytes, offset, le)
    val den = if (signed) i32(bytes, offset + 4, le).toLong() else u32Long(bytes, offset + 4, le)
    if (den == 0L) return if (zeroIfZeroOverZero && num == 0L) 0.0 else null
    return num.toDouble() / den.toDouble()
}

// ---- XMP Parser ----

private fun parseXmpExif(xml: String): MapPhotoExif {
    val latRaw = readXmpTagValue(xml, "exif:GPSLatitude")
    val lonRaw = readXmpTagValue(xml, "exif:GPSLongitude")
    val latRef = readXmpTagValue(xml, "exif:GPSLatitudeRef")
    val lonRef = readXmpTagValue(xml, "exif:GPSLongitudeRef")

    val lat = latRaw?.let { parseXmpCoordinate(it, latRef, negRef = 'S', maxAbs = 90.0) }
    val lon = lonRaw?.let { parseXmpCoordinate(it, lonRef, negRef = 'W', maxAbs = 180.0) }

    val dateRaw = readXmpTagValue(xml, "exif:DateTimeOriginal")
        ?: readXmpTagValue(xml, "xmp:CreateDate")
        ?: readXmpTagValue(xml, "photoshop:DateCreated")
    val date = formatExifDate(dateRaw)
    return MapPhotoExif(lat = lat, lon = lon, date = date)
}

private fun readXmpTagValue(xml: String, tagName: String): String? {
    // Attribute form: tagName="value" or tagName='value'
    val attrDouble = Regex("""(?:^|[\s<])${Regex.escape(tagName)}\s*=\s*"([^"]*)"""")
        .find(xml)?.groupValues?.get(1)?.trim()
    if (!attrDouble.isNullOrEmpty()) return attrDouble
    val attrSingle = Regex("""(?:^|[\s<])${Regex.escape(tagName)}\s*=\s*'([^']*)'""")
        .find(xml)?.groupValues?.get(1)?.trim()
    if (!attrSingle.isNullOrEmpty()) return attrSingle
    // Element form: <tagName>value</tagName>
    val elem = Regex("""<${Regex.escape(tagName)}(?:\s[^>]*)?>([^<]+)</${Regex.escape(tagName)}>""")
        .find(xml)?.groupValues?.get(1)?.trim()
    return elem?.takeIf { it.isNotEmpty() }
}

private fun parseXmpCoordinate(raw: String, ref: String?, negRef: Char, maxAbs: Double): Double? {
    var s = raw.trim()
    if (s.isEmpty()) return null
    val lastUpper = s.last().uppercaseChar()
    var sign = 1.0
    if (lastUpper in charArrayOf('N', 'S', 'E', 'W')) {
        if (lastUpper == 'S' || lastUpper == 'W') sign = -1.0
        s = s.dropLast(1).trim()
    } else {
        val refUpper = ref?.firstOrNull()?.uppercaseChar()
        if (refUpper == negRef) sign = -1.0
    }
    val value: Double? = when {
        ',' in s -> {
            val parts = s.split(',').mapNotNull { it.trim().toDoubleOrNull() }
            when (parts.size) {
                2 -> {
                    val f = abs(parts[1]) / 60.0
                    if (parts[0] < 0) parts[0] - f else parts[0] + f
                }
                3 -> {
                    val f = abs(parts[1]) / 60.0 + abs(parts[2]) / 3600.0
                    if (parts[0] < 0) parts[0] - f else parts[0] + f
                }
                else -> null
            }
        }
        ' ' in s -> {
            val parts = s.split(Regex("""\s+""")).mapNotNull { it.toDoubleOrNull() }
            when (parts.size) {
                2 -> {
                    val f = abs(parts[1]) / 60.0
                    if (parts[0] < 0) parts[0] - f else parts[0] + f
                }
                3 -> {
                    val f = abs(parts[1]) / 60.0 + abs(parts[2]) / 3600.0
                    if (parts[0] < 0) parts[0] - f else parts[0] + f
                }
                else -> s.toDoubleOrNull()
            }
        }
        else -> s.toDoubleOrNull()
    }
    if (value == null || !value.isFinite()) return null
    val signed = if (sign < 0.0) -abs(value) else value
    return signed.takeIf { it in -maxAbs..maxAbs }
}

// EXIF timestamps use "YYYY:MM:DD HH:MM:SS", XMP uses "YYYY-MM-DD..." -> convert cleanly to "YYYY-MM-DD"
internal fun formatExifDate(raw: String?): String? {
    if (raw == null || raw.length < 10) return null
    val sep1 = raw[4]
    val sep2 = raw[7]
    if ((sep1 != ':' && sep1 != '-') || sep2 != sep1) return null
    val y = raw.substring(0, 4).toIntOrNull() ?: return null
    val m = raw.substring(5, 7).toIntOrNull() ?: return null
    val d = raw.substring(8, 10).toIntOrNull() ?: return null
    if (y !in 1900..2200 || m !in 1..12 || d !in 1..31) return null
    return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

// ---- Byte helpers ----

private fun matchesAscii(b: ByteArray, off: Int, ascii: String): Boolean {
    if (off < 0 || off + ascii.length > b.size) return false
    for (i in ascii.indices) {
        if (b[off + i] != ascii[i].code.toByte()) return false
    }
    return true
}

private fun matchesBytes(b: ByteArray, start: Int, end: Int, needle: ByteArray): Boolean {
    if (start < 0 || start + needle.size > end || start + needle.size > b.size) return false
    for (i in needle.indices) {
        if (b[start + i] != needle[i]) return false
    }
    return true
}

private fun indexOfByte(b: ByteArray, target: Byte, start: Int, end: Int): Int {
    for (i in start until end) if (b[i] == target) return i
    return -1
}

private fun indexOfSequence(b: ByteArray, needle: ByteArray, start: Int, end: Int): Int {
    if (needle.isEmpty() || start < 0) return -1
    val max = end - needle.size
    var i = start
    while (i <= max) {
        if (matchesBytes(b, i, end, needle)) return i
        i++
    }
    return -1
}

private fun asciiFourCc(b: ByteArray, off: Int): String = charArrayOf(
    (b[off].toInt() and 0xFF).toChar(),
    (b[off + 1].toInt() and 0xFF).toChar(),
    (b[off + 2].toInt() and 0xFF).toChar(),
    (b[off + 3].toInt() and 0xFF).toChar(),
).concatToString()

private fun readUintN(b: ByteArray, off: Int, size: Int, end: Int): Long? {
    if (size == 0) return 0L
    if (size < 0 || size > 8 || off + size > end) return null
    var v = 0L
    for (i in 0 until size) {
        v = (v shl 8) or (b[off + i].toLong() and 0xFF)
    }
    return v
}

private fun u64be(b: ByteArray, off: Int): Long {
    var v = 0L
    for (i in 0 until 8) {
        v = (v shl 8) or (b[off + i].toLong() and 0xFF)
    }
    return v
}

private fun u16be(b: ByteArray, off: Int): Int =
    ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

private fun u16(b: ByteArray, off: Int, le: Boolean): Int =
    if (le) (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
    else u16be(b, off)

private fun i32(b: ByteArray, off: Int, le: Boolean): Int = u32Long(b, off, le).toInt()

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
