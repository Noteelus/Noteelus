package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerBranch
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.search.DeepSearchAttachment
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchDocument
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.Encryption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimilarAndHybridSearchTest {

    private fun qVec(axis: Int, secondary: Int = axis): ByteArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { 0.01f }
        raw[axis] = 10f
        raw[secondary] += 3f
        return SemanticVectorCodec.quantizeInt8(SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS))
    }

    @Test
    fun similarNotesWorksWithPlainUnlockedSealedAndExcludesLockedAndKeychain() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val vault = ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite()), 1_000), db, scope)
        try {
            val encCont = ContainerEntity(name = "Coffre", isEncrypted = false)
            val encId = db.containerDao().insertLast(encCont)
            val encUuid = encCont.uuid
            assertTrue(vault.encrypt(encId, "secret".toCharArray()) is Encryption.Encrypted)

            val kcCont = ContainerEntity(name = "Trousseau", isEncrypted = true, isKeychain = true)
            val plainFolder = FolderEntity(name = "Inbox")
            val encFolder = FolderEntity(name = "Secrets", containerId = encId)

            val noteOpen = NoteEntity(id = 1L, folderId = 1L, title = "Architecture", content = "")
            val noteClosePlain = NoteEntity(id = 2L, folderId = 1L, title = "Design ONNX", content = "")
            val noteCloseSealed = NoteEntity(id = 3L, folderId = 2L, title = "Notes privées ONNX", content = "")
            val noteDistant = NoteEntity(id = 4L, folderId = 1L, title = "Recette crêpes", content = "")
            val noteLocked = NoteEntity(id = 5L, folderId = 99L, title = "Locked note", content = "")

            val sealedPayload = SemanticVectorCodec.encodeSealedPayload(
                SealedSemanticPayload(SemanticModality.TEXT, 256, qVec(1, 2), snippet = null, lineNumber = 1)
            )
            val sealedItemKey = "sealed-note:$encUuid:${noteCloseSealed.uuid}:0"
            val sealedBytes = checkNotNull(vault.sealSemanticPiece(encUuid, SemanticVectorCodec.semanticPieceUuid(sealedItemKey), sealedPayload))

            db.semanticVectorDao().upsertAll(
                listOf(
                    SemanticVectorEntity("note:${noteOpen.uuid}:0", SEMANTIC_OWNER_NOTE, noteOpen.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h1", qVec(1), "a", 1, null, 1L, null),
                    SemanticVectorEntity("note:${noteClosePlain.uuid}:0", SEMANTIC_OWNER_NOTE, noteClosePlain.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h2", qVec(1, 3), "b", 1, null, 1L, null),
                    SemanticVectorEntity(sealedItemKey, SEMANTIC_OWNER_SEALED_NOTE, noteCloseSealed.uuid, encUuid, null, SEMANTIC_MODALITY_SEALED, SEMANTIC_MODEL_ID, "v1", 256, "h3", null, null, null, sealedBytes, 1L, null),
                    SemanticVectorEntity("note:${noteDistant.uuid}:0", SEMANTIC_OWNER_NOTE, noteDistant.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h4", qVec(50), "c", 1, null, 1L, null),
                    SemanticVectorEntity("note:${noteLocked.uuid}:0", SEMANTIC_OWNER_NOTE, noteLocked.uuid, null, "s1", "TEXT", SEMANTIC_MODEL_ID, "v1", 256, "h5", qVec(1), "d", 1, null, 1L, null),
                )
            )

            val lockedCont = ContainerEntity(id = 99L, name = "Verrouillé", isEncrypted = true)
            val tree = SpacesTree(
                spaces = listOf(
                    SpaceBranch(
                        space = com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity(id = 1L, uuid = "s1", name = "Travail", accentColor = AccentColor.Blue),
                        tree = NotesTree(
                            folders = listOf(FolderBranch(plainFolder, listOf(noteOpen, noteClosePlain, noteDistant))),
                            containers = listOf(
                                ContainerBranch(encCont.copy(id = encId, isEncrypted = true), folders = listOf(FolderBranch(encFolder, listOf(noteCloseSealed))), notes = emptyList(), isLocked = false),
                                ContainerBranch(lockedCont, folders = emptyList(), notes = listOf(noteLocked), isLocked = true),
                                ContainerBranch(kcCont, folders = emptyList(), notes = emptyList(), isLocked = false),
                            ),
                        ),
                    )
                ),
                activeSpaceId = 1L,
            )

            val engine = SimilarNotesEngine(db.semanticVectorDao(), vault)
            val similar = engine.findSimilarNotes(noteOpen.uuid, tree)
            assertEquals(setOf(noteClosePlain.uuid, noteCloseSealed.uuid), similar.map { it.noteUuid }.toSet())
            assertEquals(2, similar.size)
            assertTrue(similar.all { it.similarity >= 0.50f })
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun hybridMergerPreservesLexicalAndAddsSemanticNotesAndVisualAttachments() {
        val doc1 = DeepSearchDocument(
            spaceId = 1L, spaceName = "Perso", isSharedWithMe = false, isActiveSpace = true, spaceAccentColor = AccentColor.Blue,
            noteId = 10L, title = "Courses", icon = null, pathLabel = "Inbox", isUnlockedEncrypted = false,
            content = "Acheter du pain et du lait",
            attachments = emptyList(),
        )
        val doc2 = DeepSearchDocument(
            spaceId = 1L, spaceName = "Perso", isSharedWithMe = false, isActiveSpace = true, spaceAccentColor = AccentColor.Blue,
            noteId = 20L, title = "Weekend montagne", icon = null, pathLabel = "Voyages", isUnlockedEncrypted = false,
            content = "Randonnée dans les Alpes avec bivouac",
            attachments = listOf(DeepSearchAttachment(storedName = "img-1.jpg", displayName = "photo.jpg", legend = null, lineNumber = 2, offsetInNote = 20, lengthInNote = 18)),
        )
        val corpus = DeepSearchCorpus(listOf(doc1, doc2), 0, 0)
        val uuidMap = mapOf(10L to "uuid-10", 20L to "uuid-20")
        val lexical = DeepSearchEngine.search(corpus, "pain", DeepSearchScope.ALL_SPACES)
        assertEquals(listOf(10L), lexical.matchingNoteIds.toList())

        val hits = listOf(
            SemanticSearchHit(SEMANTIC_OWNER_NOTE, "uuid-20", "note:uuid-20:0", SemanticModality.TEXT, 0.72f, "Randonnée dans les Alpes", 1),
            SemanticSearchHit(SEMANTIC_OWNER_FILE, "img-1.jpg", "file:img-1.jpg:0", SemanticModality.IMAGE, 0.65f, "Sommet enneigé", null),
            SemanticSearchHit(SEMANTIC_OWNER_NOTE, "uuid-noise", "note:uuid-noise:0", SemanticModality.TEXT, 0.55f, "Bruit hors-sujet", 1),
        )
        val merged = DeepSearchHybridMerger.merge(lexical, hits, corpus, uuidMap + (99L to "uuid-noise"), DeepSearchScope.ALL_SPACES)
        assertEquals(setOf(10L, 20L), merged.matchingNoteIds)
        val occs = merged.groups.single().occurrences
        assertEquals(10L, occs.first().noteId) // Lexical weight keeps top lexical match first
        assertTrue(occs.any { it.noteId == 20L && it.kind == DeepSearchResultKind.NOTE && it.isSemanticOnly })
        assertTrue(occs.any { it.noteId == 20L && it.kind == DeepSearchResultKind.FILE && it.isSemanticOnly && it.semanticModality == SemanticModality.IMAGE })
        assertTrue(occs.none { it.noteId == 99L })
    }
}
