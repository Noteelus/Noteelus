package com.melanoxy.noteelus.app.search

import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.HEAD_ONLY
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.spacesTreeOf
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchCorpusCache
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.GatedDeepSearchCorpusFlow
import com.melanoxy.noteelus.data.search.buildDeepSearchCorpus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class DeepSearchCorpusAndGatingTest {

    private val uuid1 = "11111111-1111-4111-8111-111111111111.jpg"
    private val uuid2 = "22222222-2222-4222-8222-222222222222.png"
    private val uuid3 = "33333333-3333-4333-8333-333333333333.pdf"
    private val uuid4 = "44444444-4444-4444-8444-444444444444.mp3"

    private fun singleNoteCorpus(
        content: String,
        fileNames: Map<String, String> = emptyMap(),
    ): DeepSearchCorpus {
        val space = SpaceEntity(id = 1, name = "Work")
        val folder = FolderEntity(id = 10, name = "Docs", spaceId = 1)
        val note = NoteEntity(
            id = 100,
            folderId = 10,
            title = "Attachments Edge Cases",
            content = content,
            updatedInstant = Instant.fromEpochMilliseconds(1_000L),
        )
        val tree = spacesTreeOf(
            spaces = listOf(space),
            containers = emptyList(),
            folders = listOf(folder),
            notes = listOf(note),
            activeSpaceId = 1L,
        )
        return buildDeepSearchCorpus(
            spacesTree = tree,
            fileNamesByStoredName = fileNames,
        )
    }

    @Test
    fun extractAttachmentsHandlesEmptyAndMarkdownEdgeCasesConsistentlyWithSearch() {
        // Empty note
        assertTrue(singleNoteCorpus("").documents.single().attachments.isEmpty())

        // Edge cases: inline backticks, escaped brackets, non-UUID embed, multiple embeds on one line,
        // fenced code block (```kotlin), ```map fence, ```board fence with bullets, CRLF endings.
        val content = listOf(
            "`![inline-code]($uuid1)`",
            "\\![escaped-bang]($uuid1)",
            "![not-a-uuid](plain.png)",
            "![first]($uuid1) ![second]($uuid2)",
            "![escaped \\[alt\\]]($uuid3)",
            "```kotlin",
            "![inside-code-fence]($uuid4)",
            "```",
            "```map",
            "  ![inside-map]($uuid1)",
            "```",
            "```board",
            "- ![inside-board]($uuid2)",
            "```",
        ).joinToString("\r\n")

        val corpus = singleNoteCorpus(
            content = content,
            fileNames = mapOf(
                uuid1 to "alpha-first.jpg",
                uuid2 to "beta-second.png",
                uuid3 to "gamma-third.pdf",
                uuid4 to "delta-fourth.mp3",
            ),
        )
        val attachments = corpus.documents.single().attachments
        // uuid1 appears first on line 4 ("![first](uuid1) ![second](uuid2)"), deduplicated across line 10;
        // line 1 inline code and line 2 escaped bang are NOT pure embed lines so noteeEmbedSpansOf returns null.
        val byStored = attachments.associateBy { it.storedName }
        assertEquals(setOf(uuid1, uuid2, uuid3, uuid4), byStored.keys)
        assertEquals(4, byStored.getValue(uuid1).lineNumber)
        assertEquals(4, byStored.getValue(uuid2).lineNumber)
        assertEquals(5, byStored.getValue(uuid3).lineNumber)
        assertEquals(7, byStored.getValue(uuid4).lineNumber)

        // Verify exact slice offsets in content
        for (att in attachments) {
            val slice = content.substring(att.offsetInNote, att.offsetInNote + att.lengthInNote)
            assertTrue(slice.startsWith("![") && slice.contains(att.storedName), "Unexpected slice: $slice")
        }

        // DeepSearchEngine.search resolves matching FILE results cleanly with preview lines
        val res = DeepSearchEngine.search(corpus, "gamma-third")
        val fileOcc = res.groups.flatMap { it.occurrences }.single { it.kind == DeepSearchResultKind.FILE }
        assertEquals(uuid3, fileOcc.fileStoredName)
        assertEquals(5, fileOcc.lineNumber)
    }

    @Test
    fun corpusCacheUpdatesOnActiveEditorSealedBodyDeletionAndSameMillisecondDbEdit() {
        val space = SpaceEntity(id = 1, name = "Work")
        val unlockedContainer = ContainerEntity(id = 20, name = "Vault", spaceId = 1, isEncrypted = true)
        val folder = FolderEntity(id = 10, name = "Docs", spaceId = 1)
        val t1 = Instant.fromEpochMilliseconds(5_000L)

        val plainNote = NoteEntity(
            id = 100,
            folderId = 10,
            title = "Plain",
            content = "initial plain text",
            updatedInstant = t1,
        )
        val sealedNote = NoteEntity(
            id = 101,
            folderId = null,
            containerId = 20,
            title = "Sealed",
            content = "",
            sealedHead = null,
            sealedBody = HEAD_ONLY,
            updatedInstant = t1,
        )
        val tree = spacesTreeOf(
            spaces = listOf(space),
            containers = listOf(unlockedContainer),
            folders = listOf(folder),
            notes = listOf(plainNote, sealedNote),
            openContainers = setOf(unlockedContainer.uuid),
            activeSpaceId = 1L,
        )

        val cache = DeepSearchCorpusCache()
        val c1 = cache.build(
            spacesTree = tree,
            fileNamesByStoredName = mapOf(uuid1 to "doc-one.jpg"),
            unlockedEncryptedBodies = mapOf(101L to "vault body\n![v]($uuid1)"),
            activeEditorNoteId = 100L,
            activeEditorText = "unsaved editor text",
        )
        assertEquals(2, c1.documents.size)
        assertTrue(DeepSearchEngine.search(c1, "unsaved").matchingNoteIds.contains(100L))
        assertTrue(DeepSearchEngine.search(c1, "doc-one").matchingNoteIds.contains(101L))

        // Switch active editor away and update unlocked encrypted body with same updatedInstant
        val c2 = cache.build(
            spacesTree = tree,
            fileNamesByStoredName = mapOf(uuid1 to "doc-one-renamed.jpg", uuid2 to "vault-two.png"),
            unlockedEncryptedBodies = mapOf(101L to "vault body\n![v2]($uuid2)"),
            activeEditorNoteId = null,
            activeEditorText = null,
        )
        assertTrue(DeepSearchEngine.search(c2, "initial").matchingNoteIds.contains(100L))
        assertTrue(DeepSearchEngine.search(c2, "vault-two").matchingNoteIds.contains(101L))
        assertFalse(DeepSearchEngine.search(c2, "doc-one-renamed").matchingNoteIds.contains(101L))

        // Same-millisecond DB content update on plain note (not active in editor):
        // updatedInstant stays t1, title stays "Plain", fileNames map stays identical, content adds uuid1.
        val updatedPlain = plainNote.copy(content = "updated plain\n![added]($uuid1)")
        val treeSameTs = spacesTreeOf(
            spaces = listOf(space),
            containers = listOf(unlockedContainer),
            folders = listOf(folder),
            notes = listOf(updatedPlain, sealedNote),
            openContainers = setOf(unlockedContainer.uuid),
            activeSpaceId = 1L,
        )
        val c3 = cache.build(
            spacesTree = treeSameTs,
            fileNamesByStoredName = mapOf(uuid1 to "doc-one-renamed.jpg", uuid2 to "vault-two.png"),
            unlockedEncryptedBodies = mapOf(101L to "vault body\n![v2]($uuid2)"),
        )
        val plainAttachmentHit = DeepSearchEngine.search(c3, "doc-one-renamed")
        assertTrue(
            plainAttachmentHit.matchingNoteIds.contains(100L),
            "Same-millisecond DB edit adding attachment must not be masked by stale cache",
        )

        // Trashing plain note evicts it from corpus & cache
        val treeDeleted = spacesTreeOf(
            spaces = listOf(space),
            containers = listOf(unlockedContainer),
            folders = listOf(folder),
            notes = listOf(sealedNote),
            openContainers = setOf(unlockedContainer.uuid),
            activeSpaceId = 1L,
        )
        val c4 = cache.build(
            spacesTree = treeDeleted,
            unlockedEncryptedBodies = mapOf(101L to "vault body\n![v2]($uuid2)"),
        )
        assertEquals(listOf(101L), c4.documents.map { it.noteId })
    }

    @Test
    fun gatedFlowHandlesConcurrentAcquireReleaseWithoutUnderflow() = runBlocking {
        val demand = MutableStateFlow(0)
        val delegate = MutableStateFlow(DeepSearchCorpus())
        val gated = GatedDeepSearchCorpusFlow(demand, delegate)

        // Extra releases never underflow below 0
        gated.release()
        gated.release()
        assertEquals(0, demand.value)

        // Simulate DesktopPureTopBar + ExplorerContent acquiring concurrently
        coroutineScope {
            repeat(8) {
                launch(Dispatchers.Default) {
                    gated.acquire()
                }
            }
        }
        assertEquals(8, demand.value)

        coroutineScope {
            repeat(5) {
                launch(Dispatchers.Default) {
                    gated.release()
                }
            }
        }
        assertEquals(3, demand.value)

        repeat(4) { gated.release() }
        assertEquals(0, demand.value)

        // Can still acquire cleanly after underflow-clamped releases
        gated.acquire()
        assertEquals(1, demand.value)
    }

    @Test
    fun sharedViewModelGatesCorpusWhenClosedAndReflectsEditsMadeWhileClosedOnOpen() = runBlocking {
        val app = EditorTestApp()
        try {
            val (folder, notes) = app.folder("Dossier", "Alpha" to "initial alpha token")
            val gated = app.sharedComponentViewModel.actionBarUiState.deepSearchCorpusStateFlow as? GatedDeepSearchCorpusFlow
            assertNotNull(gated, "Expected GatedDeepSearchCorpusFlow")

            // While search is closed, corpus stays empty
            app.settle()
            assertTrue(gated.value.documents.isEmpty(), "Corpus must stay empty while gated closed")

            // Edit, create, and delete notes while search is closed
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitUntil("first note open") { app.openNoteId == notes[0].id }
            app.type("edited while search closed")
            app.waitForDatabaseText(notes[0].id, "edited while search closed")

            val createdId = app.noteRepository.createNote(
                NotePlace.Folder(folder.id),
                "Bravo",
                "created_while_closed_token",
                kotlin.uuid.Uuid.random().toString(),
            )
            val toDeleteId = app.noteRepository.createNote(
                NotePlace.Folder(folder.id),
                "Charlie",
                "deleted_while_closed_token",
                kotlin.uuid.Uuid.random().toString(),
            )
            app.noteRepository.deleteNote(toDeleteId)

            // Still empty while closed
            assertTrue(gated.value.documents.isEmpty())

            // Acquire (simulating TopBar opening search) -> corpus includes all edits made while closed
            gated.acquire()
            app.waitUntil("corpus reflects edits made while closed") {
                val ids = gated.value.documents.map { it.noteId }.toSet()
                notes[0].id in ids && createdId in ids && toDeleteId !in ids &&
                    DeepSearchEngine.search(gated.value, "edited while search closed").matchingNoteIds.contains(notes[0].id) &&
                    DeepSearchEngine.search(gated.value, "created_while_closed_token").matchingNoteIds.contains(createdId)
            }

            // Second consumer acquires (e.g. ExplorerSearch), first releases -> corpus stays populated
            gated.acquire()
            gated.release()
            app.settle()
            assertFalse(gated.value.documents.isEmpty(), "Corpus must remain active while second consumer holds demand")

            // Second consumer releases -> corpus clears back to empty
            gated.release()
            app.waitUntil("corpus resets to empty after final release") {
                gated.value.documents.isEmpty()
            }
        } finally {
            app.close()
        }
    }
}
