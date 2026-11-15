package com.melanoxy.noteelus.data.importing

internal sealed interface PdfXrefEntry {
    data object Free : PdfXrefEntry
    data class Uncompressed(val offset: Long, val gen: Int) : PdfXrefEntry
    data class Compressed(val objStmNum: Int, val index: Int) : PdfXrefEntry
}

internal class ClassicXrefResult(
    val entries: Map<Int, PdfXrefEntry>,
    val trailer: PdfObj.Dict?,
)

internal fun parseClassicXrefSection(
    bytes: ByteArray,
    offset: Int,
    baseShift: Long,
    work: PdfWork,
): ClassicXrefResult {
    var pos = offset + XREF_BYTES.size
    val entries = LinkedHashMap<Int, PdfXrefEntry>()
    val end = bytes.size

    fun skipSpaces(): Boolean {
        var saw = false
        while (pos < end && isPdfWhitespace(bytes[pos].toInt() and 0xFF)) {
            pos++
            saw = true
        }
        return saw
    }

    while (pos < end && !work.exhausted) {
        skipSpaces()
        if (pos >= end) break
        if (startsWithWordAt(bytes, pos, TRAILER_BYTES)) {
            pos += TRAILER_BYTES.size
            val trailerDict = PdfTokenizer(bytes, start = pos, work = work).parseObject(allowRefs = true) as? PdfObj.Dict
            return ClassicXrefResult(entries, trailerDict)
        }

        val tok = PdfTokenizer(bytes, start = pos, work = work)
        val firstTok = tok.nextToken()
        if (firstTok is PdfToken.Keyword && firstTok.name == "trailer") {
            val trailerDict = tok.parseObject(allowRefs = true) as? PdfObj.Dict
            return ClassicXrefResult(entries, trailerDict)
        }
        val firstInt = (firstTok as? PdfToken.IntNum)?.value ?: break
        val countInt = (tok.nextToken() as? PdfToken.IntNum)?.value ?: break
        pos = tok.pos
        if (firstInt < 0L || countInt < 0L) break

        // Cap iteration against remaining file size so a corrupt count cannot spin.
        val maxPossible = ((end - pos) / 18).coerceAtLeast(0).toLong()
        val count = minOf(countInt, maxPossible).toInt()

        for (i in 0 until count) {
            if (!work.spend(1L)) break
            while (pos < end && (bytes[pos].toInt() == ' '.code || bytes[pos].toInt() == '\r'.code || bytes[pos].toInt() == '\n'.code || bytes[pos].toInt() == '\t'.code)) {
                pos++
            }
            if (pos >= end || startsWithWordAt(bytes, pos, TRAILER_BYTES)) break

            val lineStart = pos
            val offVal = readLongWord(bytes, pos, end)
            if (offVal.nextPos == pos) break
            pos = offVal.nextPos
            while (pos < end && (bytes[pos].toInt() == ' '.code || bytes[pos].toInt() == '\t'.code)) pos++

            val genVal = readLongWord(bytes, pos, end)
            if (genVal.nextPos == pos) break
            pos = genVal.nextPos
            while (pos < end && (bytes[pos].toInt() == ' '.code || bytes[pos].toInt() == '\t'.code)) pos++

            if (pos >= end) break
            val kind = bytes[pos++].toInt() and 0xFF
            // Consume trailing space + CR/LF belonging to this 19/20/21-byte xref entry.
            while (pos < end && bytes[pos].toInt() == ' '.code) pos++
            if (pos < end && bytes[pos].toInt() == '\r'.code) pos++
            if (pos < end && bytes[pos].toInt() == '\n'.code) pos++
            if (pos == lineStart) break

            val idLong = firstInt + i.toLong()
            if (idLong in 0L..Int.MAX_VALUE.toLong()) {
                val id = idLong.toInt()
                if (id !in entries) {
                    if (kind == 'n'.code) {
                        entries[id] = PdfXrefEntry.Uncompressed(offVal.value + baseShift, genVal.value.toInt())
                    } else if (kind == 'f'.code) {
                        entries[id] = PdfXrefEntry.Free
                    }
                }
            }
        }
    }
    return ClassicXrefResult(entries, null)
}

private class LongRead(val value: Long, val nextPos: Int)

private fun readLongWord(bytes: ByteArray, start: Int, end: Int): LongRead {
    var i = start
    var acc = 0L
    while (i < end) {
        val c = bytes[i].toInt() and 0xFF
        if (c !in '0'.code..'9'.code) break
        acc = (acc * 10L + (c - '0'.code)).coerceAtMost(Long.MAX_VALUE / 10L)
        i++
    }
    return LongRead(acc, i)
}

internal class XRefStreamResult(val dict: PdfObj.Dict)

internal fun parseXRefStreamAt(
    bytes: ByteArray,
    offset: Int,
    baseShift: Long,
    xrefEntries: MutableMap<Int, PdfXrefEntry>,
    maxOutputProvider: () -> Long,
    onDecoded: (Long) -> Unit,
    onEncrypt: () -> Unit,
    work: PdfWork,
): XRefStreamResult? {
    val tok = PdfTokenizer(bytes, start = offset, work = work)
    val idTok = tok.nextToken() as? PdfToken.IntNum ?: return null
    if (idTok.value < 0L) return null
    tok.nextToken() as? PdfToken.IntNum ?: return null
    val objKw = tok.nextToken() as? PdfToken.Keyword ?: return null
    if (objKw.name != "obj") return null
    val stm = tok.parseObject(allowRefs = true) as? PdfObj.Stream ?: return null

    val typeName = (stm.dict.entries["Type"] as? PdfObj.Name)?.value
    if (typeName != "XRef") return null

    val enc = stm.dict.entries["Encrypt"]
    if (enc != null && enc != PdfObj.Null) {
        onEncrypt()
        return XRefStreamResult(stm.dict)
    }

    val maxOut = maxOutputProvider()
    if (maxOut <= 0L) return XRefStreamResult(stm.dict)
    val raw = decodePdfStream(bytes, stm.dataOffset, stm.dataLength, stm.dict, maxOut, work)
        ?: return XRefStreamResult(stm.dict)
    onDecoded(raw.size.toLong())

    val wArr = stm.dict.entries["W"] as? PdfObj.Array ?: return XRefStreamResult(stm.dict)
    if (wArr.items.size < 3) return XRefStreamResult(stm.dict)
    val w1 = (wArr.items[0] as? PdfObj.IntNum)?.value?.toInt() ?: return XRefStreamResult(stm.dict)
    val w2 = (wArr.items[1] as? PdfObj.IntNum)?.value?.toInt() ?: return XRefStreamResult(stm.dict)
    val w3 = (wArr.items[2] as? PdfObj.IntNum)?.value?.toInt() ?: return XRefStreamResult(stm.dict)
    if (w1 !in 0..8 || w2 !in 0..8 || w3 !in 0..8) return XRefStreamResult(stm.dict)
    val rowSize = w1 + w2 + w3
    if (rowSize <= 0) return XRefStreamResult(stm.dict)

    val sizeVal = (stm.dict.entries["Size"] as? PdfObj.IntNum)?.value ?: 0L
    val indexPairs = ArrayList<Pair<Long, Long>>()
    val idxArr = stm.dict.entries["Index"] as? PdfObj.Array
    if (idxArr != null && idxArr.items.size >= 2) {
        var i = 0
        while (i + 1 < idxArr.items.size) {
            val first = (idxArr.items[i] as? PdfObj.IntNum)?.value ?: break
            val count = (idxArr.items[i + 1] as? PdfObj.IntNum)?.value ?: break
            if (first >= 0L && count > 0L) indexPairs.add(first to count)
            i += 2
        }
    } else if (sizeVal > 0L) {
        indexPairs.add(0L to sizeVal)
    }

    var cursor = 0
    for ((firstId, requestedCount) in indexPairs) {
        val remainingRows = ((raw.size - cursor) / rowSize).coerceAtLeast(0).toLong()
        val count = minOf(requestedCount, remainingRows).toInt()
        for (k in 0 until count) {
            if (!work.spend(1L)) break
            val type = if (w1 == 0) 1L else readBigEndianField(raw, cursor, w1)
            val f2 = if (w2 == 0) 0L else readBigEndianField(raw, cursor + w1, w2)
            val f3 = if (w3 == 0) 0L else readBigEndianField(raw, cursor + w1 + w2, w3)
            cursor += rowSize

            val idLong = firstId + k.toLong()
            if (idLong in 0L..Int.MAX_VALUE.toLong()) {
                val id = idLong.toInt()
                if (id !in xrefEntries) {
                    when (type) {
                        0L -> xrefEntries[id] = PdfXrefEntry.Free
                        1L -> xrefEntries[id] = PdfXrefEntry.Uncompressed(f2 + baseShift, f3.toInt())
                        2L -> if (f2 in 1L..Int.MAX_VALUE.toLong()) {
                            xrefEntries[id] = PdfXrefEntry.Compressed(f2.toInt(), f3.toInt())
                        }
                    }
                }
            }
        }
        if (cursor + rowSize > raw.size) break
    }
    return XRefStreamResult(stm.dict)
}

private fun readBigEndianField(data: ByteArray, offset: Int, width: Int): Long {
    var acc = 0L
    for (i in 0 until width) {
        acc = (acc shl 8) or (data[offset + i].toInt() and 0xFF).toLong()
    }
    return acc
}

internal class ScanResult(
    val rootRef: PdfObj?,
    val infoRef: PdfObj?,
    val encrypted: Boolean,
)

internal fun scanAllObjectsIntoXref(
    bytes: ByteArray,
    headerOffset: Int,
    work: PdfWork,
    target: MutableMap<Int, PdfXrefEntry>,
): ScanResult {
    var rootRef: PdfObj? = null
    var infoRef: PdfObj? = null
    var encrypted = false
    var catalogFallback: PdfObj.Ref? = null
    val generations = HashMap<Int, Int>()

    var i = headerOffset.coerceAtLeast(0)
    val end = bytes.size
    while (i < end && !work.exhausted) {
        if ((i and 0xFF) == 0 && !work.spend(1L)) break

        // Detect trailer dictionaries during full scan so /Root and /Encrypt can still be found.
        if (bytes[i].toInt() == 't'.code && startsWithWordAt(bytes, i, TRAILER_BYTES) &&
            (i == 0 || isPdfWhitespace(bytes[i - 1].toInt() and 0xFF))
        ) {
            val tok = PdfTokenizer(bytes, start = i + TRAILER_BYTES.size, work = work)
            val dict = tok.parseObject(allowRefs = true) as? PdfObj.Dict
            if (dict != null) {
                val enc = dict.entries["Encrypt"]
                if (enc != null && enc != PdfObj.Null) encrypted = true
                dict.entries["Root"]?.let { rootRef = it }
                dict.entries["Info"]?.let { infoRef = it }
                i = tok.pos.coerceAtLeast(i + TRAILER_BYTES.size)
                continue
            }
        }

        // Look for "<digits> <ws> <digits> <ws> obj" at start of file or after whitespace/delimiter.
        val b = bytes[i].toInt() and 0xFF
        val atBoundary = i == 0 || isPdfWhitespace(bytes[i - 1].toInt() and 0xFF) || isPdfDelimiter(bytes[i - 1].toInt() and 0xFF)
        if (atBoundary && b in '0'.code..'9'.code) {
            val objStart = i
            val tok = PdfTokenizer(bytes, start = objStart, work = work)
            val t1 = tok.nextToken() as? PdfToken.IntNum
            val t2 = if (t1 != null) tok.nextToken() as? PdfToken.IntNum else null
            val t3 = if (t2 != null) tok.nextToken() as? PdfToken.Keyword else null
            if (t1 != null && t2 != null && t3?.name == "obj" &&
                t1.value in 1L..Int.MAX_VALUE.toLong() && t2.value in 0L..Int.MAX_VALUE.toLong()
            ) {
                val id = t1.value.toInt()
                val gen = t2.value.toInt()
                val prevGen = generations[id] ?: -1
                if (gen >= prevGen) {
                    generations[id] = gen
                    target[id] = PdfXrefEntry.Uncompressed(objStart.toLong(), gen)
                }
                val parsed = tok.parseObject(allowRefs = true)
                if (parsed is PdfObj.Dict && (parsed.entries["Type"] as? PdfObj.Name)?.value == "Catalog") {
                    catalogFallback = PdfObj.Ref(id, gen)
                } else if (parsed is PdfObj.Stream) {
                    if ((parsed.dict.entries["Type"] as? PdfObj.Name)?.value == "XRef") {
                        val enc = parsed.dict.entries["Encrypt"]
                        if (enc != null && enc != PdfObj.Null) encrypted = true
                        parsed.dict.entries["Root"]?.let { rootRef = it }
                        parsed.dict.entries["Info"]?.let { infoRef = it }
                    }
                    // Jump past stream payload so compressed data cannot spoof object headers.
                    i = tok.pos.coerceAtLeast(objStart + 1)
                    continue
                }
                i = tok.pos.coerceAtLeast(objStart + 1)
                continue
            }
        }
        i++
    }

    return ScanResult(
        rootRef = rootRef ?: catalogFallback,
        infoRef = infoRef,
        encrypted = encrypted,
    )
}

internal fun findPdfHeaderOffset(bytes: ByteArray): Int {
    val limit = minOf(bytes.size, 1024) - PDF_HEADER_BYTES.size
    for (i in 0..limit) {
        var match = true
        for (j in PDF_HEADER_BYTES.indices) {
            if (bytes[i + j] != PDF_HEADER_BYTES[j]) {
                match = false
                break
            }
        }
        if (match) return i
    }
    return -1
}

internal fun findLastStartXref(bytes: ByteArray, work: PdfWork): Long? {
    val scanStart = (bytes.size - 2048).coerceAtLeast(0)
    val kwLen = STARTXREF_BYTES.size
    var matchAt = -1
    var i = bytes.size - kwLen
    while (i >= scanStart) {
        if (bytes[i] == STARTXREF_BYTES[0] && startsWithBytesAt(bytes, i, STARTXREF_BYTES)) {
            val prevOk = i == 0 || isPdfWhitespace(bytes[i - 1].toInt() and 0xFF)
            val after = i + kwLen
            val nextOk = after < bytes.size && isPdfWhitespace(bytes[after].toInt() and 0xFF)
            if (prevOk && nextOk) {
                matchAt = i
                break
            }
        }
        i--
    }
    if (matchAt < 0) return null
    val tok = PdfTokenizer(bytes, start = matchAt + kwLen, work = work)
    val offset = (tok.nextToken() as? PdfToken.IntNum)?.value ?: return null
    return if (offset >= 0L) offset else null
}

internal fun looksLikeXrefAt(bytes: ByteArray, offset: Long): Boolean {
    if (offset < 0L || offset >= bytes.size.toLong()) return false
    var i = offset.toInt()
    while (i < bytes.size && isPdfWhitespace(bytes[i].toInt() and 0xFF)) i++
    if (startsWithWordAt(bytes, i, XREF_BYTES)) return true
    val tok = PdfTokenizer(bytes, start = i, end = minOf(bytes.size, i + 256))
    val t1 = tok.nextToken() as? PdfToken.IntNum ?: return false
    val t2 = tok.nextToken() as? PdfToken.IntNum ?: return false
    val t3 = tok.nextToken() as? PdfToken.Keyword ?: return false
    return t1.value >= 0L && t2.value >= 0L && t3.name == "obj"
}

internal fun startsWithWordAt(bytes: ByteArray, offset: Int, word: ByteArray): Boolean {
    if (!startsWithBytesAt(bytes, offset, word)) return false
    val after = offset + word.size
    return after == bytes.size || isPdfWhitespace(bytes[after].toInt() and 0xFF) || isPdfDelimiter(bytes[after].toInt() and 0xFF)
}

internal fun startsWithBytesAt(bytes: ByteArray, offset: Int, target: ByteArray): Boolean {
    if (offset < 0 || offset + target.size > bytes.size) return false
    for (j in target.indices) {
        if (bytes[offset + j] != target[j]) return false
    }
    return true
}

internal val XREF_BYTES = byteArrayOf('x'.code.toByte(), 'r'.code.toByte(), 'e'.code.toByte(), 'f'.code.toByte())
private val PDF_HEADER_BYTES = byteArrayOf('%'.code.toByte(), 'P'.code.toByte(), 'D'.code.toByte(), 'F'.code.toByte(), '-'.code.toByte())
private val TRAILER_BYTES = byteArrayOf(
    't'.code.toByte(), 'r'.code.toByte(), 'a'.code.toByte(), 'i'.code.toByte(),
    'l'.code.toByte(), 'e'.code.toByte(), 'r'.code.toByte(),
)
private val STARTXREF_BYTES = byteArrayOf(
    's'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(), 'r'.code.toByte(),
    't'.code.toByte(), 'x'.code.toByte(), 'r'.code.toByte(), 'e'.code.toByte(), 'f'.code.toByte(),
)
