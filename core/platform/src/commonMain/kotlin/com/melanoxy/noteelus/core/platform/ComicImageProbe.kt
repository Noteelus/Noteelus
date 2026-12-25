package com.melanoxy.noteelus.core.platform

/**
 * Pure-Kotlin image dimension header probe (PNG, JPEG, GIF, WebP, BMP) so we can detect portrait
 * vs. double-page landscape spreads without decoding full pixel bitmaps.
 */
fun probeComicImageSize(bytes: ByteArray): Pair<Int, Int>? {
    if (bytes.size < 16) return null
    return probePng(bytes)
        ?: probeJpeg(bytes)
        ?: probeGif(bytes)
        ?: probeWebp(bytes)
        ?: probeBmp(bytes)
}

private fun probePng(b: ByteArray): Pair<Int, Int>? {
    if (b.size < 24) return null
    if (b[0] != 0x89.toByte() || b[1] != 0x50.toByte() || b[2] != 0x4E.toByte() || b[3] != 0x47.toByte()) return null
    val w = be32(b, 16)
    val h = be32(b, 20)
    return if (w > 0 && h > 0) w to h else null
}

private fun probeGif(b: ByteArray): Pair<Int, Int>? {
    if (b.size < 10) return null
    if (b[0] != 'G'.code.toByte() || b[1] != 'I'.code.toByte() || b[2] != 'F'.code.toByte()) return null
    val w = le16(b, 6)
    val h = le16(b, 8)
    return if (w > 0 && h > 0) w to h else null
}

private fun probeBmp(b: ByteArray): Pair<Int, Int>? {
    if (b.size < 26) return null
    if (b[0] != 'B'.code.toByte() || b[1] != 'M'.code.toByte()) return null
    val w = le32(b, 18)
    val h = kotlin.math.abs(le32(b, 22))
    return if (w > 0 && h > 0) w to h else null
}

private fun probeWebp(b: ByteArray): Pair<Int, Int>? {
    if (b.size < 30) return null
    if (b[0] != 'R'.code.toByte() || b[1] != 'I'.code.toByte() || b[2] != 'F'.code.toByte() || b[3] != 'F'.code.toByte()) return null
    if (b[8] != 'W'.code.toByte() || b[9] != 'E'.code.toByte() || b[10] != 'B'.code.toByte() || b[11] != 'P'.code.toByte()) return null
    val chunk = "${b[12].toInt().toChar()}${b[13].toInt().toChar()}${b[14].toInt().toChar()}${b[15].toInt().toChar()}"
    return when (chunk) {
        "VP8X" -> {
            val w = 1 + ((b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or ((b[26].toInt() and 0xFF) shl 16))
            val h = 1 + ((b[27].toInt() and 0xFF) or ((b[28].toInt() and 0xFF) shl 8) or ((b[29].toInt() and 0xFF) shl 16))
            if (w > 0 && h > 0) w to h else null
        }
        "VP8L" -> {
            if (b[20] != 0x2F.toByte()) return null
            val bits = le32(b, 21)
            val w = (bits and 0x3FFF) + 1
            val h = ((bits ushr 14) and 0x3FFF) + 1
            if (w > 0 && h > 0) w to h else null
        }
        "VP8 " -> {
            if (b[23] != 0x9D.toByte() || b[24] != 0x01.toByte() || b[25] != 0x2A.toByte()) return null
            val w = le16(b, 26) and 0x3FFF
            val h = le16(b, 28) and 0x3FFF
            if (w > 0 && h > 0) w to h else null
        }
        else -> null
    }
}

private fun probeJpeg(b: ByteArray): Pair<Int, Int>? {
    if (b.size < 4 || b[0] != 0xFF.toByte() || b[1] != 0xD8.toByte()) return null
    var i = 2
    while (i + 3 < b.size) {
        while (i < b.size && b[i] != 0xFF.toByte()) i++
        while (i < b.size && b[i] == 0xFF.toByte()) i++
        if (i >= b.size) return null
        val marker = b[i].toInt() and 0xFF
        i++
        if (marker == 0xD8 || marker == 0xD9 || marker == 0x01 || (marker in 0xD0..0xD7)) continue
        if (i + 1 >= b.size) return null
        val segLen = be16(b, i)
        if (segLen < 2 || i + segLen > b.size) return null
        // SOF0..SOF3, SOF5..SOF7, SOF9..SOF11, SOF13..SOF15
        if ((marker in 0xC0..0xC3) || (marker in 0xC5..0xC7) || (marker in 0xC9..0xCB) || (marker in 0xCD..0xCF)) {
            if (segLen >= 7) {
                val h = be16(b, i + 3)
                val w = be16(b, i + 5)
                return if (w > 0 && h > 0) w to h else null
            }
            return null
        }
        i += segLen
    }
    return null
}

private fun be16(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)
private fun be32(b: ByteArray, at: Int): Int = (be16(b, at) shl 16) or be16(b, at + 2)
private fun le16(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)
private fun le32(b: ByteArray, at: Int): Int = le16(b, at) or (le16(b, at + 2) shl 16)
