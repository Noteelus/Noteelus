package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.MoveDirection
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.database.model.favouritesOnly
import com.melanoxy.noteelus.core.database.model.matching
import com.melanoxy.noteelus.data.notes.services.zipEntriesOfContainer
import com.melanoxy.noteelus.ui.components.fileTree.matchesExplorerQuery
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.noteLinkChoicesOf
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

// Containers in the database: the calls the explorer makes on them, and what walks the tree
// (the tree's flow, its sorts, search and favourites, Coller, the Corbeille, the zip, the links)
class ContainerTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(
        database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope,
    )
    private val session = repository.noteEditorSession
    private val noteDao = database.noteDao()

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    private suspend fun container(name: String, color: ContainerColor = ContainerColor.Grey) = repository.createContainer(name, color)

    private suspend fun folder(name: String, containerId: Long? = null): Long =
        repository.createFolder(FolderEntity(name = name, containerId = containerId))

    private suspend fun note(place: NotePlace, title: String, isFavorite: Boolean = false, created: Long = 1_000): NoteEntity {
        val id = noteDao.insertLast(
            NoteEntity(
                folderId = (place as? NotePlace.Folder)?.folderId,
                containerId = (place as? NotePlace.Container)?.containerId,
                title = title,
                content = "text of $title",
                isFavorite = isFavorite,
                creationInstant = Instant.fromEpochMilliseconds(created),
            )
        )
        return noteDao.getNoteById(id).first()!!
    }

    private suspend fun inFolder(folderId: Long, title: String, isFavorite: Boolean = false) = note(NotePlace.Folder(folderId), title, isFavorite)

    private suspend fun inContainer(containerId: Long, title: String, isFavorite: Boolean = false) = note(NotePlace.Container(containerId), title, isFavorite)

    private suspend fun tree() = repository.getNotesTreeFlow().first()

    private suspend fun containerNames() = repository.getAllContainersFlow().first().map { it.name }

    private suspend fun rowCount(table: String): Long = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT COUNT(*) FROM $table") { it.step(); it.getLong(0) }
    }

    private suspend fun setSortMode(sortMode: SortMode) {
        val preferences = database.userPreferencesDao()
        if (preferences.readUserPreferences() == null) {
            preferences.upsert(UserPreferencesEntity(sortMode = sortMode))
        } else {
            preferences.update { it.copy(sortMode = sortMode) }
        }
    }

    // ---- THE CONTAINER ITSELF ----

    @Test
    fun aContainerIsCreatedLastRenamedRecolouredAndReordered() = runTest {
        val work = container("Work", ContainerColor.Blue)
        val home = container("Home")
        assertEquals(listOf("Work", "Home"), containerNames())
        assertEquals(ContainerColor.Grey, repository.getContainerById(home).first()!!.color)

        val before = repository.getContainerById(work).first()!!.updatedInstant
        repository.renameContainer(work, "Travail")
        repository.setContainerColor(work, ContainerColor.Gold)
        val renamed = repository.getContainerById(work).first()!!
        assertEquals("Travail" to ContainerColor.Gold, renamed.name to renamed.color)
        assertTrue(renamed.updatedInstant >= before) // Drive reads it as a change

        assertTrue(repository.moveContainer(home, MoveDirection.Up))
        assertEquals(listOf("Home", "Travail"), containerNames())
        assertFalse(repository.moveContainer(home, MoveDirection.Up)) // already at the top
    }

    @Test
    fun aMoveUnderNameFreezesTheContainersAsShownAndTurnsToManual() = runTest {
        setSortMode(SortMode.Name)
        container("Zeta")
        val alpha = container("Alpha")
        val mid = container("Mid")

        assertTrue(repository.moveContainer(alpha, MoveDirection.Down))
        assertEquals(listOf("Mid", "Alpha", "Zeta"), containerNames())
        assertEquals(SortMode.Manual, database.explorerOrderDao().sortMode())
        assertEquals(listOf(mid, alpha), tree().containers.take(2).map { it.container.id })
    }

    // ---- LEVELS ----

    @Test
    fun foldersAndNotesHaveTheirOwnOrderInEachLevel() = runTest {
        val box = container("Box")
        val rootFolder = folder("Root")
        val first = folder("First", box)
        val second = folder("Second", box)
        inContainer(box, "Loose 1")
        inContainer(box, "Loose 2")
        inFolder(first, "In first")

        // Each level counts from 0: the folder of the root is first at its own level
        assertEquals(0, repository.getFolderById(rootFolder).first()!!.position)
        assertEquals(listOf(0, 1), listOf(first, second).map { repository.getFolderById(it).first()!!.position })
        assertEquals(listOf(0, 1), repository.getNotesDirectlyInContainerFlow(box).first().map { it.position })

        // Monter swaps within its level only: the first folder of a container stays first
        assertFalse(repository.moveFolder(first, MoveDirection.Up))
        assertTrue(repository.moveFolder(second, MoveDirection.Up))
        assertEquals(listOf("Second", "First"), tree().containers.single().folders.map { it.folder.name })
        val loose = repository.getNotesDirectlyInContainerFlow(box).first()
        assertTrue(repository.moveNote(loose[1].id, MoveDirection.Up))
        assertEquals(listOf("Loose 2", "Loose 1"), tree().containers.single().notes.map { it.title })
        assertEquals(listOf("Root"), tree().folders.map { it.folder.name })
    }

    @Test
    fun theTreeShowsContainersFirstThenTheRootAndSortsEachLevel() = runTest {
        val b = container("B box")
        val a = container("A box")
        folder("Z root")
        val inB = folder("Y in B", b)
        note(NotePlace.Container(b), "Old", created = 1_000)
        note(NotePlace.Container(b), "New", created = 9_000)
        inFolder(inB, "Inside")
        folder("X in A", a)

        val manual = tree()
        assertEquals(listOf("B box", "A box"), manual.containers.map { it.container.name })
        assertEquals(listOf("Y in B"), manual.containers[0].folders.map { it.folder.name })
        assertEquals(listOf("Old", "New"), manual.containers[0].notes.map { it.title })
        assertEquals(listOf("Z root"), manual.folders.map { it.folder.name })
        assertEquals(listOf("Inside", "Old", "New"), manual.allNotes.map { it.title })

        setSortMode(SortMode.Name)
        assertEquals(listOf("A box", "B box"), tree().containers.map { it.container.name })
        assertEquals(listOf("New", "Old"), tree().containers[1].notes.map { it.title })
        setSortMode(SortMode.Date)
        assertEquals(listOf("A box", "B box"), tree().containers.map { it.container.name }) // newest first
        assertEquals(listOf("New", "Old"), tree().containers[1].notes.map { it.title })
    }

    @Test
    fun theSearchKeepsAFoundNoteUnderItsContainerAndFolder() = runTest {
        val box = container("Projets")
        val plans = folder("Plans", box)
        inFolder(plans, "Été 2027")
        inFolder(plans, "Budget")
        inContainer(box, "Idées d'été")
        inContainer(box, "Courses")
        inFolder(folder("Maison"), "Jardin")
        val other = container("Archives")
        inContainer(other, "Vieux")

        val found = tree().matching("ete", ::matchesExplorerQuery)
        assertEquals(listOf("Projets"), found.containers.map { it.container.name })
        assertEquals(listOf("Été 2027"), found.containers.single().folders.single().notes.map { it.title })
        assertEquals(listOf("Idées d'été"), found.containers.single().notes.map { it.title })
        assertTrue(found.folders.isEmpty())

        // A container's name keeps all it holds, a folder's name all its notes
        assertEquals(1, tree().matching("archi", ::matchesExplorerQuery).containers.single().notes.size)
        assertEquals(2, tree().matching("plans", ::matchesExplorerQuery).containers.single().folders.single().notes.size)
        assertEquals(tree(), tree().matching("", ::matchesExplorerQuery))
    }

    @Test
    fun theFavouritesKeepTheirContainerAndAreInTheFavouritesFlow() = runTest {
        val box = container("Box")
        val inBox = folder("In box", box)
        val starred = inFolder(inBox, "Starred", isFavorite = true)
        inFolder(inBox, "Plain")
        val loose = inContainer(box, "Loose", isFavorite = true)
        val atRoot = inFolder(folder("Root"), "Root star", isFavorite = true)
        inContainer(container("Empty of stars"), "Plain too")

        val favourites = tree().favouritesOnly()
        assertEquals(listOf("Box"), favourites.containers.map { it.container.name })
        assertEquals(listOf(starred.id, loose.id, atRoot.id), favourites.allNotes.map { it.id })
        // In the explorer's order: the container's folders, its own notes, then the root
        assertEquals(listOf(starred.id, loose.id, atRoot.id), repository.getFavoriteNotesFlow().first().map { it.id })

        repository.deleteContainer(box)
        assertEquals(listOf(atRoot.id), repository.getFavoriteNotesFlow().first().map { it.id })
    }

    // ---- COLLER ----

    @Test
    fun aFolderMovesIntoAContainerToAnotherOneAndOutWithItsNotes() = runTest {
        val first = container("First")
        val second = container("Second")
        val plans = folder("Plans")
        val note = inFolder(plans, "Plan")
        session.openNote(note.id)

        assertEquals(PasteOutcome.Pasted, repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = first))
        assertEquals(first, repository.getFolderById(plans).first()!!.containerId)
        assertEquals(PasteOutcome.AlreadyThere, repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = first))
        assertEquals(PasteOutcome.Pasted, repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = second))
        assertEquals(listOf("Plans"), tree().containers[1].folders.map { it.folder.name })
        assertEquals(PasteOutcome.Pasted, repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = null))
        assertEquals(listOf("Plans"), tree().folders.map { it.folder.name })

        // The note never moved: it still names its folder, and stays open there
        assertEquals(note, noteDao.getNoteById(note.id).first())
        assertEquals(plans, session.editorStateFlow.value.folderId)

        repository.deleteContainer(second)
        assertEquals(PasteOutcome.TargetGone, repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = second))
    }

    @Test
    fun aNoteMovesDirectlyIntoAContainerToAnotherOneAndBackIntoAFolder() = runTest {
        val first = container("First")
        val second = container("Second")
        val plans = folder("Plans")
        val note = inFolder(plans, "Plan")
        session.openNote(note.id)

        assertEquals(PasteOutcome.Pasted, repository.pasteNote(note.id, NotePlace.Container(first), isCut = true, copySuffix = "(copie)"))
        val moved = noteDao.getNoteById(note.id).first()!!
        assertEquals(null to first, moved.folderId to moved.containerId)
        assertEquals(NotePlace.Container(first), session.editorStateFlow.value.place) // Nouvelle note goes there now
        assertEquals(PasteOutcome.AlreadyThere, repository.pasteNote(note.id, NotePlace.Container(first), isCut = true, copySuffix = "(copie)"))

        assertEquals(PasteOutcome.Pasted, repository.pasteNote(note.id, NotePlace.Container(second), isCut = true, copySuffix = "(copie)"))
        assertEquals(listOf("Plan"), tree().containers[1].notes.map { it.title })
        assertEquals(PasteOutcome.Pasted, repository.pasteNote(note.id, plans, isCut = true, copySuffix = "(copie)"))
        val back = noteDao.getNoteById(note.id).first()!!
        assertEquals(plans to null, back.folderId to back.containerId)
        assertEquals(note.uuid, back.uuid)

        assertEquals(PasteOutcome.Pasted, repository.pasteNote(note.id, NotePlace.Container(second), isCut = false, copySuffix = "(copie)"))
        assertEquals(listOf("Plan (copie)"), repository.getNotesDirectlyInContainerFlow(second).first().map { it.title })
    }

    @Test
    fun aCopiedContainerHoldsCopiesOfItsFoldersAndNotes() = runTest {
        val box = container("Box", ContainerColor.Violet)
        val plans = folder("Plans", box)
        val ideas = folder("Ideas", box)
        val plan = inFolder(plans, "Plan", isFavorite = true)
        inFolder(ideas, "Idea")
        inContainer(box, "Loose")
        assertTrue(repository.moveFolder(ideas, MoveDirection.Up))
        val gone = inContainer(box, "Gone")
        repository.deleteNote(gone.id)

        assertEquals(PasteOutcome.Pasted, repository.pasteContainer(box, isCut = false, copySuffix = "(copie)"))
        assertEquals(PasteOutcome.AlreadyThere, repository.pasteContainer(box, isCut = true, copySuffix = "(copie)"))

        val copy = tree().containers.last()
        assertEquals("Box (copie)" to ContainerColor.Violet, copy.container.name to copy.container.color)
        assertNotEquals(box, copy.container.id)
        assertEquals(listOf("Ideas", "Plans"), copy.folders.map { it.folder.name })
        assertEquals(listOf("Plan"), copy.folders[1].notes.map { it.title })
        assertEquals(listOf("Loose"), copy.notes.map { it.title }) // not the one in the Corbeille
        val copiedPlan = copy.folders[1].notes.single()
        assertNotEquals(plan.uuid, copiedPlan.uuid)
        assertFalse(copiedPlan.isFavorite)

        // A folder copied into a container
        assertEquals(PasteOutcome.Pasted, repository.pasteFolder(plans, isCut = false, copySuffix = "(copie)", containerId = copy.container.id))
        assertEquals(listOf("Ideas", "Plans", "Plans (copie)"), tree().containers.last().folders.map { it.folder.name })
    }

    // ---- NEW AND IMPORT ----

    @Test
    fun aNewNoteAndAnImportGoDirectlyIntoAContainer() = runTest {
        val box = container("Box")
        session.selectContainer(box)
        assertEquals(NotePlace.Container(box), session.editorStateFlow.value.place)

        val created = repository.createNewNote(NotePlace.Container(box))
        assertEquals(listOf(created), repository.getNotesDirectlyInContainerFlow(box).first().map { it.id })
        assertTrue(repository.importNotes(NotePlace.Container(box), listOf("Imported" to "hello")))
        assertEquals(listOf("Note 1", "Imported"), repository.getNotesDirectlyInContainerFlow(box).first().map { it.title })

        repository.deleteContainer(box)
        assertFalse(repository.importNotes(NotePlace.Container(box), listOf("Late" to "")))
    }

    // ---- CORBEILLE ----

    @Test
    fun aDeletedContainerSendsItsNotesToTheCorbeilleAndARestoreMakesItAgain() = runTest {
        val box = container("Box")
        val plans = folder("Plans", box)
        val plan = inFolder(plans, "Plan")
        val other = inFolder(plans, "Other")
        val loose = inContainer(box, "Loose")
        val kept = inFolder(folder("Elsewhere"), "Kept")
        session.openNote(plan.id)
        assertEquals(3, repository.getContainerNoteCountFlow(box).first())

        repository.deleteContainer(box)
        assertNull(session.editorStateFlow.value.noteId) // the open note went with it
        assertTrue(repository.getAllContainersFlow().first().isEmpty())
        assertNull(repository.getFolderById(plans).first())
        assertEquals(listOf("Elsewhere"), tree().folders.map { it.folder.name })
        val trash = repository.getTrashFlow().first()
        assertEquals(setOf(plan.id, other.id, loose.id), trash.map { it.noteId }.toSet())
        assertEquals("Box / Plans", trash.single { it.noteId == plan.id }.cameFrom)
        assertEquals("Box", trash.single { it.noteId == loose.id }.cameFrom)
        assertEquals(kept, noteDao.getNoteById(kept.id).first())

        // The note goes back into its folder, both made again; the folder's other note stays
        assertTrue(repository.restoreNote(plan.id))
        assertEquals(listOf("Box"), containerNames())
        assertEquals(listOf("Plan"), tree().containers.single().folders.single().notes.map { it.title })
        assertTrue(tree().containers.single().notes.isEmpty())
        assertTrue(repository.restoreNote(loose.id))
        assertEquals(listOf("Loose"), tree().containers.single().notes.map { it.title })
        assertEquals(listOf(other.id), repository.getTrashFlow().first().map { it.noteId })
    }

    // Otherwise the session would keep a note of the Corbeille open, and every key typed into it
    // would be refused by the save
    @Test
    fun deletingAContainerClosesTheNoteOpenDirectlyInIt() = runTest {
        val box = container("Box")
        val loose = inContainer(box, "Loose")
        session.openNote(loose.id)
        assertEquals(NotePlace.Container(box), session.editorStateFlow.value.place)

        repository.deleteContainer(box)
        assertNull(session.editorStateFlow.value.noteId)
        assertNull(session.editorStateFlow.value.place)
        assertEquals(listOf(loose.id), repository.getTrashFlow().first().map { it.noteId })
    }

    // A deleted container that still holds a folder, as a sync can leave one until it repairs it,
    // stays: the foreign key would take the folder and its notes with it
    @Test
    fun emptyingTheCorbeilleNeverTakesAContainerThatStillHoldsAFolder() = runTest {
        val box = container("Box")
        val plan = inFolder(folder("Plans", box), "Plan")
        database.folderDao().softDeleteContainerRow(box, 1_000)

        repository.emptyTrash()
        repository.emptyTrashDeletedBefore(Instant.fromEpochMilliseconds(Long.MAX_VALUE / 2))
        assertEquals(1, rowCount("container"))
        assertEquals(plan, noteDao.getNoteById(plan.id).first())
    }

    @Test
    fun emptyingTheCorbeilleDeletesAContainerLeftWithNothing() = runTest {
        val gone = container("Gone")
        inFolder(folder("Plans", gone), "Plan")
        inContainer(gone, "Loose")
        val back = container("Back")
        val restored = inContainer(back, "Restored")
        repository.deleteContainer(gone)
        repository.deleteContainer(back)
        repository.restoreNote(restored.id)

        repository.emptyTrash()
        assertEquals(1, rowCount("container"))
        assertEquals(0, rowCount("folder"))
        assertEquals(listOf("Back"), containerNames())
        assertNotNull(noteDao.getNoteById(restored.id).first())
    }

    // ---- ZIP, LINKS ----

    @Test
    fun theZipOfEverythingAndTheDownloadOfAContainerKeepTheTree() = runTest {
        val box = container("Box")
        val plans = folder("Plans", box)
        inFolder(plans, "Plan")
        inContainer(box, "Loose")
        folder("Empty", box)
        inFolder(folder("Box"), "Twin") // a folder of the root named as the container

        val paths = repository.exportAllEntries("Sans titre").map { it.path }
        assertEquals(listOf("Box/Plans/Plan.md", "Box/Empty/", "Box/Loose.md", "Box (2)/Twin.md"), paths)

        val branch = tree().containers.single()
        assertEquals(listOf("Box/Plans/Plan.md", "Box/Empty/", "Box/Loose.md"), zipEntriesOfContainer("Box", branch, "Sans titre").map { it.path })
    }

    @Test
    fun aLinkedNoteMovedIntoAContainerIsStillFoundByItsUuid() = runTest {
        val box = container("Box")
        val linked = inFolder(folder("Plans"), "Budget")
        val links = repository.getNotesByUuidsFlow(listOf(linked.uuid))

        repository.pasteNote(linked.id, NotePlace.Container(box), isCut = true, copySuffix = "(copie)")
        assertEquals(listOf(box), links.first().map { it.containerId })
        repository.deleteContainer(box)
        assertEquals(listOf(linked.id), links.first().map { it.id }) // read from the Corbeille too
    }

    @Test
    fun theLinkPickerListsEveryNoteWithWhereItIs() = runTest {
        val box = container("Box")
        val inPlans = inFolder(folder("Plans", box), "Plan")
        val loose = inContainer(box, "Loose")
        val root = inFolder(folder("Root"), "At root")

        val choices = noteLinkChoicesOf(tree(), openNoteId = root.id)
        assertEquals(listOf(inPlans.id to "Box / Plans", loose.id to "Box"), choices.map { it.noteId to it.folder })
    }
}
