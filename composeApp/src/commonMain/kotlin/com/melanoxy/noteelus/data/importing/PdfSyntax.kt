package com.melanoxy.noteelus.data.importing

internal class PdfWork(val limit: Long) {
    var spent: Long = 0L
        private set

    val exhausted: Boolean
        get() = spent >= limit

    fun spend(units: Long = 1L): Boolean {
        spent += units
        return spent <= limit
    }

    fun remaining(): Long = (limit - spent).coerceAtLeast(0L)
}

internal sealed interface PdfObj {
    data object Null : PdfObj
    data class Bool(val value: Boolean) : PdfObj
    data class IntNum(val value: Long) : PdfObj
    data class RealNum(val value: Double) : PdfObj

    class Str(val bytes: ByteArray) : PdfObj {
        override fun equals(other: Any?): Boolean = other is Str && bytes.contentEquals(other.bytes)
        override fun hashCode(): Int = bytes.contentHashCode()
        override fun toString(): String = "Str(${bytes.size}B)"
    }

    data class Name(val value: String) : PdfObj

    class Array(val items: List<PdfObj>) : PdfObj {
        override fun equals(other: Any?): Boolean = other is Array && items == other.items
        override fun hashCode(): Int = items.hashCode()
        override fun toString(): String = "Array($items)"
    }

    class Dict(val entries: Map<String, PdfObj>) : PdfObj {
        override fun equals(other: Any?): Boolean = other is Dict && entries == other.entries
        override fun hashCode(): Int = entries.hashCode()
        override fun toString(): String = "Dict($entries)"
    }

    data class Ref(val objNum: Int, val gen: Int) : PdfObj

    class Stream(val dict: Dict, val dataOffset: Int, val dataLength: Int) : PdfObj {
        override fun equals(other: Any?): Boolean =
            other is Stream && dict == other.dict && dataOffset == other.dataOffset && dataLength == other.dataLength

        override fun hashCode(): Int = 31 * (31 * dict.hashCode() + dataOffset) + dataLength
        override fun toString(): String = "Stream(len=$dataLength, dict=$dict)"
    }
}

internal sealed interface PdfToken {
    data class Keyword(val name: String) : PdfToken
    data class Name(val value: String) : PdfToken
    class Str(val bytes: ByteArray) : PdfToken
    data class IntNum(val value: Long) : PdfToken
    data class RealNum(val value: Double) : PdfToken
    data object ArrayStart : PdfToken
    data object ArrayEnd : PdfToken
    data object DictStart : PdfToken
    data object DictEnd : PdfToken
    data object Eof : PdfToken
}

private data class QueuedToken(val token: PdfToken, val startPos: Int, val endPos: Int)

internal class PdfTokenizer(
    val bytes: ByteArray,
    start: Int = 0,
    end: Int = bytes.size,
    val work: PdfWork = PdfWork(10_000_000L),
) {
    val end: Int = end.coerceIn(0, bytes.size)
    var pos: Int = start.coerceIn(0, this.end)
    private val lookahead = ArrayDeque<QueuedToken>(3)

    fun nextToken(): PdfToken {
        if (lookahead.isNotEmpty()) {
            val next = lookahead.removeFirst()
            pos = next.endPos
            return next.token
        }
        return readTokenDirect()
    }

    private fun peekTokenAt(offset: Int): QueuedToken {
        while (lookahead.size <= offset) {
            val savedPos = pos
            if (lookahead.isNotEmpty()) pos = lookahead.last().endPos
            skipWhitespaceAndComments()
            val tokStart = pos
            val tok = readTokenNoSkip()
            val tokEnd = pos
            lookahead.addLast(QueuedToken(tok, tokStart, tokEnd))
            pos = savedPos
        }
        return lookahead[offset]
    }

    private fun consumeLookahead(count: Int) {
        repeat(count) {
            if (lookahead.isNotEmpty()) {
                pos = lookahead.removeFirst().endPos
            }
        }
    }

    private fun readTokenDirect(): PdfToken {
        skipWhitespaceAndComments()
        return readTokenNoSkip()
    }

    private fun readTokenNoSkip(): PdfToken {
        if (pos >= end || work.exhausted) return PdfToken.Eof
        if (!work.spend(1L)) return PdfToken.Eof

        val b = bytes[pos].toInt() and 0xFF
        return when (b) {
            '('.code -> PdfToken.Str(readLiteralString())
            '<'.code -> {
                if (pos + 1 < end && bytes[pos + 1].toInt() == '<'.code) {
                    pos += 2
                    PdfToken.DictStart
                } else {
                    PdfToken.Str(readHexString())
                }
            }
            '>'.code -> {
                if (pos + 1 < end && bytes[pos + 1].toInt() == '>'.code) {
                    pos += 2
                    PdfToken.DictEnd
                } else {
                    pos++
                    PdfToken.Keyword(">")
                }
            }
            '['.code -> {
                pos++
                PdfToken.ArrayStart
            }
            ']'.code -> {
                pos++
                PdfToken.ArrayEnd
            }
            '/'.code -> PdfToken.Name(readName())
            ')'.code, '{'.code, '}'.code -> {
                pos++
                PdfToken.Keyword(b.toChar().toString())
            }
            else -> readWordOrNumber()
        }
    }

    fun skipWhitespaceAndComments() {
        while (pos < end && !work.exhausted) {
            val b = bytes[pos].toInt() and 0xFF
            if (isPdfWhitespace(b)) {
                pos++
                if ((pos and 0xFF) == 0 && !work.spend(1L)) return
            } else if (b == '%'.code) {
                pos++
                while (pos < end && !work.exhausted) {
                    val c = bytes[pos].toInt() and 0xFF
                    pos++
                    if ((pos and 0xFF) == 0 && !work.spend(1L)) return
                    if (c == '\r'.code || c == '\n'.code) break
                }
            } else {
                break
            }
        }
    }

    private fun readLiteralString(): ByteArray {
        pos++ // Consume opening '('.
        val out = PdfByteArrayBuilder(32)
        var parenDepth = 1
        while (pos < end && parenDepth > 0 && !work.exhausted) {
            if (!work.spend(1L)) break
            val b = bytes[pos++].toInt() and 0xFF
            when (b) {
                '('.code -> {
                    parenDepth++
                    out.append(b)
                }
                ')'.code -> {
                    parenDepth--
                    if (parenDepth > 0) out.append(b)
                }
                '\r'.code -> {
                    if (pos < end && bytes[pos].toInt() == '\n'.code) pos++
                    out.append('\n'.code)
                }
                '\\'.code -> {
                    if (pos >= end) break
                    val esc = bytes[pos++].toInt() and 0xFF
                    when (esc) {
                        'n'.code -> out.append('\n'.code)
                        'r'.code -> out.append('\r'.code)
                        't'.code -> out.append('\t'.code)
                        'b'.code -> out.append('\b'.code)
                        'f'.code -> out.append(0x0C)
                        '('.code, ')'.code, '\\'.code -> out.append(esc)
                        '\r'.code -> {
                            // Line continuation ignores the backslash and the following EOL.
                            if (pos < end && bytes[pos].toInt() == '\n'.code) pos++
                        }
                        '\n'.code -> Unit
                        in '0'.code..'7'.code -> {
                            var oct = esc - '0'.code
                            if (pos < end) {
                                val d2 = bytes[pos].toInt() and 0xFF
                                if (d2 in '0'.code..'7'.code) {
                                    pos++
                                    oct = (oct shl 3) or (d2 - '0'.code)
                                    if (pos < end) {
                                        val d3 = bytes[pos].toInt() and 0xFF
                                        if (d3 in '0'.code..'7'.code) {
                                            pos++
                                            oct = (oct shl 3) or (d3 - '0'.code)
                                        }
                                    }
                                }
                            }
                            out.append(oct and 0xFF)
                        }
                        else -> out.append(esc)
                    }
                }
                else -> out.append(b)
            }
        }
        return out.toByteArray()
    }

    private fun readHexString(): ByteArray {
        pos++ // Consume opening '<'.
        val out = PdfByteArrayBuilder(16)
        var highNibble = -1
        while (pos < end && !work.exhausted) {
            if (!work.spend(1L)) break
            val b = bytes[pos++].toInt() and 0xFF
            if (b == '>'.code) break
            if (isPdfWhitespace(b)) continue
            val nib = pdfHexValue(b)
            if (nib < 0) continue
            if (highNibble < 0) {
                highNibble = nib
            } else {
                out.append((highNibble shl 4) or nib)
                highNibble = -1
            }
        }
        if (highNibble >= 0) {
            out.append(highNibble shl 4)
        }
        return out.toByteArray()
    }

    private fun readName(): String {
        pos++ // Consume leading '/'.
        val raw = PdfByteArrayBuilder(16)
        while (pos < end && !work.exhausted) {
            val b = bytes[pos].toInt() and 0xFF
            if (isPdfWhitespace(b) || isPdfDelimiter(b)) break
            pos++
            if (!work.spend(1L)) break
            if (b == '#'.code && pos + 1 < end) {
                val h1 = pdfHexValue(bytes[pos].toInt() and 0xFF)
                val h2 = pdfHexValue(bytes[pos + 1].toInt() and 0xFF)
                if (h1 >= 0 && h2 >= 0) {
                    raw.append((h1 shl 4) or h2)
                    pos += 2
                    continue
                }
            }
            raw.append(b)
        }
        val arr = raw.toByteArray()
        return try {
            arr.decodeToString(throwOnInvalidSequence = true)
        } catch (_: Exception) {
            buildString(arr.size) {
                for (c in arr) append((c.toInt() and 0xFF).toChar())
            }
        }
    }

    private fun readWordOrNumber(): PdfToken {
        val startPos = pos
        while (pos < end && !work.exhausted) {
            val b = bytes[pos].toInt() and 0xFF
            if (isPdfWhitespace(b) || isPdfDelimiter(b)) break
            pos++
            if ((pos and 0xFF) == 0 && !work.spend(1L)) break
        }
        val len = pos - startPos
        parseNumberToken(bytes, startPos, len)?.let { return it }
        val word = buildString(len) {
            for (i in startPos until pos) {
                append((bytes[i].toInt() and 0xFF).toChar())
            }
        }
        return PdfToken.Keyword(word)
    }

    fun parseObject(
        allowRefs: Boolean = true,
        stopOnContentOperator: Boolean = false,
        resolveLength: ((PdfObj.Ref) -> PdfObj?)? = null,
    ): PdfObj? {
        val first = peekTokenAt(0)
        if (first.token == PdfToken.Eof) return null
        consumeLookahead(1)
        return parseFromToken(
            token = first.token,
            startPos = first.startPos,
            depth = 0,
            allowRefs = allowRefs,
            stopOnContentOperator = stopOnContentOperator,
            resolveLength = resolveLength,
        )
    }

    private fun parseFromToken(
        token: PdfToken,
        startPos: Int,
        depth: Int,
        allowRefs: Boolean,
        stopOnContentOperator: Boolean,
        resolveLength: ((PdfObj.Ref) -> PdfObj?)?,
    ): PdfObj? = when (token) {
        PdfToken.Eof -> null
        is PdfToken.Name -> PdfObj.Name(token.value)
        is PdfToken.Str -> PdfObj.Str(token.bytes)
        is PdfToken.RealNum -> PdfObj.RealNum(token.value)
        is PdfToken.IntNum -> {
            if (allowRefs && token.value in 0L..Int.MAX_VALUE.toLong()) {
                val t2 = peekTokenAt(0).token
                if (t2 is PdfToken.IntNum && t2.value in 0L..Int.MAX_VALUE.toLong()) {
                    val t3 = peekTokenAt(1).token
                    if (t3 is PdfToken.Keyword && t3.name == "R") {
                        consumeLookahead(2)
                        PdfObj.Ref(token.value.toInt(), t2.value.toInt())
                    } else {
                        PdfObj.IntNum(token.value)
                    }
                } else {
                    PdfObj.IntNum(token.value)
                }
            } else {
                PdfObj.IntNum(token.value)
            }
        }
        is PdfToken.Keyword -> when (token.name) {
            "null" -> PdfObj.Null
            "true" -> PdfObj.Bool(true)
            "false" -> PdfObj.Bool(false)
            else -> {
                if (stopOnContentOperator) {
                    // Rewind before unexpected keyword so caller can process the content operator.
                    pos = startPos
                    lookahead.clear()
                }
                null
            }
        }
        PdfToken.ArrayStart -> {
            if (depth >= MAX_PDF_SYNTAX_DEPTH) {
                skipDeepContainer(isDict = false)
                PdfObj.Null
            } else {
                parseArray(depth + 1, allowRefs, stopOnContentOperator, resolveLength)
            }
        }
        PdfToken.DictStart -> {
            if (depth >= MAX_PDF_SYNTAX_DEPTH) {
                skipDeepContainer(isDict = true)
                PdfObj.Null
            } else {
                val dict = parseDict(depth + 1, allowRefs, stopOnContentOperator, resolveLength)
                maybeReadStream(dict, resolveLength)
            }
        }
        PdfToken.ArrayEnd, PdfToken.DictEnd -> null
    }

    private fun parseArray(
        depth: Int,
        allowRefs: Boolean,
        stopOnContentOperator: Boolean,
        resolveLength: ((PdfObj.Ref) -> PdfObj?)?,
    ): PdfObj.Array {
        val items = ArrayList<PdfObj>()
        while (!work.exhausted) {
            val next = peekTokenAt(0)
            if (next.token == PdfToken.Eof) break
            if (next.token == PdfToken.ArrayEnd) {
                consumeLookahead(1)
                break
            }
            if (stopOnContentOperator && next.token is PdfToken.Keyword && !isLiteralKeyword(next.token.name)) {
                // Recover from an unclosed '[' in broken page content before the next operator.
                break
            }
            consumeLookahead(1)
            val parsed = parseFromToken(
                next.token,
                next.startPos,
                depth,
                allowRefs,
                stopOnContentOperator,
                resolveLength,
            )
            if (parsed != null) items.add(parsed)
        }
        return PdfObj.Array(items)
    }

    private fun parseDict(
        depth: Int,
        allowRefs: Boolean,
        stopOnContentOperator: Boolean,
        resolveLength: ((PdfObj.Ref) -> PdfObj?)?,
    ): PdfObj.Dict {
        val map = LinkedHashMap<String, PdfObj>()
        while (!work.exhausted) {
            val keyTok = peekTokenAt(0)
            if (keyTok.token == PdfToken.Eof) break
            if (keyTok.token == PdfToken.DictEnd) {
                consumeLookahead(1)
                break
            }
            consumeLookahead(1)
            if (keyTok.token !is PdfToken.Name) {
                continue
            }
            val valTok = peekTokenAt(0)
            if (valTok.token == PdfToken.Eof) break
            if (valTok.token == PdfToken.DictEnd) {
                consumeLookahead(1)
                break
            }
            consumeLookahead(1)
            val parsedVal = parseFromToken(
                valTok.token,
                valTok.startPos,
                depth,
                allowRefs,
                stopOnContentOperator,
                resolveLength,
            )
            if (parsedVal != null) {
                map[keyTok.token.value] = parsedVal
            }
        }
        return PdfObj.Dict(map)
    }

    /** Consumes deeply nested containers iteratively to keep stack depth strictly bounded. */
    private fun skipDeepContainer(isDict: Boolean) {
        val stack = ArrayList<Boolean>(64)
        stack.add(isDict)
        while (stack.isNotEmpty() && !work.exhausted) {
            val tok = nextToken()
            when (tok) {
                PdfToken.Eof -> break
                PdfToken.ArrayStart -> stack.add(false)
                PdfToken.DictStart -> stack.add(true)
                PdfToken.ArrayEnd -> {
                    if (!stack.last()) stack.removeAt(stack.lastIndex)
                }
                PdfToken.DictEnd -> {
                    if (stack.last()) stack.removeAt(stack.lastIndex)
                }
                else -> Unit
            }
        }
    }

    private fun maybeReadStream(
        dict: PdfObj.Dict,
        resolveLength: ((PdfObj.Ref) -> PdfObj?)?,
    ): PdfObj {
        val afterDictPos = pos
        val next = peekTokenAt(0)
        val kw = next.token as? PdfToken.Keyword ?: return dict
        if (kw.name != "stream") return dict
        consumeLookahead(1)

        // Advance right after the EOL following "stream"; preserve leading spaces inside stream data.
        var scan = pos
        while (scan < end && (bytes[scan].toInt() == ' '.code || bytes[scan].toInt() == '\t'.code)) {
            scan++
        }
        if (scan < end && (bytes[scan].toInt() == '\r'.code || bytes[scan].toInt() == '\n'.code)) {
            if (bytes[scan].toInt() == '\r'.code) {
                scan++
                if (scan < end && bytes[scan].toInt() == '\n'.code) scan++
            } else {
                scan++
            }
            pos = scan
        } else {
            // Unexpected non-EOL after stream keyword; start immediately after keyword.
            pos = afterDictPos
            return dict
        }

        val dataStart = pos
        val declared = when (val lenObj = dict.entries["Length"]) {
            is PdfObj.IntNum -> lenObj.value
            is PdfObj.Ref -> (resolveLength?.invoke(lenObj) as? PdfObj.IntNum)?.value
            else -> null
        }

        if (declared != null && declared >= 0L && dataStart.toLong() + declared <= end.toLong()) {
            val lenInt = declared.toInt()
            val afterData = dataStart + lenInt
            val endStreamEnd = matchEndstreamAfterWhitespace(afterData)
            if (endStreamEnd >= 0) {
                pos = endStreamEnd
                lookahead.clear()
                return PdfObj.Stream(dict, dataStart, lenInt)
            }
        }

        // Recover when /Length is missing, wrong, or indirect without resolver.
        val foundEndstream = findEndstream(dataStart)
        if (foundEndstream >= 0) {
            var dataEnd = foundEndstream
            if (dataEnd > dataStart && bytes[dataEnd - 1].toInt() == '\n'.code) {
                dataEnd--
                if (dataEnd > dataStart && bytes[dataEnd - 1].toInt() == '\r'.code) {
                    dataEnd--
                }
            } else if (dataEnd > dataStart && bytes[dataEnd - 1].toInt() == '\r'.code) {
                dataEnd--
            }
            pos = foundEndstream + ENDSTREAM_BYTES.size
            lookahead.clear()
            return PdfObj.Stream(dict, dataStart, (dataEnd - dataStart).coerceAtLeast(0))
        }

        val available = (end - dataStart).coerceAtLeast(0)
        pos = end
        lookahead.clear()
        return PdfObj.Stream(dict, dataStart, available)
    }

    private fun matchEndstreamAfterWhitespace(offset: Int): Int {
        var i = offset
        while (i < end && isPdfWhitespace(bytes[i].toInt() and 0xFF)) {
            i++
        }
        return if (matchesBytesAt(bytes, end, i, ENDSTREAM_BYTES)) {
            val after = i + ENDSTREAM_BYTES.size
            if (after == end || isPdfWhitespace(bytes[after].toInt() and 0xFF) || isPdfDelimiter(bytes[after].toInt() and 0xFF)) {
                after
            } else {
                -1
            }
        } else {
            -1
        }
    }

    private fun findEndstream(startOffset: Int): Int {
        var i = startOffset
        val limit = end - ENDSTREAM_BYTES.size
        while (i <= limit && !work.exhausted) {
            if ((i and 0xFF) == 0 && !work.spend(1L)) return -1
            if (bytes[i] == ENDSTREAM_BYTES[0] && matchesBytesAt(bytes, end, i, ENDSTREAM_BYTES)) {
                val after = i + ENDSTREAM_BYTES.size
                val prevOk = i == startOffset || isPdfWhitespace(bytes[i - 1].toInt() and 0xFF)
                val nextOk = after == end || isPdfWhitespace(bytes[after].toInt() and 0xFF) ||
                    isPdfDelimiter(bytes[after].toInt() and 0xFF)
                if (prevOk && nextOk) return i
            }
            i++
        }
        return -1
    }
}

internal fun parsePdfObject(
    bytes: ByteArray,
    work: PdfWork = PdfWork(10_000_000L),
): PdfObj? = PdfTokenizer(bytes, work = work).parseObject()

internal fun parsePdfObjects(
    bytes: ByteArray,
    work: PdfWork = PdfWork(10_000_000L),
): List<PdfObj> {
    val tokenizer = PdfTokenizer(bytes, work = work)
    val result = ArrayList<PdfObj>()
    while (!work.exhausted) {
        val before = tokenizer.pos
        val obj = tokenizer.parseObject(allowRefs = true)
        if (obj != null) {
            result.add(obj)
        } else if (tokenizer.pos == before) {
            // Advance if stalled at a stray token or EOF.
            val tok = tokenizer.nextToken()
            if (tok == PdfToken.Eof) break
        }
    }
    return result
}

private const val MAX_PDF_SYNTAX_DEPTH = 64

private val ENDSTREAM_BYTES = byteArrayOf(
    'e'.code.toByte(), 'n'.code.toByte(), 'd'.code.toByte(), 's'.code.toByte(),
    't'.code.toByte(), 'r'.code.toByte(), 'e'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(),
)

internal fun isPdfWhitespace(b: Int): Boolean =
    b == 0x20 || b == 0x0A || b == 0x0D || b == 0x09 || b == 0x0C || b == 0x00

internal fun isPdfDelimiter(b: Int): Boolean = when (b) {
    '('.code, ')'.code, '<'.code, '>'.code, '['.code, ']'.code, '{'.code, '}'.code, '/'.code, '%'.code -> true
    else -> false
}

internal fun pdfHexValue(b: Int): Int = when (b) {
    in '0'.code..'9'.code -> b - '0'.code
    in 'a'.code..'f'.code -> b - 'a'.code + 10
    in 'A'.code..'F'.code -> b - 'A'.code + 10
    else -> -1
}

private fun isLiteralKeyword(name: String): Boolean =
    name == "true" || name == "false" || name == "null"

private fun matchesBytesAt(bytes: ByteArray, end: Int, offset: Int, target: ByteArray): Boolean {
    if (offset < 0 || offset + target.size > end) return false
    for (j in target.indices) {
        if (bytes[offset + j] != target[j]) return false
    }
    return true
}

private fun parseNumberToken(bytes: ByteArray, start: Int, length: Int): PdfToken? {
    if (length <= 0) return null
    var i = start
    val end = start + length
    var seenSign = false
    var negative = false
    while (i < end) {
        val c = bytes[i].toInt() and 0xFF
        if (c == '+'.code) {
            seenSign = true
            i++
        } else if (c == '-'.code) {
            seenSign = true
            negative = true
            i++
        } else {
            break
        }
    }
    if (i == end) {
        return if (seenSign && !bytesContainDot(bytes, start, end)) PdfToken.IntNum(0L) else null
    }

    var dots = 0
    var digits = 0
    for (k in i until end) {
        val c = bytes[k].toInt() and 0xFF
        if (c == '.'.code) {
            dots++
            if (dots > 1) return null
        } else if (c in '0'.code..'9'.code) {
            digits++
        } else {
            return null
        }
    }
    if (digits == 0) return null

    if (dots == 0) {
        var acc = 0L
        var overflow = false
        for (k in i until end) {
            val d = (bytes[k].toInt() and 0xFF) - '0'.code
            if (acc > (Long.MAX_VALUE - d) / 10L) {
                overflow = true
                break
            }
            acc = acc * 10L + d
        }
        if (!overflow) {
            val signed = if (negative) -acc else acc
            return PdfToken.IntNum(signed)
        }
    }

    val sb = StringBuilder(length)
    if (negative) sb.append('-')
    for (k in i until end) sb.append((bytes[k].toInt() and 0xFF).toChar())
    val dbl = sb.toString().toDoubleOrNull() ?: return null
    return if (dbl.isFinite()) PdfToken.RealNum(dbl) else null
}

private fun bytesContainDot(bytes: ByteArray, start: Int, end: Int): Boolean {
    for (i in start until end) {
        if (bytes[i].toInt() == '.'.code) return true
    }
    return false
}

internal class PdfByteArrayBuilder(initialCapacity: Int = 64) {
    private var buf = ByteArray(initialCapacity.coerceAtLeast(8))
    var size: Int = 0
        private set

    fun append(b: Int) {
        if (size == buf.size) {
            buf = buf.copyOf(buf.size * 2)
        }
        buf[size++] = b.toByte()
    }

    fun appendBytes(src: ByteArray, off: Int = 0, len: Int = src.size - off) {
        if (len <= 0) return
        val needed = size + len
        if (needed > buf.size) {
            var cap = buf.size * 2
            while (cap < needed) cap *= 2
            buf = buf.copyOf(cap)
        }
        src.copyInto(buf, destinationOffset = size, startIndex = off, endIndex = off + len)
        size = needed
    }

    fun toByteArray(): ByteArray = buf.copyOf(size)
}
