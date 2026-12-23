package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.vault.ContainerVault

/**
 * Pure commonMain engine for « Notes similaires » and « Fichiers similaires » (works identically on
 * Desktop, Android, and iOS with zero ML runtime by comparing quantized vectors).
 *
 * Uses note-level centroids (incorporating attached file vectors with gentle weight so attachment-only
 * notes stay meaningfully connected) plus anisotropy removal (`SemanticRanking.removeAnisotropy`)
 * so EmbeddingGemma 2's narrow-cone baseline does not surface unrelated hub notes.
 */
class SimilarNotesEngine(
    private val dao: SemanticVectorDao,
    private val vault: ContainerVault? = null,
    private val cachedRowsProvider: (suspend () -> List<SemanticVectorEntity>?)? = null,
) {
    companion object {
        const val MIN_SIMILARITY = 0.50f
        const val DEFAULT_LIMIT = 5
        private const val ATTACHMENT_WEIGHT_IN_NOTE_CENTROID = 0.35f
        private const val ATTACHMENT_WEIGHT_SPARSE_NOTE = 0.70f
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
        val attachedStoredNames: Set<String>,
        val isTextSparse: Boolean,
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
                        val atts = if (note.holdsItsText) attachmentNamesOf(note.content) else emptySet()
                        val sparse = note.holdsItsText && note.content.length < 220 && atts.isNotEmpty()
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
                            attachedStoredNames = atts,
                            isTextSparse = sparse,
                        )
                    }
                }
                for (note in cb.notes) {
                    if (note.deletedAt != null) continue
                    val atts = if (note.holdsItsText) attachmentNamesOf(note.content) else emptySet()
                    val sparse = note.holdsItsText && note.content.length < 220 && atts.isNotEmpty()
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
                        attachedStoredNames = atts,
                        isTextSparse = sparse,
                    )
                }
            }
            for (fb in branch.tree.folders) {
                for (note in fb.notes) {
                    if (note.deletedAt != null) continue
                    val atts = if (note.holdsItsText) attachmentNamesOf(note.content) else emptySet()
                    val sparse = note.holdsItsText && note.content.length < 220 && atts.isNotEmpty()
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
                        attachedStoredNames = atts,
                        isTextSparse = sparse,
                    )
                }
            }
        }

        val targetMeta = metaByUuid[openNoteUuid] ?: return emptyList()
        val allRows = cachedRowsProvider?.invoke() ?: dao.getAllLive()
        if (allRows.isEmpty()) return emptyList()

        // Find active modelVersion from target note rows
        var targetVersion: String? = null
        for (row in allRows) {
            if (row.ownerUuid == openNoteUuid &&
                (row.ownerKind == SEMANTIC_OWNER_NOTE || row.ownerKind == SEMANTIC_OWNER_SEALED_NOTE)
            ) {
                if (extractVectorBytes(row, targetMeta.isEncrypted, targetMeta.containerUuid) != null) {
                    targetVersion = row.modelVersion
                    break
                }
            }
        }
        val activeVersion = targetVersion ?: return emptyList()

        // Collect per-note chunk vectors and per-file vectors for the active modelVersion
        val noteVectors = HashMap<String, MutableList<Pair<ByteArray, Float>>>()
        val plainFileVectors = HashMap<String, MutableList<ByteArray>>()
        val neededPlainFiles = HashSet<String>()
        for (meta in metaByUuid.values) {
            if (!meta.isEncrypted) neededPlainFiles.addAll(meta.attachedStoredNames)
        }

        for (row in allRows) {
            if (row.modelVersion != activeVersion) continue
            when (row.ownerKind) {
                SEMANTIC_OWNER_NOTE, SEMANTIC_OWNER_SEALED_NOTE -> {
                    val meta = metaByUuid[row.ownerUuid] ?: continue
                    val vec = extractVectorBytes(row, meta.isEncrypted, meta.containerUuid) ?: continue
                    noteVectors.getOrPut(row.ownerUuid) { mutableListOf() }.add(vec to 1f)
                }
                SEMANTIC_OWNER_FILE -> {
                    if (row.ownerUuid !in neededPlainFiles) continue
                    val vec = row.vectorBytes ?: continue
                    plainFileVectors.getOrPut(row.ownerUuid) { mutableListOf() }.add(vec)
                }
            }
        }

        // Fold plain attachment vectors into host note representations so attachment-heavy notes
        // (e.g. a note with only a plumber invoice PDF & receipt photo) carry their attachments' semantics.
        for ((uuid, meta) in metaByUuid) {
            if (meta.isEncrypted || meta.attachedStoredNames.isEmpty()) continue
            val list = noteVectors[uuid] ?: continue
            val weight = if (meta.isTextSparse) ATTACHMENT_WEIGHT_SPARSE_NOTE else ATTACHMENT_WEIGHT_IN_NOTE_CENTROID
            val perAttWeight = weight / meta.attachedStoredNames.size.coerceAtLeast(1)
            for (storedName in meta.attachedStoredNames) {
                val fVecs = plainFileVectors[storedName] ?: continue
                val perChunkWeight = perAttWeight / fVecs.size.coerceAtLeast(1)
                for (fv in fVecs) {
                    list += fv to perChunkWeight
                }
            }
        }

        val orderedUuids = ArrayList<String>(noteVectors.size)
        val centroids = ArrayList<FloatArray>(noteVectors.size)
        for ((uuid, weighted) in noteVectors) {
            val centroid = SemanticRanking.normalizedCentroid(weighted) ?: continue
            orderedUuids += uuid
            centroids += centroid
        }
        val targetIdx = orderedUuids.indexOf(openNoteUuid)
        if (targetIdx < 0) return emptyList()

        val rawArray = centroids.toTypedArray()
        val centeredArray = SemanticRanking.removeAnisotropy(rawArray)
        val targetRaw = rawArray[targetIdx]
        val targetCentered = centeredArray?.get(targetIdx)

        val scored = ArrayList<Pair<String, Float>>()
        for (i in orderedUuids.indices) {
            if (i == targetIdx) continue
            val rawSim = SemanticRanking.dotProduct(targetRaw, rawArray[i])
            val score: Float = if (targetCentered != null && centeredArray != null) {
                if (rawSim < SemanticRanking.ANISOTROPY_MIN_RAW_COSINE) continue
                val centeredSim = SemanticRanking.dotProduct(targetCentered, centeredArray[i])
                if (centeredSim < SemanticRanking.SIMILAR_NOTES_MIN_CENTERED_COSINE) continue
                SemanticRanking.rescaleCenteredSimilarity(centeredSim)
            } else {
                rawSim
            }
            if (score >= minSimilarity) {
                scored += orderedUuids[i] to score
            }
        }

        return scored
            .sortedByDescending { it.second }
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

    /**
     * Finds gallery files semantically closest to [targetStoredName] (cross-modal across images,
     * PDFs, videos, and audio) using synced quantized vectors and anisotropy removal.
     */
    suspend fun findSimilarFiles(
        targetStoredName: String,
        files: List<GalleryFile>,
        limit: Int = 24,
        minSimilarity: Float = MIN_SIMILARITY,
    ): Map<String, Pair<Float, SemanticModality>> {
        if (targetStoredName.isBlank() || files.size < 2) return emptyMap()
        val fileByStored = files.associateBy { it.storedName }
        val targetFile = fileByStored[targetStoredName] ?: return emptyMap()

        val allRows = cachedRowsProvider?.invoke() ?: dao.getAllLive()
        if (allRows.isEmpty()) return emptyList<Pair<String, Pair<Float, SemanticModality>>>().toMap()

        var targetVersion: String? = null
        for (row in allRows) {
            if (row.ownerUuid != targetStoredName) continue
            if (row.ownerKind != SEMANTIC_OWNER_FILE && row.ownerKind != SEMANTIC_OWNER_SEALED_FILE) continue
            if (extractVectorAndModality(row, targetFile.isSealed, targetFile.containerUuid) != null) {
                targetVersion = row.modelVersion
                break
            }
        }
        val activeVersion = targetVersion ?: return emptyMap()

        val vectorsByStored = HashMap<String, MutableList<Pair<ByteArray, Float>>>()
        val modalityByStored = HashMap<String, SemanticModality>()
        for (row in allRows) {
            if (row.modelVersion != activeVersion) continue
            if (row.ownerKind != SEMANTIC_OWNER_FILE && row.ownerKind != SEMANTIC_OWNER_SEALED_FILE) continue
            val gf = fileByStored[row.ownerUuid] ?: continue
            val extracted = extractVectorAndModality(row, gf.isSealed, gf.containerUuid) ?: continue
            vectorsByStored.getOrPut(row.ownerUuid) { mutableListOf() }.add(extracted.first to 1f)
            if (row.ownerUuid !in modalityByStored) modalityByStored[row.ownerUuid] = extracted.second
        }

        val orderedNames = ArrayList<String>(vectorsByStored.size)
        val centroids = ArrayList<FloatArray>(vectorsByStored.size)
        for ((storedName, weighted) in vectorsByStored) {
            val centroid = SemanticRanking.normalizedCentroid(weighted) ?: continue
            orderedNames += storedName
            centroids += centroid
        }
        val targetIdx = orderedNames.indexOf(targetStoredName)
        if (targetIdx < 0) return emptyMap()

        val rawArray = centroids.toTypedArray()
        val centeredArray = SemanticRanking.removeAnisotropy(rawArray)
        val targetRaw = rawArray[targetIdx]
        val targetCentered = centeredArray?.get(targetIdx)

        val scored = ArrayList<Pair<String, Pair<Float, SemanticModality>>>()
        for (i in orderedNames.indices) {
            if (i == targetIdx) continue
            val rawSim = SemanticRanking.dotProduct(targetRaw, rawArray[i])
            val score: Float = if (targetCentered != null && centeredArray != null) {
                if (rawSim < SemanticRanking.ANISOTROPY_MIN_RAW_COSINE) continue
                val centeredSim = SemanticRanking.dotProduct(targetCentered, centeredArray[i])
                if (centeredSim < SemanticRanking.SIMILAR_FILES_MIN_CENTERED_COSINE) continue
                SemanticRanking.rescaleCenteredSimilarity(centeredSim)
            } else {
                rawSim
            }
            if (score >= minSimilarity) {
                val mod = modalityByStored[orderedNames[i]] ?: SemanticModality.TEXT
                scored += orderedNames[i] to (score to mod)
            }
        }

        return scored
            .sortedByDescending { it.second.first }
            .take(limit)
            .toMap()
    }

    private suspend fun extractVectorBytes(
        row: SemanticVectorEntity,
        isEncrypted: Boolean,
        containerUuid: String?,
    ): ByteArray? = extractVectorAndModality(row, isEncrypted, containerUuid)?.first

    private suspend fun extractVectorAndModality(
        row: SemanticVectorEntity,
        isEncrypted: Boolean,
        containerUuid: String?,
    ): Pair<ByteArray, SemanticModality>? {
        if (row.containerUuid == null) {
            if (isEncrypted) return null
            val bytes = row.vectorBytes ?: return null
            val mod = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
            return bytes to mod
        }
        val rowContainerUuid = row.containerUuid
        if (!isEncrypted || rowContainerUuid == null || containerUuid != rowContainerUuid) return null
        val sealed = row.sealedPayload ?: return null
        val vaultRef = vault ?: return null
        val pieceUuid = SemanticVectorCodec.semanticPieceUuid(row.itemKey)
        val plain = vaultRef.openSemanticPiece(rowContainerUuid, pieceUuid, sealed) ?: return null
        return try {
            val decoded = SemanticVectorCodec.decodeSealedPayload(plain) ?: return null
            decoded.vectorBytes to decoded.modality
        } finally {
            plain.fill(0)
        }
    }
}
