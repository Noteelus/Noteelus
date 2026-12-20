package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchDocument
import com.melanoxy.noteelus.data.search.DeepSearchOccurrence
import com.melanoxy.noteelus.data.search.DeepSearchPreviewLine
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchResults
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.DeepSearchSpaceGroup

object DeepSearchHybridMerger {

    private const val RRF_K = 60.0
    private const val LEXICAL_WEIGHT = 1.6
    private const val SEMANTIC_WEIGHT = 1.0
    private const val MIN_SEMANTIC_SCORE = 0.62f

    private data class SpaceKey(val spaceId: Long?, val isSharedWithMe: Boolean)

    fun merge(
        lexical: DeepSearchResults,
        semanticHits: List<SemanticSearchHit>,
        corpus: DeepSearchCorpus,
        noteUuidByNoteId: Map<Long, String>,
        scope: DeepSearchScope = DeepSearchScope.ALL_SPACES,
        maxTotal: Int = 80,
        attachedInNoteFormatter: (String) -> String = { "Joint dans « $it »" },
    ): DeepSearchResults {
        val validHits = semanticHits.filter { it.score >= MIN_SEMANTIC_SCORE }
        if (validHits.isEmpty()) return lexical

        val scopedDocs = if (scope == DeepSearchScope.ACTIVE_SPACE) {
            corpus.documents.filter { it.isActiveSpace }
        } else {
            corpus.documents
        }
        val docByNoteUuid = HashMap<String, DeepSearchDocument>(scopedDocs.size)
        val docsByStoredFile = HashMap<String, MutableList<DeepSearchDocument>>()
        for (doc in scopedDocs) {
            val uuid = noteUuidByNoteId[doc.noteId] ?: continue
            docByNoteUuid[uuid] = doc
            for (att in doc.attachments) {
                docsByStoredFile.getOrPut(att.storedName) { mutableListOf() }.add(doc)
            }
        }

        // Group lexical occurrences by noteId (and attachment) while preserving their order
        val lexicalRankByNoteId = HashMap<Long, Int>()
        val lexicalOccurrencesByNoteId = HashMap<Long, MutableList<DeepSearchOccurrence>>()
        val fileLexicalRankByKey = HashMap<String, Int>()
        var lexRank = 0
        for (group in lexical.groups) {
            for (occ in group.occurrences) {
                if (occ.noteId !in lexicalRankByNoteId) {
                    lexicalRankByNoteId[occ.noteId] = lexRank++
                }
                lexicalOccurrencesByNoteId.getOrPut(occ.noteId) { mutableListOf() }.add(occ)
                if (occ.kind == DeepSearchResultKind.FILE && occ.fileStoredName != null) {
                    val fileKey = "${occ.noteId}:${occ.fileStoredName}"
                    if (fileKey !in fileLexicalRankByKey) fileLexicalRankByKey[fileKey] = lexRank
                }
            }
        }

        val bestSemanticHitByNoteId = HashMap<Long, SemanticSearchHit>()
        val semanticRankByNoteId = HashMap<Long, Int>()
        val semanticOnlyFileHits = mutableListOf<Triple<DeepSearchDocument, SemanticSearchHit, Int>>()

        validHits.forEachIndexed { idx, hit ->
            val isFileHit = hit.ownerKind == SEMANTIC_OWNER_FILE || hit.ownerKind == SEMANTIC_OWNER_SEALED_FILE
            if (isFileHit) {
                val docs = docsByStoredFile[hit.ownerUuid].orEmpty()
                for (doc in docs) {
                    if ("${doc.noteId}:${hit.ownerUuid}" !in fileLexicalRankByKey) {
                        semanticOnlyFileHits += Triple(doc, hit, idx)
                    }
                    if (doc.noteId !in semanticRankByNoteId) {
                        semanticRankByNoteId[doc.noteId] = idx
                        bestSemanticHitByNoteId[doc.noteId] = hit
                    }
                }
            } else {
                val doc = docByNoteUuid[hit.ownerUuid] ?: return@forEachIndexed
                if (doc.noteId !in semanticRankByNoteId) {
                    semanticRankByNoteId[doc.noteId] = idx
                    bestSemanticHitByNoteId[doc.noteId] = hit
                }
            }
        }

        val allCandidateNoteIds = LinkedHashSet<Long>()
        allCandidateNoteIds.addAll(lexicalOccurrencesByNoteId.keys)
        allCandidateNoteIds.addAll(semanticRankByNoteId.keys)

        // Score every note via confidence-weighted RRF so high-margin semantic hits outrank borderline ones
        val rrfScores = HashMap<Long, Double>(allCandidateNoteIds.size)
        for (noteId in allCandidateNoteIds) {
            val lRank = lexicalRankByNoteId[noteId]
            val sRank = semanticRankByNoteId[noteId]
            var score = 0.0
            if (lRank != null) score += LEXICAL_WEIGHT / (RRF_K + lRank + 1)
            if (sRank != null) {
                val hitScore = bestSemanticHitByNoteId[noteId]?.score ?: MIN_SEMANTIC_SCORE
                val confidenceGain = (0.65 + 0.70 * ((hitScore - MIN_SEMANTIC_SCORE) / 0.25f).coerceIn(0f, 1f))
                score += (SEMANTIC_WEIGHT * confidenceGain) / (RRF_K + sRank + 1)
            }
            rrfScores[noteId] = score
        }

        val docByNoteId = scopedDocs.associateBy { it.noteId }
        val fileHitsByNoteId = semanticOnlyFileHits.groupBy { it.first.noteId }

        val spaceOrder = LinkedHashMap<SpaceKey, DeepSearchDocument>()
        val blocksBySpace = LinkedHashMap<SpaceKey, MutableList<Pair<Double, List<DeepSearchOccurrence>>>>()

        // Keep active space first as lexical does
        for (doc in scopedDocs) {
            val key = SpaceKey(doc.spaceId, doc.isSharedWithMe)
            if (key !in spaceOrder) spaceOrder[key] = doc
        }

        val matchingNoteIds = HashSet<Long>(lexical.matchingNoteIds)
        var totalNotes = 0
        var totalFiles = 0
        var totalOccurrences = 0

        for (noteId in allCandidateNoteIds) {
            val doc = docByNoteId[noteId] ?: continue
            val existingOccs = lexicalOccurrencesByNoteId[noteId]
            val bestHit = bestSemanticHitByNoteId[noteId]
            val occs = mutableListOf<DeepSearchOccurrence>()

            if (!existingOccs.isNullOrEmpty()) {
                val semScore = bestHit?.score
                val semMod = bestHit?.modality
                existingOccs.forEachIndexed { idx, occ ->
                    occs += if (idx == 0 && semScore != null) {
                        occ.copy(semanticScore = semScore, semanticModality = semMod)
                    } else occ
                }
            } else if (bestHit != null) {
                val isFileHit = bestHit.ownerKind == SEMANTIC_OWNER_FILE || bestHit.ownerKind == SEMANTIC_OWNER_SEALED_FILE
                if (!isFileHit) {
                    val snippet = bestHit.snippet?.takeIf { it.isNotBlank() }
                        ?: SemanticTextChunker.buildSnippet(doc.content).ifBlank { doc.pathLabel }
                    val lines = doc.content.lines()
                    val targetIdx = ((bestHit.lineNumber ?: 1) - 1).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
                    val preview = if (lines.isEmpty()) emptyList() else {
                        val from = (targetIdx - 3).coerceAtLeast(0)
                        val to = (targetIdx + 3).coerceAtMost(lines.lastIndex)
                        (from..to).map { i -> DeepSearchPreviewLine(i + 1, lines[i], isMatchLine = i == targetIdx) }
                    }
                    occs += DeepSearchOccurrence(
                        id = "sem-note-${doc.noteId}-${bestHit.itemKey}",
                        spaceId = doc.spaceId,
                        spaceName = doc.spaceName,
                        isSharedWithMe = doc.isSharedWithMe,
                        isActiveSpace = doc.isActiveSpace,
                        spaceAccentColor = doc.spaceAccentColor,
                        kind = DeepSearchResultKind.NOTE,
                        noteId = doc.noteId,
                        noteTitle = doc.title,
                        noteIcon = doc.icon,
                        pathLabel = doc.pathLabel,
                        isUnlockedEncrypted = doc.isUnlockedEncrypted,
                        lineNumber = bestHit.lineNumber ?: 1,
                        snippet = snippet,
                        matchOffsetInNote = null,
                        matchLengthInNote = null,
                        previewLines = preview,
                        semanticScore = bestHit.score,
                        semanticModality = bestHit.modality,
                        isSemanticOnly = true,
                    )
                }
            }

            // Append semantic-only attachment hits for this note (e.g., matching a photo/audio/PDF by text!)
            val extraFileHits = fileHitsByNoteId[noteId].orEmpty()
            val addedStored = HashSet<String>()
            for ((_, hit, _) in extraFileHits) {
                if (!addedStored.add(hit.ownerUuid)) continue
                val att = doc.attachments.firstOrNull { it.storedName == hit.ownerUuid } ?: continue
                val isPdf = att.storedName.endsWith(".pdf", ignoreCase = true)
                val pdfPage = hit.lineNumber?.takeIf { isPdf && it >= 1 }
                val rawSnippet = hit.snippet?.takeIf { it.isNotBlank() }
                val filePreview = if (rawSnippet != null) {
                    listOf(DeepSearchPreviewLine(lineNumber = pdfPage ?: att.lineNumber, text = rawSnippet, isMatchLine = true))
                } else {
                    emptyList()
                }
                occs += DeepSearchOccurrence(
                    id = "sem-file-${doc.noteId}-${att.storedName}",
                    spaceId = doc.spaceId,
                    spaceName = doc.spaceName,
                    isSharedWithMe = doc.isSharedWithMe,
                    isActiveSpace = doc.isActiveSpace,
                    spaceAccentColor = doc.spaceAccentColor,
                    kind = DeepSearchResultKind.FILE,
                    noteId = doc.noteId,
                    noteTitle = doc.title,
                    noteIcon = doc.icon,
                    pathLabel = doc.pathLabel,
                    isUnlockedEncrypted = doc.isUnlockedEncrypted,
                    lineNumber = att.lineNumber,
                    snippet = rawSnippet ?: attachedInNoteFormatter(doc.title),
                    matchOffsetInNote = att.offsetInNote,
                    matchLengthInNote = att.lengthInNote,
                    previewLines = filePreview,
                    fileDisplayName = att.displayName,
                    fileStoredName = att.storedName,
                    filePageNumber = pdfPage,
                    semanticScore = hit.score,
                    semanticModality = hit.modality,
                    isSemanticOnly = true,
                )
            }

            if (occs.isEmpty()) continue
            matchingNoteIds += noteId
            if (occs.any { it.kind == DeepSearchResultKind.NOTE }) totalNotes++
            totalFiles += occs.count { it.kind == DeepSearchResultKind.FILE }
            totalOccurrences += occs.size

            val key = SpaceKey(doc.spaceId, doc.isSharedWithMe)
            if (key !in spaceOrder) spaceOrder[key] = doc
            val rrf = rrfScores[noteId] ?: 0.0
            blocksBySpace.getOrPut(key) { mutableListOf() }.add(rrf to occs)
        }

        var emitted = 0
        val groups = spaceOrder.keys.mapNotNull { key ->
            if (emitted >= maxTotal) return@mapNotNull null
            val blocks = blocksBySpace[key] ?: return@mapNotNull null
            val sortedOccs = blocks.sortedByDescending { it.first }.flatMap { it.second }
            val remaining = maxTotal - emitted
            val capped = if (sortedOccs.size > remaining) sortedOccs.take(remaining) else sortedOccs
            if (capped.isEmpty()) return@mapNotNull null
            emitted += capped.size
            val meta = spaceOrder.getValue(key)
            DeepSearchSpaceGroup(
                spaceId = meta.spaceId,
                spaceName = meta.spaceName,
                isSharedWithMe = meta.isSharedWithMe,
                isActiveSpace = meta.isActiveSpace,
                spaceAccentColor = meta.spaceAccentColor,
                occurrences = capped,
            )
        }

        return DeepSearchResults(
            query = lexical.query,
            groups = groups,
            totalOccurrences = totalOccurrences,
            totalNotes = totalNotes,
            totalFiles = totalFiles,
            lockedContainerCount = lexical.lockedContainerCount,
            matchingNoteIds = matchingNoteIds,
        )
    }
}
