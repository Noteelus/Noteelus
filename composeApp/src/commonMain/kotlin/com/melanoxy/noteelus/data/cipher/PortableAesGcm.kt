package com.melanoxy.noteelus.data.cipher

/**
 * Portable FIPS-197 AES-256 + NIST SP 800-38D GCM (12-byte IV, 16-byte tag) used by WebAssembly
 * targets where synchronous AES-GCM primitives are needed alongside async Web Crypto PBKDF2.
 * Round keys and working blocks are wiped in finally blocks; tag verification uses [sameBytes].
 */
internal object PortableAesGcm : AesGcm {

    override fun seal(
        key: ByteArray,
        nonce: ByteArray,
        associatedData: ByteArray,
        input: ByteArray,
        inputOffset: Int,
        inputLength: Int,
        output: ByteArray,
        outputOffset: Int,
    ) {
        require(key.size == KEY_BYTES && nonce.size == NONCE_BYTES)
        require(inputOffset >= 0 && inputLength >= 0 && inputOffset + inputLength <= input.size)
        require(outputOffset >= 0 && outputOffset + inputLength + TAG_BYTES <= output.size)

        val roundKeys = expandKey256(key)
        val h = ByteArray(16)
        val j0 = ByteArray(16)
        val counter = ByteArray(16)
        val keystream = ByteArray(16)
        val tag = ByteArray(16)
        try {
            aesEncryptBlock(roundKeys, h, 0, h, 0) // H = E_K(0^128)
            nonce.copyInto(j0, 0, 0, NONCE_BYTES)
            j0[15] = 1
            j0.copyInto(counter)

            // GCTR starting at inc32(J0)
            var pos = 0
            while (pos < inputLength) {
                inc32(counter)
                aesEncryptBlock(roundKeys, counter, 0, keystream, 0)
                val take = minOf(16, inputLength - pos)
                for (i in 0 until take) {
                    output[outputOffset + pos + i] =
                        (input[inputOffset + pos + i].toInt() xor keystream[i].toInt()).toByte()
                }
                pos += take
            }

            // S = GHASH_H(A || 0^v || C || 0^u || len(A)_64 || len(C)_64)
            computeGhash(h, associatedData, output, outputOffset, inputLength, tag)
            // T = GCTR_K(J0, S) = E_K(J0) xor S
            aesEncryptBlock(roundKeys, j0, 0, keystream, 0)
            for (i in 0 until TAG_BYTES) {
                output[outputOffset + inputLength + i] =
                    (tag[i].toInt() xor keystream[i].toInt()).toByte()
            }
        } finally {
            roundKeys.fill(0)
            h.fill(0)
            j0.fill(0)
            counter.fill(0)
            keystream.fill(0)
            tag.fill(0)
        }
    }

    override fun open(
        key: ByteArray,
        nonce: ByteArray,
        associatedData: ByteArray,
        input: ByteArray,
        inputOffset: Int,
        inputLength: Int,
        output: ByteArray,
        outputOffset: Int,
    ): Boolean {
        require(key.size == KEY_BYTES && nonce.size == NONCE_BYTES)
        if (inputLength < TAG_BYTES) return false
        val plainLength = inputLength - TAG_BYTES
        require(inputOffset >= 0 && inputOffset + inputLength <= input.size)
        require(outputOffset >= 0 && outputOffset + plainLength <= output.size)

        val roundKeys = expandKey256(key)
        val h = ByteArray(16)
        val j0 = ByteArray(16)
        val counter = ByteArray(16)
        val keystream = ByteArray(16)
        val expectedTag = ByteArray(16)
        val actualTag = ByteArray(16)
        try {
            aesEncryptBlock(roundKeys, h, 0, h, 0)
            nonce.copyInto(j0, 0, 0, NONCE_BYTES)
            j0[15] = 1

            // Authenticate BEFORE decrypting into output
            computeGhash(h, associatedData, input, inputOffset, plainLength, expectedTag)
            aesEncryptBlock(roundKeys, j0, 0, keystream, 0)
            for (i in 0 until TAG_BYTES) {
                expectedTag[i] = (expectedTag[i].toInt() xor keystream[i].toInt()).toByte()
            }
            input.copyInto(actualTag, 0, inputOffset + plainLength, inputOffset + inputLength)
            if (!sameBytes(expectedTag, actualTag)) return false

            j0.copyInto(counter)
            var pos = 0
            while (pos < plainLength) {
                inc32(counter)
                aesEncryptBlock(roundKeys, counter, 0, keystream, 0)
                val take = minOf(16, plainLength - pos)
                for (i in 0 until take) {
                    output[outputOffset + pos + i] =
                        (input[inputOffset + pos + i].toInt() xor keystream[i].toInt()).toByte()
                }
                pos += take
            }
            return true
        } finally {
            roundKeys.fill(0)
            h.fill(0)
            j0.fill(0)
            counter.fill(0)
            keystream.fill(0)
            expectedTag.fill(0)
            actualTag.fill(0)
        }
    }

    private fun inc32(block: ByteArray) {
        for (i in 15 downTo 12) {
            val v = (block[i].toInt() and 0xFF) + 1
            block[i] = v.toByte()
            if (v <= 0xFF) break
        }
    }

    // GHASH in GF(2^128) with polynomial x^128 + x^7 + x^2 + x + 1 (NIST SP 800-38D §6.4),
    // accelerated 4x with Shoup's 4-bit table (16 precomputed multiples of H, wiped in finally).
    private fun computeGhash(
        h: ByteArray,
        aad: ByteArray,
        cipher: ByteArray,
        cipherOffset: Int,
        cipherLength: Int,
        out: ByteArray,
    ) {
        val mHi = LongArray(16)
        val mLo = LongArray(16)
        val block = ByteArray(16)
        try {
            // Build M[0..15] where M[8] = H, M[4] = H*x, M[2] = H*x^2, M[1] = H*x^3
            var tHi = getLongBE(h, 0)
            var tLo = getLongBE(h, 8)
            mHi[8] = tHi
            mLo[8] = tLo
            for (bit in intArrayOf(4, 2, 1)) {
                val rMask = -(tLo and 1L)
                tLo = (tLo ushr 1) or (tHi shl 63)
                tHi = (tHi ushr 1) xor (0xE100000000000000UL.toLong() and rMask)
                mHi[bit] = tHi
                mLo[bit] = tLo
            }
            for (i in 1 until 16) {
                val lowBit = i and -i
                if (lowBit != i) {
                    val rest = i xor lowBit
                    mHi[i] = mHi[rest] xor mHi[lowBit]
                    mLo[i] = mLo[rest] xor mLo[lowBit]
                }
            }

            var xHi = 0L
            var xLo = 0L

            fun ghashBlock(bHi: Long, bLo: Long) {
                val yHi = xHi xor bHi
                val yLo = xLo xor bLo
                var zHi = 0L
                var zLo = 0L
                // Process 16 bytes LSB-to-MSB, two 4-bit nibbles per byte (32 iterations vs 128)
                for (i in 0 until 16) {
                    val nibble = ((yLo ushr (i * 4)) and 0xFL).toInt()
                    val rem = (zLo and 0xFL).toInt()
                    zLo = (zLo ushr 4) or (zHi shl 60)
                    zHi = (zHi ushr 4) xor (GHASH_R[rem] shl 48)
                    zHi = zHi xor mHi[nibble]
                    zLo = zLo xor mLo[nibble]
                }
                for (i in 0 until 16) {
                    val nibble = ((yHi ushr (i * 4)) and 0xFL).toInt()
                    val rem = (zLo and 0xFL).toInt()
                    zLo = (zLo ushr 4) or (zHi shl 60)
                    zHi = (zHi ushr 4) xor (GHASH_R[rem] shl 48)
                    zHi = zHi xor mHi[nibble]
                    zLo = zLo xor mLo[nibble]
                }
                xHi = zHi
                xLo = zLo
            }

            var pos = 0
            while (pos + 16 <= aad.size) {
                ghashBlock(getLongBE(aad, pos), getLongBE(aad, pos + 8))
                pos += 16
            }
            if (pos < aad.size) {
                block.fill(0)
                aad.copyInto(block, 0, pos, aad.size)
                ghashBlock(getLongBE(block, 0), getLongBE(block, 8))
            }

            pos = 0
            while (pos + 16 <= cipherLength) {
                ghashBlock(getLongBE(cipher, cipherOffset + pos), getLongBE(cipher, cipherOffset + pos + 8))
                pos += 16
            }
            if (pos < cipherLength) {
                block.fill(0)
                cipher.copyInto(block, 0, cipherOffset + pos, cipherOffset + cipherLength)
                ghashBlock(getLongBE(block, 0), getLongBE(block, 8))
            }

            // Length block: 64-bit big-endian bit length of AAD || 64-bit big-endian bit length of C
            ghashBlock(aad.size.toLong() * 8L, cipherLength.toLong() * 8L)
            putLongBE(out, 0, xHi)
            putLongBE(out, 8, xLo)
        } finally {
            mHi.fill(0L)
            mLo.fill(0L)
            block.fill(0)
        }
    }

    private val GHASH_R = longArrayOf(
        0x0000L, 0x1C20L, 0x3840L, 0x2460L, 0x7080L, 0x6CA0L, 0x48C0L, 0x54E0L,
        0xE100L, 0xFD20L, 0xD940L, 0xC560L, 0x9180L, 0x8DA0L, 0xA9C0L, 0xB5E0L,
    )

    private fun getLongBE(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 56) or
            ((b[off + 1].toLong() and 0xFF) shl 48) or
            ((b[off + 2].toLong() and 0xFF) shl 40) or
            ((b[off + 3].toLong() and 0xFF) shl 32) or
            ((b[off + 4].toLong() and 0xFF) shl 24) or
            ((b[off + 5].toLong() and 0xFF) shl 16) or
            ((b[off + 6].toLong() and 0xFF) shl 8) or
            (b[off + 7].toLong() and 0xFF)

    private fun putLongBE(b: ByteArray, off: Int, v: Long) {
        b[off] = (v ushr 56).toByte()
        b[off + 1] = (v ushr 48).toByte()
        b[off + 2] = (v ushr 40).toByte()
        b[off + 3] = (v ushr 32).toByte()
        b[off + 4] = (v ushr 24).toByte()
        b[off + 5] = (v ushr 16).toByte()
        b[off + 6] = (v ushr 8).toByte()
        b[off + 7] = v.toByte()
    }

    // ---- FIPS-197 AES-256 (14 rounds, 60 32-bit words) ----

    private val SBOX = intArrayOf(
        0x63, 0x7c, 0x77, 0x7b, 0xf2, 0x6b, 0x6f, 0xc5, 0x30, 0x01, 0x67, 0x2b, 0xfe, 0xd7, 0xab, 0x76,
        0xca, 0x82, 0xc9, 0x7d, 0xfa, 0x59, 0x47, 0xf0, 0xad, 0xd4, 0xa2, 0xaf, 0x9c, 0xa4, 0x72, 0xc0,
        0xb7, 0xfd, 0x93, 0x26, 0x36, 0x3f, 0xf7, 0xcc, 0x34, 0xa5, 0xe5, 0xf1, 0x71, 0xd8, 0x31, 0x15,
        0x04, 0xc7, 0x23, 0xc3, 0x18, 0x96, 0x05, 0x9a, 0x07, 0x12, 0x80, 0xe2, 0xeb, 0x27, 0xb2, 0x75,
        0x09, 0x83, 0x2c, 0x1a, 0x1b, 0x6e, 0x5a, 0xa0, 0x52, 0x3b, 0xd6, 0xb3, 0x29, 0xe3, 0x2f, 0x84,
        0x53, 0xd1, 0x00, 0xed, 0x20, 0xfc, 0xb1, 0x5b, 0x6a, 0xcb, 0xbe, 0x39, 0x4a, 0x4c, 0x58, 0xcf,
        0xd0, 0xef, 0xaa, 0xfb, 0x43, 0x4d, 0x33, 0x85, 0x45, 0xf9, 0x02, 0x7f, 0x50, 0x3c, 0x9f, 0xa8,
        0x51, 0xa3, 0x40, 0x8f, 0x92, 0x9d, 0x38, 0xf5, 0xbc, 0xb6, 0xda, 0x21, 0x10, 0xff, 0xf3, 0xd2,
        0xcd, 0x0c, 0x13, 0xec, 0x5f, 0x97, 0x44, 0x17, 0xc4, 0xa7, 0x7e, 0x3d, 0x64, 0x5d, 0x19, 0x73,
        0x60, 0x81, 0x4f, 0xdc, 0x22, 0x2a, 0x90, 0x88, 0x46, 0xee, 0xb8, 0x14, 0xde, 0x5e, 0x0b, 0xdb,
        0xe0, 0x32, 0x3a, 0x0a, 0x49, 0x06, 0x24, 0x5c, 0xc2, 0xd3, 0xac, 0x62, 0x91, 0x95, 0xe4, 0x79,
        0xe7, 0xc8, 0x37, 0x6d, 0x8d, 0xd5, 0x4e, 0xa9, 0x6c, 0x56, 0xf4, 0xea, 0x65, 0x7a, 0xae, 0x08,
        0xba, 0x78, 0x25, 0x2e, 0x1c, 0xa6, 0xb4, 0xc6, 0xe8, 0xdd, 0x74, 0x1f, 0x4b, 0xbd, 0x8b, 0x8a,
        0x70, 0x3e, 0xb5, 0x66, 0x48, 0x03, 0xf6, 0x0e, 0x61, 0x35, 0x57, 0xb9, 0x86, 0xc1, 0x1d, 0x9e,
        0xe1, 0xf8, 0x98, 0x11, 0x69, 0xd9, 0x8e, 0x94, 0x9b, 0x1e, 0x87, 0xe9, 0xce, 0x55, 0x28, 0xdf,
        0x8c, 0xa1, 0x89, 0x0d, 0xbf, 0xe6, 0x42, 0x68, 0x41, 0x99, 0x2d, 0x0f, 0xb0, 0x54, 0xbb, 0x16,
    )

    private val RCON = intArrayOf(
        0x01000000, 0x02000000, 0x04000000, 0x08000000,
        0x10000000, 0x20000000, 0x40000000,
    )

    private fun subWord(w: Int): Int =
        (SBOX[(w ushr 24) and 0xFF] shl 24) or
            (SBOX[(w ushr 16) and 0xFF] shl 16) or
            (SBOX[(w ushr 8) and 0xFF] shl 8) or
            SBOX[w and 0xFF]

    private fun expandKey256(key: ByteArray): IntArray {
        val w = IntArray(60)
        for (i in 0 until 8) {
            val o = i * 4
            w[i] = ((key[o].toInt() and 0xFF) shl 24) or
                ((key[o + 1].toInt() and 0xFF) shl 16) or
                ((key[o + 2].toInt() and 0xFF) shl 8) or
                (key[o + 3].toInt() and 0xFF)
        }
        for (i in 8 until 60) {
            var temp = w[i - 1]
            if (i % 8 == 0) {
                temp = subWord((temp shl 8) or (temp ushr 24)) xor RCON[i / 8 - 1]
            } else if (i % 8 == 4) {
                temp = subWord(temp)
            }
            w[i] = w[i - 8] xor temp
        }
        return w
    }

    private fun xtime(b: Int): Int {
        val shifted = (b shl 1) and 0xFF
        return if ((b and 0x80) != 0) shifted xor 0x1B else shifted
    }

    private fun aesEncryptBlock(rk: IntArray, input: ByteArray, inOff: Int, output: ByteArray, outOff: Int) {
        val s = IntArray(16)
        for (i in 0 until 16) s[i] = input[inOff + i].toInt() and 0xFF

        addRoundKey(s, rk, 0)

        for (round in 1..13) {
            // SubBytes
            for (i in 0 until 16) s[i] = SBOX[s[i]]
            // ShiftRows
            var t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t
            t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t
            t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t
            // MixColumns
            for (col in 0 until 4) {
                val c = col * 4
                val a0 = s[c]; val a1 = s[c + 1]; val a2 = s[c + 2]; val a3 = s[c + 3]
                val u = a0 xor a1 xor a2 xor a3
                s[c] = a0 xor u xor xtime(a0 xor a1)
                s[c + 1] = a1 xor u xor xtime(a1 xor a2)
                s[c + 2] = a2 xor u xor xtime(a2 xor a3)
                s[c + 3] = a3 xor u xor xtime(a3 xor a0)
            }
            addRoundKey(s, rk, round * 4)
        }

        // Final round (no MixColumns)
        for (i in 0 until 16) s[i] = SBOX[s[i]]
        var t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t
        t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t
        t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t
        addRoundKey(s, rk, 14 * 4)

        for (i in 0 until 16) output[outOff + i] = s[i].toByte()
        s.fill(0)
    }

    private fun addRoundKey(s: IntArray, rk: IntArray, wOff: Int) {
        for (col in 0 until 4) {
            val w = rk[wOff + col]
            val c = col * 4
            s[c] = s[c] xor ((w ushr 24) and 0xFF)
            s[c + 1] = s[c + 1] xor ((w ushr 16) and 0xFF)
            s[c + 2] = s[c + 2] xor ((w ushr 8) and 0xFF)
            s[c + 3] = s[c + 3] xor (w and 0xFF)
        }
    }
}
