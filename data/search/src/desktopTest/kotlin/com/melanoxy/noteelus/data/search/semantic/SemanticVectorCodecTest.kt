package com.melanoxy.noteelus.data.search.semantic

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemanticVectorCodecTest {

    @Test
    fun truncateAndNormalizeMatryoshka256D() {
        val raw = FloatArray(768) { i -> (i + 1).toFloat() }
        val unit = SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS)
        assertEquals(SEMANTIC_DEFAULT_DIMS, unit.size)
        var normSq = 0.0
        for (v in unit) normSq += v * v
        assertEquals(1.0, normSq, 1e-4)
    }

    @Test
    fun rejectNonFiniteOrZeroVectors() {
        val nanVec = FloatArray(256) { if (it == 10) Float.NaN else 1f }
        assertFailsWith<IllegalArgumentException> {
            SemanticVectorCodec.truncateAndNormalize(nanVec, 256)
        }
        val zeroVec = FloatArray(256) { 0f }
        assertFailsWith<IllegalArgumentException> {
            SemanticVectorCodec.truncateAndNormalize(zeroVec, 256)
        }
    }

    @Test
    fun quantizeInt8PreservesCosineAccuracy() {
        val rawA = FloatArray(256) { i -> kotlin.math.sin((i + 1) * 0.13).toFloat() }
        val rawB = FloatArray(256) { i -> kotlin.math.cos((i + 2) * 0.19).toFloat() }
        val unitA = SemanticVectorCodec.truncateAndNormalize(rawA, 256)
        val unitB = SemanticVectorCodec.truncateAndNormalize(rawB, 256)

        val qA = SemanticVectorCodec.quantizeInt8(unitA)
        val qB = SemanticVectorCodec.quantizeInt8(unitB)
        assertEquals(4 + 256, qA.size)

        var exactDot = 0f
        for (i in 0 until 256) exactDot += unitA[i] * unitB[i]

        val queryVsQuant = SemanticVectorCodec.dotProductQuantized(unitA, qB)
        val quantVsQuant = SemanticVectorCodec.dotProductQuantizedPair(qA, qB)
        val selfDot = SemanticVectorCodec.dotProductQuantizedPair(qA, qA)

        assertTrue(abs(exactDot - queryVsQuant) < 0.01f, "Expected float-q dot diff < 0.01, got ${abs(exactDot - queryVsQuant)}")
        assertTrue(abs(exactDot - quantVsQuant) < 0.015f, "Expected q-q dot diff < 0.015, got ${abs(exactDot - quantVsQuant)}")
        assertTrue(selfDot > 0.99f, "Expected self similarity > 0.99, got $selfDot")
    }

    @Test
    fun sealedPayloadRoundTrip() {
        val vec = SemanticVectorCodec.quantizeInt8(
            SemanticVectorCodec.truncateAndNormalize(FloatArray(256) { (it + 1).toFloat() }, 256)
        )
        val payload = SealedSemanticPayload(
            modality = SemanticModality.IMAGE,
            dims = 256,
            vectorBytes = vec,
            snippet = "Tableau blanc architecture",
            lineNumber = 42,
        )
        val encoded = SemanticVectorCodec.encodeSealedPayload(payload)
        val decoded = assertNotNull(SemanticVectorCodec.decodeSealedPayload(encoded))
        assertEquals(SemanticModality.IMAGE, decoded.modality)
        assertEquals(256, decoded.dims)
        assertEquals(42, decoded.lineNumber)
        assertEquals("Tableau blanc architecture", decoded.snippet)
        assertTrue(vec.contentEquals(decoded.vectorBytes))

        val noSnippetPayload = payload.copy(snippet = null, lineNumber = null)
        val decodedNoSnippet = assertNotNull(
            SemanticVectorCodec.decodeSealedPayload(SemanticVectorCodec.encodeSealedPayload(noSnippetPayload))
        )
        assertNull(decodedNoSnippet.snippet)
        assertNull(decodedNoSnippet.lineNumber)
        assertNull(SemanticVectorCodec.decodeSealedPayload(byteArrayOf(1, 2, 3)))
    }
}
