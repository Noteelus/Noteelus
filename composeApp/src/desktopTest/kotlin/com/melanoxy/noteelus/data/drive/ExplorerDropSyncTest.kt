package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.model.ExplorerNeighbour
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A drag of the explorer tells Drive what Couper and Coller tell it: a new place is one change, a
// new order alone none, since the order stays on the device
class ExplorerDropSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)

    @AfterTest
    fun close() {
        a.close()
        b.close()
    }

    private suspend fun SyncDevice.changesOfASync(): List<String> {
        drive.requests.clear()
        synced()
        return drive.requests.filter { !it.startsWith("GET") }
    }

    @Test
    fun aNoteDroppedBetweenTheNotesOfAnotherFolderIsOneChange() = runBlocking {
        val plans = a.folder("Plans")
        val plan = a.note(plans, "Plan", "text")
        val ideas = a.folder("Ideas")
        val first = a.note(ideas, "First", "1")
        a.note(ideas, "Second", "2")
        a.synced()
        b.synced()

        val outcome = a.repository.pasteNote(plan, NotePlace.Folder(ideas), isCut = true, copySuffix = "(copie)", beside = ExplorerNeighbour(first, isAfter = true))
        assertEquals(PasteOutcome.Pasted, outcome)
        assertEquals(1, a.changesOfASync().size)
        b.synced()
        assertEquals(b.folders().single { it.name == "Ideas" }.id, b.note("Plan").folderId)
    }

    @Test
    fun aFolderDroppedBetweenTheFoldersOfAContainerIsOneChange() = runBlocking {
        val loose = a.folder("Loose")
        val box = a.container("Box")
        val inside = a.folder("Inside", box)
        a.synced()
        b.synced()

        a.repository.pasteFolder(loose, isCut = true, copySuffix = "(copie)", containerId = box, beside = ExplorerNeighbour(inside, isAfter = false))
        assertEquals(1, a.changesOfASync().size)
        b.synced()
        assertEquals(b.containers().single().id, b.folders().single { it.name == "Loose" }.containerId)
    }

    @Test
    fun aReorderInItsOwnFolderOrAmongTheContainersSendsNothing() = runBlocking {
        val plans = a.folder("Plans")
        val one = a.note(plans, "One", "1")
        val two = a.note(plans, "Two", "2")
        val boxOne = a.container("Box one")
        val boxTwo = a.container("Box two")
        val left = a.folder("Left", boxOne)
        val right = a.folder("Right", boxOne)
        a.synced()
        val noteDate = a.repository.getNoteById(one).first()!!.updatedInstant
        val folderDate = a.repository.getFolderById(left).first()!!.updatedInstant

        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(one, NotePlace.Folder(plans), isCut = true, copySuffix = "(copie)", beside = ExplorerNeighbour(two, isAfter = true)))
        assertEquals(PasteOutcome.Pasted, a.repository.pasteFolder(left, isCut = true, copySuffix = "(copie)", containerId = boxOne, beside = ExplorerNeighbour(right, isAfter = true)))
        assertEquals(PasteOutcome.Pasted, a.repository.pasteContainer(boxTwo, isCut = true, copySuffix = "(copie)", beside = ExplorerNeighbour(boxOne, isAfter = false)))
        assertTrue(a.changesOfASync().isEmpty())
        // A new order alone is no edit: the dates the explorer shows and sorts by stay
        assertEquals(noteDate, a.repository.getNoteById(one).first()!!.updatedInstant)
        assertEquals(folderDate, a.repository.getFolderById(left).first()!!.updatedInstant)
    }
}
