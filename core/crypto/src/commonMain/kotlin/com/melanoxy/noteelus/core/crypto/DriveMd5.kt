package com.melanoxy.noteelus.data.drive

// Pure-Kotlin RFC 1321 MD5 for matching Google Drive's `md5Checksum` across Desktop, Android and iOS
// without platform crypto dependencies, plus deterministic RFC 4122 v3-style UUID derivation.
internal fun md5Bytes(input: ByteArray): ByteArray {
    val msgLen = input.size
    val numBlocks = ((msgLen + 8) ushr 6) + 1
    val totalLen = numBlocks shl 6
    val padded = ByteArray(totalLen)
    input.copyInto(padded)
    padded[msgLen] = 0x80.toByte()

    val bitLen = msgLen.toLong() * 8L
    for (i in 0 until 8) {
        padded[totalLen - 8 + i] = ((bitLen ushr (8 * i)) and 0xFFL).toByte()
    }

    var a0 = 0x67452301
    var b0 = 0xEFCDAB89.toInt()
    var c0 = 0x98BADCFE.toInt()
    var d0 = 0x10325476

    val m = IntArray(16)
    for (block in 0 until numBlocks) {
        val base = block shl 6
        for (j in 0 until 16) {
            val idx = base + (j shl 2)
            m[j] = (padded[idx].toInt() and 0xFF) or
                ((padded[idx + 1].toInt() and 0xFF) shl 8) or
                ((padded[idx + 2].toInt() and 0xFF) shl 16) or
                ((padded[idx + 3].toInt() and 0xFF) shl 24)
        }
        var a = a0
        var b = b0
        var c = c0
        var d = d0
        for (i in 0 until 64) {
            val f: Int
            val g: Int
            when {
                i < 16 -> {
                    f = (b and c) or (b.inv() and d)
                    g = i
                }
                i < 32 -> {
                    f = (d and b) or (d.inv() and c)
                    g = (5 * i + 1) and 15
                }
                i < 48 -> {
                    f = b xor c xor d
                    g = (3 * i + 5) and 15
                }
                else -> {
                    f = c xor (b or d.inv())
                    g = (7 * i) and 15
                }
            }
            val temp = d
            d = c
            c = b
            b += (a + f + MD5_K[i] + m[g]).rotateLeft(MD5_S[i])
            a = temp
        }
        a0 += a
        b0 += b
        c0 += c
        d0 += d
    }

    val out = ByteArray(16)
    val regs = intArrayOf(a0, b0, c0, d0)
    for (r in 0 until 4) {
        val v = regs[r]
        out[r * 4] = (v and 0xFF).toByte()
        out[r * 4 + 1] = ((v ushr 8) and 0xFF).toByte()
        out[r * 4 + 2] = ((v ushr 16) and 0xFF).toByte()
        out[r * 4 + 3] = ((v ushr 24) and 0xFF).toByte()
    }
    return out
}

internal fun md5Hex(bytes: ByteArray): String {
    val digest = md5Bytes(bytes)
    val chars = CharArray(32)
    for (i in digest.indices) {
        val v = digest[i].toInt() and 0xFF
        chars[i * 2] = HEX_DIGITS[v ushr 4]
        chars[i * 2 + 1] = HEX_DIGITS[v and 0x0F]
    }
    return chars.concatToString()
}

internal fun md5Hex(text: String): String = md5Hex(text.encodeToByteArray())

// Deterministic lowercase RFC 4122 UUID derived from `seed` (version 3, RFC 4122 variant).
// Guarantees idempotent note/folder/container creation across network cuts and multi-device syncs.
internal fun deterministicUuid(seed: String): String {
    val bytes = md5Bytes(seed.encodeToByteArray())
    bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x30).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
    return buildString(36) {
        for (i in 0 until 16) {
            if (i == 4 || i == 6 || i == 8 || i == 10) append('-')
            val v = bytes[i].toInt() and 0xFF
            append(HEX_DIGITS[v ushr 4])
            append(HEX_DIGITS[v and 0x0F])
        }
    }
}

private const val HEX_DIGITS = "0123456789abcdef"

private val MD5_S = intArrayOf(
    7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
    5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
    4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
    6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
)

private val MD5_K = intArrayOf(
    0xD76AA478.toInt(), 0xE8C7B756.toInt(), 0x242070DB, 0xC1BDCEEE.toInt(),
    0xF57C0FAF.toInt(), 0x4787C62A, 0xA8304613.toInt(), 0xFD469501.toInt(),
    0x698098D8, 0x8B44F7AF.toInt(), 0xFFFF5BB1.toInt(), 0x895CD7BE.toInt(),
    0x6B901122, 0xFD987193.toInt(), 0xA679438E.toInt(), 0x49B40821,
    0xF61E2562.toInt(), 0xC040B340.toInt(), 0x265E5A51, 0xE9B6C7AA.toInt(),
    0xD62F105D.toInt(), 0x02441453, 0xD8A1E681.toInt(), 0xE7D3FBC8.toInt(),
    0x21E1CDE6, 0xC33707D6.toInt(), 0xF4D50D87.toInt(), 0x455A14ED,
    0xA9E3E905.toInt(), 0xFCEFA3F8.toInt(), 0x676F02D9, 0x8D2A4C8A.toInt(),
    0xFFFA3942.toInt(), 0x8771F681.toInt(), 0x6D9D6122, 0xFDE5380C.toInt(),
    0xA4BEEA44.toInt(), 0x4BDECFA9, 0xF6BB4B60.toInt(), 0xBEBFBC70.toInt(),
    0x289B7EC6, 0xEAA127FA.toInt(), 0xD4EF3085.toInt(), 0x04881D05,
    0xD9D4D039.toInt(), 0xE6DB99E5.toInt(), 0x1FA27CF8, 0xC4AC5665.toInt(),
    0xF4292244.toInt(), 0x432AFF97, 0xAB9423A7.toInt(), 0xFC93A039.toInt(),
    0x655B59C3, 0x8F0CCC92.toInt(), 0xFFEFF47D.toInt(), 0x85845DD1.toInt(),
    0x6FA87E4F, 0xFE2CE6E0.toInt(), 0xA3014314.toInt(), 0x4E0811A1,
    0xF7537E82.toInt(), 0xBD3AF235.toInt(), 0x2AD7D2BB, 0xEB86D391.toInt(),
)
