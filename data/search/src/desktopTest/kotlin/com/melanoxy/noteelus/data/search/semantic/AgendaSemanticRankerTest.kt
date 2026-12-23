package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.Encryption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AgendaSemanticRankerTest {

    private fun unitFloatVec(axis: Int, secondary: Int = axis): FloatArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { 0.01f }
        raw[axis] = 10f
        raw[secondary] += 3f
        return SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS)
    }

    private fun qVec(axis: Int, secondary: Int = axis): ByteArray =
        SemanticVectorCodec.quantizeInt8(unitFloatVec(axis, secondary))

    @Test
    fun buildContextQueryDeduplicatesBlanksAndCapsLength() {
        assertEquals("", buildAgendaPickerContextQuery(null, "   "))
        assertEquals("", buildAgendaPickerContextQuery("a", "A"))
        assertEquals(
            "Facture plombier — Rénovation salle de bain",
            buildAgendaPickerContextQuery(
                primaryText = "  Facture   plombier ",
                secondaryText = "facture plombier",
                extraParts = listOf("Rénovation salle de bain", "   ", "rénovation SALLE de bain"),
            ),
        )
        val long = "word ".repeat(80)
        assertTrue(buildAgendaPickerContextQuery(long).length <= 240)
    }

    @Test
    fun orderAgendaPickerItemsHandlesSuggestionsAndHybridSearchWithoutDuplicates() {
        val items = listOf("n1", "n2", "n3", "n4", "n5", "n6")

        // Context mode (empty query): top 4 suggested sorted by score desc, remainder in original order
        val contextOrdered = orderAgendaPickerItems(
            allItems = items,
            lexicalMatches = items,
            query = "",
            keyOf = { it },
            semanticScores = mapOf(
                "n2" to 0.72f,
                "n4" to 0.91f,
                "n5" to 0.85f,
                "n6" to 0.65f,
                "n1" to 0.80f,
            ),
            semanticModalities = mapOf("n4" to SemanticModality.IMAGE),
            maxSuggestions = 4,
        )
        assertEquals(listOf("n4", "n5", "n1", "n2"), contextOrdered.suggested.map { it.item })
        assertTrue(contextOrdered.suggested.all { it.isSuggested && !it.isSemanticMatch })
        assertEquals(SemanticModality.IMAGE, contextOrdered.suggested.first().semanticModality)
        assertEquals(listOf("n3", "n6"), contextOrdered.regular.map { it.item })
        assertTrue(contextOrdered.regular.none { it.isSuggested })

        // Hybrid mode (non-empty query): lexical first, then semantic-only sorted by score desc
        val hybridOrdered = orderAgendaPickerItems(
            allItems = items,
            lexicalMatches = listOf("n3", "n1"),
            query = "travaux",
            keyOf = { it },
            semanticScores = mapOf(
                "n1" to 0.95f, // already lexical -> must not duplicate
                "n6" to 0.70f,
                "n4" to 0.88f,
            ),
            semanticModalities = mapOf("n4" to SemanticModality.AUDIO),
        )
        assertTrue(hybridOrdered.suggested.isEmpty())
        assertEquals(listOf("n3", "n1", "n4", "n6"), hybridOrdered.regular.map { it.item })
        assertEquals(listOf(false, false, true, true), hybridOrdered.regular.map { it.isSemanticMatch })
        assertEquals(SemanticModality.AUDIO, hybridOrdered.regular[2].semanticModality)

        // Empty semantic scores passthrough preserves original order
        val emptyOrdered = orderAgendaPickerItems(
            allItems = items,
            lexicalMatches = items,
            query = "",
            keyOf = { it },
            semanticScores = emptyMap(),
        )
        assertTrue(emptyOrdered.suggested.isEmpty())
        assertEquals(items, emptyOrdered.regular.map { it.item })
    }

    @Test
    fun desktopRankerScoresPlainSealedHostFallbackAndEphemeralCandidatesWithCache() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val vault = ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite()), 1_000), db, scope)
        try {
            val unlockedEnc = ContainerEntity(name = "Coffre ouvert", isEncrypted = false)
            val unlockedId = db.containerDao().insertLast(unlockedEnc)
            val unlockedUuid = unlockedEnc.uuid
            assertTrue(vault.encrypt(unlockedId, "secret".toCharArray()) is Encryption.Encrypted)

            val lockedUuid = "locked-container-uuid"

            val sealedPayload = SemanticVectorCodec.encodeSealedPayload(
                SealedSemanticPayload(SemanticModality.TEXT, SEMANTIC_DEFAULT_DIMS, qVec(10, 11), snippet = null, lineNumber = 1)
            )
            val sealedItemKey = "sealed-note:$unlockedUuid:note-sealed:0"
            val sealedBytes = checkNotNull(
                vault.sealSemanticPiece(unlockedUuid, SemanticVectorCodec.semanticPieceUuid(sealedItemKey), sealedPayload)
            )

            db.semanticVectorDao().upsertAll(
                listOf(
                    SemanticVectorEntity("note:note-plain:0", SEMANTIC_OWNER_NOTE, "note-plain", null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", SEMANTIC_DEFAULT_DIMS, "h1", qVec(10), "snippet", 1, null, 1L, null),
                    SemanticVectorEntity("note:note-distant:0", SEMANTIC_OWNER_NOTE, "note-distant", null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", SEMANTIC_DEFAULT_DIMS, "h2", qVec(60), "other", 1, null, 1L, null),
                    SemanticVectorEntity(sealedItemKey, SEMANTIC_OWNER_SEALED_NOTE, "note-sealed", unlockedUuid, null, SEMANTIC_MODALITY_SEALED, SEMANTIC_MODEL_ID, "v1", SEMANTIC_DEFAULT_DIMS, "h3", null, null, null, sealedBytes, 1L, null),
                    SemanticVectorEntity("sealed-note:$lockedUuid:note-locked:0", SEMANTIC_OWNER_SEALED_NOTE, "note-locked", lockedUuid, null, SEMANTIC_MODALITY_SEALED, SEMANTIC_MODEL_ID, "v1", SEMANTIC_DEFAULT_DIMS, "h4", null, null, null, sealedBytes, 1L, null),
                    SemanticVectorEntity("file:img.png:0", SEMANTIC_OWNER_FILE, "img.png", null, "s1", "IMAGE", SEMANTIC_MODEL_ID, "v1", SEMANTIC_DEFAULT_DIMS, "h5", qVec(10), "photo", 1, null, 1L, null),
                    SemanticVectorEntity("file:memo.m4a:0", SEMANTIC_OWNER_FILE, "memo.m4a", null, "s1", "AUDIO", SEMANTIC_MODEL_ID, "v1", SEMANTIC_DEFAULT_DIMS, "h6", qVec(10), "audio", 1, null, 1L, null),
                )
            )

            var queryEmbedCalls = 0
            var docEmbedCalls = 0
            val ranker = DesktopAgendaSemanticRanker(
                vectorDao = db.semanticVectorDao(),
                extractRowPayload = { row ->
                    val rowContainerUuid = row.containerUuid
                    if (rowContainerUuid == null) {
                        val vec = row.vectorBytes ?: return@DesktopAgendaSemanticRanker null
                        val mod = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
                        ExtractedSemanticRow(vec, mod, row.snippet, row.lineNumber)
                    } else {
                        if (!vault.isOpen(rowContainerUuid)) return@DesktopAgendaSemanticRanker null
                        val sealed = row.sealedPayload ?: return@DesktopAgendaSemanticRanker null
                        val plain = vault.openSemanticPiece(
                            rowContainerUuid,
                            SemanticVectorCodec.semanticPieceUuid(row.itemKey),
                            sealed,
                        ) ?: return@DesktopAgendaSemanticRanker null
                        try {
                            val decoded = SemanticVectorCodec.decodeSealedPayload(plain) ?: return@DesktopAgendaSemanticRanker null
                            ExtractedSemanticRow(decoded.vectorBytes, decoded.modality, decoded.snippet, decoded.lineNumber)
                        } finally {
                            plain.fill(0)
                        }
                    }
                },
                embedQuery = { q ->
                    queryEmbedCalls++
                    when {
                        q.contains("plombier", ignoreCase = true) -> unitFloatVec(10)
                        else -> unitFloatVec(90)
                    }
                },
                embedDocument = { text ->
                    docEmbedCalls++
                    when {
                        text.contains("fuite", ignoreCase = true) || text.contains("robinet", ignoreCase = true) -> unitFloatVec(10)
                        else -> unitFloatVec(80)
                    }
                },
            )

            val scores = ranker.rank(
                modelVersion = "v1",
                query = "Appeler plombier",
                noteUuids = setOf("note-plain", "note-distant", "note-sealed", "note-locked"),
                attachmentStoredNames = setOf("img.png", "memo.m4a", "unindexed.pdf", "unrelated.pdf"),
                attachmentHostNoteUuids = mapOf(
                    "unindexed.pdf" to listOf("note-plain"),
                    "unrelated.pdf" to listOf("note-distant"),
                ),
                eventCandidates = listOf(
                    AgendaSemanticCandidate("cal:ev1", "Réparer fuite évier"),
                    AgendaSemanticCandidate("cal:ev2", "Cours de piano"),
                ),
                taskCandidates = listOf(
                    AgendaSemanticCandidate("t1", "Changer joint robinet"),
                    AgendaSemanticCandidate("t2", "Réserver vacances"),
                ),
                minScore = 0.60f,
            )

            // Notes: plain & unlocked sealed match; distant & locked sealed excluded
            assertTrue("note-plain" in scores.noteScores)
            assertTrue("note-sealed" in scores.noteScores)
            assertFalse("note-distant" in scores.noteScores)
            assertFalse("note-locked" in scores.noteScores)

            // Attachments: direct visual & audio match, plus unindexed.pdf via host-note fallback (* 0.92f)
            assertEquals(SemanticModality.IMAGE, scores.attachmentScores["img.png"]?.second)
            assertEquals(SemanticModality.AUDIO, scores.attachmentScores["memo.m4a"]?.second)
            val fallbackScore = scores.attachmentScores["unindexed.pdf"]?.first
            val hostScore = scores.noteScores["note-plain"]
            assertTrue(fallbackScore != null && hostScore != null)
            assertEquals(hostScore * 0.92f, fallbackScore, 0.01f)
            assertFalse("unrelated.pdf" in scores.attachmentScores)

            // Ephemeral events & tasks
            assertTrue("cal:ev1" in scores.eventScores)
            assertFalse("cal:ev2" in scores.eventScores)
            assertTrue("t1" in scores.taskScores)
            assertFalse("t2" in scores.taskScores)

            assertEquals(1, queryEmbedCalls)
            assertEquals(4, docEmbedCalls)

            // Second identical call hits caches (0 new embeddings)
            ranker.rank(
                modelVersion = "v1",
                query = "appeler plombier",
                eventCandidates = listOf(AgendaSemanticCandidate("cal:ev1", "Réparer fuite évier")),
                taskCandidates = listOf(AgendaSemanticCandidate("t1", "Changer joint robinet")),
            )
            assertEquals(1, queryEmbedCalls)
            assertEquals(4, docEmbedCalls)

            // Model version change invalidates caches
            ranker.rank(
                modelVersion = "v2",
                query = "appeler plombier",
                eventCandidates = listOf(AgendaSemanticCandidate("cal:ev1", "Réparer fuite évier")),
            )
            assertEquals(2, queryEmbedCalls)
            assertEquals(5, docEmbedCalls)

            // clear() invalidates caches
            ranker.clear()
            ranker.rank(
                modelVersion = "v2",
                query = "appeler plombier",
                taskCandidates = listOf(AgendaSemanticCandidate("t1", "Changer joint robinet")),
            )
            assertEquals(3, queryEmbedCalls)
            assertEquals(6, docEmbedCalls)
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun buildCrossTabSuggestionsMergesAllKindsByScoreAndRespectsValidityAndCap() {
        val scores = AgendaSemanticScores(
            noteScores = mapOf(
                "n1" to 0.85f,
                "n-invalid" to 0.99f,
            ),
            attachmentScores = mapOf(
                "a1.pdf" to (0.91f to SemanticModality.TEXT),
                "a-invalid.jpg" to (0.98f to SemanticModality.IMAGE),
            ),
            eventScores = mapOf(
                "cal:ev1" to 0.85f,
                "cal:ev2" to 0.78f,
                "cal:ev-invalid" to 0.97f,
            ),
            taskScores = mapOf(
                "t1" to 0.88f,
                "t-invalid" to 0.96f,
            ),
        )
        val result = buildCrossTabSuggestions(
            scores = scores,
            validNoteUuids = setOf("n1"),
            validAttachmentStoredNames = setOf("a1.pdf"),
            validEventKeys = setOf("cal:ev1", "cal:ev2"),
            validTaskUuids = setOf("t1"),
            maxItems = 3,
        )
        // Expected order: a1.pdf (0.91), t1 (0.88), n1 (0.85 beats ev1 0.85 by kind priority Note < Event)
        assertEquals(
            listOf(
                AgendaCrossTabSuggestion.Attachment("a1.pdf", SemanticModality.TEXT, 0.91f),
                AgendaCrossTabSuggestion.Task("t1", 0.88f),
                AgendaCrossTabSuggestion.Note("n1", 0.85f),
            ),
            result,
        )
        assertTrue(
            buildCrossTabSuggestions(
                scores = AgendaSemanticScores(),
                validNoteUuids = setOf("n1"),
                validAttachmentStoredNames = emptySet(),
                validEventKeys = emptySet(),
                validTaskUuids = emptySet(),
            ).isEmpty(),
        )
    }
}
