package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.crypto.deterministicUuid
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val SEMANTIC_MODEL_ID = "embeddinggemma-2"
const val SEMANTIC_DEFAULT_DIMS = 256
private const val SEALED_PAYLOAD_FORMAT = 1

enum class SemanticModality(val wire: String) {
    TEXT("TEXT"),
    IMAGE("IMAGE"),
    VIDEO("VIDEO"),
    AUDIO("AUDIO");

    companion object {
        fun fromWire(value: String?): SemanticModality? = entries.firstOrNull { it.wire == value }
    }
}

data class SealedSemanticPayload(
    val modality: SemanticModality,
    val dims: Int,
    val vectorBytes: ByteArray,
    val snippet: String?,
    val lineNumber: Int?,
)

object SemanticVectorCodec {

    fun semanticPieceUuid(itemKey: String): String = deterministicUuid("semantic:$itemKey")

    /**
     * Applies Matryoshka truncation to [dims] dimensions, rejects NaN/Inf, and L2-normalizes.
     */
    fun truncateAndNormalize(raw: FloatArray, dims: Int = SEMANTIC_DEFAULT_DIMS): FloatArray {
        require(dims > 0 && raw.size >= dims) { "Expected vector of >= $dims dims, got ${raw.size}" }
        val out = FloatArray(dims)
        var sumSq = 0.0
        for (i in 0 until dims) {
            val v = raw[i]
            require(v.isFinite()) { "Embedding contains non-finite value at index $i" }
            out[i] = v
            sumSq += v.toDouble() * v.toDouble()
        }
        val norm = sqrt(sumSq)
        require(norm > 1e-12) { "Embedding norm is zero" }
        val inv = (1.0 / norm).toFloat()
        for (i in 0 until dims) {
            out[i] *= inv
        }
        return out
    }

    /**
     * Quantizes a unit-norm FloatArray into [4-byte big-endian float scale | dims signed bytes].
     */
    fun quantizeInt8(unitVector: FloatArray): ByteArray {
        val dims = unitVector.size
        var maxAbs = 0f
        for (v in unitVector) {
            require(v.isFinite()) { "Non-finite value in vector" }
            val a = abs(v)
            if (a > maxAbs) maxAbs = a
        }
        val scale = if (maxAbs > 1e-12f) maxAbs / 127f else 1f / 127f
        val out = ByteArray(4 + dims)
        writeFloatBE(out, 0, scale)
        val invScale = 1f / scale
        for (i in 0 until dims) {
            out[4 + i] = (unitVector[i] * invScale).roundToInt().coerceIn(-127, 127).toByte()
        }
        return out
    }

    fun dequantizeInt8(bytes: ByteArray): FloatArray {
        require(bytes.size > 4) { "Invalid quantized vector length: ${bytes.size}" }
        val scale = readFloatBE(bytes, 0)
        val dims = bytes.size - 4
        val out = FloatArray(dims)
        for (i in 0 until dims) {
            out[i] = bytes[4 + i].toInt() * scale
        }
        return out
    }

    /**
     * Allocation-free dot product between a query unit vector and a quantized int8 vector.
     */
    fun dotProductQuantized(queryUnit: FloatArray, quantizedBytes: ByteArray): Float {
        if (quantizedBytes.size != 4 + queryUnit.size) return 0f
        val scale = readFloatBE(quantizedBytes, 0)
        if (!scale.isFinite()) return 0f
        var acc = 0f
        for (i in queryUnit.indices) {
            acc += queryUnit[i] * quantizedBytes[4 + i].toInt()
        }
        return (acc * scale).coerceIn(-1f, 1f)
    }

    /**
     * Allocation-free cosine similarity estimate between two quantized int8 vectors.
     */
    fun dotProductQuantizedPair(a: ByteArray, b: ByteArray): Float {
        if (a.size <= 4 || a.size != b.size) return 0f
        val scaleA = readFloatBE(a, 0)
        val scaleB = readFloatBE(b, 0)
        if (!scaleA.isFinite() || !scaleB.isFinite()) return 0f
        var acc = 0L
        for (i in 4 until a.size) {
            acc += a[i].toInt() * b[i].toInt()
        }
        return (acc.toFloat() * scaleA * scaleB).coerceIn(-1f, 1f)
    }

    /**
     * Serializes a [SealedSemanticPayload] before sealing with [ContainerVault.sealSemanticPiece].
     * Format: [format=1][modalityOrdinal][dims:int32][lineNumber:int32 (-1 if null)][vecLen:int32][vec][snippetLen:int32][snippetUtf8]
     */
    fun encodeSealedPayload(payload: SealedSemanticPayload): ByteArray {
        val snippetBytes = payload.snippet?.encodeToByteArray() ?: ByteArray(0)
        val hasSnippet = if (payload.snippet != null) snippetBytes.size else -1
        val out = ByteArray(1 + 1 + 4 + 4 + 4 + payload.vectorBytes.size + 4 + snippetBytes.size)
        var pos = 0
        out[pos++] = SEALED_PAYLOAD_FORMAT.toByte()
        out[pos++] = payload.modality.ordinal.toByte()
        writeIntBE(out, pos, payload.dims); pos += 4
        writeIntBE(out, pos, payload.lineNumber ?: -1); pos += 4
        writeIntBE(out, pos, payload.vectorBytes.size); pos += 4
        payload.vectorBytes.copyInto(out, pos); pos += payload.vectorBytes.size
        writeIntBE(out, pos, hasSnippet); pos += 4
        if (snippetBytes.isNotEmpty()) {
            snippetBytes.copyInto(out, pos)
        }
        return out
    }

    fun decodeSealedPayload(bytes: ByteArray): SealedSemanticPayload? {
        if (bytes.size < 18) return null
        var pos = 0
        val format = bytes[pos++].toInt() and 0xFF
        if (format != SEALED_PAYLOAD_FORMAT) return null
        val modOrd = bytes[pos++].toInt() and 0xFF
        val modality = SemanticModality.entries.getOrNull(modOrd) ?: return null
        val dims = readIntBE(bytes, pos); pos += 4
        val rawLine = readIntBE(bytes, pos); pos += 4
        val lineNumber = if (rawLine < 0) null else rawLine
        val vecLen = readIntBE(bytes, pos); pos += 4
        if (vecLen <= 4 || dims <= 0 || pos + vecLen + 4 > bytes.size) return null
        val vec = bytes.copyOfRange(pos, pos + vecLen); pos += vecLen
        val snippetLen = readIntBE(bytes, pos); pos += 4
        val snippet = when {
            snippetLen < 0 -> null
            pos + snippetLen > bytes.size -> return null
            snippetLen == 0 -> ""
            else -> bytes.copyOfRange(pos, pos + snippetLen).decodeToString()
        }
        return SealedSemanticPayload(
            modality = modality,
            dims = dims,
            vectorBytes = vec,
            snippet = snippet,
            lineNumber = lineNumber,
        )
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

    private fun writeFloatBE(buf: ByteArray, offset: Int, value: Float) =
        writeIntBE(buf, offset, value.toRawBits())

    private fun readFloatBE(buf: ByteArray, offset: Int): Float =
        Float.fromBits(readIntBE(buf, offset))
}
