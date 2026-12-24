package com.melanoxy.noteelus.core.designsystem.qr

import kotlin.math.abs

// A two-dimensional square matrix of black and white modules.
class QrMatrix(val version: Int, val size: Int, private val dark: BooleanArray) {

    // Returns whether the module at the given column and row is dark.
    operator fun get(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) return false
        return dark[y * size + x]
    }

    // Two matrices are equal when they share their dimensions and module pattern.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QrMatrix) return false
        return version == other.version && size == other.size && dark.contentEquals(other.dark)
    }

    // Distributes hash codes across the matrix dimensions and module contents.
    override fun hashCode(): Int {
        var result = version
        result = 31 * result + size
        result = 31 * result + dark.contentHashCode()
        return result
    }
}

// Generates ISO/IEC 18004 compliant QR codes in byte mode with error correction level M.
object QrCode {

    // Capacity and block configuration for error correction level M across versions 1 to 6.
    private data class VersionInfo(
        val version: Int,
        val maxBytes: Int,
        val dataCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocks: Int,
        val remainderBits: Int,
        val alignmentCenter: Int
    )

    // Lookup table for versions 1 to 6.
    private val VERSION_TABLE = listOf(
        VersionInfo(version = 1, maxBytes = 14, dataCodewords = 16, ecCodewordsPerBlock = 10, numBlocks = 1, remainderBits = 0, alignmentCenter = -1),
        VersionInfo(version = 2, maxBytes = 26, dataCodewords = 28, ecCodewordsPerBlock = 16, numBlocks = 1, remainderBits = 7, alignmentCenter = 18),
        VersionInfo(version = 3, maxBytes = 42, dataCodewords = 44, ecCodewordsPerBlock = 26, numBlocks = 1, remainderBits = 7, alignmentCenter = 22),
        VersionInfo(version = 4, maxBytes = 62, dataCodewords = 64, ecCodewordsPerBlock = 18, numBlocks = 2, remainderBits = 7, alignmentCenter = 26),
        VersionInfo(version = 5, maxBytes = 84, dataCodewords = 86, ecCodewordsPerBlock = 24, numBlocks = 2, remainderBits = 7, alignmentCenter = 30),
        VersionInfo(version = 6, maxBytes = 106, dataCodewords = 108, ecCodewordsPerBlock = 16, numBlocks = 4, remainderBits = 7, alignmentCenter = 34)
    )

    // Exponential lookup table for GF(256) arithmetic with primitive polynomial 0x11D.
    private val EXP = IntArray(512)

    // Logarithm lookup table for GF(256) arithmetic.
    private val LOG = IntArray(256)

    init {
        var value = 1
        for (i in 0 until 255) {
            EXP[i] = value
            EXP[i + 255] = value
            LOG[value] = i
            value = value shl 1
            if (value >= 256) {
                value = value xor 0x11D
            }
        }
    }

    // Multiplies two elements in GF(256).
    private fun gfMultiply(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return EXP[LOG[a] + LOG[b]]
    }

    // Computes the monic generator polynomial for Reed-Solomon with roots alpha^0 to alpha^(degree-1).
    private fun generatorPolynomial(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val root = EXP[i]
            val next = IntArray(poly.size + 1)
            next[0] = poly[0]
            for (j in 1 until poly.size) {
                next[j] = poly[j] xor gfMultiply(poly[j - 1], root)
            }
            next[poly.size] = gfMultiply(poly[poly.size - 1], root)
            poly = next
        }
        return poly
    }

    // Calculates the Reed-Solomon error correction remainder over GF(256).
    internal fun reedSolomonRemainder(data: IntArray, degree: Int): IntArray {
        val poly = generatorPolynomial(degree)
        val remainder = IntArray(degree)
        for (byte in data) {
            val factor = byte xor remainder[0]
            for (i in 0 until degree - 1) {
                remainder[i] = remainder[i + 1] xor gfMultiply(poly[i + 1], factor)
            }
            remainder[degree - 1] = gfMultiply(poly[degree], factor)
        }
        return remainder
    }

    // Encodes a text into a QR code matrix using the smallest fitting version between 1 and 6.
    fun encode(text: String): QrMatrix {
        val utf8Bytes = text.encodeToByteArray()
        val info = VERSION_TABLE.firstOrNull { utf8Bytes.size <= it.maxBytes }
            ?: throw IllegalArgumentException("Text does not fit in version 6 level M")

        val size = 17 + 4 * info.version
        val isFunction = BooleanArray(size * size)
        val functionPattern = BooleanArray(size * size)

        fun setFunction(x: Int, y: Int, dark: Boolean) {
            isFunction[y * size + x] = true
            functionPattern[y * size + x] = dark
        }

        // Places a 7x7 finder pattern at the specified offset.
        fun placeFinder(originX: Int, originY: Int) {
            for (dy in 0 until 7) {
                for (dx in 0 until 7) {
                    val border = dx == 0 || dx == 6 || dy == 0 || dy == 6
                    val core = dx in 2..4 && dy in 2..4
                    setFunction(originX + dx, originY + dy, border || core)
                }
            }
        }

        // Three finder patterns in top-left, top-right, and bottom-left.
        placeFinder(0, 0)
        placeFinder(size - 7, 0)
        placeFinder(0, size - 7)

        // Separators around finder patterns are light.
        for (i in 0 until 8) {
            setFunction(7, i, false)
            setFunction(i, 7, false)
            setFunction(size - 8, i, false)
            setFunction(size - 8 + i, 7, false)
            setFunction(7, size - 8 + i, false)
            setFunction(i, size - 8, false)
        }

        // Horizontal and vertical timing patterns alternate starting dark at index 8.
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            setFunction(i, 6, dark)
            setFunction(6, i, dark)
        }

        // The dark module is permanently dark.
        setFunction(8, 4 * info.version + 9, true)

        // Alignment pattern for versions 2 through 6.
        if (info.alignmentCenter != -1) {
            val c = info.alignmentCenter
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dist = maxOf(abs(dx), abs(dy))
                    setFunction(c + dx, c + dy, dist != 1)
                }
            }
        }

        // Format bit areas must not be overwritten by data bits.
        for (i in 0..8) {
            isFunction[8 * size + i] = true
            isFunction[i * size + 8] = true
        }
        for (i in 0 until 8) {
            isFunction[8 * size + (size - 8 + i)] = true
            isFunction[(size - 8 + i) * size + 8] = true
        }

        // Encodes the payload bitstream in byte mode.
        val totalDataBits = info.dataCodewords * 8
        val bitStream = ArrayList<Int>(totalDataBits)

        // Byte mode indicator 0100.
        bitStream.add(0)
        bitStream.add(1)
        bitStream.add(0)
        bitStream.add(0)

        // Character count indicator as an 8-bit integer.
        val count = utf8Bytes.size
        for (b in 7 downTo 0) {
            bitStream.add((count shr b) and 1)
        }

        // UTF-8 payload bytes.
        for (byte in utf8Bytes) {
            val v = byte.toInt() and 0xFF
            for (b in 7 downTo 0) {
                bitStream.add((v shr b) and 1)
            }
        }

        // Up to 4 terminator zero bits.
        val terminatorCount = minOf(4, totalDataBits - bitStream.size)
        repeat(terminatorCount) { bitStream.add(0) }

        // Pad with zero bits to byte boundary.
        while (bitStream.size % 8 != 0) {
            bitStream.add(0)
        }

        // Alternating pad bytes 0xEC and 0x11 until capacity is reached.
        val padPatterns = intArrayOf(0xEC, 0x11)
        var padIndex = 0
        while (bitStream.size < totalDataBits) {
            val pad = padPatterns[padIndex % 2]
            for (b in 7 downTo 0) {
                bitStream.add((pad shr b) and 1)
            }
            padIndex++
        }

        // Converts bit stream into data codewords.
        val dataCodewords = IntArray(info.dataCodewords)
        for (i in 0 until info.dataCodewords) {
            var byteVal = 0
            for (b in 0 until 8) {
                byteVal = (byteVal shl 1) or bitStream[i * 8 + b]
            }
            dataCodewords[i] = byteVal
        }

        // Partitions data codewords into blocks and calculates error correction.
        val perBlock = info.dataCodewords / info.numBlocks
        val blocksData = Array(info.numBlocks) { b ->
            IntArray(perBlock) { j -> dataCodewords[b * perBlock + j] }
        }
        val blocksEc = Array(info.numBlocks) { b ->
            reedSolomonRemainder(blocksData[b], info.ecCodewordsPerBlock)
        }

        // Interleaves data codewords then error correction codewords across blocks.
        val totalCodewords = info.dataCodewords + info.numBlocks * info.ecCodewordsPerBlock
        val interleaved = ArrayList<Int>(totalCodewords * 8 + info.remainderBits)
        for (i in 0 until perBlock) {
            for (b in 0 until info.numBlocks) {
                val byteVal = blocksData[b][i]
                for (bit in 7 downTo 0) {
                    interleaved.add((byteVal shr bit) and 1)
                }
            }
        }
        for (i in 0 until info.ecCodewordsPerBlock) {
            for (b in 0 until info.numBlocks) {
                val byteVal = blocksEc[b][i]
                for (bit in 7 downTo 0) {
                    interleaved.add((byteVal shr bit) and 1)
                }
            }
        }
        repeat(info.remainderBits) {
            interleaved.add(0)
        }

        // Places interleaved bits in the standard right-to-left zig-zag order.
        val rawDataGrid = BooleanArray(size * size)
        var bitPtr = 0
        var right = size - 1
        var movingUp = true
        while (right > 0) {
            if (right == 6) right--
            val yRange = if (movingUp) (size - 1 downTo 0) else (0 until size)
            for (y in yRange) {
                for (x in intArrayOf(right, right - 1)) {
                    if (!isFunction[y * size + x]) {
                        rawDataGrid[y * size + x] = (interleaved[bitPtr++] == 1)
                    }
                }
            }
            right -= 2
            movingUp = !movingUp
        }

        // Evaluates all 8 mask patterns and chooses the one with the lowest penalty.
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestMatrix: BooleanArray? = null

        for (mask in 0..7) {
            val candidate = BooleanArray(size * size)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val idx = y * size + x
                    if (isFunction[idx]) {
                        candidate[idx] = functionPattern[idx]
                    } else {
                        val masked = isMaskActive(mask, x, y)
                        candidate[idx] = rawDataGrid[idx] xor masked
                    }
                }
            }

            writeFormatBits(candidate, size, mask)
            val penalty = calculatePenalty(candidate, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestMatrix = candidate
            }
        }

        return QrMatrix(info.version, size, bestMatrix!!)
    }

    // Evaluates whether the given mask pattern condition applies to module (x, y).
    private fun isMaskActive(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> (y + x) % 2 == 0
        1 -> y % 2 == 0
        2 -> x % 3 == 0
        3 -> (y + x) % 3 == 0
        4 -> (y / 2 + x / 3) % 2 == 0
        5 -> ((y * x) % 2) + ((y * x) % 3) == 0
        6 -> (((y * x) % 2) + ((y * x) % 3)) % 2 == 0
        7 -> (((y + x) % 2) + ((y * x) % 3)) % 2 == 0
        else -> false
    }

    // Computes the 15-bit format information word using BCH(15, 5) with generator 0x537 and XOR mask 0x5412.
    private fun formatCodeword(mask: Int): Int {
        val d = mask and 0x07 // Error correction level M is 00.
        var rem = d shl 10
        for (i in 4 downTo 0) {
            if ((rem and (1 shl (i + 10))) != 0) {
                rem = rem xor (0x537 shl i)
            }
        }
        val codeword = (d shl 10) or rem
        return codeword xor 0x5412
    }

    // Writes the 15 format bits around the top-left, bottom-left, and top-right finder patterns.
    private fun writeFormatBits(grid: BooleanArray, size: Int, mask: Int) {
        val codeword = formatCodeword(mask)
        fun bit(i: Int): Boolean = ((codeword shr i) and 1) != 0

        // Around top-left finder.
        grid[8 * size + 0] = bit(14)
        grid[8 * size + 1] = bit(13)
        grid[8 * size + 2] = bit(12)
        grid[8 * size + 3] = bit(11)
        grid[8 * size + 4] = bit(10)
        grid[8 * size + 5] = bit(9)
        grid[8 * size + 7] = bit(8)
        grid[8 * size + 8] = bit(7)
        grid[7 * size + 8] = bit(6)
        grid[5 * size + 8] = bit(5)
        grid[4 * size + 8] = bit(4)
        grid[3 * size + 8] = bit(3)
        grid[2 * size + 8] = bit(2)
        grid[1 * size + 8] = bit(1)
        grid[0 * size + 8] = bit(0)

        // Around bottom-left finder.
        for (i in 0 until 7) {
            grid[(size - 1 - i) * size + 8] = bit(14 - i)
        }

        // Around top-right finder.
        for (i in 0 until 8) {
            grid[8 * size + (size - 8 + i)] = bit(7 - i)
        }
    }

    // Computes the total mask penalty score based on the four ISO/IEC 18004 evaluation rules.
    private fun calculatePenalty(grid: BooleanArray, size: Int): Int {
        var penalty = 0

        // Rule 1: Consecutive same-color modules in rows.
        for (y in 0 until size) {
            var currentColor = grid[y * size + 0]
            var runLength = 1
            for (x in 1 until size) {
                val color = grid[y * size + x]
                if (color == currentColor) {
                    runLength++
                } else {
                    if (runLength >= 5) {
                        penalty += 3 + (runLength - 5)
                    }
                    currentColor = color
                    runLength = 1
                }
            }
            if (runLength >= 5) {
                penalty += 3 + (runLength - 5)
            }
        }

        // Rule 1: Consecutive same-color modules in columns.
        for (x in 0 until size) {
            var currentColor = grid[0 * size + x]
            var runLength = 1
            for (y in 1 until size) {
                val color = grid[y * size + x]
                if (color == currentColor) {
                    runLength++
                } else {
                    if (runLength >= 5) {
                        penalty += 3 + (runLength - 5)
                    }
                    currentColor = color
                    runLength = 1
                }
            }
            if (runLength >= 5) {
                penalty += 3 + (runLength - 5)
            }
        }

        // Rule 2: 2x2 blocks of modules with the same color.
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val color = grid[y * size + x]
                if (grid[y * size + (x + 1)] == color &&
                    grid[(y + 1) * size + x] == color &&
                    grid[(y + 1) * size + (x + 1)] == color
                ) {
                    penalty += 3
                }
            }
        }

        // Rule 3: Horizontal 1:1:3:1:1 finder-like patterns with 4 light modules on a side.
        for (y in 0 until size) {
            for (x in 0 until size - 6) {
                if (grid[y * size + x] &&
                    !grid[y * size + (x + 1)] &&
                    grid[y * size + (x + 2)] &&
                    grid[y * size + (x + 3)] &&
                    grid[y * size + (x + 4)] &&
                    !grid[y * size + (x + 5)] &&
                    grid[y * size + (x + 6)]
                ) {
                    val leftLight = x >= 4 &&
                        !grid[y * size + (x - 1)] &&
                        !grid[y * size + (x - 2)] &&
                        !grid[y * size + (x - 3)] &&
                        !grid[y * size + (x - 4)]
                    val rightLight = (x + 10 < size) &&
                        !grid[y * size + (x + 7)] &&
                        !grid[y * size + (x + 8)] &&
                        !grid[y * size + (x + 9)] &&
                        !grid[y * size + (x + 10)]
                    if (leftLight || rightLight) {
                        penalty += 40
                    }
                }
            }
        }

        // Rule 3: Vertical 1:1:3:1:1 finder-like patterns with 4 light modules on a side.
        for (x in 0 until size) {
            for (y in 0 until size - 6) {
                if (grid[y * size + x] &&
                    !grid[(y + 1) * size + x] &&
                    grid[(y + 2) * size + x] &&
                    grid[(y + 3) * size + x] &&
                    grid[(y + 4) * size + x] &&
                    !grid[(y + 5) * size + x] &&
                    grid[(y + 6) * size + x]
                ) {
                    val topLight = y >= 4 &&
                        !grid[(y - 1) * size + x] &&
                        !grid[(y - 2) * size + x] &&
                        !grid[(y - 3) * size + x] &&
                        !grid[(y - 4) * size + x]
                    val bottomLight = (y + 10 < size) &&
                        !grid[(y + 7) * size + x] &&
                        !grid[(y + 8) * size + x] &&
                        !grid[(y + 9) * size + x] &&
                        !grid[(y + 10) * size + x]
                    if (topLight || bottomLight) {
                        penalty += 40
                    }
                }
            }
        }

        // Rule 4: Balance of dark versus light modules.
        var darkCount = 0
        val total = size * size
        for (i in 0 until total) {
            if (grid[i]) darkCount++
        }
        val variance = abs(darkCount * 20 - total * 10) / total
        penalty += variance * 10

        return penalty
    }
}
