package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.local.dao.SemanticVectorDao
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.vault.ContainerVault

/**
 * Pure commonMain engine for « Notes similaires » (works identically on Desktop AND Android,
 * including on Android with zero ML runtime by comparing synced quantized vectors).
 */
class SimilarNotesEngine(
    private val dao: SemanticVectorDao,
    private val vault: ContainerVault? = null,
) {
    companion object {
        const val MIN_SIMILARITY = 0.50f
        const val DEFAULT_LIMIT = 5
    }

    private data class AccessibleNoteMeta(
        val noteId: Long,
        val noteUuid: String,
        val title: String,
        val icon: String?,
        val spaceId: Long?,
        val spaceName: String,
        val spaceAccentColor: AccentColor?,
        val pathLabel: String,
        val isEncrypted: Boolean,
        val containerUuid: String?,
    )

    suspend fun findSimilarNotes(
        openNoteUuid: String,
        spacesTree: SpacesTree,
        untitledLabel: String = "Sans titre",
        limit: Int = DEFAULT_LIMIT,
        minSimilarity: Float = MIN_SIMILARITY,
    ): List<SimilarNoteItem> {
        if (openNoteUuid.isBlank()) return emptyList()

        val metaByUuid = HashMap<String, AccessibleNoteMeta>()
        for (branch in spacesTree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain || cb.isLocked) continue
                val isEnc = cb.container.isEncrypted
                val contUuid = cb.container.uuid.takeIf { isEnc }
                for (fb in cb.folders) {
                    val path = "${cb.container.name} / ${fb.folder.name}"
                    for (note in fb.notes) {
                        if (note.deletedAt != null) continue
                        metaByUuid[note.uuid] = AccessibleNoteMeta(
                            noteId = note.id,
                            noteUuid = note.uuid,
                            title = note.title.ifBlank { untitledLabel },
                            icon = note.icon,
                            spaceId = branch.space.id,
                            spaceName = branch.space.name,
                            spaceAccentColor = branch.space.accentColor,
                            pathLabel = path,
                            isEncrypted = isEnc,
                            containerUuid = contUuid,
                        )
                    }
                }
                for (note in cb.notes) {
                    if (note.deletedAt != null) continue
                    metaByUuid[note.uuid] = AccessibleNoteMeta(
                        noteId = note.id,
                        noteUuid = note.uuid,
                        title = note.title.ifBlank { untitledLabel },
                        icon = note.icon,
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        spaceAccentColor = branch.space.accentColor,
                        pathLabel = cb.container.name,
                        isEncrypted = isEnc,
                        containerUuid = contUuid,
                    )
                }
            }
            for (fb in branch.tree.folders) {
                for (note in fb.notes) {
                    if (note.deletedAt != null) continue
                    metaByUuid[note.uuid] = AccessibleNoteMeta(
                        noteId = note.id,
                        noteUuid = note.uuid,
                        title = note.title.ifBlank { untitledLabel },
                        icon = note.icon,
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        spaceAccentColor = branch.space.accentColor,
                        pathLabel = fb.folder.name,
                        isEncrypted = false,
                        containerUuid = null,
                    )
                }
            }
        }

        val targetMeta = metaByUuid[openNoteUuid] ?: return emptyList()
        val allRows = dao.getAllLive()
        if (allRows.isEmpty()) return emptyList()

        // Extract vectors for the target note first so we know its modelVersion
        val targetVectors = ArrayList<Pair<String, ByteArray>>()
        for (row in allRows) {
            if (row.ownerUuid != openNoteUuid) continue
            if (row.ownerKind != SEMANTIC_OWNER_NOTE && row.ownerKind != SEMANTIC_OWNER_SEALED_NOTE) continue
            val vec = extractVectorBytes(row, targetMeta) ?: continue
            targetVectors += row.modelVersion to vec
        }
        if (targetVectors.isEmpty()) return emptyList()

        val targetVersion = targetVectors.first().first
        val targetVecs = targetVectors.filter { it.first == targetVersion }.map { it.second }
        if (targetVecs.isEmpty()) return emptyList()

        val bestScoreByNoteUuid = HashMap<String, Float>()
        for (row in allRows) {
            if (row.ownerUuid == openNoteUuid) continue
            if (row.modelVersion != targetVersion) continue
            if (row.ownerKind != SEMANTIC_OWNER_NOTE && row.ownerKind != SEMANTIC_OWNER_SEALED_NOTE) continue
            val candidateMeta = metaByUuid[row.ownerUuid] ?: continue
            val candidateVec = extractVectorBytes(row, candidateMeta) ?: continue

            var bestChunkSim = -1f
            for (tv in targetVecs) {
                val sim = SemanticVectorCodec.dotProductQuantizedPair(tv, candidateVec)
                if (sim > bestChunkSim) bestChunkSim = sim
            }
            if (bestChunkSim >= minSimilarity) {
                val prev = bestScoreByNoteUuid[row.ownerUuid]
                if (prev == null || bestChunkSim > prev) {
                    bestScoreByNoteUuid[row.ownerUuid] = bestChunkSim
                }
            }
        }

        return bestScoreByNoteUuid.entries
            .sortedByDescending { it.value }
            .take(limit)
            .mapNotNull { (uuid, score) ->
                val meta = metaByUuid[uuid] ?: return@mapNotNull null
                SimilarNoteItem(
                    noteId = meta.noteId,
                    noteUuid = meta.noteUuid,
                    title = meta.title,
                    icon = meta.icon,
                    spaceId = meta.spaceId,
                    spaceName = meta.spaceName,
                    spaceAccentColor = meta.spaceAccentColor,
                    pathLabel = meta.pathLabel,
                    similarity = score,
                )
            }
    }

    private suspend fun extractVectorBytes(row: SemanticVectorEntity, meta: AccessibleNoteMeta): ByteArray? {
        if (row.containerUuid == null) {
            return if (!meta.isEncrypted) row.vectorBytes else null
        }
        if (!meta.isEncrypted || meta.containerUuid != row.containerUuid) return null
        val sealed = row.sealedPayload ?: return null
        val vaultRef = vault ?: return null
        val pieceUuid = SemanticVectorCodec.semanticPieceUuid(row.itemKey)
        val plain = vaultRef.openSemanticPiece(row.containerUuid, pieceUuid, sealed) ?: return null
        return try {
            SemanticVectorCodec.decodeSealedPayload(plain)?.vectorBytes
        } finally {
            plain.fill(0)
        }
    }
}
