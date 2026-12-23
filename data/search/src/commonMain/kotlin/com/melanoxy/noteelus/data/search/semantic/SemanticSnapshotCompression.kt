package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.crypto.ByteSink
import com.melanoxy.noteelus.core.platform.inflate
import kotlin.io.encoding.Base64

private const val DEFLATE_WIRE_PREFIX = "DEFLATE1:"
private const val MAX_DECOMPRESSED_SNAPSHOT_BYTES = 32L * 1024 * 1024 // 32 MiB safety cap

internal expect fun platformDeflateRaw(input: ByteArray): ByteArray?

/**
 * Encodes a semantic index JSON snapshot for Google Drive storage.
 * Uses raw RFC 1951 DEFLATE + Base64 (`DEFLATE1:...`) when compression shrinks the wire payload,
 * and falls back cleanly to plain JSON for tiny snapshots or read-only targets.
 */
internal fun encodeSemanticSnapshotWire(jsonText: String): String {
    val rawBytes = jsonText.encodeToByteArray()
    if (rawBytes.size < 256) return jsonText
    val deflated = runCatching { platformDeflateRaw(rawBytes) }.getOrNull() ?: return jsonText
    if (deflated.isEmpty()) return jsonText
    val encoded = DEFLATE_WIRE_PREFIX + Base64.encode(deflated)
    return if (encoded.length < jsonText.length) encoded else jsonText
}

/**
 * Decodes a semantic index wire payload downloaded from Google Drive, transparently supporting both
 * compressed `DEFLATE1:<base64>` payloads (pure-Kotlin RFC 1951 inflate across Desktop/Android/iOS)
 * and legacy/uncompressed plain JSON snapshots.
 */
internal fun decodeSemanticSnapshotWire(raw: String): String? {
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
            maxOutput = MAX_DECOMPRESSED_SNAPSHOT_BYTES,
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
