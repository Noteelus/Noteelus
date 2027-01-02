package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import kotlin.math.sqrt

enum class ComicSemanticMode {
    ALL,
    STORY,
    VISUAL,
}

data class ComicSemanticSeriesInput(
    val seriesKey: String,
    val seriesName: String,
    val textDocument: String,
    val textHash: String,
    val coverPath: String?,
    val visualHash: String?,
    val sampleInteriorPages: (suspend () -> List<ByteArray>)? = null,
)

data class ComicSemanticHit(
    val seriesKey: String,
    val score: Float,
    val matchedText: Boolean,
    val matchedVisual: Boolean,
    val primaryModality: SemanticModality,
)

data class ComicSimilarSeriesResult(
    val seriesKey: String,
    val score: Float,
    val matchedModality: SemanticModality,
)

data class ComicSemanticIndexProgress(
    val processed: Int = 0,
    val total: Int = 0,
    val indexedText: Int = 0,
    val indexedVisual: Int = 0,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val currentLabel: String? = null,
)

data class ComicSemanticStats(
    val textSeriesCount: Int = 0,
    val visualSeriesCount: Int = 0,
) {
    val hasAnyVectors: Boolean get() = textSeriesCount > 0 || visualSeriesCount > 0
}

data class ComicLikeQueryMatch(
    val targetSeriesKey: String,
    val targetSeriesName: String,
    val mode: ComicSemanticMode,
)

data class ComicVectorEntry(
    val seriesKey: String,
    val modality: SemanticModality,
    val vectorBytes: ByteArray,
)

/**
 * Snapshot of dequantized comic similarity corpora and taxonomy anchor vectors for local,
 * offline stats/discovery computation on Desktop, Android, and iOS.
 */
data class ComicSemanticCorpusSnapshot(
    val storyCorpus: ComicSimilarityCorpus? = null,
    val visualCorpus: ComicSimilarityCorpus? = null,
    val genreAnchors: Map<String, FloatArray> = emptyMap(),
    val visualAnchors: Map<String, FloatArray> = emptyMap(),
) {
    val hasStoryVectors: Boolean get() = (storyCorpus?.keys?.size ?: 0) > 0
    val hasVisualVectors: Boolean get() = (visualCorpus?.keys?.size ?: 0) > 0
    val hasGenreAnchors: Boolean get() = genreAnchors.isNotEmpty()
    val hasVisualAnchors: Boolean get() = visualAnchors.isNotEmpty()

    companion object {
        val EMPTY = ComicSemanticCorpusSnapshot()
    }
}

/**
 * Pre-dequantized and anisotropy-centered similarity corpus for a single comic modality
 * (`TEXT` or `IMAGE`), allowing `O(1)` target lookup and `O(N)` primitive dot products.
 */
class ComicSimilarityCorpus(
    val modality: SemanticModality,
    val keys: List<String>,
    val keyToIndex: Map<String, Int>,
    val rawVectors: Array<FloatArray>,
    val centeredVectors: Array<FloatArray>?,
)

/**
 * Pure commonMain helpers for comic semantic indexing, multimodal query scoring, natural-language
 * similarity query parsing ("comme Djinn", "style de dessin comme Mages"), and peer-to-peer
 * series similarity with anisotropy removal. Works identically on Desktop, iOS, and Android.
 */
object ComicSemanticEngine {

    const val ITEM_KEY_TEXT_PREFIX = "comic_text:"
    const val ITEM_KEY_VISUAL_PREFIX = "comic_visual:"

    const val TEXT_MIN_BASE_FLOOR = 0.58f
    const val TEXT_MIN_STRONG_FLOOR = 0.63f
    const val VISUAL_MIN_BASE_FLOOR = 0.54f
    const val VISUAL_MIN_STRONG_FLOOR = 0.58f
    const val DUAL_MODALITY_BOOST = 0.04f

    const val SIMILAR_MIN_RAW_COSINE = 0.38f
    const val SIMILAR_MIN_CENTERED_COSINE = 0.15f

    const val COVER_WEIGHT_WITH_INTERIORS = 0.45f
    const val INTERIOR_WEIGHT_WITH_COVER = 0.55f

    fun itemKeyText(seriesKey: String): String = "$ITEM_KEY_TEXT_PREFIX$seriesKey"
    fun itemKeyVisual(seriesKey: String): String = "$ITEM_KEY_VISUAL_PREFIX$seriesKey"

    /**
     * Combines a cover embedding with zero or more interior page embeddings into a single
     * L2-normalized visual style vector (`0.45 * cover + 0.55 * mean(interiors)`).
     */
    fun combineWeightedVisualVectors(
        coverVec: FloatArray,
        interiorVecs: List<FloatArray>,
    ): FloatArray {
        val dims = coverVec.size
        if (dims == 0) return coverVec
        val validInteriors = interiorVecs.filter { it.size == dims }
        if (validInteriors.isEmpty()) {
            return l2Normalize(coverVec.copyOf())
        }
        val interiorMean = FloatArray(dims)
        for (vec in validInteriors) {
            for (d in 0 until dims) interiorMean[d] += vec[d]
        }
        val invCount = 1f / validInteriors.size.toFloat()
        val combined = FloatArray(dims) { d ->
            COVER_WEIGHT_WITH_INTERIORS * coverVec[d] +
                INTERIOR_WEIGHT_WITH_COVER * (interiorMean[d] * invCount)
        }
        return l2Normalize(combined)
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    private data class LikePrefix(val prefix: String, val mode: ComicSemanticMode)

    // Ordered longest-first within each priority so specific visual/story phrases match before "comme ".
    private val LIKE_PREFIXES = listOf(
        LikePrefix("style de dessin similaire a ", ComicSemanticMode.VISUAL),
        LikePrefix("style graphique similaire a ", ComicSemanticMode.VISUAL),
        LikePrefix("style de dessin comme ", ComicSemanticMode.VISUAL),
        LikePrefix("style graphique comme ", ComicSemanticMode.VISUAL),
        LikePrefix("style de dessin de ", ComicSemanticMode.VISUAL),
        LikePrefix("style graphique de ", ComicSemanticMode.VISUAL),
        LikePrefix("dessin similaire a ", ComicSemanticMode.VISUAL),
        LikePrefix("drawing style like ", ComicSemanticMode.VISUAL),
        LikePrefix("art style like ", ComicSemanticMode.VISUAL),
        LikePrefix("dessin comme ", ComicSemanticMode.VISUAL),
        LikePrefix("drawn like ", ComicSemanticMode.VISUAL),
        LikePrefix("histoire similaire a ", ComicSemanticMode.STORY),
        LikePrefix("themes similaires a ", ComicSemanticMode.STORY),
        LikePrefix("dans l'esprit de ", ComicSemanticMode.STORY),
        LikePrefix("histoire comme ", ComicSemanticMode.STORY),
        LikePrefix("theme comme ", ComicSemanticMode.STORY),
        LikePrefix("story like ", ComicSemanticMode.STORY),
        LikePrefix("plot like ", ComicSemanticMode.STORY),
        LikePrefix("dans le style de ", ComicSemanticMode.ALL),
        LikePrefix("similaires a ", ComicSemanticMode.ALL),
        LikePrefix("similaire a ", ComicSemanticMode.ALL),
        LikePrefix("style comme ", ComicSemanticMode.ALL),
        LikePrefix("proches de ", ComicSemanticMode.ALL),
        LikePrefix("similar to ", ComicSemanticMode.ALL),
        LikePrefix("proche de ", ComicSemanticMode.ALL),
        LikePrefix("style ", ComicSemanticMode.ALL),
        LikePrefix("comme ", ComicSemanticMode.ALL),
        LikePrefix("like ", ComicSemanticMode.ALL),
    )

    /**
     * Returns `true` when [rawQuery] begins with a supported French or English similarity prefix
     * (e.g. "comme ...", "style de dessin comme ...", "like ...") followed by at least 2 characters.
     */
    fun hasLikeQueryPrefix(rawQuery: String): Boolean = matchLikePrefix(rawQuery) != null

    private fun matchLikePrefix(rawQuery: String): Pair<ComicSemanticMode, String>? {
        val folded = foldSearchString(rawQuery)
            .trimEnd('?', '.', '!', ',', ';', ':')
            .trim()
        if (folded.length < 4) return null

        val matchedPrefix = LIKE_PREFIXES.firstOrNull { folded.startsWith(it.prefix) } ?: return null
        val rawTarget = folded.removePrefix(matchedPrefix.prefix).trim()
            .trim('«', '»', '"', '\'', ' ')
        if (rawTarget.length < 2) return null
        return matchedPrefix.mode to rawTarget
    }

    /**
     * Detects natural-language similarity queries in French or English (e.g. "comme Djinn",
     * "style de dessin comme Mages", "histoire similaire à Blacksad") and resolves the target
     * series key against [seriesByKey] (`seriesKey -> displayName`).
     */
    fun parseComicLikeQuery(
        rawQuery: String,
        seriesByKey: Map<String, String>,
    ): ComicLikeQueryMatch? {
        if (seriesByKey.isEmpty()) return null
        val (mode, rawTarget) = matchLikePrefix(rawQuery) ?: return null

        val targetTokens = rawTarget.split(' ').filter { it.isNotEmpty() }
        if (targetTokens.isEmpty()) return null

        var bestKey: String? = null
        var bestName: String? = null
        var bestRank = 0
        var bestLen = Int.MAX_VALUE

        for ((key, displayName) in seriesByKey) {
            val normName = foldSearchString(displayName)
            if (normName.isEmpty()) continue
            val rank = when {
                normName == rawTarget -> 400
                normName.startsWith("$rawTarget ") || normName.startsWith("$rawTarget-") || normName.startsWith("$rawTarget:") -> 320
                normName.startsWith(rawTarget) -> 260
                targetTokens.all { tok -> normName.contains(tok) } &&
                    (rawTarget.length >= 3 || normName.split(' ').any { it == rawTarget }) -> 180
                else -> 0
            }
            if (rank == 0) continue
            if (rank > bestRank || (rank == bestRank && normName.length < bestLen)) {
                bestRank = rank
                bestLen = normName.length
                bestKey = key
                bestName = displayName
            }
        }
        return if (bestKey != null && bestName != null) {
            ComicLikeQueryMatch(
                targetSeriesKey = bestKey,
                targetSeriesName = bestName,
                mode = mode,
            )
        } else {
            null
        }
    }

    fun scoreQueryAgainstComicRows(
        queryVec: FloatArray,
        rows: List<SemanticVectorEntity>,
        mode: ComicSemanticMode = ComicSemanticMode.ALL,
        limit: Int = 40,
    ): Map<String, ComicSemanticHit> {
        val entries = rows.mapNotNull { row ->
            if (row.ownerKind != SEMANTIC_OWNER_COMIC_SERIES || row.deletedAt != null) return@mapNotNull null
            val bytes = row.vectorBytes ?: return@mapNotNull null
            val modality = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
            ComicVectorEntry(
                seriesKey = row.ownerUuid,
                modality = modality,
                vectorBytes = bytes,
            )
        }
        return scoreQueryAgainstComicEntries(queryVec, entries, mode, limit)
    }

    fun scoreQueryAgainstComicEntries(
        queryVec: FloatArray,
        entries: List<ComicVectorEntry>,
        mode: ComicSemanticMode = ComicSemanticMode.ALL,
        limit: Int = 40,
    ): Map<String, ComicSemanticHit> {
        if (entries.isEmpty() || limit <= 0) return emptyMap()
        val allowText = mode == ComicSemanticMode.ALL || mode == ComicSemanticMode.STORY
        val allowVisual = mode == ComicSemanticMode.ALL || mode == ComicSemanticMode.VISUAL

        val textScores = HashMap<String, Float>()
        val visualScores = HashMap<String, Float>()

        for (entry in entries) {
            when (entry.modality) {
                SemanticModality.TEXT -> if (allowText) {
                    val s = SemanticVectorCodec.dotProductQuantized(queryVec, entry.vectorBytes)
                    val prev = textScores[entry.seriesKey]
                    if (prev == null || s > prev) textScores[entry.seriesKey] = s
                }
                SemanticModality.IMAGE -> if (allowVisual) {
                    val s = SemanticVectorCodec.dotProductQuantized(queryVec, entry.vectorBytes)
                    val prev = visualScores[entry.seriesKey]
                    if (prev == null || s > prev) visualScores[entry.seriesKey] = s
                }
                else -> Unit
            }
        }

        val textCutoff = if (textScores.isNotEmpty()) {
            SemanticRanking.adaptiveSearchCutoff(
                allCandidateScores = textScores.values,
                baseFloor = TEXT_MIN_BASE_FLOOR,
                strongFloor = TEXT_MIN_STRONG_FLOOR,
            )
        } else 1f

        val visualCutoff = if (visualScores.isNotEmpty()) {
            SemanticRanking.adaptiveSearchCutoff(
                allCandidateScores = visualScores.values,
                baseFloor = VISUAL_MIN_BASE_FLOOR,
                strongFloor = VISUAL_MIN_STRONG_FLOOR,
            )
        } else 1f

        val candidateKeys = HashSet<String>(textScores.size + visualScores.size)
        for ((k, s) in textScores) if (s >= textCutoff) candidateKeys += k
        for ((k, s) in visualScores) if (s >= visualCutoff) candidateKeys += k
        if (candidateKeys.isEmpty()) return emptyMap()

        val hits = ArrayList<ComicSemanticHit>(candidateKeys.size)
        for (key in candidateKeys) {
            val tScore = textScores[key]?.takeIf { it >= textCutoff }
            val vScore = visualScores[key]?.takeIf { it >= visualCutoff }
            val matchedText = tScore != null
            val matchedVisual = vScore != null
            val rawBest = maxOf(tScore ?: Float.NEGATIVE_INFINITY, vScore ?: Float.NEGATIVE_INFINITY)
            val combinedScore = if (matchedText && matchedVisual) {
                (rawBest + DUAL_MODALITY_BOOST).coerceAtMost(1f)
            } else {
                rawBest
            }
            val primaryModality = when {
                matchedVisual && !matchedText -> SemanticModality.IMAGE
                matchedText && !matchedVisual -> SemanticModality.TEXT
                (vScore ?: 0f) > (tScore ?: 0f) + 0.02f -> SemanticModality.IMAGE
                else -> SemanticModality.TEXT
            }
            hits += ComicSemanticHit(
                seriesKey = key,
                score = combinedScore,
                matchedText = matchedText,
                matchedVisual = matchedVisual,
                primaryModality = primaryModality,
            )
        }

        hits.sortByDescending { it.score }
        val result = LinkedHashMap<String, ComicSemanticHit>(minOf(hits.size, limit))
        for (hit in hits.take(limit)) {
            result[hit.seriesKey] = hit
        }
        return result
    }

    fun findSimilarSeriesFromRows(
        targetSeriesKey: String,
        rows: List<SemanticVectorEntity>,
        mode: ComicSemanticMode = ComicSemanticMode.STORY,
        limit: Int = 12,
    ): List<ComicSimilarSeriesResult> {
        val entries = rows.mapNotNull { row ->
            if (row.ownerKind != SEMANTIC_OWNER_COMIC_SERIES || row.deletedAt != null) return@mapNotNull null
            val bytes = row.vectorBytes ?: return@mapNotNull null
            val modality = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
            ComicVectorEntry(
                seriesKey = row.ownerUuid,
                modality = modality,
                vectorBytes = bytes,
            )
        }
        return findSimilarSeriesFromEntries(targetSeriesKey, entries, mode, limit)
    }

    fun buildSimilarityCorpus(
        entries: List<ComicVectorEntry>,
        modality: SemanticModality,
    ): ComicSimilarityCorpus {
        val bySeries = LinkedHashMap<String, FloatArray>()
        for (entry in entries) {
            if (entry.modality != modality) continue
            if (bySeries.containsKey(entry.seriesKey)) continue
            val vec = runCatching { SemanticVectorCodec.dequantizeInt8(entry.vectorBytes) }.getOrNull() ?: continue
            bySeries[entry.seriesKey] = vec
        }
        val keys = bySeries.keys.toList()
        val keyToIndex = HashMap<String, Int>(keys.size * 2)
        for (i in keys.indices) {
            keyToIndex[keys[i]] = i
        }
        val rawVectors = Array(keys.size) { idx -> bySeries.getValue(keys[idx]) }
        val centeredVectors = SemanticRanking.removeAnisotropy(rawVectors)
        return ComicSimilarityCorpus(
            modality = modality,
            keys = keys,
            keyToIndex = keyToIndex,
            rawVectors = rawVectors,
            centeredVectors = centeredVectors,
        )
    }

    fun findSimilarSeriesFromCorpora(
        targetSeriesKey: String,
        storyCorpus: ComicSimilarityCorpus?,
        visualCorpus: ComicSimilarityCorpus?,
        mode: ComicSemanticMode = ComicSemanticMode.STORY,
        limit: Int = 12,
    ): List<ComicSimilarSeriesResult> {
        if (limit <= 0) return emptyList()
        return when (mode) {
            ComicSemanticMode.STORY ->
                if (storyCorpus != null) findSimilarForModality(targetSeriesKey, storyCorpus, limit) else emptyList()
            ComicSemanticMode.VISUAL ->
                if (visualCorpus != null) findSimilarForModality(targetSeriesKey, visualCorpus, limit) else emptyList()
            ComicSemanticMode.ALL -> {
                val poolLimit = limit * 3
                val story = if (storyCorpus != null) {
                    findSimilarForModality(targetSeriesKey, storyCorpus, poolLimit).associateBy { it.seriesKey }
                } else emptyMap()
                val visual = if (visualCorpus != null) {
                    findSimilarForModality(targetSeriesKey, visualCorpus, poolLimit).associateBy { it.seriesKey }
                } else emptyMap()
                mergeAllSimilarResults(story, visual, limit)
            }
        }
    }

    fun findSimilarSeriesFromEntries(
        targetSeriesKey: String,
        entries: List<ComicVectorEntry>,
        mode: ComicSemanticMode = ComicSemanticMode.STORY,
        limit: Int = 12,
    ): List<ComicSimilarSeriesResult> {
        if (entries.isEmpty() || limit <= 0) return emptyList()

        return when (mode) {
            ComicSemanticMode.STORY ->
                findSimilarForModality(targetSeriesKey, buildSimilarityCorpus(entries, SemanticModality.TEXT), limit)
            ComicSemanticMode.VISUAL ->
                findSimilarForModality(targetSeriesKey, buildSimilarityCorpus(entries, SemanticModality.IMAGE), limit)
            ComicSemanticMode.ALL -> {
                val poolLimit = limit * 3
                val story = findSimilarForModality(
                    targetSeriesKey,
                    buildSimilarityCorpus(entries, SemanticModality.TEXT),
                    poolLimit,
                ).associateBy { it.seriesKey }
                val visual = findSimilarForModality(
                    targetSeriesKey,
                    buildSimilarityCorpus(entries, SemanticModality.IMAGE),
                    poolLimit,
                ).associateBy { it.seriesKey }
                mergeAllSimilarResults(story, visual, limit)
            }
        }
    }

    private fun mergeAllSimilarResults(
        story: Map<String, ComicSimilarSeriesResult>,
        visual: Map<String, ComicSimilarSeriesResult>,
        limit: Int,
    ): List<ComicSimilarSeriesResult> {
        val allKeys = (story.keys + visual.keys)
        if (allKeys.isEmpty()) return emptyList()
        return allKeys.mapNotNull { key ->
            val s = story[key]?.score
            val v = visual[key]?.score
            val mergedScore = when {
                s != null && v != null -> (0.60f * s + 0.40f * v).coerceIn(0f, 1f)
                s != null -> s
                v != null -> v
                else -> return@mapNotNull null
            }
            val modality = if (v != null && (s == null || v > s + 0.05f)) {
                SemanticModality.IMAGE
            } else {
                SemanticModality.TEXT
            }
            ComicSimilarSeriesResult(seriesKey = key, score = mergedScore, matchedModality = modality)
        }.sortedByDescending { it.score }.take(limit)
    }

    fun findSimilarForModality(
        targetSeriesKey: String,
        corpus: ComicSimilarityCorpus,
        limit: Int,
    ): List<ComicSimilarSeriesResult> {
        if (limit <= 0) return emptyList()
        val targetIdx = corpus.keyToIndex[targetSeriesKey] ?: return emptyList()
        val keys = corpus.keys
        if (keys.size < 2) return emptyList()

        val rawVectors = corpus.rawVectors
        val targetRaw = rawVectors[targetIdx]
        val centeredVectors = corpus.centeredVectors
        val targetCentered = centeredVectors?.get(targetIdx)

        val results = ArrayList<ComicSimilarSeriesResult>()
        for (i in keys.indices) {
            if (i == targetIdx) continue
            val rawCos = SemanticRanking.dotProduct(targetRaw, rawVectors[i])
            if (rawCos < SIMILAR_MIN_RAW_COSINE) continue

            val finalScore = if (targetCentered != null) {
                val centeredCos = SemanticRanking.dotProduct(targetCentered, centeredVectors[i])
                if (centeredCos < SIMILAR_MIN_CENTERED_COSINE) continue
                SemanticRanking.rescaleCenteredSimilarity(centeredCos)
            } else {
                rawCos.coerceIn(0f, 1f)
            }
            results += ComicSimilarSeriesResult(
                seriesKey = keys[i],
                score = finalScore,
                matchedModality = corpus.modality,
            )
        }
        results.sortByDescending { it.score }
        return results.take(limit)
    }

    private fun foldSearchString(input: String): String {
        val sb = StringBuilder(input.length)
        var prevSpace = true
        for (rawCh in input) {
            val ch = when (rawCh.lowercaseChar()) {
                'à', 'á', 'â', 'ã', 'ä', 'å' -> 'a'
                'ç' -> 'c'
                'è', 'é', 'ê', 'ë' -> 'e'
                'ì', 'í', 'î', 'ï' -> 'i'
                'ñ' -> 'n'
                'ò', 'ó', 'ô', 'õ', 'ö' -> 'o'
                'ù', 'ú', 'û', 'ü' -> 'u'
                'ý', 'ÿ' -> 'y'
                'œ' -> {
                    sb.append("oe")
                    prevSpace = false
                    continue
                }
                'æ' -> {
                    sb.append("ae")
                    prevSpace = false
                    continue
                }
                '’', '‘', 'ʼ' -> '\''
                else -> rawCh.lowercaseChar()
            }
            if (ch.isWhitespace()) {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(ch)
                prevSpace = false
            }
        }
        return sb.toString().trim()
    }
}
