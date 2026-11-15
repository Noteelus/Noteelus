package com.melanoxy.noteelus.data.importing

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import javax.imageio.ImageIO

internal fun asciiBytes(s: String): ByteArray = s.toByteArray(StandardCharsets.ISO_8859_1)

internal fun deflateZlib(data: ByteArray): ByteArray {
    val deflater = Deflater()
    deflater.setInput(data)
    deflater.finish()
    val out = ByteArrayOutputStream()
    val buf = ByteArray(1024)
    while (!deflater.finished()) {
        val n = deflater.deflate(buf)
        if (n > 0) out.write(buf, 0, n)
    }
    deflater.end()
    return out.toByteArray()
}

internal fun asciiHexEncode(data: ByteArray, withEod: Boolean = true): ByteArray {
    val sb = StringBuilder(data.size * 2 + 1)
    for (b in data) {
        val v = b.toInt() and 0xFF
        sb.append(HEX_CHARS[v ushr 4])
        sb.append(HEX_CHARS[v and 0x0F])
    }
    if (withEod) sb.append('>')
    return asciiBytes(sb.toString())
}

private const val HEX_CHARS = "0123456789ABCDEF"

internal fun ascii85Encode(data: ByteArray, withEod: Boolean = true, withPrefix: Boolean = false): ByteArray {
    val sb = StringBuilder()
    if (withPrefix) sb.append("<~")
    var i = 0
    while (i < data.size) {
        val rem = minOf(4, data.size - i)
        var v = 0L
        for (j in 0 until 4) {
            val b = if (j < rem) (data[i + j].toInt() and 0xFF) else 0
            v = (v shl 8) or b.toLong()
        }
        if (rem == 4 && v == 0L) {
            sb.append('z')
        } else {
            val chars = CharArray(5)
            var tmp = v
            for (k in 4 downTo 0) {
                chars[k] = ((tmp % 85L).toInt() + 33).toChar()
                tmp /= 85L
            }
            for (k in 0 until rem + 1) sb.append(chars[k])
        }
        i += rem
    }
    if (withEod) sb.append("~>")
    return asciiBytes(sb.toString())
}

internal fun lzwEncode(data: ByteArray, earlyChange: Int = 1): ByteArray {
    val out = ByteArrayOutputStream()
    var bitBuf = 0
    var bitCount = 0

    fun writeCode(code: Int, width: Int) {
        bitBuf = (bitBuf shl width) or code
        bitCount += width
        while (bitCount >= 8) {
            bitCount -= 8
            out.write((bitBuf ushr bitCount) and 0xFF)
            bitBuf = bitBuf and ((1 shl bitCount) - 1)
        }
    }

    val dict = HashMap<List<Byte>, Int>()
    var nextCode = 258
    var codeWidth = 9

    fun resetDict() {
        dict.clear()
        for (b in 0..255) dict[listOf(b.toByte())] = b
        nextCode = 258
        codeWidth = 9
    }

    resetDict()
    writeCode(256, codeWidth)
    if (data.isNotEmpty()) {
        var current = listOf(data[0])
        for (i in 1 until data.size) {
            val b = data[i]
            val candidate = current + b
            if (dict.containsKey(candidate)) {
                current = candidate
            } else {
                writeCode(dict.getValue(current), codeWidth)
                if (nextCode < 4096) {
                    dict[candidate] = nextCode++
                    val threshold = (1 shl codeWidth) - earlyChange
                    if (nextCode >= threshold && codeWidth < 12) {
                        codeWidth++
                    }
                } else {
                    writeCode(256, codeWidth)
                    resetDict()
                }
                current = listOf(b)
            }
        }
        writeCode(dict.getValue(current), codeWidth)
    }
    writeCode(257, codeWidth)
    if (bitCount > 0) {
        out.write((bitBuf shl (8 - bitCount)) and 0xFF)
    }
    return out.toByteArray()
}

internal fun runLengthEncode(data: ByteArray, withEod: Boolean = true): ByteArray {
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < data.size) {
        var runLen = 1
        while (i + runLen < data.size && runLen < 128 && data[i + runLen] == data[i]) {
            runLen++
        }
        if (runLen >= 2) {
            out.write(257 - runLen)
            out.write(data[i].toInt() and 0xFF)
            i += runLen
        } else {
            var litLen = 0
            while (i + litLen < data.size && litLen < 128) {
                if (i + litLen + 1 < data.size && data[i + litLen] == data[i + litLen + 1]) break
                litLen++
            }
            out.write(litLen - 1)
            out.write(data, i, litLen)
            i += litLen
        }
    }
    if (withEod) out.write(128)
    return out.toByteArray()
}

internal fun pngPredictEncode(
    raw: ByteArray,
    columns: Int,
    colors: Int = 1,
    bpc: Int = 8,
    filterType: Int = 2,
): ByteArray {
    val bpp = maxOf(1, (colors * bpc + 7) / 8)
    val rowBytes = (columns * colors * bpc + 7) / 8
    val rows = raw.size / rowBytes
    val out = ByteArrayOutputStream(rows * (1 + rowBytes))
    var prev = ByteArray(rowBytes)
    for (r in 0 until rows) {
        val base = r * rowBytes
        out.write(filterType)
        val cur = ByteArray(rowBytes) { idx -> raw[base + idx] }
        for (i in 0 until rowBytes) {
            val x = cur[i].toInt() and 0xFF
            val a = if (i >= bpp) (cur[i - bpp].toInt() and 0xFF) else 0
            val b = prev[i].toInt() and 0xFF
            val c = if (i >= bpp) (prev[i - bpp].toInt() and 0xFF) else 0
            val encoded = when (filterType) {
                0 -> x
                1 -> (x - a) and 0xFF
                2 -> (x - b) and 0xFF
                3 -> (x - ((a + b) ushr 1)) and 0xFF
                4 -> {
                    val p = a + b - c
                    val pa = kotlin.math.abs(p - a)
                    val pb = kotlin.math.abs(p - b)
                    val pc = kotlin.math.abs(p - c)
                    val pr = when {
                        pa <= pb && pa <= pc -> a
                        pb <= pc -> b
                        else -> c
                    }
                    (x - pr) and 0xFF
                }
                else -> error("Unsupported PNG filter $filterType")
            }
            out.write(encoded)
        }
        prev = cur
    }
    return out.toByteArray()
}

internal fun tiffPredictEncode(
    raw: ByteArray,
    columns: Int,
    colors: Int = 1,
    bpc: Int = 8,
): ByteArray {
    val rowBytes = (columns * colors * bpc + 7) / 8
    val rows = raw.size / rowBytes
    val out = raw.copyOf()
    if (bpc == 8) {
        for (r in 0 until rows) {
            val base = r * rowBytes
            for (i in rowBytes - 1 downTo colors) {
                val cur = out[base + i].toInt() and 0xFF
                val left = out[base + i - colors].toInt() and 0xFF
                out[base + i] = ((cur - left) and 0xFF).toByte()
            }
        }
    } else if (bpc == 16) {
        val step = colors * 2
        for (r in 0 until rows) {
            val base = r * rowBytes
            var col = columns - 1
            while (col >= 1) {
                for (c in 0 until colors) {
                    val idx = base + col * step + c * 2
                    val prevIdx = idx - step
                    val cur = ((out[idx].toInt() and 0xFF) shl 8) or (out[idx + 1].toInt() and 0xFF)
                    val left = ((out[prevIdx].toInt() and 0xFF) shl 8) or (out[prevIdx + 1].toInt() and 0xFF)
                    val diff = (cur - left) and 0xFFFF
                    out[idx] = (diff ushr 8).toByte()
                    out[idx + 1] = (diff and 0xFF).toByte()
                }
                col--
            }
        }
    }
    return out
}

internal fun makeTestJpeg(width: Int, height: Int): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    g.color = Color(0x33, 0x66, 0x99)
    g.fillRect(0, 0, width, height)
    g.color = Color(0xEE, 0x88, 0x22)
    g.fillOval(1, 1, maxOf(1, width - 2), maxOf(1, height - 2))
    g.dispose()
    val baos = ByteArrayOutputStream()
    ImageIO.write(image, "jpg", baos)
    return baos.toByteArray()
}

internal class PdfBuilder(private val version: String = "1.4") {
    private data class ObjData(
        val id: Int,
        val gen: Int,
        val body: ByteArray,
        val streamData: ByteArray? = null,
    )

    private var nextId = 1
    private val objects = ArrayList<ObjData>()

    fun allocId(): Int = nextId++

    fun setObj(id: Int, body: String, gen: Int = 0) {
        if (id >= nextId) nextId = id + 1
        objects.add(ObjData(id, gen, asciiBytes(body)))
    }

    fun addObj(body: String, gen: Int = 0): Int {
        val id = allocId()
        setObj(id, body, gen)
        return id
    }

    fun setStream(
        id: Int,
        dictEntries: Map<String, String>,
        data: ByteArray,
        compress: Boolean = false,
        declareLength: Int? = null,
        extraDictRaw: String = "",
        gen: Int = 0,
    ) {
        if (id >= nextId) nextId = id + 1
        val payload = if (compress) deflateZlib(data) else data
        val sb = StringBuilder("<<")
        for ((k, v) in dictEntries) {
            sb.append(" /$k $v")
        }
        if (compress && !dictEntries.containsKey("Filter")) {
            sb.append(" /Filter /FlateDecode")
        }
        if (!dictEntries.containsKey("Length")) {
            sb.append(" /Length ${declareLength ?: payload.size}")
        }
        if (extraDictRaw.isNotEmpty()) {
            sb.append(" $extraDictRaw")
        }
        sb.append(" >>")
        objects.add(ObjData(id, gen, asciiBytes(sb.toString()), payload))
    }

    fun addStream(
        dictEntries: Map<String, String>,
        data: ByteArray,
        compress: Boolean = false,
        declareLength: Int? = null,
        extraDictRaw: String = "",
        gen: Int = 0,
    ): Int {
        val id = allocId()
        setStream(id, dictEntries, data, compress, declareLength, extraDictRaw, gen)
        return id
    }

    fun addContentStream(content: String, compress: Boolean = true): Int =
        addStream(emptyMap(), asciiBytes(content), compress = compress)

    fun buildClassic(
        rootId: Int,
        infoId: Int? = null,
        encryptRaw: String? = null,
        prefixJunk: ByteArray = ByteArray(0),
        offsetsRelativeToHeader: Boolean = false,
        omitXref: Boolean = false,
        corruptStartXref: Long? = null,
        trailingNewlineAfterStream: Boolean = true,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(prefixJunk)
        val headerBase = if (offsetsRelativeToHeader) out.size() else 0
        out.write(asciiBytes("%PDF-$version\n%\u00e2\u00e3\u00cf\u00d3\n"))

        val offsets = LinkedHashMap<Int, Pair<Int, Int>>()
        val maxId = maxOf(nextId - 1, objects.maxOfOrNull { it.id } ?: 0)
        for (obj in objects) {
            offsets[obj.id] = (out.size() - headerBase) to obj.gen
            out.write(asciiBytes("${obj.id} ${obj.gen} obj\n"))
            out.write(obj.body)
            if (obj.streamData != null) {
                out.write(asciiBytes("\nstream\n"))
                out.write(obj.streamData)
                if (trailingNewlineAfterStream) out.write('\n'.code)
                out.write(asciiBytes("endstream"))
            }
            out.write(asciiBytes("\nendobj\n"))
        }

        val xrefOffset = out.size() - headerBase
        if (!omitXref) {
            out.write(asciiBytes("xref\n"))
            out.write(asciiBytes("0 ${maxId + 1}\n"))
            out.write(asciiBytes("0000000000 65535 f \n"))
            for (id in 1..maxId) {
                val entry = offsets[id]
                if (entry == null) {
                    out.write(asciiBytes("0000000000 00000 f \n"))
                } else {
                    val offStr = entry.first.toString().padStart(10, '0')
                    val genStr = entry.second.toString().padStart(5, '0')
                    out.write(asciiBytes("$offStr $genStr n \n"))
                }
            }
            out.write(asciiBytes("trailer\n<< /Size ${maxId + 1} /Root $rootId 0 R"))
            if (infoId != null) out.write(asciiBytes(" /Info $infoId 0 R"))
            if (encryptRaw != null) out.write(asciiBytes(" /Encrypt $encryptRaw"))
            out.write(asciiBytes(" >>\n"))
        }
        val finalStartXref = corruptStartXref ?: xrefOffset.toLong()
        out.write(asciiBytes("startxref\n$finalStartXref\n%%EOF\n"))
        return out.toByteArray()
    }

    fun appendIncrementalUpdate(
        basePdf: ByteArray,
        prevXrefOffset: Int,
        rootId: Int,
        updatedObjects: Map<Int, String>,
        freedIds: List<Int> = emptyList(),
        infoId: Int? = null,
        totalSize: Int,
    ): Pair<ByteArray, Int> {
        val out = ByteArrayOutputStream()
        out.write(basePdf)
        val writtenOffsets = LinkedHashMap<Int, Int>()
        for ((id, body) in updatedObjects) {
            writtenOffsets[id] = out.size()
            out.write(asciiBytes("$id 0 obj\n$body\nendobj\n"))
        }
        val newXrefOffset = out.size()
        out.write(asciiBytes("xref\n"))
        for (id in freedIds) {
            out.write(asciiBytes("$id 1\n0000000000 00001 f \n"))
        }
        for ((id, off) in writtenOffsets) {
            val offStr = off.toString().padStart(10, '0')
            out.write(asciiBytes("$id 1\n$offStr 00000 n \n"))
        }
        out.write(asciiBytes("trailer\n<< /Size $totalSize /Root $rootId 0 R /Prev $prevXrefOffset"))
        if (infoId != null) out.write(asciiBytes(" /Info $infoId 0 R"))
        out.write(asciiBytes(" >>\nstartxref\n$newXrefOffset\n%%EOF\n"))
        return out.toByteArray() to newXrefOffset
    }

    fun buildXRefStreamPdf(
        rootId: Int,
        compressedObjects: Map<Int, String> = emptyMap(),
        compressXrefStream: Boolean = true,
        infoId: Int? = null,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(asciiBytes("%PDF-1.5\n%\u00e2\u00e3\u00cf\u00d3\n"))

        val directOffsets = LinkedHashMap<Int, Int>()
        for (obj in objects) {
            directOffsets[obj.id] = out.size()
            out.write(asciiBytes("${obj.id} ${obj.gen} obj\n"))
            out.write(obj.body)
            if (obj.streamData != null) {
                out.write(asciiBytes("\nstream\n"))
                out.write(obj.streamData)
                out.write(asciiBytes("\nendstream"))
            }
            out.write(asciiBytes("\nendobj\n"))
        }

        var objStmId: Int? = null
        val compressedLocations = LinkedHashMap<Int, Pair<Int, Int>>()
        if (compressedObjects.isNotEmpty()) {
            objStmId = allocId()
            val header = StringBuilder()
            val bodies = ByteArrayOutputStream()
            var idx = 0
            for ((cid, cbody) in compressedObjects) {
                header.append("$cid ${bodies.size()} ")
                bodies.write(asciiBytes(cbody))
                bodies.write(' '.code)
                compressedLocations[cid] = objStmId to idx
                idx++
            }
            val headerBytes = asciiBytes(header.toString())
            val rawObjStm = headerBytes + bodies.toByteArray()
            val compressedObjStm = deflateZlib(rawObjStm)
            directOffsets[objStmId] = out.size()
            out.write(
                asciiBytes(
                    "$objStmId 0 obj\n<< /Type /ObjStm /N ${compressedObjects.size} /First ${headerBytes.size} /Filter /FlateDecode /Length ${compressedObjStm.size} >>\nstream\n"
                )
            )
            out.write(compressedObjStm)
            out.write(asciiBytes("\nendstream\nendobj\n"))
        }

        val xrefId = allocId()
        val maxId = maxOf(
            nextId - 1,
            directOffsets.keys.maxOrNull() ?: 0,
            compressedLocations.keys.maxOrNull() ?: 0,
        )
        directOffsets[xrefId] = out.size()

        val rawXref = ByteArrayOutputStream()
        fun writeEntry(type: Int, f2: Int, f3: Int) {
            rawXref.write(type)
            rawXref.write((f2 ushr 16) and 0xFF)
            rawXref.write((f2 ushr 8) and 0xFF)
            rawXref.write(f2 and 0xFF)
            rawXref.write(f3 and 0xFF)
        }
        writeEntry(0, 0, 255)
        for (id in 1..maxId) {
            val comp = compressedLocations[id]
            val off = directOffsets[id]
            when {
                off != null -> writeEntry(1, off, 0)
                comp != null -> writeEntry(2, comp.first, comp.second)
                else -> writeEntry(0, 0, 0)
            }
        }
        val xrefBytes = rawXref.toByteArray()
        val payload = if (compressXrefStream) deflateZlib(xrefBytes) else xrefBytes
        val filterPart = if (compressXrefStream) "/Filter /FlateDecode " else ""
        val infoPart = if (infoId != null) "/Info $infoId 0 R " else ""
        val xrefOff = directOffsets.getValue(xrefId)
        out.write(
            asciiBytes(
                "$xrefId 0 obj\n<< /Type /XRef /Size ${maxId + 1} /W [1 3 1] /Root $rootId 0 R $infoPart$filterPart/Length ${payload.size} >>\nstream\n"
            )
        )
        out.write(payload)
        out.write(asciiBytes("\nendstream\nendobj\nstartxref\n$xrefOff\n%%EOF\n"))
        return out.toByteArray()
    }
}

internal fun buildSinglePagePdf(
    contentStream: String,
    mediaBox: String = "[0 0 612 792]",
    fontsDict: String = "<< /F1 5 0 R >>",
    extraResources: String = "",
    fontObjects: List<Pair<Int, String>> = listOf(
        5 to "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"
    ),
    extraPageEntries: String = "",
    extraObjects: List<Pair<Int, String>> = emptyList(),
    streamObjects: List<Triple<Int, Map<String, String>, ByteArray>> = emptyList(),
    compressContent: Boolean = false,
): ByteArray {
    val b = PdfBuilder()
    val catalogId = 1
    val pagesId = 2
    val pageId = 3
    val contentId = 4
    var maxUsed = 4
    for ((fid, _) in fontObjects) if (fid > maxUsed) maxUsed = fid
    for ((eid, _) in extraObjects) if (eid > maxUsed) maxUsed = eid
    for ((sid, _, _) in streamObjects) if (sid > maxUsed) maxUsed = sid
    while (b.allocId() <= maxUsed) { /* reserve */ }

    b.setObj(catalogId, "<< /Type /Catalog /Pages $pagesId 0 R >>")
    b.setObj(pagesId, "<< /Type /Pages /Kids [$pageId 0 R] /Count 1 >>")
    b.setObj(
        pageId,
        "<< /Type /Page /Parent $pagesId 0 R /MediaBox $mediaBox /Resources << /Font $fontsDict $extraResources >> /Contents $contentId 0 R $extraPageEntries >>"
    )
    b.setStream(contentId, emptyMap(), asciiBytes(contentStream), compress = compressContent)
    for ((fid, fbody) in fontObjects) b.setObj(fid, fbody)
    for ((eid, ebody) in extraObjects) b.setObj(eid, ebody)
    for ((sid, sdict, sdata) in streamObjects) b.setStream(sid, sdict, sdata, compress = false)
    return b.buildClassic(rootId = catalogId)
}
