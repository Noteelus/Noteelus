package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.cipher.ByteSink

// DEFLATE (RFC 1951) read in plain Kotlin, for the zips that other programs write: Finder, Windows
// and the zip command compress what they put in a zip, and Noteelus's own are stored. Written once
// here, not on each platform, so that it behaves the same on the Mac, Windows, Android and iOS, and
// so that the bytes it produces can be counted and refused at a limit as they come: a zip that says
// it holds 10 KB and inflates to 10 GB is stopped at the 10 KB it said
//
// It follows zlib's puff.c, the reference decoder of the format: a canonical Huffman code is read
// bit by bit through its counts, never through a table built from an input. A code that is
// over-subscribed, an incomplete one that is not a single symbol, a distance before the start and a
// block that is cut all refuse (InflateException); nothing is ever read past the data given. What a
// sink was given before a refusal is to be thrown away: the window is given whole, as it fills

internal class InflateException(message: String) : Exception(message)

private const val MAX_BITS = 15
private const val WINDOW = 32768
private const val MAX_LITERAL_CODES = 286
private const val MAX_DISTANCE_CODES = 30
private const val FIXED_LITERAL_CODES = 288

private val LENGTH_BASE = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
private val LENGTH_EXTRA = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
private val DISTANCE_BASE = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
private val DISTANCE_EXTRA = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
private val CODE_LENGTH_ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

// A canonical Huffman code: how many symbols have each length, and the symbols in code order
private class Huffman(maximumSymbols: Int) {
    val count = IntArray(MAX_BITS + 1)
    val symbol = IntArray(maximumSymbols)

    // From the lengths of the first n symbols. 0 for a complete code, a positive number for an
    // incomplete one, a negative number for an over-subscribed one (puff.c's construct)
    fun build(lengths: IntArray, offset: Int, n: Int): Int {
        count.fill(0)
        for (i in 0 until n) count[lengths[offset + i]]++
        if (count[0] == n) return 0
        var left = 1
        for (length in 1..MAX_BITS) {
            left = left shl 1
            left -= count[length]
            if (left < 0) return left
        }
        val offsets = IntArray(MAX_BITS + 2)
        for (length in 1..MAX_BITS) offsets[length + 1] = offsets[length] + count[length]
        for (i in 0 until n) if (lengths[offset + i] != 0) symbol[offsets[lengths[offset + i]]++] = i
        return left
    }
}

private val FIXED_LITERALS = Huffman(FIXED_LITERAL_CODES).also { code ->
    val lengths = IntArray(FIXED_LITERAL_CODES) { if (it < 144) 8 else if (it < 256) 9 else if (it < 280) 7 else 8 }
    code.build(lengths, 0, FIXED_LITERAL_CODES)
}
private val FIXED_DISTANCES = Huffman(MAX_DISTANCE_CODES).also { it.build(IntArray(MAX_DISTANCE_CODES) { 5 }, 0, MAX_DISTANCE_CODES) }

// Reads input[from until to] as one DEFLATE stream and writes what it makes to sink, at most
// maxOutput bytes: the stream that makes more is refused at the byte after the limit. Returns the
// number of bytes made
internal fun inflate(input: ByteArray, from: Int, to: Int, maxOutput: Long, sink: ByteSink): Long {
    require(from in 0..to && to <= input.size)
    return Inflater(input, from, to, maxOutput, sink).run()
}

private class Inflater(
    private val input: ByteArray,
    private var position: Int,
    private val end: Int,
    private val maxOutput: Long,
    private val sink: ByteSink,
) {
    private var bitBuffer = 0
    private var bitCount = 0
    // The last 32 KiB made, in a ring: a copy reads from it, and it is given to the sink when it fills
    private val window = ByteArray(WINDOW)
    private var made = 0L

    fun run(): Long {
        do {
            val isLast = bits(1) == 1
            when (bits(2)) {
                0 -> stored()
                1 -> codes(FIXED_LITERALS, FIXED_DISTANCES)
                2 -> dynamic()
                else -> throw InflateException("block type")
            }
        } while (!isLast)
        val rest = (made and (WINDOW - 1).toLong()).toInt()
        if (rest > 0) sink.write(window, 0, rest)
        return made
    }

    private fun bits(need: Int): Int {
        while (bitCount < need) {
            if (position >= end) throw InflateException("cut")
            bitBuffer = bitBuffer or ((input[position++].toInt() and 0xFF) shl bitCount)
            bitCount += 8
        }
        val value = bitBuffer and ((1 shl need) - 1)
        bitBuffer = bitBuffer ushr need
        bitCount -= need
        return value
    }

    private fun decode(code: Huffman): Int {
        var value = 0
        var first = 0
        var index = 0
        for (length in 1..MAX_BITS) {
            value = value or bits(1)
            val count = code.count[length]
            if (value - count < first) return code.symbol[index + (value - first)]
            index += count
            first += count
            first = first shl 1
            value = value shl 1
        }
        throw InflateException("code")
    }

    private fun put(byte: Int) {
        if (made >= maxOutput) throw InflateException("more than the size it said")
        window[(made and (WINDOW - 1).toLong()).toInt()] = byte.toByte()
        made++
        if ((made and (WINDOW - 1).toLong()) == 0L) sink.write(window, 0, WINDOW)
    }

    private fun stored() {
        // What is left of the byte in hand is not part of the block
        bitBuffer = 0
        bitCount = 0
        if (position + 4 > end) throw InflateException("cut")
        val length = (input[position].toInt() and 0xFF) or ((input[position + 1].toInt() and 0xFF) shl 8)
        val inverse = (input[position + 2].toInt() and 0xFF) or ((input[position + 3].toInt() and 0xFF) shl 8)
        position += 4
        if (length != inverse.inv() and 0xFFFF) throw InflateException("stored length")
        if (position + length > end) throw InflateException("cut")
        for (i in 0 until length) put(input[position + i].toInt() and 0xFF)
        position += length
    }

    private fun codes(literals: Huffman, distances: Huffman) {
        while (true) {
            var symbol = decode(literals)
            if (symbol < 256) {
                put(symbol)
                continue
            }
            if (symbol == 256) return
            symbol -= 257
            if (symbol >= LENGTH_BASE.size) throw InflateException("length symbol")
            val length = LENGTH_BASE[symbol] + bits(LENGTH_EXTRA[symbol])
            val distanceSymbol = decode(distances)
            if (distanceSymbol >= MAX_DISTANCE_CODES) throw InflateException("distance symbol")
            val distance = DISTANCE_BASE[distanceSymbol] + bits(DISTANCE_EXTRA[distanceSymbol])
            if (distance.toLong() > made) throw InflateException("distance too far back")
            repeat(length) {
                put(window[((made - distance) and (WINDOW - 1).toLong()).toInt()].toInt() and 0xFF)
            }
        }
    }

    // An incomplete code is taken only when it is one code of one bit, as zlib takes it (inflate_table:
    // « max != 1 » is refused) and puff.c: one symbol of any other length was read here and refused
    // by every other inflater (the check of K6)
    private fun isOneCodeOfOneBit(code: Huffman, n: Int): Boolean = n == code.count[0] + code.count[1]

    private fun dynamic() {
        val literalCount = bits(5) + 257
        val distanceCount = bits(5) + 1
        val lengthCodeCount = bits(4) + 4
        if (literalCount > MAX_LITERAL_CODES || distanceCount > MAX_DISTANCE_CODES) throw InflateException("counts")
        val lengths = IntArray(literalCount + distanceCount)
        val lengthLengths = IntArray(19)
        for (i in 0 until lengthCodeCount) lengthLengths[CODE_LENGTH_ORDER[i]] = bits(3)
        val lengthCode = Huffman(19)
        if (lengthCode.build(lengthLengths, 0, 19) != 0) throw InflateException("length code")
        var index = 0
        while (index < literalCount + distanceCount) {
            var symbol = decode(lengthCode)
            if (symbol < 16) {
                lengths[index++] = symbol
                continue
            }
            var length = 0
            when (symbol) {
                16 -> {
                    if (index == 0) throw InflateException("repeat with nothing before")
                    length = lengths[index - 1]
                    symbol = 3 + bits(2)
                }
                17 -> symbol = 3 + bits(3)
                else -> symbol = 11 + bits(7)
            }
            if (index + symbol > literalCount + distanceCount) throw InflateException("too many lengths")
            repeat(symbol) { lengths[index++] = length }
        }
        if (lengths[256] == 0) throw InflateException("no end of block")
        val literals = Huffman(literalCount)
        val literalsError = literals.build(lengths, 0, literalCount)
        if (literalsError < 0 || (literalsError > 0 && !isOneCodeOfOneBit(literals, literalCount))) throw InflateException("literal code")
        val distances = Huffman(distanceCount)
        val distancesError = distances.build(lengths, literalCount, distanceCount)
        if (distancesError < 0 || (distancesError > 0 && !isOneCodeOfOneBit(distances, distanceCount))) throw InflateException("distance code")
        codes(literals, distances)
    }
}
