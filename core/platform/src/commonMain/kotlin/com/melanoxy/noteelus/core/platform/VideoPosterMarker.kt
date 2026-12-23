package com.melanoxy.noteelus.data.services

private const val POSTER_MILLIS_PREFIX = "NOTEELUS_POSTER_MS="
private const val JPEG_SOI_0: Byte = 0xFF.toByte()
private const val JPEG_SOI_1: Byte = 0xD8.toByte()
private const val JPEG_COM_0: Byte = 0xFF.toByte()
private const val JPEG_COM_1: Byte = 0xFE.toByte()

/**
 * Embeds [atMillis] inside a standard JPEG COM (`FF FE`) segment right after the SOI (`FF D8`)
 * marker. For encrypted containers this travels inside the ciphertext (no clear metadata on Drive),
 * and every JPEG decoder skips COM segments natively. Non-JPEG inputs are returned untouched.
 */
internal fun withPosterMillisMarker(bytes: ByteArray, atMillis: Long): ByteArray {
    if (bytes.size < 2 || bytes[0] != JPEG_SOI_0 || bytes[1] != JPEG_SOI_1) return bytes
    val target = atMillis.coerceAtLeast(0L)
    val payload = "$POSTER_MILLIS_PREFIX$target".encodeToByteArray()
    val segLen = payload.size + 2
    val bodyStart = existingPosterMarkerEnd(bytes) ?: 2
    val out = ByteArray(2 + 4 + payload.size + (bytes.size - bodyStart))
    out[0] = JPEG_SOI_0
    out[1] = JPEG_SOI_1
    out[2] = JPEG_COM_0
    out[3] = JPEG_COM_1
    out[4] = ((segLen ushr 8) and 0xFF).toByte()
    out[5] = (segLen and 0xFF).toByte()
    payload.copyInto(out, destinationOffset = 6)
    bytes.copyInto(out, destinationOffset = 6 + payload.size, startIndex = bodyStart, endIndex = bytes.size)
    return out
}

/**
 * Reads back the poster timestamp embedded by [withPosterMillisMarker], or `null` when absent
 * (legacy poster or non-JPEG bytes).
 */
internal fun readPosterMillisMarker(bytes: ByteArray): Long? {
    val end = existingPosterMarkerEnd(bytes) ?: return null
    val text = bytes.decodeToString(startIndex = 6, endIndex = end)
    return text.removePrefix(POSTER_MILLIS_PREFIX).toLongOrNull()?.takeIf { it >= 0L }
}

private fun existingPosterMarkerEnd(bytes: ByteArray): Int? {
    if (bytes.size < 6 || bytes[0] != JPEG_SOI_0 || bytes[1] != JPEG_SOI_1) return null
    if (bytes[2] != JPEG_COM_0 || bytes[3] != JPEG_COM_1) return null
    val len = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
    val end = 4 + len
    if (len < 2 || end > bytes.size) return null
    val text = bytes.decodeToString(startIndex = 6, endIndex = end)
    return if (text.startsWith(POSTER_MILLIS_PREFIX)) end else null
}
