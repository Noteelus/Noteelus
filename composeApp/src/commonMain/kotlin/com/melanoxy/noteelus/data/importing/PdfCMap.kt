package com.melanoxy.noteelus.data.importing

internal class PdfCMap(
    private val codeSpaceRanges: List<CodeSpaceRange> = emptyList(),
    private val unicodeEntries: Map<Long, String> = emptyMap(),
    private val cidEntries: Map<Long, Int> = emptyMap(),
) {
    internal class CodeSpaceRange(
        val length: Int,
        val lo: ByteArray,
        val hi: ByteArray,
    )

    fun nextCodeLength(bytes: ByteArray, offset: Int, defaultLen: Int): Int {
        val rem = bytes.size - offset
        if (rem <= 0) return 0
        for (range in codeSpaceRanges) {
            if (range.length <= rem && matchesRange(bytes, offset, range)) {
                return range.length
            }
        }
        return defaultLen.coerceIn(1, rem)
    }

    fun unicodeOf(codeLen: Int, code: Int): String? =
        unicodeEntries[packKey(codeLen, code)]

    fun cidOf(codeLen: Int, code: Int): Int? =
        cidEntries[packKey(codeLen, code)]

    val hasUnicodeMappings: Boolean
        get() = unicodeEntries.isNotEmpty()

    private fun matchesRange(bytes: ByteArray, offset: Int, range: CodeSpaceRange): Boolean {
        for (i in 0 until range.length) {
            val b = bytes[offset + i].toInt() and 0xFF
            val lo = range.lo[i].toInt() and 0xFF
            val hi = range.hi[i].toInt() and 0xFF
            if (b !in lo..hi) return false
        }
        return true
    }
}

internal fun parsePdfCMap(
    bytes: ByteArray,
    work: PdfWork = PdfWork(10_000_000L),
): PdfCMap {
    if (bytes.isEmpty() || bytes.size > MAX_CMAP_BYTES) return PdfCMap()
    val ranges = ArrayList<PdfCMap.CodeSpaceRange>()
    val unicodeEntries = HashMap<Long, String>()
    val cidEntries = HashMap<Long, Int>()
    val tok = PdfTokenizer(bytes, work = work)

    while (!work.exhausted && unicodeEntries.size + cidEntries.size < MAX_CMAP_ENTRIES) {
        val t = tok.nextToken()
        if (t == PdfToken.Eof) break
        val kw = (t as? PdfToken.Keyword)?.name ?: continue
        when (kw) {
            "begincodespacerange" -> readCodespaceRanges(tok, ranges, work)
            "beginbfchar" -> readBfChars(tok, unicodeEntries, work)
            "beginbfrange" -> readBfRanges(tok, unicodeEntries, work)
            "begincidchar" -> readCidChars(tok, cidEntries, work)
            "begincidrange" -> readCidRanges(tok, cidEntries, work)
        }
    }
    return PdfCMap(ranges, unicodeEntries, cidEntries)
}

private fun readCodespaceRanges(
    tok: PdfTokenizer,
    out: MutableList<PdfCMap.CodeSpaceRange>,
    work: PdfWork,
) {
    while (!work.exhausted && out.size < 256) {
        val t1 = tok.nextToken()
        if (t1 == PdfToken.Eof || (t1 is PdfToken.Keyword && t1.name == "endcodespacerange")) break
        val s1 = t1 as? PdfToken.Str ?: continue
        val s2 = tok.nextToken() as? PdfToken.Str ?: break
        if (s1.bytes.size == s2.bytes.size && s1.bytes.size in 1..4) {
            out.add(PdfCMap.CodeSpaceRange(s1.bytes.size, s1.bytes, s2.bytes))
        }
    }
}

private fun readBfChars(
    tok: PdfTokenizer,
    out: MutableMap<Long, String>,
    work: PdfWork,
) {
    while (!work.exhausted && out.size < MAX_CMAP_ENTRIES) {
        val t1 = tok.nextToken()
        if (t1 == PdfToken.Eof || (t1 is PdfToken.Keyword && t1.name == "endbfchar")) break
        val src = t1 as? PdfToken.Str ?: continue
        if (src.bytes.size !in 1..4) {
            tok.nextToken()
            continue
        }
        val code = bytesToIntCode(src.bytes)
        val uni = readBfDestination(tok.nextToken()) ?: continue
        out[packKey(src.bytes.size, code)] = uni
    }
}

private fun readBfRanges(
    tok: PdfTokenizer,
    out: MutableMap<Long, String>,
    work: PdfWork,
) {
    while (!work.exhausted && out.size < MAX_CMAP_ENTRIES) {
        val t1 = tok.nextToken()
        if (t1 == PdfToken.Eof || (t1 is PdfToken.Keyword && t1.name == "endbfrange")) break
        val lo = t1 as? PdfToken.Str ?: continue
        val hi = tok.nextToken() as? PdfToken.Str ?: break
        val dstTok = tok.nextToken()
        if (lo.bytes.size != hi.bytes.size || lo.bytes.size !in 1..4) {
            if (dstTok == PdfToken.ArrayStart) skipArrayTokens(tok, work)
            continue
        }
        val codeLen = lo.bytes.size
        val loVal = bytesToUnsignedLong(lo.bytes)
        val hiVal = bytesToUnsignedLong(hi.bytes)

        when (dstTok) {
            is PdfToken.Str -> {
                if (loVal > hiVal) continue
                val remaining = (MAX_CMAP_ENTRIES - out.size).toLong().coerceAtLeast(0L)
                val count = minOf(hiVal - loVal + 1L, MAX_RANGE_SPAN, remaining).toInt()
                val dstBytes = dstTok.bytes.copyOf()
                for (i in 0 until count) {
                    if (!work.spend(1L)) break
                    val uni = decodeCMapUtf16Bytes(dstBytes)
                    if (uni != null) {
                        out[packKey(codeLen, (loVal + i.toLong()).toInt())] = uni
                    }
                    if (i + 1 < count && !incrementBigEndianBytes(dstBytes)) break
                }
            }
            PdfToken.ArrayStart -> {
                var idx = 0L
                val maxIdx = hiVal - loVal
                while (!work.exhausted && out.size < MAX_CMAP_ENTRIES) {
                    val elem = tok.nextToken()
                    if (elem == PdfToken.Eof || elem == PdfToken.ArrayEnd) break
                    if (idx in 0L..maxIdx && idx < MAX_RANGE_SPAN) {
                        val uni = readBfDestination(elem)
                        if (uni != null) {
                            out[packKey(codeLen, (loVal + idx).toInt())] = uni
                        }
                    }
                    idx++
                }
            }
            else -> Unit
        }
    }
}

private fun readCidChars(
    tok: PdfTokenizer,
    out: MutableMap<Long, Int>,
    work: PdfWork,
) {
    while (!work.exhausted && out.size < MAX_CMAP_ENTRIES) {
        val t1 = tok.nextToken()
        if (t1 == PdfToken.Eof || (t1 is PdfToken.Keyword && t1.name == "endcidchar")) break
        val src = t1 as? PdfToken.Str ?: continue
        val cidTok = tok.nextToken() as? PdfToken.IntNum ?: break
        if (src.bytes.size in 1..4) {
            out[packKey(src.bytes.size, bytesToIntCode(src.bytes))] = cidTok.value.toInt()
        }
    }
}

private fun readCidRanges(
    tok: PdfTokenizer,
    out: MutableMap<Long, Int>,
    work: PdfWork,
) {
    while (!work.exhausted && out.size < MAX_CMAP_ENTRIES) {
        val t1 = tok.nextToken()
        if (t1 == PdfToken.Eof || (t1 is PdfToken.Keyword && t1.name == "endcidrange")) break
        val lo = t1 as? PdfToken.Str ?: continue
        val hi = tok.nextToken() as? PdfToken.Str ?: break
        val cidTok = tok.nextToken() as? PdfToken.IntNum ?: break
        if (lo.bytes.size != hi.bytes.size || lo.bytes.size !in 1..4) continue
        val loVal = bytesToUnsignedLong(lo.bytes)
        val hiVal = bytesToUnsignedLong(hi.bytes)
        if (loVal > hiVal) continue
        val remaining = (MAX_CMAP_ENTRIES - out.size).toLong().coerceAtLeast(0L)
        val count = minOf(hiVal - loVal + 1L, MAX_RANGE_SPAN, remaining).toInt()
        val baseCid = cidTok.value.toInt()
        for (i in 0 until count) {
            if (!work.spend(1L)) break
            out[packKey(lo.bytes.size, (loVal + i.toLong()).toInt())] = baseCid + i
        }
    }
}

private fun skipArrayTokens(tok: PdfTokenizer, work: PdfWork) {
    while (!work.exhausted) {
        val elem = tok.nextToken()
        if (elem == PdfToken.Eof || elem == PdfToken.ArrayEnd) break
    }
}

private fun readBfDestination(tok: PdfToken): String? = when (tok) {
    is PdfToken.Str -> decodeCMapUtf16Bytes(tok.bytes)
    is PdfToken.Name -> glyphNameToUnicode(tok.value)
    else -> null
}

private fun decodeCMapUtf16Bytes(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return null
    if (bytes.size == 1) {
        val ch = (bytes[0].toInt() and 0xFF).toChar()
        return ch.toString()
    }
    val sb = StringBuilder(bytes.size / 2)
    var i = 0
    while (i + 1 < bytes.size) {
        val unit = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
        sb.append(unit.toChar())
        i += 2
    }
    return if (sb.isEmpty()) null else sb.toString()
}

private fun incrementBigEndianBytes(bytes: ByteArray): Boolean {
    for (i in bytes.lastIndex downTo 0) {
        val next = (bytes[i].toInt() and 0xFF) + 1
        if (next <= 0xFF) {
            bytes[i] = next.toByte()
            return true
        }
        bytes[i] = 0
    }
    return false
}

internal fun bytesToIntCode(bytes: ByteArray, offset: Int = 0, len: Int = bytes.size): Int {
    var acc = 0
    for (i in 0 until len) {
        acc = (acc shl 8) or (bytes[offset + i].toInt() and 0xFF)
    }
    return acc
}

private fun bytesToUnsignedLong(bytes: ByteArray): Long {
    var acc = 0L
    for (b in bytes) {
        acc = (acc shl 8) or (b.toInt() and 0xFF).toLong()
    }
    return acc
}

private fun packKey(codeLen: Int, code: Int): Long =
    ((codeLen.toLong() and 0xFL) shl 32) or (code.toLong() and 0xFFFFFFFFL)

private const val MAX_CMAP_BYTES = 1_048_576
private const val MAX_CMAP_ENTRIES = 100_000
private const val MAX_RANGE_SPAN = 65_536L
