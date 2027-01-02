package com.melanoxy.noteelus.feature.shell.localai

import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchDocument
import com.melanoxy.noteelus.data.search.DeepSearchOccurrence
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchResults
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.DeepSearchSpaceGroup
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchHit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AskNotesRagBuilderTest {

    @Test
    fun buildsDeduplicatedPassagesPrioritizingSemanticHitsAndTrackingSealedStatus() {
        val doc1 = DeepSearchDocument(
            spaceId = 1L,
            spaceName = "Work",
            isSharedWithMe = false,
            isActiveSpace = true,
            spaceAccentColor = null,
            noteId = 10L,
            title = "Q4 Architecture",
            icon = null,
            pathLabel = "Work / Architecture",
            content = "Line 1 intro\nLine 2 Qwen3 runs locally via ONNX Runtime.\nLine 3 EmbeddingGemma indexes notes.",
            isUnlockedEncrypted = false,
            attachments = emptyList(),
        )
        val doc2 = DeepSearchDocument(
            spaceId = 2L,
            spaceName = "Private",
            isSharedWithMe = false,
            isActiveSpace = false,
            spaceAccentColor = null,
            noteId = 20L,
            title = "Sealed Secret Plan",
            icon = null,
            pathLabel = "Private / Vault",
            content = "Confidential roadmap for local AI launch.",
            isUnlockedEncrypted = true,
            attachments = emptyList(),
        )
        val corpus = DeepSearchCorpus(documents = listOf(doc1, doc2))
        val uuids = mapOf(10L to "uuid-10", 20L to "uuid-20")

        val semanticHits = listOf(
            SemanticSearchHit(
                ownerKind = "note",
                ownerUuid = "uuid-20",
                itemKey = "chunk0",
                modality = SemanticModality.TEXT,
                score = 0.92f,
                snippet = "Confidential roadmap",
                lineNumber = 1,
            ),
            SemanticSearchHit(
                ownerKind = "note",
                ownerUuid = "uuid-10",
                itemKey = "chunk1",
                modality = SemanticModality.TEXT,
                score = 0.81f,
                snippet = "Qwen3 runs locally",
                lineNumber = 2,
            ),
        )
        val lexical = DeepSearchResults(
            query = "local AI",
            groups = listOf(
                DeepSearchSpaceGroup(
                    spaceId = 1L,
                    spaceName = "Work",
                    isSharedWithMe = false,
                    isActiveSpace = true,
                    spaceAccentColor = null,
                    occurrences = listOf(
                        DeepSearchOccurrence(
                            id = "occ-1",
                            spaceId = 1L,
                            spaceName = "Work",
                            isSharedWithMe = false,
                            isActiveSpace = true,
                            spaceAccentColor = null,
                            noteId = 10L,
                            noteTitle = "Q4 Architecture",
                            noteIcon = null,
                            pathLabel = "Work / Architecture",
                            isUnlockedEncrypted = false,
                            lineNumber = 2,
                            matchOffsetInNote = 13,
                            matchLengthInNote = 8,
                            snippet = "Qwen3 runs locally",
                            previewLines = emptyList(),
                            kind = DeepSearchResultKind.NOTE,
                        ),
                    ),
                ),
            ),
        )

        val (allPassages, allSealed) = buildRagPassagesForQuestion(
            corpus = corpus,
            scope = DeepSearchScope.ALL_SPACES,
            noteUuidByNoteId = uuids,
            semanticHits = semanticHits,
            lexicalResults = lexical,
            maxPassages = 5,
        )
        assertEquals(2, allPassages.size)
        assertEquals(20L, allPassages[0].noteId, "Highest semantic score passage must come first")
        assertEquals(10L, allPassages[1].noteId)
        assertEquals(1, allPassages[0].index)
        assertEquals(2, allPassages[1].index)
        assertTrue(allSealed, "Sealed flag must be true when any retrieved passage is from an encrypted container")

        // Active space scope must exclude doc2 and therefore NOT be sealed.
        val (activePassages, activeSealed) = buildRagPassagesForQuestion(
            corpus = corpus,
            scope = DeepSearchScope.ACTIVE_SPACE,
            noteUuidByNoteId = uuids,
            semanticHits = semanticHits,
            lexicalResults = lexical,
            maxPassages = 5,
        )
        assertEquals(1, activePassages.size)
        assertEquals(10L, activePassages[0].noteId)
        assertFalse(activeSealed)
    }

    @Test
    fun fallsBackToKeywordOverlapForNaturalLanguageQuestionsWithoutSemanticOrExactHits() {
        val doc1 = DeepSearchDocument(
            spaceId = 1L,
            spaceName = "Dev",
            isSharedWithMe = false,
            isActiveSpace = true,
            spaceAccentColor = null,
            noteId = 101L,
            title = "Database Migrations",
            icon = null,
            pathLabel = "Dev / DB",
            content = "Intro line\nThe database schema version is 15 with Room migrations.\nFooter",
            isUnlockedEncrypted = false,
            attachments = emptyList(),
        )
        val doc2 = DeepSearchDocument(
            spaceId = 1L,
            spaceName = "Dev",
            isSharedWithMe = false,
            isActiveSpace = true,
            spaceAccentColor = null,
            noteId = 102L,
            title = "Grocery List",
            icon = null,
            pathLabel = "Dev / Misc",
            content = "Milk, eggs, bread",
            isUnlockedEncrypted = false,
            attachments = emptyList(),
        )
        val (passages, sealed) = buildRagPassagesForQuestion(
            corpus = DeepSearchCorpus(documents = listOf(doc1, doc2)),
            scope = DeepSearchScope.ACTIVE_SPACE,
            noteUuidByNoteId = mapOf(101L to "u-101", 102L to "u-102"),
            semanticHits = emptyList(),
            lexicalResults = DeepSearchResults(query = "What is the database schema version?"),
            query = "What is the database schema version?",
        )
        assertEquals(1, passages.size)
        assertEquals(101L, passages[0].noteId)
        assertEquals(2, passages[0].lineNumber)
        assertFalse(sealed)
    }

    @Test
    fun returnsEmptyForEmptyCorpus() {
        val (passages, sealed) = buildRagPassagesForQuestion(
            corpus = DeepSearchCorpus(),
            scope = DeepSearchScope.ALL_SPACES,
            noteUuidByNoteId = emptyMap(),
            semanticHits = emptyList(),
            lexicalResults = DeepSearchResults(query = "hello"),
        )
        assertTrue(passages.isEmpty())
        assertFalse(sealed)
    }
}
