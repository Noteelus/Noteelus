package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_AUDIO
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_TEXT
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_VIDEO
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.search.DeepSearchAttachment
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.foldForDeepSearch
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.isNoteeNoteLink
import com.melanoxy.noteelus.core.notee.noteeBoardNoteCardUuidsOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeNoteLink
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

enum class NotesMapNodeKind {
    NOTE,
    DOCUMENT,
    IMAGE,
    VIDEO,
    AUDIO,
}

enum class NotesMapEdgeKind {
    EXPLICIT_LINK,
    SEMANTIC,
    ATTACHMENT,
}

data class NotesMapChunkInfo(
    val lineNumber: Int?,
    val snippet: String,
    val modality: SemanticModality,
)

data class NotesMapNode(
    val id: String,
    val kind: NotesMapNodeKind,
    val noteId: Long,
    val noteUuid: String,
    val title: String,
    val icon: String?,
    val spaceId: Long?,
    val spaceName: String,
    val spaceAccentColor: AccentColor?,
    val containerColor: ContainerColor?,
    val pathLabel: String,
    val snippet: String?,
    val isIndexed: Boolean,
    val isEncryptedUnlocked: Boolean,
    val isFavorite: Boolean,
    val chunkCount: Int,
    val explicitLinkCount: Int,
    val semanticNeighborCount: Int,
    val x: Float,
    val y: Float,
    val vectorFingerprint: List<Float> = emptyList(),
    val chunks: List<NotesMapChunkInfo> = emptyList(),
    val concepts: List<String> = emptyList(),
)

data class NotesMapEdge(
    val sourceId: String,
    val targetId: String,
    val kind: NotesMapEdgeKind,
    val weight: Float,
)

data class NotesMapCoverage(
    val totalAccessibleNotes: Int = 0,
    val indexedNotes: Int = 0,
    val unindexedNotes: Int = 0,
    val indexedVectorRows: Int = 0,
    val indexedMediaNodes: Int = 0,
    val indexedSealedNotes: Int = 0,
    val lockedContainerCount: Int = 0,
    val modelVersion: String? = null,
    val explicitLinkCount: Int = 0,
    val semanticEdgeCount: Int = 0,
)

data class NotesMapCluster(
    val id: String,
    val label: String,
    val nodeIds: List<String>,
    val centerX: Float,
    val centerY: Float,
    val radius: Float,
    val accentColor: AccentColor?,
    val containerColor: ContainerColor?,
)

data class NotesMapGraph(
    val nodes: List<NotesMapNode> = emptyList(),
    val edges: List<NotesMapEdge> = emptyList(),
    val coverage: NotesMapCoverage = NotesMapCoverage(),
    val clusters: List<NotesMapCluster> = emptyList(),
)

/**
 * Pure commonMain engine that builds a 2D semantic + explicit-link constellation from Room's
 * quantized 256D embeddings and unlocked workspace notes. Runs locally on both Desktop and Android
 * without requiring any ML runtime.
 */
class NotesMapEngine(
    private val dao: SemanticVectorDao,
    private val vault: ContainerVault? = null,
) {
    companion object {
        const val MIN_STORED_SIMILARITY = 0.45f
        const val MAX_SEMANTIC_NEIGHBORS = 6
        private const val FINGERPRINT_BUCKETS = 64
        private const val CLUSTER_LINK_THRESHOLD = 0.64f
        private const val ANISOTROPY_MIN_NODES = 5
        private const val ANISOTROPY_MIN_MEAN_NORM = 0.25f
        private const val ANISOTROPY_MIN_RAW_COSINE = 0.40f
        private const val MAX_CHUNKS_PER_NODE = 12
        private const val MAX_CONCEPTS_PER_NODE = 5
        private const val PCA_POWER_ITERATIONS = 25
        private const val REPULSION_ITERATIONS = 35
        private const val OUTER_RING_RADIUS = 1.06f
        private const val PCA_MAX_SPAN = 0.82f

        fun noteNodeId(noteUuid: String): String = "note:${noteUuid.lowercase()}"
        fun fileNodeId(storedName: String): String = "file:$storedName"
    }

    private data class AccessibleNoteMeta(
        val noteId: Long,
        val noteUuid: String,
        val title: String,
        val icon: String?,
        val spaceId: Long?,
        val spaceName: String,
        val spaceAccentColor: AccentColor?,
        val containerColor: ContainerColor?,
        val pathLabel: String,
        val isEncrypted: Boolean,
        val containerUuid: String?,
        val isFavorite: Boolean,
    )

    private data class VectorAccumulator(
        var dims: Int = 0,
        var sum: FloatArray? = null,
        var count: Int = 0,
        var snippet: String? = null,
        var modality: String = "",
        val chunks: MutableList<NotesMapChunkInfo> = mutableListOf(),
    ) {
        fun add(
            quantizedBytes: ByteArray,
            chunkSnippet: String?,
            chunkLineNumber: Int?,
            chunkModality: String,
        ) {
            val vec = runCatching { SemanticVectorCodec.dequantizeInt8(quantizedBytes) }.getOrNull() ?: return
            val acc = sum
            if (acc == null) {
                dims = vec.size
                sum = vec.copyOf()
            } else if (acc.size == vec.size) {
                for (i in vec.indices) acc[i] += vec[i]
            } else {
                return
            }
            count++
            val cleanedSnippet = chunkSnippet?.trim()?.takeIf { it.isNotEmpty() }?.take(160)
            if (snippet.isNullOrBlank() && cleanedSnippet != null) {
                snippet = cleanedSnippet
            }
            if (modality.isBlank() && chunkModality.isNotBlank()) {
                modality = chunkModality
            }
            val parsedMod = SemanticModality.fromWire(chunkModality) ?: SemanticModality.TEXT
            if (cleanedSnippet != null || chunkLineNumber != null) {
                chunks += NotesMapChunkInfo(
                    lineNumber = chunkLineNumber,
                    snippet = cleanedSnippet.orEmpty(),
                    modality = parsedMod,
                )
            }
        }

        fun orderedChunks(): List<NotesMapChunkInfo> = chunks
            .sortedWith(compareBy<NotesMapChunkInfo> { it.lineNumber ?: Int.MAX_VALUE }.thenBy { it.snippet })
            .take(MAX_CHUNKS_PER_NODE)

        fun normalizedCentroid(): FloatArray? {
            val raw = sum ?: return null
            if (count <= 0) return null
            var sumSq = 0.0
            for (v in raw) sumSq += v.toDouble() * v.toDouble()
            val norm = sqrt(sumSq)
            if (norm <= 1e-12) return null
            val out = FloatArray(raw.size)
            val inv = (1.0 / norm).toFloat()
            for (i in raw.indices) out[i] = raw[i] * inv
            return out
        }
    }

    suspend fun buildGraph(
        spacesTree: SpacesTree,
        corpus: DeepSearchCorpus,
        spaceIdFilter: Long? = null,
        includeMedia: Boolean = true,
        untitledLabel: String = "Sans titre",
        preferredModelVersion: String? = null,
    ): NotesMapGraph {
        val metaByUuid = LinkedHashMap<String, AccessibleNoteMeta>()
        val noteIdToUuid = HashMap<Long, String>()
        var lockedContainerCount = 0

        for (branch in spacesTree.spaces) {
            if (spaceIdFilter != null && branch.space.id != spaceIdFilter) continue
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain) continue
                if (cb.isLocked) {
                    lockedContainerCount++
                    continue
                }
                val isEnc = cb.container.isEncrypted
                val contUuid = cb.container.uuid.takeIf { isEnc }
                val contColor = cb.container.color
                for (fb in cb.folders) {
                    val path = "${cb.container.name} / ${fb.folder.name}"
                    for (note in fb.notes) {
                        if (note.deletedAt != null) continue
                        val uuid = note.uuid.lowercase()
                        val meta = AccessibleNoteMeta(
                            noteId = note.id,
                            noteUuid = uuid,
                            title = note.title.ifBlank { untitledLabel },
                            icon = note.icon,
                            spaceId = branch.space.id,
                            spaceName = branch.space.name,
                            spaceAccentColor = branch.space.accentColor,
                            containerColor = contColor,
                            pathLabel = path,
                            isEncrypted = isEnc,
                            containerUuid = contUuid,
                            isFavorite = note.isFavorite,
                        )
                        metaByUuid[uuid] = meta
                        noteIdToUuid[note.id] = uuid
                    }
                }
                for (note in cb.notes) {
                    if (note.deletedAt != null) continue
                    val uuid = note.uuid.lowercase()
                    val meta = AccessibleNoteMeta(
                        noteId = note.id,
                        noteUuid = uuid,
                        title = note.title.ifBlank { untitledLabel },
                        icon = note.icon,
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        spaceAccentColor = branch.space.accentColor,
                        containerColor = contColor,
                        pathLabel = cb.container.name,
                        isEncrypted = isEnc,
                        containerUuid = contUuid,
                        isFavorite = note.isFavorite,
                    )
                    metaByUuid[uuid] = meta
                    noteIdToUuid[note.id] = uuid
                }
            }
            for (fb in branch.tree.folders) {
                for (note in fb.notes) {
                    if (note.deletedAt != null) continue
                    val uuid = note.uuid.lowercase()
                    val meta = AccessibleNoteMeta(
                        noteId = note.id,
                        noteUuid = uuid,
                        title = note.title.ifBlank { untitledLabel },
                        icon = note.icon,
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        spaceAccentColor = branch.space.accentColor,
                        containerColor = null,
                        pathLabel = fb.folder.name,
                        isEncrypted = false,
                        containerUuid = null,
                        isFavorite = note.isFavorite,
                    )
                    metaByUuid[uuid] = meta
                    noteIdToUuid[note.id] = uuid
                }
            }
        }

        // Map attachments, body texts (safe unlocked RAM only), and explicit ::note links
        val attachmentOwnerByStoredName = LinkedHashMap<String, Pair<AccessibleNoteMeta, DeepSearchAttachment>>()
        val explicitPairs = LinkedHashSet<Pair<String, String>>()
        val explicitCounts = HashMap<String, Int>()
        val snippetFallbackByUuid = HashMap<String, String>()
        val contentByUuid = HashMap<String, String>()

        for (doc in corpus.documents) {
            if (doc.isSharedWithMe) continue
            val srcUuid = noteIdToUuid[doc.noteId] ?: continue
            val meta = metaByUuid[srcUuid] ?: continue

            contentByUuid[srcUuid] = doc.content

            if (!snippetFallbackByUuid.containsKey(srcUuid)) {
                doc.content.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotBlank() && !it.startsWith("::") && !it.startsWith("![") }
                    ?.take(140)
                    ?.let { snippetFallbackByUuid[srcUuid] = it }
            }

            if (includeMedia) {
                for (att in doc.attachments) {
                    if (!attachmentOwnerByStoredName.containsKey(att.storedName)) {
                        attachmentOwnerByStoredName[att.storedName] = meta to att
                    }
                }
            }

            val linkedUuids = collectNoteLinkUuids(doc.content)
            for (rawDst in linkedUuids) {
                val dstUuid = rawDst.lowercase()
                if (dstUuid == srcUuid || dstUuid !in metaByUuid) continue
                val srcId = noteNodeId(srcUuid)
                val dstId = noteNodeId(dstUuid)
                val canonical = if (srcId < dstId) srcId to dstId else dstId to srcId
                if (explicitPairs.add(canonical)) {
                    explicitCounts[srcId] = (explicitCounts[srcId] ?: 0) + 1
                    explicitCounts[dstId] = (explicitCounts[dstId] ?: 0) + 1
                }
            }
        }

        val allLiveRows = dao.getAllLive()
        val activeModelVersion = resolveActiveModelVersion(allLiveRows, preferredModelVersion)

        val noteAcc = HashMap<String, VectorAccumulator>()
        val fileAcc = HashMap<String, VectorAccumulator>()
        var indexedVectorRows = 0

        for (row in allLiveRows) {
            if (activeModelVersion != null && row.modelVersion != activeModelVersion) continue
            when (row.ownerKind) {
                SEMANTIC_OWNER_NOTE, SEMANTIC_OWNER_SEALED_NOTE -> {
                    val uuid = row.ownerUuid.lowercase()
                    val meta = metaByUuid[uuid] ?: continue
                    val extracted = extractVectorAndMeta(
                        row = row,
                        isEncrypted = meta.isEncrypted,
                        expectedContainerUuid = meta.containerUuid,
                    ) ?: continue
                    indexedVectorRows++
                    noteAcc.getOrPut(uuid) { VectorAccumulator() }
                        .add(
                            quantizedBytes = extracted.vectorBytes,
                            chunkSnippet = extracted.snippet ?: row.snippet,
                            chunkLineNumber = extracted.lineNumber ?: row.lineNumber,
                            chunkModality = extracted.modality ?: row.modality,
                        )
                }

                SEMANTIC_OWNER_FILE, SEMANTIC_OWNER_SEALED_FILE -> {
                    if (!includeMedia) continue
                    val (ownerMeta, _) = attachmentOwnerByStoredName[row.ownerUuid] ?: continue
                    val extracted = extractVectorAndMeta(
                        row = row,
                        isEncrypted = ownerMeta.isEncrypted,
                        expectedContainerUuid = ownerMeta.containerUuid,
                    ) ?: continue
                    indexedVectorRows++
                    fileAcc.getOrPut(row.ownerUuid) { VectorAccumulator() }
                        .add(
                            quantizedBytes = extracted.vectorBytes,
                            chunkSnippet = extracted.snippet ?: row.snippet,
                            chunkLineNumber = extracted.lineNumber ?: row.lineNumber,
                            chunkModality = extracted.modality ?: row.modality,
                        )
                }
            }
        }

        // Finalize normalized centroids & 32-bucket fingerprints
        val centroidsByNodeId = LinkedHashMap<String, FloatArray>()
        val fingerprintsByNodeId = LinkedHashMap<String, List<Float>>()
        val mediaMetaByNodeId = LinkedHashMap<String, Triple<AccessibleNoteMeta, DeepSearchAttachment, VectorAccumulator>>()

        for ((uuid, acc) in noteAcc) {
            val centroid = acc.normalizedCentroid() ?: continue
            val nId = noteNodeId(uuid)
            centroidsByNodeId[nId] = centroid
            fingerprintsByNodeId[nId] = computeFingerprint32(centroid)
        }

        val attachmentEdges = mutableListOf<NotesMapEdge>()
        if (includeMedia) {
            for ((storedName, acc) in fileAcc) {
                val (ownerMeta, att) = attachmentOwnerByStoredName[storedName] ?: continue
                val centroid = acc.normalizedCentroid() ?: continue
                val fId = fileNodeId(storedName)
                centroidsByNodeId[fId] = centroid
                fingerprintsByNodeId[fId] = computeFingerprint32(centroid)
                mediaMetaByNodeId[fId] = Triple(ownerMeta, att, acc)
                attachmentEdges += NotesMapEdge(
                    sourceId = noteNodeId(ownerMeta.noteUuid),
                    targetId = fId,
                    kind = NotesMapEdgeKind.ATTACHMENT,
                    weight = 1f,
                )
            }
        }

        // Compute candidate semantic edges among indexed centroids (excluding attachment self-pairs)
        val attachmentPairSet = attachmentEdges.mapTo(HashSet()) { edge ->
            if (edge.sourceId < edge.targetId) edge.sourceId to edge.targetId else edge.targetId to edge.sourceId
        }

        val indexedIds = centroidsByNodeId.keys.sorted()
        val semanticPairWeights = HashMap<Pair<String, String>, Float>()
        if (indexedIds.size >= 2) {
            val topNeighborsById = Array(indexedIds.size) { mutableListOf<Pair<Int, Float>>() }
            val vectors = Array(indexedIds.size) { centroidsByNodeId.getValue(indexedIds[it]) }
            val projected = computeAnisotropyRemovedVectors(indexedIds, vectors)

            for (i in indexedIds.indices) {
                val vi = vectors[i]
                for (j in i + 1 until indexedIds.size) {
                    val idA = indexedIds[i]
                    val idB = indexedIds[j]
                    val pair = idA to idB
                    if (pair in attachmentPairSet) continue
                    val sim = if (projected != null) {
                        val rawSim = dotProduct(vi, vectors[j])
                        if (rawSim < ANISOTROPY_MIN_RAW_COSINE) {
                            0f
                        } else {
                            val centered = dotProduct(projected[i], projected[j])
                            (0.5f + 0.5f * centered).coerceIn(0f, 1f)
                        }
                    } else {
                        dotProduct(vi, vectors[j])
                    }
                    if (sim >= MIN_STORED_SIMILARITY) {
                        topNeighborsById[i] += j to sim
                        topNeighborsById[j] += i to sim
                    }
                }
            }

            for (i in indexedIds.indices) {
                val best = topNeighborsById[i].sortedByDescending { it.second }.take(MAX_SEMANTIC_NEIGHBORS)
                for ((j, sim) in best) {
                    val idA = indexedIds[i]
                    val idB = indexedIds[j]
                    val canonical = if (idA < idB) idA to idB else idB to idA
                    val prev = semanticPairWeights[canonical]
                    if (prev == null || sim > prev) {
                        semanticPairWeights[canonical] = sim
                    }
                }
            }
        }

        val semanticCounts = HashMap<String, Int>()
        val semanticEdges = semanticPairWeights.entries
            .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, Float>> { it.value }.thenBy { it.key.first }.thenBy { it.key.second })
            .map { (pair, sim) ->
                semanticCounts[pair.first] = (semanticCounts[pair.first] ?: 0) + 1
                semanticCounts[pair.second] = (semanticCounts[pair.second] ?: 0) + 1
                NotesMapEdge(
                    sourceId = pair.first,
                    targetId = pair.second,
                    kind = NotesMapEdgeKind.SEMANTIC,
                    weight = sim,
                )
            }

        val explicitEdges = explicitPairs
            .sortedWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })
            .map { (a, b) -> NotesMapEdge(sourceId = a, targetId = b, kind = NotesMapEdgeKind.EXPLICIT_LINK, weight = 1f) }

        // Deterministic 2D projection for indexed centroids
        val coordsById = projectTo2D(indexedIds, centroidsByNodeId)

        // Place unindexed accessible notes cleanly on the outer orbit ring
        val unindexedMetas = metaByUuid.values
            .filter { noteNodeId(it.noteUuid) !in centroidsByNodeId }
            .sortedWith(compareBy<AccessibleNoteMeta> { it.spaceName }.thenBy { it.title }.thenBy { it.noteUuid })

        if (unindexedMetas.isNotEmpty()) {
            placeUnindexedNotesOnRing(
                unindexedMetas = unindexedMetas,
                explicitPairs = explicitPairs,
                coordsById = coordsById,
            )
        }

        // Local TF-IDF concept extraction per node (including semantic neighborhood blend)
        val rawDocsForConcepts = LinkedHashMap<String, Pair<String, String>>()
        for (meta in metaByUuid.values) {
            val id = noteNodeId(meta.noteUuid)
            val acc = noteAcc[meta.noteUuid]
            val bodyText = contentByUuid[meta.noteUuid]
                ?: acc?.chunks?.joinToString("\n") { it.snippet }
                ?: snippetFallbackByUuid[meta.noteUuid]
                ?: ""
            rawDocsForConcepts[id] = meta.title to bodyText
        }
        for ((fId, triple) in mediaMetaByNodeId) {
            val (_, att, acc) = triple
            val bodyText = acc.snippet ?: att.legend ?: ""
            rawDocsForConcepts[fId] = att.displayName to bodyText
        }
        val conceptsByNodeId = extractNodeConcepts(rawDocsForConcepts, semanticEdges)

        // Assemble final node list
        val nodes = ArrayList<NotesMapNode>(metaByUuid.size + mediaMetaByNodeId.size)
        var indexedNotesCount = 0
        var indexedSealedCount = 0

        for (meta in metaByUuid.values) {
            val id = noteNodeId(meta.noteUuid)
            val acc = noteAcc[meta.noteUuid]
            val isIndexed = id in centroidsByNodeId
            if (isIndexed) {
                indexedNotesCount++
                if (meta.isEncrypted) indexedSealedCount++
            }
            val pos = coordsById[id] ?: (0f to 0f)
            nodes += NotesMapNode(
                id = id,
                kind = NotesMapNodeKind.NOTE,
                noteId = meta.noteId,
                noteUuid = meta.noteUuid,
                title = meta.title,
                icon = meta.icon,
                spaceId = meta.spaceId,
                spaceName = meta.spaceName,
                spaceAccentColor = meta.spaceAccentColor,
                containerColor = meta.containerColor,
                pathLabel = meta.pathLabel,
                snippet = acc?.snippet ?: snippetFallbackByUuid[meta.noteUuid],
                isIndexed = isIndexed,
                isEncryptedUnlocked = meta.isEncrypted,
                isFavorite = meta.isFavorite,
                chunkCount = acc?.count ?: 0,
                explicitLinkCount = explicitCounts[id] ?: 0,
                semanticNeighborCount = semanticCounts[id] ?: 0,
                x = pos.first,
                y = pos.second,
                vectorFingerprint = fingerprintsByNodeId[id].orEmpty(),
                chunks = acc?.orderedChunks().orEmpty(),
                concepts = conceptsByNodeId[id].orEmpty(),
            )
        }

        for ((fId, triple) in mediaMetaByNodeId) {
            val (ownerMeta, att, acc) = triple
            val pos = coordsById[fId] ?: (0f to 0f)
            val kind = when (acc.modality) {
                SEMANTIC_MODALITY_VIDEO -> NotesMapNodeKind.VIDEO
                SEMANTIC_MODALITY_AUDIO -> NotesMapNodeKind.AUDIO
                SEMANTIC_MODALITY_TEXT -> NotesMapNodeKind.DOCUMENT
                SEMANTIC_MODALITY_IMAGE -> NotesMapNodeKind.IMAGE
                else -> NotesMapNodeKind.DOCUMENT
            }
            nodes += NotesMapNode(
                id = fId,
                kind = kind,
                noteId = ownerMeta.noteId,
                noteUuid = ownerMeta.noteUuid,
                title = att.displayName,
                icon = null,
                spaceId = ownerMeta.spaceId,
                spaceName = ownerMeta.spaceName,
                spaceAccentColor = ownerMeta.spaceAccentColor,
                containerColor = ownerMeta.containerColor,
                pathLabel = "${ownerMeta.pathLabel} · ${ownerMeta.title}",
                snippet = acc.snippet ?: att.legend,
                isIndexed = true,
                isEncryptedUnlocked = ownerMeta.isEncrypted,
                isFavorite = false,
                chunkCount = acc.count,
                explicitLinkCount = 0,
                semanticNeighborCount = semanticCounts[fId] ?: 0,
                x = pos.first,
                y = pos.second,
                vectorFingerprint = fingerprintsByNodeId[fId].orEmpty(),
                chunks = acc.orderedChunks(),
                concepts = conceptsByNodeId[fId].orEmpty(),
            )
        }

        val coverage = NotesMapCoverage(
            totalAccessibleNotes = metaByUuid.size,
            indexedNotes = indexedNotesCount,
            unindexedNotes = (metaByUuid.size - indexedNotesCount).coerceAtLeast(0),
            indexedVectorRows = indexedVectorRows,
            indexedMediaNodes = mediaMetaByNodeId.size,
            indexedSealedNotes = indexedSealedCount,
            lockedContainerCount = lockedContainerCount,
            modelVersion = activeModelVersion,
            explicitLinkCount = explicitEdges.size,
            semanticEdgeCount = semanticEdges.size,
        )

        val allEdges = explicitEdges + semanticEdges + attachmentEdges
        val clusters = detectClusters(nodes = nodes, edges = allEdges)

        return NotesMapGraph(
            nodes = nodes,
            edges = allEdges,
            coverage = coverage,
            clusters = clusters,
        )
    }

    private fun detectClusters(
        nodes: List<NotesMapNode>,
        edges: List<NotesMapEdge>,
    ): List<NotesMapCluster> {
        val nodeById = nodes.associateBy { it.id }
        val indexedNoteIds = nodes.asSequence()
            .filter { it.kind == NotesMapNodeKind.NOTE && it.isIndexed }
            .map { it.id }
            .sorted()
            .toList()
        if (indexedNoteIds.size < 2) return emptyList()

        val adjacency = HashMap<String, MutableList<String>>()
        for (edge in edges) {
            if (edge.kind != NotesMapEdgeKind.SEMANTIC || edge.weight < CLUSTER_LINK_THRESHOLD) continue
            val src = nodeById[edge.sourceId] ?: continue
            val dst = nodeById[edge.targetId] ?: continue
            if (src.kind != NotesMapNodeKind.NOTE || dst.kind != NotesMapNodeKind.NOTE) continue
            adjacency.getOrPut(edge.sourceId) { mutableListOf() }.add(edge.targetId)
            adjacency.getOrPut(edge.targetId) { mutableListOf() }.add(edge.sourceId)
        }

        val attachedByNote = HashMap<String, MutableList<String>>()
        for (edge in edges) {
            if (edge.kind == NotesMapEdgeKind.ATTACHMENT) {
                attachedByNote.getOrPut(edge.sourceId) { mutableListOf() }.add(edge.targetId)
            }
        }

        val visited = HashSet<String>()
        val result = mutableListOf<NotesMapCluster>()
        var clusterIdx = 0

        for (startId in indexedNoteIds) {
            if (!visited.add(startId)) continue
            val componentNotes = mutableListOf<String>()
            val queue = ArrayDeque<String>()
            queue.addLast(startId)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                componentNotes += curr
                for (next in adjacency[curr].orEmpty()) {
                    if (visited.add(next)) queue.addLast(next)
                }
            }
            if (componentNotes.size < 2) continue

            val memberIds = LinkedHashSet<String>(componentNotes)
            for (nId in componentNotes) {
                memberIds += attachedByNote[nId].orEmpty()
            }
            val memberNodes = memberIds.mapNotNull { nodeById[it] }
            if (memberNodes.size < 2) continue

            val cx = memberNodes.map { it.x }.average().toFloat()
            val cy = memberNodes.map { it.y }.average().toFloat()
            val maxDist = memberNodes.maxOf { hypot(it.x - cx, it.y - cy) }
            val radius = (maxDist + 0.14f).coerceIn(0.18f, 0.72f)

            val noteMembers = componentNotes.mapNotNull { nodeById[it] }
            val conceptCounts = HashMap<String, Float>()
            for (nm in noteMembers) {
                nm.concepts.forEachIndexed { rank, c ->
                    val folded = c.trim()
                    if (folded.isNotEmpty()) {
                        conceptCounts[folded] = (conceptCounts[folded] ?: 0f) + (nm.concepts.size - rank).toFloat()
                    }
                }
            }
            val topConcepts = conceptCounts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Float>> { it.value }.thenBy { it.key })
                .take(2)
                .map { it.key.replaceFirstChar { ch -> ch.uppercaseChar() } }
            val label = if (topConcepts.isNotEmpty()) {
                topConcepts.joinToString(" · ")
            } else {
                noteMembers.groupingBy { it.spaceName }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            }

            val dominantSpaceAccent = noteMembers.mapNotNull { it.spaceAccentColor }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            val dominantContainerColor = noteMembers.mapNotNull { it.containerColor }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

            result += NotesMapCluster(
                id = "cluster-${clusterIdx++}",
                label = label,
                nodeIds = memberIds.toList(),
                centerX = cx,
                centerY = cy,
                radius = radius,
                accentColor = dominantSpaceAccent,
                containerColor = dominantContainerColor,
            )
        }

        return result
    }

    private data class ExtractedVectorMeta(
        val vectorBytes: ByteArray,
        val snippet: String?,
        val lineNumber: Int?,
        val modality: String?,
    )

    private suspend fun extractVectorAndMeta(
        row: SemanticVectorEntity,
        isEncrypted: Boolean,
        expectedContainerUuid: String?,
    ): ExtractedVectorMeta? {
        if (row.containerUuid == null) {
            val vec = if (!isEncrypted) row.vectorBytes else null
            return vec?.let { ExtractedVectorMeta(it, row.snippet, row.lineNumber, row.modality) }
        }
        val rowContainerUuid = row.containerUuid
        if (!isEncrypted || rowContainerUuid == null || expectedContainerUuid != rowContainerUuid) return null
        val sealed = row.sealedPayload ?: return null
        val vaultRef = vault ?: return null
        val pieceUuid = SemanticVectorCodec.semanticPieceUuid(row.itemKey)
        val plain = vaultRef.openSemanticPiece(rowContainerUuid, pieceUuid, sealed) ?: return null
        return try {
            val decoded = SemanticVectorCodec.decodeSealedPayload(plain) ?: return null
            ExtractedVectorMeta(decoded.vectorBytes, decoded.snippet, decoded.lineNumber, decoded.modality.wire)
        } finally {
            plain.fill(0)
        }
    }

    private fun computeFingerprint32(centroid: FloatArray): List<Float> {
        if (centroid.isEmpty()) return emptyList()
        val bucketCount = FINGERPRINT_BUCKETS.coerceAtMost(centroid.size)
        val out = FloatArray(bucketCount)
        var maxAbs = 0f
        for (b in 0 until bucketCount) {
            val start = (b * centroid.size) / bucketCount
            val end = (((b + 1) * centroid.size) / bucketCount).coerceAtLeast(start + 1)
            var sum = 0f
            for (i in start until end) sum += centroid[i]
            val avg = sum / (end - start).toFloat()
            out[b] = avg
            val a = abs(avg)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs > 1e-6f) {
            for (b in 0 until bucketCount) out[b] = (out[b] / maxAbs).coerceIn(-1f, 1f)
        }
        return out.toList()
    }

    private fun extractNodeConcepts(
        docsById: Map<String, Pair<String, String>>,
        semanticEdges: List<NotesMapEdge>,
    ): Map<String, List<String>> {
        if (docsById.isEmpty()) return emptyMap()
        val nDocs = docsById.size
        val displayForms = HashMap<String, String>()
        val tfMaps = HashMap<String, Map<String, Float>>(nDocs)
        val docFreq = HashMap<String, Int>()

        for ((id, pair) in docsById) {
            val (title, body) = pair
            val counts = HashMap<String, Float>()
            val seenTerms = HashSet<String>()

            fun accumulate(text: String, weight: Float) {
                val cleaned = stripMarkupForConcepts(text)
                for (token in TOKEN_RE.findAll(cleaned)) {
                    val raw = token.value.trim('_', '-', '.')
                    if (raw.length < 3 || raw.all { it.isDigit() }) continue
                    val folded = foldForDeepSearch(raw)
                    if (folded.length < 3 || folded in CONCEPT_STOPWORDS) continue
                    counts[folded] = (counts[folded] ?: 0f) + weight
                    seenTerms += folded
                    val prev = displayForms[folded]
                    if (prev == null || (raw.any { it.isUpperCase() } && !prev.any { it.isUpperCase() })) {
                        displayForms[folded] = raw.lowercase()
                    }
                }
            }

            accumulate(title, 3.0f)
            accumulate(body, 1.0f)
            tfMaps[id] = counts
            for (term in seenTerms) {
                docFreq[term] = (docFreq[term] ?: 0) + 1
            }
        }

        val tfidfById = HashMap<String, Map<String, Float>>(nDocs)
        for ((id, tf) in tfMaps) {
            val totalWeight = tf.values.sum().coerceAtLeast(1f)
            val scored = HashMap<String, Float>(tf.size)
            for ((term, w) in tf) {
                val df = docFreq[term] ?: 1
                val idf = ln((nDocs + 1.0) / (df + 0.5)).toFloat() + 0.35f
                scored[term] = (w / totalWeight) * idf
            }
            tfidfById[id] = scored
        }

        val neighbors = HashMap<String, MutableList<Pair<String, Float>>>()
        for (edge in semanticEdges) {
            neighbors.getOrPut(edge.sourceId) { mutableListOf() }.add(edge.targetId to edge.weight)
            neighbors.getOrPut(edge.targetId) { mutableListOf() }.add(edge.sourceId to edge.weight)
        }

        val out = HashMap<String, List<String>>(nDocs)
        for (id in docsById.keys) {
            val blended = HashMap<String, Float>()
            for ((term, score) in tfidfById[id].orEmpty()) {
                blended[term] = (blended[term] ?: 0f) + score
            }
            for ((nbrId, weight) in neighbors[id].orEmpty()) {
                val factor = 0.35f * weight
                for ((term, score) in tfidfById[nbrId].orEmpty()) {
                    blended[term] = (blended[term] ?: 0f) + score * factor
                }
            }
            out[id] = blended.entries
                .sortedWith(compareByDescending<Map.Entry<String, Float>> { it.value }.thenBy { it.key })
                .take(MAX_CONCEPTS_PER_NODE)
                .map { displayForms[it.key] ?: it.key }
        }
        return out
    }

    private fun stripMarkupForConcepts(raw: String): String {
        if (raw.isBlank()) return ""
        val cleanText = SemanticTextChunker.cleanNoteeText(raw)
            .joinToString(" ") { it.second }
            .ifBlank { raw }
        return cleanText
            .replace(URL_RE, " ")
            .replace(NOTEE_DIRECTIVE_RE, " ")
            .replace(FILE_EXT_RE, " ")
    }

    private fun resolveActiveModelVersion(
        rows: List<SemanticVectorEntity>,
        preferredModelVersion: String?,
    ): String? {
        if (rows.isEmpty()) return null
        if (!preferredModelVersion.isNullOrBlank() && rows.any { it.modelVersion == preferredModelVersion }) {
            return preferredModelVersion
        }
        return rows.groupingBy { it.modelVersion }.eachCount().maxByOrNull { it.value }?.key
    }

    private fun collectNoteLinkUuids(content: String): List<String> {
        val hasDirective = content.contains("::note")
        val hasBoard = "```board" in content.lowercase()
        if (!hasDirective && !hasBoard) return emptyList()
        val out = LinkedHashSet<String>()
        if (hasDirective) {
            val blocks = parseNoteeBlocks(content)
            val stack = ArrayDeque<Iterator<NoteeBlock>>()
            stack.addLast(blocks.iterator())
            while (stack.isNotEmpty()) {
                val it = stack.last()
                if (!it.hasNext()) {
                    stack.removeLast()
                    continue
                }
                when (val block = it.next()) {
                    is NoteeBlock.Container -> stack.addLast(block.blocks.iterator())
                    is NoteeBlock.Directive -> if (isNoteeNoteLink(block)) {
                        (readNoteeNoteLink(block) as? NoteeNoteLink)?.let { link -> out += link.uuid }
                    }
                    else -> Unit
                }
            }
        }
        if (hasBoard) {
            out += noteeBoardNoteCardUuidsOf(content)
        }
        return out.toList()
    }

    private fun computeAnisotropyRemovedVectors(
        indexedIds: List<String>,
        vectors: Array<FloatArray>,
    ): Array<FloatArray>? {
        if (indexedIds.size < ANISOTROPY_MIN_NODES) return null
        val dims = vectors[0].size
        if (dims == 0) return null

        val noteIndices = indexedIds.indices.filter { indexedIds[it].startsWith("note:") }
        val basisIndices = if (noteIndices.size >= ANISOTROPY_MIN_NODES) noteIndices else indexedIds.indices.toList()
        val mu = FloatArray(dims)
        for (idx in basisIndices) {
            val v = vectors[idx]
            if (v.size != dims) return null
            for (d in 0 until dims) mu[d] += v[d]
        }
        val invN = 1f / basisIndices.size.toFloat()
        var meanSq = 0f
        for (d in 0 until dims) {
            mu[d] *= invN
            meanSq += mu[d] * mu[d]
        }
        val meanNorm = sqrt(meanSq)
        if (meanNorm < ANISOTROPY_MIN_MEAN_NORM) return null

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

    private fun dotProduct(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var acc = 0f
        for (i in a.indices) acc += a[i] * b[i]
        return acc.coerceIn(-1f, 1f)
    }

    private fun projectTo2D(
        indexedIds: List<String>,
        centroidsByNodeId: Map<String, FloatArray>,
    ): MutableMap<String, Pair<Float, Float>> {
        val out = HashMap<String, Pair<Float, Float>>(indexedIds.size)
        val n = indexedIds.size
        if (n == 0) return out
        if (n == 1) {
            out[indexedIds[0]] = 0f to 0f
            return out
        }
        if (n == 2) {
            val sim = dotProduct(centroidsByNodeId.getValue(indexedIds[0]), centroidsByNodeId.getValue(indexedIds[1]))
            val dist = (0.48f * (1f - sim * 0.5f)).coerceIn(0.24f, 0.58f)
            out[indexedIds[0]] = -dist to 0f
            out[indexedIds[1]] = dist to 0f
            return out
        }

        val vectors = Array(n) { centroidsByNodeId.getValue(indexedIds[it]) }
        val dims = vectors[0].size
        val mu = FloatArray(dims)
        for (v in vectors) {
            for (d in 0 until dims) mu[d] += v[d]
        }
        val invN = 1f / n.toFloat()
        for (d in 0 until dims) mu[d] *= invN

        val centered = Array(n) { i ->
            FloatArray(dims) { d -> vectors[i][d] - mu[d] }
        }

        val pc1 = powerIterationPcaAxis(centered, dims, orthogonalTo = null)
        val pc2 = powerIterationPcaAxis(centered, dims, orthogonalTo = pc1)

        val tx = FloatArray(n)
        val ty = FloatArray(n)
        var maxAbs = 0f
        for (i in 0 until n) {
            val row = centered[i]
            var px = 0f
            var py = 0f
            for (d in 0 until dims) {
                px += row[d] * pc1[d]
                py += row[d] * pc2[d]
            }
            tx[i] = px
            ty[i] = py
            val ax = abs(px)
            val ay = abs(py)
            if (ax > maxAbs) maxAbs = ax
            if (ay > maxAbs) maxAbs = ay
        }

        if (maxAbs < 1e-5f) {
            for (i in 0 until n) {
                val angle = (2.0 * PI * i / n) - PI / 2.0
                out[indexedIds[i]] = (0.52f * cos(angle).toFloat()) to (0.52f * sin(angle).toFloat())
            }
            return out
        }

        val scale = PCA_MAX_SPAN / maxAbs
        val x = FloatArray(n) { tx[it] * scale }
        val y = FloatArray(n) { ty[it] * scale }
        val anchorX = x.copyOf()
        val anchorY = y.copyOf()

        val minDist = (0.16f / sqrt((n.toFloat() / 6f).coerceAtLeast(1f))).coerceIn(0.065f, 0.20f)
        val minDistSq = minDist * minDist
        val anchorPull = 0.28f

        repeat(REPULSION_ITERATIONS) {
            for (i in 0 until n) {
                var fx = (anchorX[i] - x[i]) * anchorPull
                var fy = (anchorY[i] - y[i]) * anchorPull
                for (j in 0 until n) {
                    if (i == j) continue
                    val dx = x[i] - x[j]
                    val dy = y[i] - y[j]
                    val dSq = dx * dx + dy * dy
                    if (dSq < minDistSq) {
                        val d = sqrt(dSq)
                        if (d > 1e-4f) {
                            val push = ((minDist - d) / minDist) * 0.18f
                            fx += (dx / d) * push
                            fy += (dy / d) * push
                        } else {
                            val angle = ((i * 7 + j * 13) % 360) * (PI / 180.0)
                            fx += cos(angle).toFloat() * 0.04f
                            fy += sin(angle).toFloat() * 0.04f
                        }
                    }
                }
                x[i] = (x[i] + fx).coerceIn(-0.92f, 0.92f)
                y[i] = (y[i] + fy).coerceIn(-0.92f, 0.92f)
            }
        }

        for (i in 0 until n) {
            out[indexedIds[i]] = x[i] to y[i]
        }
        return out
    }

    private fun powerIterationPcaAxis(
        centered: Array<FloatArray>,
        dims: Int,
        orthogonalTo: FloatArray?,
    ): FloatArray {
        val v = FloatArray(dims) { d -> sin((d + 1) * 1.6180339887).toFloat() }
        if (orthogonalTo != null) {
            subtractProjection(v, orthogonalTo)
        }
        normalizeInPlace(v)

        val scores = FloatArray(centered.size)
        val next = FloatArray(dims)

        repeat(PCA_POWER_ITERATIONS) {
            for (i in centered.indices) {
                val row = centered[i]
                var s = 0f
                for (d in 0 until dims) s += row[d] * v[d]
                scores[i] = s
            }
            next.fill(0f)
            for (i in centered.indices) {
                val s = scores[i]
                if (s == 0f) continue
                val row = centered[i]
                for (d in 0 until dims) next[d] += row[d] * s
            }
            if (orthogonalTo != null) {
                subtractProjection(next, orthogonalTo)
            }
            val norm = normalizeInPlace(next)
            if (norm > 1e-8f) {
                next.copyInto(v)
            }
        }

        var maxAbs = 0f
        var dominantSign = 1f
        for (d in 0 until dims) {
            val a = abs(v[d])
            if (a > maxAbs + 1e-6f) {
                maxAbs = a
                dominantSign = if (v[d] >= 0f) 1f else -1f
            }
        }
        if (dominantSign < 0f) {
            for (d in 0 until dims) v[d] = -v[d]
        }
        return v
    }

    private fun subtractProjection(v: FloatArray, axis: FloatArray) {
        var dot = 0f
        for (i in v.indices) dot += v[i] * axis[i]
        for (i in v.indices) v[i] -= dot * axis[i]
    }

    private fun normalizeInPlace(v: FloatArray): Float {
        var sumSq = 0.0
        for (x in v) sumSq += x.toDouble() * x.toDouble()
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-8f) {
            val inv = 1f / norm
            for (i in v.indices) v[i] *= inv
        }
        return norm
    }

    private fun placeUnindexedNotesOnRing(
        unindexedMetas: List<AccessibleNoteMeta>,
        explicitPairs: Set<Pair<String, String>>,
        coordsById: MutableMap<String, Pair<Float, Float>>,
    ) {
        val adj = HashMap<String, MutableList<String>>()
        for ((a, b) in explicitPairs) {
            adj.getOrPut(a) { mutableListOf() }.add(b)
            adj.getOrPut(b) { mutableListOf() }.add(a)
        }

        val total = unindexedMetas.size
        val step = (2.0 * PI) / total.toDouble()
        val orderedWithPreferredAngle = unindexedMetas.mapIndexed { idx, meta ->
            val id = noteNodeId(meta.noteUuid)
            val neighbors = adj[id].orEmpty().mapNotNull { coordsById[it] }
            val preferredAngle = if (neighbors.isNotEmpty()) {
                var sx = 0.0
                var sy = 0.0
                for ((nx, ny) in neighbors) {
                    val len = hypot(nx.toDouble(), ny.toDouble()).coerceAtLeast(1e-4)
                    sx += nx / len
                    sy += ny / len
                }
                atan2(sy, sx)
            } else {
                -PI / 2.0 + idx * step
            }
            Triple(id, preferredAngle, idx)
        }.sortedWith(compareBy<Triple<String, Double, Int>> { it.second }.thenBy { it.first })

        for (slot in orderedWithPreferredAngle.indices) {
            val angle = -PI / 2.0 + slot * step
            val id = orderedWithPreferredAngle[slot].first
            coordsById[id] = (OUTER_RING_RADIUS * cos(angle).toFloat()) to (OUTER_RING_RADIUS * sin(angle).toFloat())
        }
    }
}

private val URL_RE = Regex("""https?://\S+""")
internal val NOTEE_DIRECTIVE_RE = Regex("""::[a-zA-Z0-9_-]+(?:\[[^\]]*\])?(?:\{[^\}]*\})?""")
private val FILE_EXT_RE = Regex("""\b[\w-]+\.(?:png|jpe?g|webp|gif|mp4|mov|webm|m4a|mp3|wav|pdf|docx)\b""", RegexOption.IGNORE_CASE)
private val TOKEN_RE = Regex("""[\p{L}\p{N}_-]+""")

private val CONCEPT_STOPWORDS = setOf(
    // French
    "les", "des", "une", "dans", "pour", "avec", "sur", "par", "plus", "tout", "tous", "toute",
    "toutes", "mais", "comme", "sans", "sous", "entre", "vers", "chez", "depuis", "avant", "apres",
    "aussi", "bien", "tres", "trop", "peu", "ici", "puis", "alors", "donc", "car", "que", "qui",
    "quoi", "dont", "cette", "cet", "ces", "mon", "ton", "son", "mes", "tes", "ses", "nos", "vos",
    "leur", "leurs", "nous", "vous", "ils", "elles", "elle", "lui", "eux", "etre", "avoir", "faire",
    "dit", "dire", "peut", "faut", "sont", "etait", "ete", "sera", "ont", "aux", "est", "pas", "non",
    "oui", "ou", "et", "du", "de", "la", "le", "un", "en", "au", "ne", "se", "ce", "je", "tu", "il",
    // English
    "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "have", "has",
    "had", "will", "would", "could", "should", "can", "may", "might", "not", "but", "into",
    "over", "under", "between", "after", "before", "about", "above", "below", "through", "such",
    "some", "any", "all", "each", "more", "most", "other", "than", "then", "there", "here",
    "when", "where", "why", "how", "what", "which", "who", "whom", "their", "them", "they",
    "you", "your", "our", "out", "use", "used", "using", "via", "also", "only", "just",
)

/**
 * Extracts a 1-hop or 2-hop ego-graph around [centerNodeId] honoring the active edge filters.
 */
fun filterLocalNeighborhood(
    graph: NotesMapGraph,
    centerNodeId: String,
    hops: Int = 1,
    minSemanticSimilarity: Float = 0.62f,
    includeExplicit: Boolean = true,
    includeSemantic: Boolean = true,
    includeMedia: Boolean = true,
    includeUnindexed: Boolean = true,
): NotesMapGraph {
    val nodeById = graph.nodes.associateBy { it.id }
    val center = nodeById[centerNodeId] ?: return graph
    val maxHops = hops.coerceIn(1, 3)

    val activeEdges = graph.edges.filter { edge ->
        val src = nodeById[edge.sourceId] ?: return@filter false
        val dst = nodeById[edge.targetId] ?: return@filter false
        if (!includeMedia && (src.kind != NotesMapNodeKind.NOTE || dst.kind != NotesMapNodeKind.NOTE)) return@filter false
        if (!includeUnindexed && (!src.isIndexed || !dst.isIndexed)) return@filter false
        when (edge.kind) {
            NotesMapEdgeKind.EXPLICIT_LINK -> includeExplicit
            NotesMapEdgeKind.SEMANTIC -> includeSemantic && edge.weight >= minSemanticSimilarity
            NotesMapEdgeKind.ATTACHMENT -> includeMedia
        }
    }

    val adjacency = HashMap<String, MutableList<String>>()
    for (edge in activeEdges) {
        adjacency.getOrPut(edge.sourceId) { mutableListOf() }.add(edge.targetId)
        adjacency.getOrPut(edge.targetId) { mutableListOf() }.add(edge.sourceId)
    }

    val visited = LinkedHashSet<String>()
    val queue = ArrayDeque<Pair<String, Int>>()
    visited += center.id
    queue.addLast(center.id to 0)

    while (queue.isNotEmpty()) {
        val (curr, depth) = queue.removeFirst()
        if (depth >= maxHops) continue
        for (next in adjacency[curr].orEmpty()) {
            if (visited.add(next)) {
                queue.addLast(next to (depth + 1))
            }
        }
    }

    val localNodes = graph.nodes.filter { it.id in visited }
    val localEdges = activeEdges.filter { it.sourceId in visited && it.targetId in visited }
    return graph.copy(nodes = localNodes, edges = localEdges, clusters = emptyList())
}

/**
 * Repositions a local subgraph into a concentric similarity radar centered on [centerNodeId].
 * Higher semantic similarity nodes sit closer to the origin; explicit-only links sit in an outer ring.
 */
fun layoutLocalRadar(
    localGraph: NotesMapGraph,
    centerNodeId: String,
    minSemanticSimilarity: Float = 0.50f,
): NotesMapGraph {
    val nodeById = localGraph.nodes.associateBy { it.id }
    val center = nodeById[centerNodeId] ?: return localGraph
    val others = localGraph.nodes.filter { it.id != centerNodeId }
    if (others.isEmpty()) {
        return localGraph.copy(
            nodes = listOf(center.copy(x = 0f, y = 0f)),
            clusters = emptyList(),
        )
    }

    val bestSemanticWeight = HashMap<String, Float>()
    val attachmentIds = HashSet<String>()
    for (edge in localGraph.edges) {
        val otherId = when {
            edge.sourceId == centerNodeId -> edge.targetId
            edge.targetId == centerNodeId -> edge.sourceId
            else -> continue
        }
        when (edge.kind) {
            NotesMapEdgeKind.SEMANTIC -> {
                val prev = bestSemanticWeight[otherId]
                if (prev == null || edge.weight > prev) bestSemanticWeight[otherId] = edge.weight
            }
            NotesMapEdgeKind.ATTACHMENT -> attachmentIds += otherId
            NotesMapEdgeKind.EXPLICIT_LINK -> Unit
        }
    }

    val sortedOthers = others.sortedWith(
        compareByDescending<NotesMapNode> { bestSemanticWeight[it.id] ?: -1f }
            .thenByDescending { it.id in attachmentIds }
            .thenBy { it.id }
    )

    val step = (2.0 * PI) / sortedOthers.size.toDouble()
    val maxSim = 0.96f
    val span = (maxSim - minSemanticSimilarity).coerceAtLeast(0.15f)
    val startAngle = -PI / 3.0

    val positioned = ArrayList<NotesMapNode>(localGraph.nodes.size)
    positioned += center.copy(x = 0f, y = 0f)
    sortedOthers.forEachIndexed { idx, node ->
        val angle = startAngle + idx * step
        val sim = bestSemanticWeight[node.id]
        val radius = when {
            sim != null -> (0.24f + ((maxSim - sim) / span).coerceIn(0f, 1f) * 0.58f).coerceIn(0.24f, 0.84f)
            node.id in attachmentIds -> 0.34f
            else -> 0.72f
        }
        positioned += node.copy(
            x = (radius * cos(angle).toFloat()),
            y = (radius * sin(angle).toFloat()),
        )
    }

    return localGraph.copy(nodes = positioned, clusters = emptyList())
}
