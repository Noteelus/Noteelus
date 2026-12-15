package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerBranch
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.search.DeepSearchAttachment
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchDocument
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.Encryption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NotesMapEngineTest {

    private fun qVec(vararg axisWeights: Pair<Int, Float>): ByteArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { 0.005f }
        for ((axis, weight) in axisWeights) {
            raw[axis] = weight
        }
        return SemanticVectorCodec.quantizeInt8(
            SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS)
        )
    }

    @Test
    fun buildsDeterministicClustersExplicitLinksMediaVaultPrivacyAndLocalSubgraph() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val vault = ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite()), 1_000), db, scope)
        try {
            val encCont = ContainerEntity(name = "Coffre", isEncrypted = false, color = ContainerColor.Violet)
            val encId = db.containerDao().insertLast(encCont)
            val encUuid = encCont.uuid
            assertTrue(vault.encrypt(encId, "secret".toCharArray()) is Encryption.Encrypted)

            val lockedCont = ContainerEntity(id = 99L, name = "Verrouillé", isEncrypted = true)
            val kcCont = ContainerEntity(id = 100L, name = "Trousseau", isEncrypted = true, isKeychain = true)
            val folderWork = FolderEntity(id = 10L, name = "Travail")
            val folderVault = FolderEntity(id = 11L, name = "Privé", containerId = encId)

            val nAi1 = NoteEntity(id = 1L, folderId = 10L, title = "Architecture ONNX", content = "")
            val nAi2 = NoteEntity(id = 2L, folderId = 10L, title = "EmbeddingGemma", content = "")
            val nSealed = NoteEntity(id = 3L, folderId = 11L, title = "Clés ONNX privées", content = "")
            val nCook1 = NoteEntity(id = 4L, folderId = 10L, title = "Tarte aux pommes", content = "")
            val nCook2 = NoteEntity(id = 5L, folderId = 10L, title = "Crêpes bretonnes", content = "")
            val nUnindexed = NoteEntity(id = 6L, folderId = 10L, title = "Brouillon libre", content = "")
            val nLocked = NoteEntity(id = 7L, folderId = 99L, title = "Locked secret", content = "")
            val nKeychain = NoteEntity(id = 8L, folderId = 100L, title = "Bank login", content = "")

            val sealedPayload = SemanticVectorCodec.encodeSealedPayload(
                SealedSemanticPayload(SemanticModality.TEXT, 256, qVec(1 to 10f, 3 to 4f), snippet = "Secret ONNX note", lineNumber = 1)
            )
            val sealedItemKey = "sealed-note:$encUuid:${nSealed.uuid}:0"
            val sealedBytes = checkNotNull(
                vault.sealSemanticPiece(encUuid, SemanticVectorCodec.semanticPieceUuid(sealedItemKey), sealedPayload)
            )

            db.semanticVectorDao().upsertAll(
                listOf(
                    SemanticVectorEntity("note:${nAi1.uuid}:0", SEMANTIC_OWNER_NOTE, nAi1.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h1", qVec(1 to 10f, 2 to 2f), "Runtime embeddings", 1, null, 1L, null),
                    SemanticVectorEntity("note:${nAi2.uuid}:0", SEMANTIC_OWNER_NOTE, nAi2.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h2", qVec(1 to 9f, 4 to 2f), "Quantized int8 vectors", 1, null, 1L, null),
                    SemanticVectorEntity(sealedItemKey, SEMANTIC_OWNER_SEALED_NOTE, nSealed.uuid, encUuid, null, SEMANTIC_MODALITY_SEALED, SEMANTIC_MODEL_ID, "v1", 256, "h3", null, null, null, sealedBytes, 1L, null),
                    SemanticVectorEntity("note:${nCook1.uuid}:0", SEMANTIC_OWNER_NOTE, nCook1.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h4", qVec(80 to 10f, 81 to 3f), "Pâte brisée et pommes", 1, null, 1L, null),
                    SemanticVectorEntity("note:${nCook2.uuid}:0", SEMANTIC_OWNER_NOTE, nCook2.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h5", qVec(80 to 9f, 82 to 3f), "Farine et lait", 1, null, 1L, null),
                    SemanticVectorEntity("file:lisbonne.png:0", SEMANTIC_OWNER_FILE, "lisbonne.png", null, "s1", SEMANTIC_MODALITY_IMAGE, SEMANTIC_MODEL_ID, "v1", 256, "hf", qVec(120 to 10f), "Sunset in Lisbon", 1, null, 1L, null),
                    SemanticVectorEntity("note:${nLocked.uuid}:0", SEMANTIC_OWNER_NOTE, nLocked.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h6", qVec(1 to 10f), "Locked", 1, null, 1L, null),
                    SemanticVectorEntity("note:${nKeychain.uuid}:0", SEMANTIC_OWNER_NOTE, nKeychain.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h7", qVec(1 to 10f), "Keychain", 1, null, 1L, null),
                )
            )

            val tree = SpacesTree(
                spaces = listOf(
                    SpaceBranch(
                        space = SpaceEntity(id = 1L, uuid = "s1", name = "Perso", accentColor = AccentColor.Blue),
                        tree = NotesTree(
                            folders = listOf(FolderBranch(folderWork, listOf(nAi1, nAi2, nCook1, nCook2, nUnindexed))),
                            containers = listOf(
                                ContainerBranch(encCont.copy(id = encId, isEncrypted = true), folders = listOf(FolderBranch(folderVault, listOf(nSealed))), notes = emptyList(), isLocked = false),
                                ContainerBranch(lockedCont, folders = emptyList(), notes = listOf(nLocked), isLocked = true),
                                ContainerBranch(kcCont, folders = emptyList(), notes = listOf(nKeychain), isLocked = false),
                            ),
                        ),
                    )
                ),
                activeSpaceId = 1L,
            )

            val corpus = DeepSearchCorpus(
                documents = listOf(
                    DeepSearchDocument(1L, "Perso", false, true, AccentColor.Blue, nUnindexed.id, nUnindexed.title, null, "Travail", "::note[Architecture ONNX]{name=${nAi1.uuid}}\nDu texte libre", false, emptyList()),
                    DeepSearchDocument(1L, "Perso", false, true, AccentColor.Blue, nCook1.id, nCook1.title, null, "Travail", "Recette\n![Lisbonne](lisbonne.png)", false, listOf(DeepSearchAttachment("lisbonne.png", "lisbonne.png", null, 2, 8, 25))),
                ),
                lockedContainerCountAll = 1,
                lockedContainerCountActive = 1,
            )

            val engine = NotesMapEngine(db.semanticVectorDao(), vault)
            val graph1 = engine.buildGraph(tree, corpus, includeMedia = true)
            val graph2 = engine.buildGraph(tree, corpus, includeMedia = true)

            // Deterministic projection & counts
            assertEquals(graph1.nodes.map { it.id to (it.x to it.y) }, graph2.nodes.map { it.id to (it.x to it.y) })

            val cov = graph1.coverage
            assertEquals(6, cov.totalAccessibleNotes)
            assertEquals(5, cov.indexedNotes)
            assertEquals(1, cov.unindexedNotes)
            assertEquals(1, cov.indexedMediaNodes)
            assertEquals(1, cov.indexedSealedNotes)
            assertEquals(1, cov.lockedContainerCount)

            // Privacy: locked container & keychain notes must never appear
            val uuids = graph1.nodes.map { it.noteUuid }.toSet()
            assertFalse(nLocked.uuid.lowercase() in uuids)
            assertFalse(nKeychain.uuid.lowercase() in uuids)
            assertTrue(nSealed.uuid.lowercase() in uuids)

            // Semantic cluster proximity: AI cluster tighter together than AI<->Cook distance
            val nodeAi1 = graph1.nodes.first { it.noteId == nAi1.id }
            val nodeAi2 = graph1.nodes.first { it.noteId == nAi2.id }
            val nodeCook1 = graph1.nodes.first { it.noteId == nCook1.id }
            val nodeUnindexed = graph1.nodes.first { it.noteId == nUnindexed.id }

            val intraDist = hypot(nodeAi1.x - nodeAi2.x, nodeAi1.y - nodeAi2.y)
            val interDist = hypot(nodeAi1.x - nodeCook1.x, nodeAi1.y - nodeCook1.y)
            assertTrue(intraDist < interDist, "Expected AI cluster ($intraDist) < inter-cluster ($interDist)")

            // Per-note semantic inspector metadata: 64-bucket fingerprint, indexed chunks, local concepts
            assertEquals(64, nodeAi1.vectorFingerprint.size)
            assertTrue(nodeAi1.chunks.isNotEmpty())
            assertTrue(nodeAi1.concepts.isNotEmpty())
            assertEquals(64, nodeCook1.vectorFingerprint.size)
            assertTrue(graph1.clusters.isNotEmpty(), "Expected detected semantic clusters")

            // Unindexed placed on outer ring
            assertFalse(nodeUnindexed.isIndexed)
            assertTrue(hypot(nodeUnindexed.x, nodeUnindexed.y) > 0.98f)

            // Hybrid edges present: explicit ::note link + semantic edges + media attachment edge
            assertTrue(graph1.edges.any { it.kind == NotesMapEdgeKind.EXPLICIT_LINK })
            assertTrue(graph1.edges.any { it.kind == NotesMapEdgeKind.SEMANTIC && it.weight > 0.7f })
            assertTrue(graph1.edges.any { it.kind == NotesMapEdgeKind.ATTACHMENT && it.sourceId == nodeCook1.id })

            // Local neighborhood + radial radar layout around nAi1
            val local = filterLocalNeighborhood(graph1, centerNodeId = nodeAi1.id, hops = 1, minSemanticSimilarity = 0.60f)
            val localNoteIds = local.nodes.map { it.noteId }.toSet()
            assertTrue(nAi1.id in localNoteIds)
            assertTrue(nAi2.id in localNoteIds)
            assertTrue(nSealed.id in localNoteIds)
            assertTrue(nUnindexed.id in localNoteIds)
            assertFalse(nCook1.id in localNoteIds)
            assertNotNull(local.nodes.firstOrNull { it.noteId == nSealed.id }?.isEncryptedUnlocked)

            val radar = layoutLocalRadar(local, centerNodeId = nodeAi1.id, minSemanticSimilarity = 0.60f)
            val radarCenter = radar.nodes.first { it.id == nodeAi1.id }
            assertEquals(0f, radarCenter.x)
            assertEquals(0f, radarCenter.y)
            val radarAi2 = radar.nodes.first { it.id == nodeAi2.id }
            val radarUnindexed = radar.nodes.first { it.id == nodeUnindexed.id }
            assertTrue(hypot(radarAi2.x, radarAi2.y) < hypot(radarUnindexed.x, radarUnindexed.y))
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun noteeDirectiveRegexEscapesDelimitersForAndroidIcuAndStripsDirectives() {
        val pattern = NOTEE_DIRECTIVE_RE.pattern
        assertTrue("""\]""" in pattern, "Expected escaped closing bracket in $pattern")
        assertTrue("""\}""" in pattern, "Expected escaped closing brace in $pattern")
        val stripped = "Alpha ::callout[Info]{color=blue} beta ::toc gamma"
            .replace(NOTEE_DIRECTIVE_RE, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        assertEquals("Alpha beta gamma", stripped)
    }

    @Test
    fun anisotropyCenteringSeparatesTrueMatchesFromSharedConeNoise() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val folder = FolderEntity(id = 1L, name = "Inbox")
            val notes = List(10) { idx ->
                NoteEntity(id = (idx + 1).toLong(), folderId = 1L, title = "Note $idx", content = "")
            }
            // Every note shares a dominant cone vector on axis 0 (raw cosine > 0.70 across all pairs),
            // while Topic A (0,1) shares axis 10, Topic B (2,3) shares axis 20, and 4..9 have distinct axes.
            val vectors = notes.mapIndexed { idx, note ->
                val vec = when (idx) {
                    0, 1 -> qVec(0 to 10f, 10 to 4.5f)
                    2, 3 -> qVec(0 to 10f, 20 to 4.5f)
                    else -> qVec(0 to 10f, (30 + idx) to 4.5f)
                }
                SemanticVectorEntity(
                    itemKey = "note:${note.uuid}:0",
                    ownerKind = SEMANTIC_OWNER_NOTE,
                    ownerUuid = note.uuid,
                    containerUuid = null,
                    spaceUuid = "s1",
                    modality = "TEXT",
                    modelId = SEMANTIC_MODEL_ID,
                    modelVersion = "v1",
                    dims = SEMANTIC_DEFAULT_DIMS,
                    contentHash = "h$idx",
                    vectorBytes = vec,
                    snippet = "Note $idx",
                    lineNumber = 1,
                    sealedPayload = null,
                    updatedAt = 1L,
                    deletedAt = null,
                )
            }
            db.semanticVectorDao().upsertAll(vectors)

            val tree = SpacesTree(
                spaces = listOf(
                    SpaceBranch(
                        space = SpaceEntity(id = 1L, uuid = "s1", name = "Perso", accentColor = AccentColor.Blue),
                        tree = NotesTree(folders = listOf(FolderBranch(folder, notes)), containers = emptyList()),
                    )
                ),
                activeSpaceId = 1L,
            )
            val corpus = DeepSearchCorpus(
                documents = notes.map { n ->
                    DeepSearchDocument(1L, "Perso", false, true, AccentColor.Blue, n.id, n.title, null, "Inbox", "", false, emptyList())
                },
                lockedContainerCountAll = 0,
                lockedContainerCountActive = 0,
            )

            val graph = NotesMapEngine(db.semanticVectorDao()).buildGraph(tree, corpus, includeMedia = false)
            val strongSemantic = graph.edges.filter { it.kind == NotesMapEdgeKind.SEMANTIC && it.weight >= 0.62f }
            val pairs = strongSemantic.map { edge -> setOf(edge.sourceId, edge.targetId) }.toSet()

            val pairA = setOf(NotesMapEngine.noteNodeId(notes[0].uuid), NotesMapEngine.noteNodeId(notes[1].uuid))
            val pairB = setOf(NotesMapEngine.noteNodeId(notes[2].uuid), NotesMapEngine.noteNodeId(notes[3].uuid))
            assertEquals(setOf(pairA, pairB), pairs)
            assertTrue(strongSemantic.all { it.weight >= 0.65f })
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
