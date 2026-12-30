package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.ByteSink
import kotlin.io.encoding.Base64

private const val DEFLATE_WIRE_PREFIX = "DEFLATE1:"
private const val DEFAULT_MAX_DECOMPRESSED_WIRE_BYTES = 64L * 1024 * 1024 // 64 MiB safety cap

internal expect fun platformDeflateRaw(input: ByteArray): ByteArray?

/**
 * Encodes a UTF-8 JSON payload for Google Drive storage using raw RFC 1951 DEFLATE + Base64
 * (`DEFLATE1:<base64>`) when compression shrinks the wire payload; otherwise returns plain JSON.
 */
fun encodeDeflateWire(jsonText: String): String {
    val rawBytes = jsonText.encodeToByteArray()
    if (rawBytes.size < 256) return jsonText
    val deflated = runCatching { platformDeflateRaw(rawBytes) }.getOrNull() ?: return jsonText
    if (deflated.isEmpty()) return jsonText
    val encoded = DEFLATE_WIRE_PREFIX + Base64.encode(deflated)
    return if (encoded.length < jsonText.length) encoded else jsonText
}

/**
 * Decodes a `DEFLATE1:<base64>` payload downloaded from Google Drive via pure-Kotlin RFC 1951
 * inflate (supported across Desktop, Android, iOS, and Web), or returns plain JSON as-is.
 */
fun decodeDeflateWire(raw: String, maxOutputBytes: Long = DEFAULT_MAX_DECOMPRESSED_WIRE_BYTES): String? {
    if (!raw.startsWith(DEFLATE_WIRE_PREFIX)) return raw
    val compressed = runCatching { Base64.decode(raw.substring(DEFLATE_WIRE_PREFIX.length)) }.getOrNull()
        ?: return null
    if (compressed.isEmpty()) return null
    return runCatching {
        val out = ArrayList<ByteArray>()
        var total = 0
        val sink = object : ByteSink {
            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                if (length <= 0) return
                out += bytes.copyOfRange(offset, offset + length)
                total += length
            }
        }
        inflate(
            input = compressed,
            from = 0,
            to = compressed.size,
            maxOutput = maxOutputBytes,
            sink = sink,
        )
        val merged = ByteArray(total)
        var pos = 0
        for (chunk in out) {
            chunk.copyInto(merged, pos)
            pos += chunk.size
        }
        merged.decodeToString()
    }.getOrNull()
}
