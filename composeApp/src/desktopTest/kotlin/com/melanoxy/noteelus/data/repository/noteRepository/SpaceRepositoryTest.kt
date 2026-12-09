package com.melanoxy.noteelus.data.repository.noteRepository

import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.data.local.domain.model.favouritesOnly
import com.melanoxy.noteelus.data.local.domain.model.matching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpaceRepositoryTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(
        folderDao = database.folderDao(),
        noteDao = database.noteDao(),
        explorerOrderDao = database.explorerOrderDao(),
        trashDao = database.trashDao(),
        containerDao = database.containerDao(),
        applicationScope = applicationScope,
        spaceDao = database.spaceDao(),
    )
    private val session = repository.noteEditorSession

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    @Test
    fun ensureDefaultAndScopeCreationPerActiveSpace() = runTest {
        val personal = repository.ensureDefaultSpace("Personnel")
        assertEquals(DEFAULT_SPACE_UUID, personal.uuid)
        assertEquals(personal.id, repository.activeSpaceIdFlow.value)

        val f1 = repository.createFolder(FolderEntity(name = "Perso Folder"))
        val c1 = repository.createContainer("Perso Box", ContainerColor.Blue)
        val n1 = repository.createNote(NotePlace.Folder(f1), "Note 1", "body 1", "u1")

        val workId = repository.createSpace("Travail", AccentColor.Blue, "pro@atelier.fr")
        repository.selectSpace(workId)
        assertEquals(workId, repository.activeSpaceIdFlow.value)

        val f2 = repository.createFolder(FolderEntity(name = "Work Folder"))
        val n2 = repository.createNote(NotePlace.Folder(f2), "Spec Note", "spec body", "u2", isFavorite = true)

        // Active tree shows only Travail's items
        val activeTree = repository.getNotesTreeFlow().first()
        assertEquals(listOf("Work Folder"), activeTree.folders.map { it.folder.name })
        assertTrue(activeTree.containers.isEmpty())

        // SpacesTree holds both Spaces independently and supports cross-Space search/favourites
        val spacesTree = repository.getSpacesTreeFlow().first()
        assertEquals(listOf("Personnel", "Travail"), spacesTree.spaces.map { it.space.name })
        assertEquals(listOf("Perso Box"), spacesTree.spaces[0].tree.containers.map { it.container.name })
        assertEquals(listOf("Perso Folder"), spacesTree.spaces[0].tree.folders.map { it.folder.name })
        assertEquals(listOf(n1), spacesTree.spaces[0].tree.allNotes().map { it.id })
        assertEquals(listOf(n2), spacesTree.spaces[1].tree.allNotes().map { it.id })

        val favBranches = spacesTree.favouritesOnly().nonEmptyBranches()
        assertEquals(listOf(workId), favBranches.map { it.space.id })
        assertEquals(listOf(c1), spacesTree.spaces[0].tree.containers.map { it.container.id })

        val searchMatches = spacesTree.matching("Spec") { text, q -> text.contains(q, ignoreCase = true) }.nonEmptyBranches()
        assertEquals(listOf(workId), searchMatches.map { it.space.id })
    }

    @Test
    fun perSpaceNavigationHistoryAndLastOpenNoteAreIsolated() = runTest {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        val f1 = repository.createFolder(FolderEntity(name = "F1"))
        val a = repository.createNote(NotePlace.Folder(f1), "A", "text A", "ua")
        val b = repository.createNote(NotePlace.Folder(f1), "B", "text B", "ub")

        val s2 = repository.createSpace("Travail", AccentColor.Violet)
        repository.selectSpace(s2)
        val f2 = repository.createFolder(FolderEntity(name = "F2"))
        val x = repository.createNote(NotePlace.Folder(f2), "X", "text X", "ux")
        val y = repository.createNote(NotePlace.Folder(f2), "Y", "text Y", "uy")

        // Navigate inside Space 1: A -> B
        repository.selectSpace(s1)
        session.openNote(a)
        session.openNote(b)
        assertEquals(b, session.editorStateFlow.value.noteId)
        assertTrue(session.historyStateFlow.value.canGoBack)

        // Navigate inside Space 2: X -> Y -> Back -> X (Forward = Y)
        repository.selectSpace(s2)
        assertNull(session.editorStateFlow.value.noteId) // Space 2 had no open note yet
        session.openNote(x)
        session.openNote(y)
        assertTrue(session.navigateBack())
        assertEquals(x, session.editorStateFlow.value.noteId)
        assertTrue(session.historyStateFlow.value.canGoForward)

        // Switch back to Space 1 -> restores B with Back = A, Forward = false
        repository.selectSpace(s1)
        assertEquals(b, session.editorStateFlow.value.noteId)
        assertTrue(session.historyStateFlow.value.canGoBack)
        assertFalse(session.historyStateFlow.value.canGoForward)
        assertTrue(session.navigateBack())
        assertEquals(a, session.editorStateFlow.value.noteId)

        // Switch back to Space 2 -> restores X with Forward = Y
        repository.selectSpace(s2)
        assertEquals(x, session.editorStateFlow.value.noteId)
        assertTrue(session.historyStateFlow.value.canGoForward)
        assertTrue(session.navigateForward())
        assertEquals(y, session.editorStateFlow.value.noteId)
    }

    @Test
    fun crossSpaceMoveCopyReorderDeleteAndTrashRestore() = runTest {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        val f1 = repository.createFolder(FolderEntity(name = "PersoNotes"))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Alpha", "content", "u-alpha")
        val c1 = repository.createContainer("Projects", ContainerColor.Green)
        val cf1 = repository.createFolder(FolderEntity(name = "Inside", containerId = c1))
        val cn1 = repository.createNote(NotePlace.Folder(cf1), "Nested", "nested content", "u-nested")

        val s2 = repository.createSpace("Projets", AccentColor.Coral)
        val s3 = repository.createSpace("Archives", AccentColor.Gold)

        // Reorder Spaces: [s3, s1, s2]
        repository.reorderSpaces(listOf(s3, s1, s2))
        assertEquals(listOf(s3, s1, s2), repository.spacesFlow.first().map { it.id })

        // Copy Container c1 from s1 to s2 -> preserves name & copies folder + note
        assertEquals(PasteOutcome.Pasted, repository.copyContainerToSpace(c1, s2))
        // Move root folder f1 from s1 to s3
        assertEquals(PasteOutcome.Pasted, repository.moveFolderToSpace(f1, s3))
        // Move container c1 from s1 to s2
        assertEquals(PasteOutcome.Pasted, repository.moveContainerToSpace(c1, s2))

        val spacesTree = repository.getSpacesTreeFlow().first()
        val s3Branch = spacesTree.spaces.single { it.space.id == s3 }
        val s2Branch = spacesTree.spaces.single { it.space.id == s2 }
        assertEquals(listOf(n1), s3Branch.tree.allNotes().map { it.id })
        // s2 now has copied container + moved c1 with cn1
        assertEquals(2, s2Branch.tree.containers.size)
        assertTrue(s2Branch.tree.allNotes().any { it.id == cn1 })

        // Move a single note n1 from s3 to s2 -> lands in plain folder in s2
        assertEquals(PasteOutcome.Pasted, repository.moveNoteToSpace(n1, s2))
        val updatedS2 = repository.getSpacesTreeFlow().first().spaces.single { it.space.id == s2 }
        assertTrue(updatedS2.tree.allNotes().any { it.id == n1 })

        // Cannot delete last Space, CAN delete s2 -> moves to neighbor & puts s2 notes in Trash with spaceName
        repository.selectSpace(s2)
        assertTrue(repository.deleteSpace(s2))
        assertEquals(2, repository.spacesFlow.first().size)
        val trashed = repository.getTrashFlow().first()
        assertTrue(trashed.any { it.noteId == n1 && it.spaceName == "Projets" })

        // Restoring n1 brings Space 2 back live automatically
        assertTrue(repository.restoreNote(n1))
        assertEquals(3, repository.spacesFlow.first().size)

        // Deleting remaining two down to 1 refuses deleting the last live Space
        assertTrue(repository.deleteSpace(s3))
        assertTrue(repository.deleteSpace(s2))
        assertFalse(repository.deleteSpace(s1))
        assertEquals(listOf(s1), repository.spacesFlow.first().map { it.id })
    }

    @Test
    fun initialActiveSpaceIdSeedsImmediatelyBeforeEnsureDefaultSpace() = runTest {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        val f1 = repository.createFolder(FolderEntity(name = "Perso"))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Perso Note", "body", "u-p")
        val s2 = repository.createSpace("Work", AccentColor.Blue)
        repository.selectSpace(s2)
        val f2 = repository.createFolder(FolderEntity(name = "WorkFolder"))
        val n2 = repository.createNote(NotePlace.Folder(f2), "Work Note", "body", "u-w")

        // Simulate a fresh launch seeded synchronously from DeviceSettings with Space 2 active
        val relaunched = NoteRepositoryImp(
            folderDao = database.folderDao(),
            noteDao = database.noteDao(),
            explorerOrderDao = database.explorerOrderDao(),
            trashDao = database.trashDao(),
            containerDao = database.containerDao(),
            applicationScope = applicationScope,
            spaceDao = database.spaceDao(),
            initialActiveSpaceId = s2,
        )
        assertEquals(s2, relaunched.activeSpaceIdFlow.value)
        assertEquals(s2, relaunched.activeSpaceFlow.first()?.id)
        assertEquals(s2, relaunched.getSpacesTreeFlow().first().activeSpaceId)
        assertEquals(listOf("WorkFolder"), relaunched.getNotesTreeFlow().first().folders.map { it.folder.name })
        assertEquals(s1, relaunched.spaceOfNote(n1))
        assertEquals(s2, relaunched.spaceOfNote(n2))

        val chosen = relaunched.ensureDefaultSpace("Personnel", preferredSpaceId = relaunched.activeSpaceIdFlow.value)
        assertEquals(s2, chosen.id)
    }

    @Test
    fun movingContainerBetweenSpacesClearsFolderSpaceIdAndProtectsAgainstCascadeDelete() = runTest {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        val s2 = repository.createSpace("Travail")
        val c1 = repository.createContainer("Projet", ContainerColor.Blue)
        val f1 = repository.createFolder(FolderEntity(name = "Docs", containerId = c1))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Spec", "important", "u-spec")

        assertEquals(PasteOutcome.Pasted, repository.moveContainerToSpace(c1, s2))
        val movedFolder = repository.getFolderById(f1).first()
        assertNull(movedFolder?.spaceId, "Folder inside a container must have NULL spaceId")

        // Permanently delete Space 1; folder & note in Space 2 must survive intact.
        database.spaceDao().hardDeleteSpaceData(s1)
        assertEquals("Spec", repository.getNoteById(n1).first()?.title)
        assertEquals(s2, repository.spaceOfNote(n1))
    }

    @Test
    fun movingFolderOutOfContainerToRootPreservesTargetSpaceId() = runTest {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        val s2 = repository.createSpace("Travail")
        val c1 = repository.createContainer("Box", ContainerColor.Coral)
        val f1 = repository.createFolder(FolderEntity(name = "Nested", containerId = c1))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Memo", "body", "u-memo")

        assertEquals(PasteOutcome.Pasted, repository.pasteFolder(f1, isCut = true, copySuffix = "(copie)", containerId = null, targetSpaceId = s1))
        assertEquals(s1, repository.getFolderById(f1).first()?.spaceId)

        assertEquals(PasteOutcome.Pasted, repository.moveFolderToSpace(f1, s2))
        assertEquals(s2, repository.getFolderById(f1).first()?.spaceId)
        assertEquals(s2, repository.spaceOfNote(n1))
    }
}
