package com.melanoxy.noteelus.data.search.semantic

import kotlin.math.sqrt

/**
 * Shared ranking and geometry helpers for EmbeddingGemma 2 quantized 256D vectors:
 * - Anisotropy removal (centering by subtracting the corpus mean direction) for peer-to-peer
 *   similarity (`SimilarNotesEngine`, similar files, `NotesMapEngine`).
 * - Adaptive query-time score gating (combining an absolute floor, z-score noise gate, and
 *   relative margin to the top hit) so anisotropic noise (~0.60 baseline) does not flood search
 *   results while small or orthogonal pools keep clean recall.
 */
object SemanticRanking {

    const val DEFAULT_MIN_SEARCH_FLOOR = 0.62f
    const val ANISOTROPIC_STRONG_FLOOR = 0.67f
    const val ANISOTROPIC_MEAN_TRIGGER = 0.48f
    const val DEFAULT_RELATIVE_MARGIN = 0.09f
    const val DEFAULT_Z_SCORE_MULTIPLIER = 1.45f
    const val MIN_STATS_SAMPLE_SIZE = 8

    const val ANISOTROPY_MIN_NODES = 5
    const val ANISOTROPY_MIN_MEAN_NORM = 0.25f
    const val ANISOTROPY_MIN_RAW_COSINE = 0.40f
    const val SIMILAR_NOTES_MIN_CENTERED_COSINE = 0.18f
    const val SIMILAR_FILES_MIN_CENTERED_COSINE = 0.20f

    /**
     * Computes an adaptive cosine similarity cutoff from the score distribution of all scored
     * candidates for a single query.
     *
     * When the candidate pool is large enough (>= [minStatsSample]) and exhibits EmbeddingGemma 2's
     * narrow-cone anisotropy (mean >= [ANISOTROPIC_MEAN_TRIGGER]), raises the cutoff using:
     * `max(strongFloor, mean + zScoreMultiplier * std, topScore - relativeMargin)`.
     * Otherwise falls back cleanly to [baseFloor].
     */
    fun adaptiveSearchCutoff(
        allCandidateScores: Collection<Float>,
        baseFloor: Float = DEFAULT_MIN_SEARCH_FLOOR,
        strongFloor: Float = ANISOTROPIC_STRONG_FLOOR,
        relativeMargin: Float = DEFAULT_RELATIVE_MARGIN,
        zScoreMultiplier: Float = DEFAULT_Z_SCORE_MULTIPLIER,
        minStatsSample: Int = MIN_STATS_SAMPLE_SIZE,
    ): Float {
        if (allCandidateScores.size < minStatsSample) return baseFloor
        var sum = 0.0
        var top = Float.NEGATIVE_INFINITY
        var count = 0
        for (s in allCandidateScores) {
            if (!s.isFinite()) continue
            sum += s.toDouble()
            if (s > top) top = s
            count++
        }
        if (count < minStatsSample || !top.isFinite()) return baseFloor
        val mean = (sum / count).toFloat()
        if (mean < ANISOTROPIC_MEAN_TRIGGER) return baseFloor

        var varSum = 0.0
        for (s in allCandidateScores) {
            if (!s.isFinite()) continue
            val d = s - mean
            varSum += d.toDouble() * d.toDouble()
        }
        val std = sqrt(varSum / count).toFloat()
        val statGate = mean + zScoreMultiplier * std
        val marginGate = top - relativeMargin
        val floor = maxOf(baseFloor, strongFloor)
        return maxOf(floor, statGate, marginGate)
    }

    /**
     * Removes the dominant shared cone direction (corpus mean vector) from unit vectors and
     * re-normalizes each residual onto the unit sphere. Returns `null` if fewer than [minNodes]
     * vectors exist or if the distribution is already isotropic (`||mean|| < minMeanNorm`).
     */
    fun removeAnisotropy(
        vectors: Array<FloatArray>,
        basisIndices: List<Int>? = null,
        minNodes: Int = ANISOTROPY_MIN_NODES,
        minMeanNorm: Float = ANISOTROPY_MIN_MEAN_NORM,
    ): Array<FloatArray>? {
        if (vectors.size < minNodes) return null
        val dims = vectors[0].size
        if (dims == 0) return null

        val basis = if (basisIndices != null && basisIndices.size >= minNodes) {
            basisIndices
        } else {
            vectors.indices.toList()
        }
        val mu = FloatArray(dims)
        for (idx in basis) {
            val v = vectors[idx]
            if (v.size != dims) return null
            for (d in 0 until dims) mu[d] += v[d]
        }
        val invN = 1f / basis.size.toFloat()
        var meanSq = 0f
        for (d in 0 until dims) {
            mu[d] *= invN
            meanSq += mu[d] * mu[d]
        }
        val meanNorm = sqrt(meanSq)
        if (meanNorm < minMeanNorm) return null

        val uMu = FloatArray(dims) { d -> mu[d] / meanNorm }
        return Array(vectors.size) { i ->
            val vi = vectors[i]
            val proj = dotProduct(vi, uMu)
            val diff = FloatArray(dims) { d -> vi[d] - proj * uMu[d] }
            var sumSq = 0f
            for (d in 0 until dims) sumSq += diff[d] * diff[d]
            val norm = sqrt(sumSq)
            if (norm > 1e-5f) {
                for (d in 0 until dims) diff[d] /= norm
            } else {
                diff.fill(0f)
            }
            diff
        }
    }

    /**
     * Rescales a centered cosine similarity `[-1, 1]` into `[0, 1]` matching `NotesMapEngine`.
     */
    fun rescaleCenteredSimilarity(centeredCosine: Float): Float =
        (0.5f + 0.5f * centeredCosine).coerceIn(0f, 1f)

    fun dotProduct(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var acc = 0f
        for (i in a.indices) acc += a[i] * b[i]
        return acc.coerceIn(-1f, 1f)
    }

    /**
     * Weighted L2-normalized centroid of quantized int8 vectors.
     */
    fun normalizedCentroid(weightedVectors: List<Pair<ByteArray, Float>>): FloatArray? {
        if (weightedVectors.isEmpty()) return null
        var sum: FloatArray? = null
        var count = 0
        for ((bytes, weight) in weightedVectors) {
            if (weight <= 0f) continue
            val vec = runCatching { SemanticVectorCodec.dequantizeInt8(bytes) }.getOrNull() ?: continue
            val acc = sum
            if (acc == null) {
                sum = FloatArray(vec.size) { i -> vec[i] * weight }
            } else if (acc.size == vec.size) {
                for (i in vec.indices) acc[i] += vec[i] * weight
            } else {
                continue
            }
            count++
        }
        val raw = sum ?: return null
        if (count == 0) return null
        var sumSq = 0.0
        for (v in raw) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq)
        if (norm <= 1e-12) return null
        val inv = (1.0 / norm).toFloat()
        for (i in raw.indices) raw[i] *= inv
        return raw
    }
}
