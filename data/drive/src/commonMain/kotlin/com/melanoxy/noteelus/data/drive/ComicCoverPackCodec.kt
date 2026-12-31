package com.melanoxy.noteelus.data.drive

private val NCCP_MAGIC = byteArrayOf('N'.code.toByte(), 'C'.code.toByte(), 'C'.code.toByte(), 'P'.code.toByte())
private const val NCCP_VERSION = 1
private const val NCCP_MAX_KEY_BYTES = 256
private const val NCCP_MAX_RECORD_BYTES = 4 * 1024 * 1024

/**
 * Validates that a cover cache key is safe to store on every platform filesystem
 * (no path separators, traversal sequences, or control characters).
 */
fun isSafeComicCoverKey(key: String): Boolean {
    if (key.isEmpty() || key.length > 128 || ".." in key) return false
    return key.all { ch ->
        ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '.' || ch == '-'
    }
}

/**
 * Encodes `(comicKey, jpegBytes)` pairs into a compact immutable `NCCP` v1 binary pack:
 * `[4B magic "NCCP"][4B version=1] ([2B keyLen BE][key UTF-8][4B dataLen BE][bytes])*`.
 */
fun encodeComicCoverPack(entries: List<Pair<String, ByteArray>>): ByteArray {
    val valid = ArrayList<Pair<ByteArray, ByteArray>>(entries.size)
    var totalSize = 8
    for ((key, data) in entries) {
        if (!isSafeComicCoverKey(key)) continue
        if (data.isEmpty() || data.size > NCCP_MAX_RECORD_BYTES) continue
        val keyBytes = key.encodeToByteArray()
        if (keyBytes.isEmpty() || keyBytes.size > NCCP_MAX_KEY_BYTES) continue
        valid += keyBytes to data
        totalSize += 2 + keyBytes.size + 4 + data.size
    }
    val out = ByteArray(totalSize)
    NCCP_MAGIC.copyInto(out, 0)
    writeIntBE(out, 4, NCCP_VERSION)
    var pos = 8
    for ((keyBytes, data) in valid) {
        out[pos] = ((keyBytes.size ushr 8) and 0xFF).toByte()
        out[pos + 1] = (keyBytes.size and 0xFF).toByte()
        pos += 2
        keyBytes.copyInto(out, pos)
        pos += keyBytes.size
        writeIntBE(out, pos, data.size)
        pos += 4
        data.copyInto(out, pos)
        pos += data.size
    }
    return out
}

/**
 * Decodes an `NCCP` v1 binary cover pack strictly, returning an empty map if the header is
 * corrupted or truncated. Unsafe keys are rejected.
 */
fun decodeComicCoverPack(bytes: ByteArray): Map<String, ByteArray> {
    if (bytes.size < 8) return emptyMap()
    if (!NCCP_MAGIC.indices.all { bytes[it] == NCCP_MAGIC[it] }) return emptyMap()
    if (readIntBE(bytes, 4) != NCCP_VERSION) return emptyMap()
    val result = LinkedHashMap<String, ByteArray>()
    var pos = 8
    while (pos < bytes.size) {
        if (pos + 2 > bytes.size) return emptyMap()
        val keyLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
        pos += 2
        if (keyLen <= 0 || keyLen > NCCP_MAX_KEY_BYTES || pos + keyLen + 4 > bytes.size) return emptyMap()
        val key = bytes.decodeToString(pos, pos + keyLen)
        pos += keyLen
        val dataLen = readIntBE(bytes, pos)
        pos += 4
        if (dataLen <= 0 || dataLen > NCCP_MAX_RECORD_BYTES || pos + dataLen > bytes.size) return emptyMap()
        val data = bytes.copyOfRange(pos, pos + dataLen)
        pos += dataLen
        if (isSafeComicCoverKey(key)) {
            result[key] = data
        }
    }
    return result
}

private fun writeIntBE(buf: ByteArray, offset: Int, value: Int) {
    buf[offset] = ((value ushr 24) and 0xFF).toByte()
    buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
    buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
    buf[offset + 3] = (value and 0xFF).toByte()
}

private fun readIntBE(buf: ByteArray, offset: Int): Int =
    ((buf[offset].toInt() and 0xFF) shl 24) or
        ((buf[offset + 1].toInt() and 0xFF) shl 16) or
        ((buf[offset + 2].toInt() and 0xFF) shl 8) or
        (buf[offset + 3].toInt() and 0xFF)
