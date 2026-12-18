package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.local.dao.SemanticVectorDao
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity

data class ExtractedSemanticRow(
    val vectorBytes: ByteArray,
    val modality: SemanticModality,
    val snippet: String?,
    val lineNumber: Int?,
)

private const val MAX_QUERY_CACHE = 32
private const val MAX_EPHEMERAL_DOC_CACHE = 1024
private const val MAX_EPHEMERAL_CANDIDATES = 48
private const val HOST_NOTE_ATTACHMENT_FALLBACK_FACTOR = 0.92f

/**
 * Ranks Agenda association picker items (notes, attachments, calendar events, and tasks) on Desktop
 * using EmbeddingGemma 2 vectors in Room (for indexed notes & files) and bounded in-memory ephemeral
 * embeddings (for calendar event and task titles).
 */
class DesktopAgendaSemanticRanker(
    private val vectorDao: SemanticVectorDao,
    private val extractRowPayload: suspend (SemanticVectorEntity) -> ExtractedSemanticRow?,
    private val embedQuery: suspend (String) -> FloatArray,
    private val embedDocument: suspend (String) -> FloatArray,
    private val cachedRowsProvider: (suspend (String) -> List<CachedSemanticVector>?)? = null,
) {
    private val cacheLock = Any()
    private var cachedModelVersion: String? = null

    private val queryCache = object : LinkedHashMap<String, FloatArray>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean =
            size > MAX_QUERY_CACHE
    }

    private val ephemeralDocCache = object : LinkedHashMap<String, ByteArray>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean =
            size > MAX_EPHEMERAL_DOC_CACHE
    }

    fun clear() {
        synchronized(cacheLock) {
            cachedModelVersion = null
            queryCache.clear()
            ephemeralDocCache.clear()
        }
    }

    suspend fun rank(
        modelVersion: String,
        query: String,
        noteUuids: Set<String> = emptySet(),
        attachmentStoredNames: Set<String> = emptySet(),
        attachmentHostNoteUuids: Map<String, List<String>> = emptyMap(),
        eventCandidates: List<AgendaSemanticCandidate> = emptyList(),
        taskCandidates: List<AgendaSemanticCandidate> = emptyList(),
        minScore: Float = 0.60f,
        limitPerKind: Int = 8,
    ): AgendaSemanticScores {
        val trimmed = query.trim()
        if (trimmed.length < 2 || limitPerKind <= 0) return AgendaSemanticScores()
        if (noteUuids.isEmpty() &&
            attachmentStoredNames.isEmpty() &&
            eventCandidates.isEmpty() &&
            taskCandidates.isEmpty()
        ) {
            return AgendaSemanticScores()
        }

        val queryVec = getOrComputeQueryVector(modelVersion, trimmed) ?: return AgendaSemanticScores()

        var noteScores: Map<String, Float> = emptyMap()
        var attachmentScores: Map<String, Pair<Float, SemanticModality>> = emptyMap()

        if (noteUuids.isNotEmpty() || attachmentStoredNames.isNotEmpty()) {
            val allowedHostNotes = HashSet<String>()
            for (hosts in attachmentHostNoteUuids.values) {
                allowedHostNotes.addAll(hosts)
            }
            val allNeededNotes = HashSet<String>(noteUuids.size + allowedHostNotes.size).apply {
                addAll(noteUuids)
                addAll(allowedHostNotes)
            }

            val allNoteScores = HashMap<String, Float>()
            val directFileScores = HashMap<String, Pair<Float, SemanticModality>>()

            val cached = cachedRowsProvider?.invoke(modelVersion)
            if (cached != null) {
                for (row in cached) {
                    val isNote = row.ownerKind == SEMANTIC_OWNER_NOTE || row.ownerKind == SEMANTIC_OWNER_SEALED_NOTE
                    val isFile = row.ownerKind == SEMANTIC_OWNER_FILE || row.ownerKind == SEMANTIC_OWNER_SEALED_FILE
                    if (isNote && row.ownerUuid !in allNeededNotes) continue
                    if (isFile && row.ownerUuid !in attachmentStoredNames) continue
                    if (!isNote && !isFile) continue
                    val score = SemanticVectorCodec.dotProductQuantized(queryVec, row.vectorBytes)
                    if (isNote) {
                        val prev = allNoteScores[row.ownerUuid]
                        if (prev == null || score > prev) allNoteScores[row.ownerUuid] = score
                    } else {
                        val prev = directFileScores[row.ownerUuid]
                        if (prev == null || score > prev.first) directFileScores[row.ownerUuid] = score to row.modality
                    }
                }
            } else {
                val rows = vectorDao.getLiveForModel(SEMANTIC_MODEL_ID, modelVersion)
                for (row in rows) {
                    val isNote = row.ownerKind == SEMANTIC_OWNER_NOTE || row.ownerKind == SEMANTIC_OWNER_SEALED_NOTE
                    val isFile = row.ownerKind == SEMANTIC_OWNER_FILE || row.ownerKind == SEMANTIC_OWNER_SEALED_FILE
                    if (isNote && row.ownerUuid !in allNeededNotes) continue
                    if (isFile && row.ownerUuid !in attachmentStoredNames) continue
                    if (!isNote && !isFile) continue

                    val extracted = extractRowPayload(row) ?: continue
                    val score = SemanticVectorCodec.dotProductQuantized(queryVec, extracted.vectorBytes)
                    if (isNote) {
                        val prev = allNoteScores[row.ownerUuid]
                        if (prev == null || score > prev) {
                            allNoteScores[row.ownerUuid] = score
                        }
                    } else {
                        val prev = directFileScores[row.ownerUuid]
                        if (prev == null || score > prev.first) {
                            directFileScores[row.ownerUuid] = score to extracted.modality
                        }
                    }
                }
            }

            if (noteUuids.isNotEmpty()) {
                val noteCutoff = SemanticRanking.adaptiveSearchCutoff(
                    allCandidateScores = allNoteScores.entries.filter { it.key in noteUuids }.map { it.value },
                    baseFloor = minScore,
                )
                noteScores = allNoteScores.entries
                    .asSequence()
                    .filter { (uuid, score) -> uuid in noteUuids && score >= noteCutoff }
                    .sortedByDescending { it.value }
                    .take(limitPerKind)
                    .associate { it.key to it.value }
            }

            if (attachmentStoredNames.isNotEmpty()) {
                val rawAtt = HashMap<String, Pair<Float, SemanticModality>>()
                for (storedName in attachmentStoredNames) {
                    val direct = directFileScores[storedName]
                    val hostFallbackScore = attachmentHostNoteUuids[storedName]
                        .orEmpty()
                        .mapNotNull { hostUuid -> allNoteScores[hostUuid] }
                        .maxOrNull()
                        ?.times(HOST_NOTE_ATTACHMENT_FALLBACK_FACTOR)

                    val chosen: Pair<Float, SemanticModality>? = when {
                        direct != null && hostFallbackScore != null -> {
                            if (direct.first >= hostFallbackScore) direct else hostFallbackScore to SemanticModality.TEXT
                        }
                        direct != null -> direct
                        hostFallbackScore != null -> hostFallbackScore to SemanticModality.TEXT
                        else -> null
                    }
                    if (chosen != null) {
                        rawAtt[storedName] = chosen
                    }
                }
                val attCutoff = SemanticRanking.adaptiveSearchCutoff(
                    allCandidateScores = rawAtt.values.map { it.first },
                    baseFloor = minScore,
                )
                attachmentScores = rawAtt.entries
                    .asSequence()
                    .filter { it.value.first >= attCutoff }
                    .sortedByDescending { it.value.first }
                    .take(limitPerKind)
                    .associate { it.key to it.value }
            }
        }

        val eventScores = rankEphemeralCandidates(
            modelVersion = modelVersion,
            queryVec = queryVec,
            candidates = eventCandidates,
            minScore = minScore,
            limit = limitPerKind,
        )
        val taskScores = rankEphemeralCandidates(
            modelVersion = modelVersion,
            queryVec = queryVec,
            candidates = taskCandidates,
            minScore = minScore,
            limit = limitPerKind,
        )

        return AgendaSemanticScores(
            noteScores = noteScores,
            attachmentScores = attachmentScores,
            eventScores = eventScores,
            taskScores = taskScores,
        )
    }

    private suspend fun rankEphemeralCandidates(
        modelVersion: String,
        queryVec: FloatArray,
        candidates: List<AgendaSemanticCandidate>,
        minScore: Float,
        limit: Int,
    ): Map<String, Float> {
        if (candidates.isEmpty()) return emptyMap()
        val allScored = HashMap<String, Float>()
        for (candidate in candidates.take(MAX_EPHEMERAL_CANDIDATES)) {
            val text = candidate.text.trim()
            if (text.length < 2) continue
            val docVec = getOrComputeEphemeralDocVector(modelVersion, text) ?: continue
            val score = SemanticVectorCodec.dotProductQuantized(queryVec, docVec)
            val prev = allScored[candidate.id]
            if (prev == null || score > prev) {
                allScored[candidate.id] = score
            }
        }
        val cutoff = SemanticRanking.adaptiveSearchCutoff(
            allCandidateScores = allScored.values,
            baseFloor = minScore,
        )
        return allScored.entries
            .asSequence()
            .filter { it.value >= cutoff }
            .sortedByDescending { it.value }
            .take(limit)
            .associate { it.key to it.value }
    }

    private suspend fun getOrComputeQueryVector(modelVersion: String, trimmedQuery: String): FloatArray? {
        val key = trimmedQuery.lowercase()
        synchronized(cacheLock) {
            ensureVersionLocked(modelVersion)
            queryCache[key]?.let { return it }
        }
        val raw = runCatching { embedQuery(trimmedQuery) }.getOrNull() ?: return null
        val unit = runCatching {
            SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS)
        }.getOrNull() ?: return null
        synchronized(cacheLock) {
            ensureVersionLocked(modelVersion)
            queryCache[key] = unit
        }
        return unit
    }

    private suspend fun getOrComputeEphemeralDocVector(modelVersion: String, trimmedText: String): ByteArray? {
        val key = trimmedText.lowercase()
        synchronized(cacheLock) {
            ensureVersionLocked(modelVersion)
            ephemeralDocCache[key]?.let { return it }
        }
        val raw = runCatching { embedDocument(trimmedText) }.getOrNull() ?: return null
        val unit = runCatching {
            SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS)
        }.getOrNull() ?: return null
        val quantized = runCatching { SemanticVectorCodec.quantizeInt8(unit) }.getOrNull() ?: return null
        synchronized(cacheLock) {
            ensureVersionLocked(modelVersion)
            ephemeralDocCache[key] = quantized
        }
        return quantized
    }

    private fun ensureVersionLocked(modelVersion: String) {
        if (cachedModelVersion != modelVersion) {
            cachedModelVersion = modelVersion
            queryCache.clear()
            ephemeralDocCache.clear()
        }
    }
}
