package com.melanoxy.noteelus.core.designsystem.qr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// Verifies QR code generation, Reed-Solomon coding, module placement, and decoding round trips.
class QrCodeTest {

    // 1. Verifies that the Reed-Solomon polynomial division matches the known specification vector.
    @Test
    fun reedSolomonRemainderMatchesStandardVector() {
        val data = intArrayOf(32, 91, 11, 120, 209, 114, 220, 77, 67, 64, 236, 17, 236, 17, 236, 17)
        val remainder = QrCode.reedSolomonRemainder(data, 10)
        val expected = intArrayOf(196, 35, 39, 119, 235, 215, 231, 226, 93, 23)
        assertTrue(expected.contentEquals(remainder))
    }

    // 2. Verifies that the chosen version and matrix size strictly follow the payload byte capacity.
    @Test
    fun versionFollowsPayloadLength() {
        assertEquals(1, QrCode.encode("a".repeat(14)).version)
        assertEquals(21, QrCode.encode("a".repeat(14)).size)

        assertEquals(2, QrCode.encode("a".repeat(15)).version)
        assertEquals(25, QrCode.encode("a".repeat(15)).size)

        assertEquals(2, QrCode.encode("a".repeat(26)).version)
        assertEquals(3, QrCode.encode("a".repeat(27)).version)
        assertEquals(4, QrCode.encode("a".repeat(62)).version)
        assertEquals(5, QrCode.encode("a".repeat(63)).version)

        val v6 = QrCode.encode("a".repeat(106))
        assertEquals(6, v6.version)
        assertEquals(41, v6.size)

        assertFailsWith<IllegalArgumentException> {
            QrCode.encode("a".repeat(107))
        }
    }

    // 3. Verifies that finder, separator, timing, alignment, and dark module patterns are positioned correctly.
    @Test
    fun functionPatternsArePlacedCorrectly() {
        val shortCode = QrCode.encode("HELLO")
        val longCode = QrCode.encode("a".repeat(50))

        for (matrix in listOf(shortCode, longCode)) {
            val size = matrix.size

            // Checks a 7x7 finder pattern at the specified top-left corner offset.
            fun checkFinder(startX: Int, startY: Int) {
                for (dy in 0 until 7) {
                    for (dx in 0 until 7) {
                        val isBorder = dx == 0 || dx == 6 || dy == 0 || dy == 6
                        val isInner = dx in 2..4 && dy in 2..4
                        val expected = isBorder || isInner
                        assertEquals(expected, matrix[startX + dx, startY + dy])
                    }
                }
            }

            checkFinder(0, 0)
            checkFinder(size - 7, 0)
            checkFinder(0, size - 7)

            // Top-left separator must be light.
            for (i in 0 until 8) {
                assertFalse(matrix[7, i])
                assertFalse(matrix[i, 7])
            }

            // Top-right separator must be light.
            for (i in 0 until 8) {
                assertFalse(matrix[size - 8, i])
                assertFalse(matrix[size - 8 + i, 7])
            }

            // Bottom-left separator must be light.
            for (i in 0 until 8) {
                assertFalse(matrix[7, size - 8 + i])
                assertFalse(matrix[i, size - 8])
            }

            // Timing patterns on row 6 and column 6 alternate dark and light starting dark at index 8.
            for (i in 8 until size - 8) {
                val expected = (i % 2 == 0)
                assertEquals(expected, matrix[i, 6])
                assertEquals(expected, matrix[6, i])
            }

            // The dark module is always dark.
            val darkModuleY = 4 * matrix.version + 9
            assertTrue(matrix[8, darkModuleY])
        }

        // Version 4 has an alignment pattern centred at (26, 26).
        assertEquals(4, longCode.version)
        val c = 26
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val expected = dist != 1
                assertEquals(expected, longCode[c + dx, c + dy])
            }
        }
    }

    // 4. Verifies that the format bits form a valid BCH codeword with error correction level M.
    @Test
    fun formatBitsAreValidBchWithLevelM() {
        val matrix = QrCode.encode("HELLO")
        val coords = listOf(
            0 to 8, 1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8, 7 to 8, 8 to 8,
            8 to 7, 8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0
        )
        var raw = 0
        for ((idx, coord) in coords.withIndex()) {
            if (matrix[coord.first, coord.second]) {
                raw = raw or (1 shl (14 - idx))
            }
        }

        val unmasked = raw xor 0x5412
        val d = (unmasked shr 10) and 0x1F

        // Top two bits represent error correction level M (binary 00).
        assertEquals(0, d shr 3)

        fun bch(data: Int): Int {
            var rem = data shl 10
            for (i in 4 downTo 0) {
                if ((rem and (1 shl (i + 10))) != 0) {
                    rem = rem xor (0x537 shl i)
                }
            }
            return rem
        }

        assertEquals(unmasked, (d shl 10) or bch(d))
    }

    // 5. Unmasks, reads zig-zag bit order, de-interleaves, and verifies exact text recovery.
    @Test
    fun roundTripDecodesPayloadCorrectly() {
        for (text in listOf("HELLO", "a".repeat(50))) {
            val matrix = QrCode.encode(text)
            val decoded = decodePayload(matrix)
            assertEquals(text, decoded)
        }
    }

    // 6. Verifies deterministic output for identical inputs and divergence for distinct inputs.
    @Test
    fun deterministicAndDifferentiatingOutput() {
        val m1 = QrCode.encode("same-length-one")
        val m2 = QrCode.encode("same-length-one")
        val m3 = QrCode.encode("same-length-two")

        assertEquals(m1, m2)
        assertNotEquals(m1, m3)
    }

    // 7. Verifies that byte length rather than character count determines payload capacity and header.
    @Test
    fun nonAsciiCountsBytesNotCharacters() {
        // "é" is 2 bytes in UTF-8.
        val accented = QrCode.encode("é")
        assertEquals(2, decodePayload(accented).encodeToByteArray().size)

        // "日本" is 2 characters and 6 bytes in UTF-8.
        val japanese = QrCode.encode("日本")
        assertEquals(6, decodePayload(japanese).encodeToByteArray().size)

        // 8 Japanese characters = 24 bytes, which fits in version 2 (max 26 bytes) but not version 1 (max 14 bytes).
        val eightJapaneseChars = "日本".repeat(4)
        assertEquals(2, QrCode.encode(eightJapaneseChars).version)
    }

    // 8. Verifies that out of bounds matrix coordinates return false.
    @Test
    fun coordinatesOutsideMatrixReturnFalse() {
        val matrix = QrCode.encode("HELLO")
        assertFalse(matrix[-1, 0])
        assertFalse(matrix[0, -1])
        assertFalse(matrix[matrix.size, 0])
        assertFalse(matrix[0, matrix.size])
        assertFalse(matrix[100, 100])
    }

    // Helper reader that recovers text payload from a QrMatrix.
    private fun decodePayload(matrix: QrMatrix): String {
        val size = matrix.size
        val version = matrix.version

        val coords = listOf(
            0 to 8, 1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8, 7 to 8, 8 to 8,
            8 to 7, 8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0
        )
        var rawFormat = 0
        for ((idx, coord) in coords.withIndex()) {
            if (matrix[coord.first, coord.second]) {
                rawFormat = rawFormat or (1 shl (14 - idx))
            }
        }
        val mask = ((rawFormat xor 0x5412) shr 10) and 0b111

        fun isFunction(x: Int, y: Int): Boolean {
            if (x in 0..8 && y in 0..8) return true
            if (x in (size - 8) until size && y in 0..8) return true
            if (x in 0..8 && y in (size - 8) until size) return true
            if (x == 6 || y == 6) return true
            val alignCenter = when (version) {
                2 -> 18
                3 -> 22
                4 -> 26
                5 -> 30
                6 -> 34
                else -> -1
            }
            if (alignCenter != -1 && x in (alignCenter - 2)..(alignCenter + 2) && y in (alignCenter - 2)..(alignCenter + 2)) {
                return true
            }
            return false
        }

        fun isMasked(m: Int, x: Int, y: Int): Boolean = when (m) {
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

        val bits = mutableListOf<Int>()
        var right = size - 1
        var movingUp = true
        while (right > 0) {
            if (right == 6) right--
            val yRange = if (movingUp) (size - 1 downTo 0) else (0 until size)
            for (y in yRange) {
                for (x in intArrayOf(right, right - 1)) {
                    if (!isFunction(x, y)) {
                        val unmasked = matrix[x, y] xor isMasked(mask, x, y)
                        bits.add(if (unmasked) 1 else 0)
                    }
                }
            }
            right -= 2
            movingUp = !movingUp
        }

        val codewords = IntArray(bits.size / 8)
        for (i in codewords.indices) {
            var b = 0
            for (bitIdx in 0 until 8) {
                b = (b shl 1) or bits[i * 8 + bitIdx]
            }
            codewords[i] = b
        }

        val (numBlocks, dataCodewords) = when (version) {
            1 -> 1 to 16
            2 -> 1 to 28
            3 -> 1 to 44
            4 -> 2 to 64
            5 -> 2 to 86
            6 -> 4 to 108
            else -> error("Unsupported version $version")
        }
        val perBlock = dataCodewords / numBlocks
        val blocks = Array(numBlocks) { IntArray(perBlock) }
        for (i in 0 until dataCodewords) {
            blocks[i % numBlocks][i / numBlocks] = codewords[i]
        }

        val dataBytes = ByteArray(dataCodewords)
        var ptr = 0
        for (b in 0 until numBlocks) {
            for (j in 0 until perBlock) {
                dataBytes[ptr++] = blocks[b][j].toByte()
            }
        }

        // Mode indicator is 4 bits: 0100 (byte mode).
        val mode = (dataBytes[0].toInt() and 0xFF) shr 4
        assertEquals(4, mode)

        // Character count indicator is 8 bits (lower 4 bits of byte 0, upper 4 bits of byte 1).
        val count = ((dataBytes[0].toInt() and 0x0F) shl 4) or ((dataBytes[1].toInt() and 0xFF) shr 4)

        // Text bytes are offset by 12 bits (1.5 bytes).
        val textBytes = ByteArray(count)
        for (i in 0 until count) {
            val high = (dataBytes[i + 1].toInt() and 0x0F) shl 4
            val low = (dataBytes[i + 2].toInt() and 0xFF) shr 4
            textBytes[i] = (high or low).toByte()
        }
        return textBytes.decodeToString()
    }

    // A known matrix: the code of « Hi » as Apple's CoreImage decoder read it back (checked once by hand)
    @Test
    fun theMatrixOfHiIsTheOneAScannerReads() {
        val expected = listOf(
            "#######..##...#######",
            "#.....#.#.#...#.....#",
            "#.###.#...#.#.#.###.#",
            "#.###.#..#.##.#.###.#",
            "#.###.#.#..##.#.###.#",
            "#.....#....#..#.....#",
            "#######.#.#.#.#######",
            "..........#..........",
            "#.#.#.#.....#...#..#.",
            ".#..#..##..#.#.#.####",
            ".#.#######.#.###.####",
            ".....#.#######.###.#.",
            "####..#.##.#.###..#..",
            "........###...#...##.",
            "#######..#..#...#..##",
            "#.....#..##...#...###",
            "#.###.#.#.#.#.#.#.#.#",
            "#.###.#..###.#.#.#.#.",
            "#.###.#.#.##.###.##.#",
            "#.....#..#####.###.#.",
            "#######.#..#.###.####",
        )
        val matrix = QrCode.encode("Hi")
        assertEquals(21, matrix.size)
        val drawn = (0 until matrix.size).map { y -> (0 until matrix.size).joinToString("") { x -> if (matrix[x, y]) "#" else "." } }
        assertEquals(expected, drawn)
    }
}
