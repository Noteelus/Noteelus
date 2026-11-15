package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.data.cipher.ByteSink
import com.melanoxy.noteelus.data.services.InflateException
import com.melanoxy.noteelus.data.services.inflate

internal fun decodePdfStream(
    raw: ByteArray,
    offset: Int = 0,
    length: Int = raw.size - offset,
    dict: PdfObj.Dict,
    maxOutput: Long,
    work: PdfWork = PdfWork(10_000_000L),
    resolveObj: (PdfObj?) -> PdfObj? = { it },
): ByteArray? {
    if (maxOutput < 0L || offset < 0 || length < 0 || offset.toLong() + length.toLong() > raw.size.toLong()) {
        return null
    }
    val filterObj = resolveObj(dict.entries["Filter"] ?: dict.entries["F"])
    val filters = extractFilterNames(filterObj, resolveObj) ?: return null
    if (filters.isEmpty()) {
        if (length.toLong() > maxOutput) return null
        return raw.copyOfRange(offset, offset + length)
    }

    val parmsObj = resolveObj(dict.entries["DecodeParms"] ?: dict.entries["DP"])
    val parmsList = extractDecodeParms(parmsObj, filters.size, resolveObj) ?: return null

    var current = raw
    var curOff = offset
    var curLen = length

    for (i in filters.indices) {
        if (work.exhausted) return null
        val name = filters[i]
        val parms = parmsList[i]
        val decoded = when (name) {
            "FlateDecode", "Fl" -> {
                val rawOut = decodeFlate(current, curOff, curLen, maxOutput, work) ?: return null
                applyPredictor(rawOut, parms, maxOutput, work)
            }
            "ASCIIHexDecode", "AHx" -> decodeAsciiHex(current, curOff, curLen, maxOutput, work)
            "ASCII85Decode", "A85" -> decodeAscii85(current, curOff, curLen, maxOutput, work)
            "LZWDecode", "LZW" -> {
                val rawOut = decodeLzw(current, curOff, curLen, parms, maxOutput, work) ?: return null
                applyPredictor(rawOut, parms, maxOutput, work)
            }
            "RunLengthDecode", "RL" -> decodeRunLength(current, curOff, curLen, maxOutput, work)
            else -> null
        } ?: return null

        if (decoded.size.toLong() > maxOutput) return null
        current = decoded
        curOff = 0
        curLen = decoded.size
    }
    return if (curOff == 0 && curLen == current.size) current else current.copyOfRange(curOff, curOff + curLen)
}

private fun extractFilterNames(obj: PdfObj?, resolveObj: (PdfObj?) -> PdfObj?): List<String>? = when (obj) {
    null, PdfObj.Null -> emptyList()
    is PdfObj.Name -> listOf(obj.value)
    is PdfObj.Array -> {
        if (obj.items.size > MAX_FILTER_CHAIN) {
            null
        } else {
            val out = ArrayList<String>(obj.items.size)
            for (item in obj.items) {
                val name = (resolveObj(item) as? PdfObj.Name)?.value ?: return null
                out.add(name)
            }
            out
        }
    }
    else -> null
}

private fun extractDecodeParms(
    obj: PdfObj?,
    count: Int,
    resolveObj: (PdfObj?) -> PdfObj?,
): List<PdfObj.Dict?>? = when (obj) {
    null, PdfObj.Null -> List(count) { null }
    is PdfObj.Dict -> List(count) { i -> if (i == 0) obj else null }
    is PdfObj.Array -> {
        val out = ArrayList<PdfObj.Dict?>(count)
        for (i in 0 until count) {
            val item = if (i < obj.items.size) resolveObj(obj.items[i]) else null
            when (item) {
                null, PdfObj.Null -> out.add(null)
                is PdfObj.Dict -> out.add(item)
                else -> return null
            }
        }
        out
    }
    else -> null
}

private fun decodeFlate(
    input: ByteArray,
    offset: Int,
    length: Int,
    maxOutput: Long,
    work: PdfWork,
): ByteArray? {
    if (length < 2) return null
    val cmf = input[offset].toInt() and 0xFF
    val flg = input[offset + 1].toInt() and 0xFF
    if ((cmf and 0x0F) != 8 || (cmf ushr 4) > 7) return null
    if (((cmf shl 8) or flg) % 31 != 0) return null
    if ((flg and 0x20) != 0) return null // Reject zlib streams requesting a preset dictionary (FDICT).

    val out = PdfByteArrayBuilder(minOf(length * 2, 65536).coerceAtLeast(64))
    val sink = ByteSink { buf, off, len ->
        if (out.size.toLong() + len.toLong() > maxOutput) {
            throw InflateException("limit")
        }
        if (!work.spend(len.toLong().coerceAtLeast(1L))) {
            throw InflateException("work")
        }
        out.appendBytes(buf, off, len)
    }
    return try {
        inflate(input, offset + 2, offset + length, maxOutput, sink)
        out.toByteArray()
    } catch (_: InflateException) {
        null
    }
}

private fun applyPredictor(
    data: ByteArray,
    parms: PdfObj.Dict?,
    maxOutput: Long,
    work: PdfWork,
): ByteArray? {
    if (parms == null) return data
    val predictor = (parms.entries["Predictor"] as? PdfObj.IntNum)?.value?.toInt() ?: 1
    if (predictor <= 1) return data

    val colors = ((parms.entries["Colors"] as? PdfObj.IntNum)?.value ?: 1L).toInt()
    val bpc = ((parms.entries["BitsPerComponent"] as? PdfObj.IntNum)?.value ?: 8L).toInt()
    val columns = ((parms.entries["Columns"] as? PdfObj.IntNum)?.value ?: 1L)
    if (colors !in 1..64 || columns !in 1L..10_000_000L) return null
    if (bpc != 8 && bpc != 16) return null

    val rowBits = columns * colors.toLong() * bpc.toLong()
    val rowBytesLong = (rowBits + 7L) / 8L
    if (rowBytesLong <= 0L || rowBytesLong > maxOutput) return null
    val rowBytes = rowBytesLong.toInt()
    if (data.isEmpty()) return data

    if (predictor == 2) {
        if (data.size % rowBytes != 0) return null
        val out = data.copyOf()
        val rows = out.size / rowBytes
        if (!work.spend(out.size.toLong())) return null
        if (bpc == 8) {
            for (r in 0 until rows) {
                val base = r * rowBytes
                for (i in colors until rowBytes) {
                    val left = out[base + i - colors].toInt() and 0xFF
                    val cur = out[base + i].toInt() and 0xFF
                    out[base + i] = ((cur + left) and 0xFF).toByte()
                }
            }
        } else {
            val step = colors * 2
            val colCount = columns.toInt()
            for (r in 0 until rows) {
                val base = r * rowBytes
                for (col in 1 until colCount) {
                    for (c in 0 until colors) {
                        val idx = base + col * step + c * 2
                        val prevIdx = idx - step
                        val cur = ((out[idx].toInt() and 0xFF) shl 8) or (out[idx + 1].toInt() and 0xFF)
                        val left = ((out[prevIdx].toInt() and 0xFF) shl 8) or (out[prevIdx + 1].toInt() and 0xFF)
                        val sum = (cur + left) and 0xFFFF
                        out[idx] = (sum ushr 8).toByte()
                        out[idx + 1] = (sum and 0xFF).toByte()
                    }
                }
            }
        }
        return out
    }

    if (predictor in 10..15) {
        val strideLong = rowBytesLong + 1L
        if (data.size.toLong() % strideLong != 0L) return null
        val stride = strideLong.toInt()
        val rows = data.size / stride
        val outSize = rows.toLong() * rowBytesLong
        if (outSize > maxOutput) return null
        if (!work.spend(outSize)) return null

        val bpp = (colors * bpc + 7) / 8
        val out = ByteArray(outSize.toInt())
        var src = 0
        for (r in 0 until rows) {
            val tag = data[src++].toInt() and 0xFF
            val curBase = r * rowBytes
            val prevBase = (r - 1) * rowBytes
            when (tag) {
                0 -> data.copyInto(out, destinationOffset = curBase, startIndex = src, endIndex = src + rowBytes)
                1 -> {
                    for (i in 0 until rowBytes) {
                        val raw = data[src + i].toInt() and 0xFF
                        val left = if (i >= bpp) (out[curBase + i - bpp].toInt() and 0xFF) else 0
                        out[curBase + i] = ((raw + left) and 0xFF).toByte()
                    }
                }
                2 -> {
                    for (i in 0 until rowBytes) {
                        val raw = data[src + i].toInt() and 0xFF
                        val up = if (r > 0) (out[prevBase + i].toInt() and 0xFF) else 0
                        out[curBase + i] = ((raw + up) and 0xFF).toByte()
                    }
                }
                3 -> {
                    for (i in 0 until rowBytes) {
                        val raw = data[src + i].toInt() and 0xFF
                        val left = if (i >= bpp) (out[curBase + i - bpp].toInt() and 0xFF) else 0
                        val up = if (r > 0) (out[prevBase + i].toInt() and 0xFF) else 0
                        out[curBase + i] = ((raw + ((left + up) ushr 1)) and 0xFF).toByte()
                    }
                }
                4 -> {
                    for (i in 0 until rowBytes) {
                        val raw = data[src + i].toInt() and 0xFF
                        val a = if (i >= bpp) (out[curBase + i - bpp].toInt() and 0xFF) else 0
                        val b = if (r > 0) (out[prevBase + i].toInt() and 0xFF) else 0
                        val c = if (r > 0 && i >= bpp) (out[prevBase + i - bpp].toInt() and 0xFF) else 0
                        val p = a + b - c
                        val pa = kotlin.math.abs(p - a)
                        val pb = kotlin.math.abs(p - b)
                        val pc = kotlin.math.abs(p - c)
                        val pr = when {
                            pa <= pb && pa <= pc -> a
                            pb <= pc -> b
                            else -> c
                        }
                        out[curBase + i] = ((raw + pr) and 0xFF).toByte()
                    }
                }
                else -> return null
            }
            src += rowBytes
        }
        return out
    }

    return null
}

private fun decodeAsciiHex(
    input: ByteArray,
    offset: Int,
    length: Int,
    maxOutput: Long,
    work: PdfWork,
): ByteArray? {
    val end = offset + length
    val out = PdfByteArrayBuilder(length / 2 + 1)
    var high = -1
    var sawEod = false
    var i = offset
    while (i < end && !work.exhausted) {
        if ((i and 0xFF) == 0 && !work.spend(1L)) return null
        val b = input[i++].toInt() and 0xFF
        if (b == '>'.code) {
            sawEod = true
            break
        }
        if (isPdfWhitespace(b)) continue
        val nib = pdfHexValue(b)
        if (nib < 0) return null
        if (high < 0) {
            high = nib
        } else {
            if (out.size.toLong() + 1L > maxOutput) return null
            out.append((high shl 4) or nib)
            high = -1
        }
    }
    if (!sawEod) return null
    if (high >= 0) {
        if (out.size.toLong() + 1L > maxOutput) return null
        out.append(high shl 4)
    }
    return out.toByteArray()
}

private fun decodeAscii85(
    input: ByteArray,
    offset: Int,
    length: Int,
    maxOutput: Long,
    work: PdfWork,
): ByteArray? {
    val end = offset + length
    var i = offset
    while (i < end && isPdfWhitespace(input[i].toInt() and 0xFF)) i++
    if (i + 1 < end && input[i].toInt() == '<'.code && input[i + 1].toInt() == '~'.code) {
        i += 2
    }

    val out = PdfByteArrayBuilder((length * 4) / 5 + 4)
    val digits = IntArray(5)
    var count = 0
    var sawEod = false

    while (i < end && !work.exhausted) {
        if ((i and 0xFF) == 0 && !work.spend(1L)) return null
        val b = input[i++].toInt() and 0xFF
        if (isPdfWhitespace(b)) continue
        if (b == '~'.code) {
            if (i < end && input[i].toInt() == '>'.code) {
                sawEod = true
                break
            }
            return null
        }
        if (b == 'z'.code) {
            if (count != 0) return null
            if (out.size.toLong() + 4L > maxOutput) return null
            out.append(0)
            out.append(0)
            out.append(0)
            out.append(0)
            continue
        }
        if (b !in '!'.code..'u'.code) return null
        digits[count++] = b - '!'.code
        if (count == 5) {
            var acc = 0L
            for (k in 0..4) acc = acc * 85L + digits[k].toLong()
            if (acc > 0xFFFFFFFFL) return null
            if (out.size.toLong() + 4L > maxOutput) return null
            out.append(((acc ushr 24) and 0xFF).toInt())
            out.append(((acc ushr 16) and 0xFF).toInt())
            out.append(((acc ushr 8) and 0xFF).toInt())
            out.append((acc and 0xFF).toInt())
            count = 0
        }
    }

    if (!sawEod || count == 1) return null
    if (count in 2..4) {
        for (k in count until 5) digits[k] = 84 // Pad missing tuples with 'u' (value 84).
        var acc = 0L
        for (k in 0..4) acc = acc * 85L + digits[k].toLong()
        if (acc > 0xFFFFFFFFL) return null
        val emit = count - 1
        if (out.size.toLong() + emit.toLong() > maxOutput) return null
        for (k in 0 until emit) {
            val shift = 24 - k * 8
            out.append(((acc ushr shift) and 0xFF).toInt())
        }
    }
    return out.toByteArray()
}

private fun decodeLzw(
    input: ByteArray,
    offset: Int,
    length: Int,
    parms: PdfObj.Dict?,
    maxOutput: Long,
    work: PdfWork,
): ByteArray? {
    val earlyChange = if ((parms?.entries?.get("EarlyChange") as? PdfObj.IntNum)?.value == 0L) 0 else 1
    val end = offset + length
    var bytePos = offset
    var bitBuf = 0
    var bitCount = 0

    fun readBits(width: Int): Int {
        while (bitCount < width) {
            if (bytePos >= end) return -1
            bitBuf = (bitBuf shl 8) or (input[bytePos++].toInt() and 0xFF)
            bitCount += 8
        }
        bitCount -= width
        val mask = (1 shl width) - 1
        val code = (bitBuf ushr bitCount) and mask
        bitBuf = bitBuf and ((1 shl bitCount) - 1)
        return code
    }

    val prefix = IntArray(4096) { -1 }
    val firstByte = IntArray(4096)
    val lastByte = IntArray(4096)
    val seqLen = IntArray(4096)
    for (c in 0..255) {
        firstByte[c] = c
        lastByte[c] = c
        seqLen[c] = 1
    }

    var nextCode = 258
    var codeWidth = 9
    var prevCode = -1
    var sawEod = false
    val out = PdfByteArrayBuilder(minOf(length * 2, 65536).coerceAtLeast(64))
    val scratch = ByteArray(4096)

    fun emitEntry(code: Int): Boolean {
        val len = seqLen[code]
        if (len <= 0 || out.size.toLong() + len.toLong() > maxOutput) return false
        if (!work.spend(len.toLong())) return false
        var cur = code
        for (idx in len - 1 downTo 0) {
            scratch[idx] = lastByte[cur].toByte()
            cur = prefix[cur]
        }
        out.appendBytes(scratch, 0, len)
        return true
    }

    while (!work.exhausted) {
        val code = readBits(codeWidth)
        if (code < 0) break
        if (code == 257) {
            sawEod = true
            break
        }
        if (code == 256) {
            nextCode = 258
            codeWidth = 9
            prevCode = -1
            continue
        }
        if (prevCode < 0) {
            if (code > 255) return null
            if (!emitEntry(code)) return null
            prevCode = code
            continue
        }
        val extraByte = when {
            code < nextCode -> {
                if (!emitEntry(code)) return null
                firstByte[code]
            }
            code == nextCode -> {
                val c0 = firstByte[prevCode]
                if (!emitEntry(prevCode)) return null
                if (out.size.toLong() + 1L > maxOutput) return null
                out.append(c0)
                c0
            }
            else -> return null
        }

        if (nextCode < 4096) {
            prefix[nextCode] = prevCode
            firstByte[nextCode] = firstByte[prevCode]
            lastByte[nextCode] = extraByte
            seqLen[nextCode] = seqLen[prevCode] + 1
            nextCode++
            val threshold = (1 shl codeWidth) - earlyChange
            if (nextCode >= threshold && codeWidth < 12) {
                codeWidth++
            }
        }
        prevCode = code
    }
    return if (sawEod) out.toByteArray() else null
}

private fun decodeRunLength(
    input: ByteArray,
    offset: Int,
    length: Int,
    maxOutput: Long,
    work: PdfWork,
): ByteArray? {
    val end = offset + length
    var i = offset
    val out = PdfByteArrayBuilder(length)
    var sawEod = false
    while (i < end && !work.exhausted) {
        val b = input[i++].toInt() and 0xFF
        if (b == 128) {
            sawEod = true
            break
        }
        if (b < 128) {
            val count = b + 1
            if (i + count > end) return null
            if (out.size.toLong() + count.toLong() > maxOutput) return null
            if (!work.spend(count.toLong())) return null
            out.appendBytes(input, i, count)
            i += count
        } else {
            if (i >= end) return null
            val rep = input[i++].toInt() and 0xFF
            val count = 257 - b
            if (out.size.toLong() + count.toLong() > maxOutput) return null
            if (!work.spend(count.toLong())) return null
            repeat(count) { out.append(rep) }
        }
    }
    return if (sawEod) out.toByteArray() else null
}

private const val MAX_FILTER_CHAIN = 8
