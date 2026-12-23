package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Containers on Drive, between two devices: a folder of « Noteelus » marked as a container with
// its colour, its folders and its own notes inside it
class ContainerSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)

    @AfterTest
    fun close() {
        a.close()
        b.close()
    }

    private fun containerFile(name: String) =
        drive.files.values.single { it.name == name && it.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER }

    private fun FakeDrive.noteFile(title: String) = noteFiles().single { it.name == noteFileName(title) }

    // What a sync of the device asked Drive to change (excluding the auto-updated INDEX.md)
    private suspend fun SyncDevice.changesOfASync(): List<String> {
        drive.requests.clear()
        synced()
        val indexId = drive.agentFile(DRIVE_KIND_AGENT_INDEX)?.id
        return drive.requests.filter { !it.startsWith("GET") && (indexId == null || !it.endsWith("/$indexId")) }
    }

    @Test
    fun aContainerItsFolderAndItsOwnNoteGoAcross() = runBlocking {
        val box = a.container("Box", ContainerColor.Blue)
        a.note(a.folder("Plans", box), "Plan", "in a folder")
        a.noteIn(box, "Loose", "directly in the box")
        a.synced()

        val root = assertNotNull(drive.root())
        val boxFile = containerFile("Box")
        assertEquals(listOf(root.id), boxFile.parents)
        assertEquals("Blue", boxFile.appProperties["color"])
        assertEquals(listOf(boxFile.id), drive.folderNamed("Plans").parents)
        assertEquals(listOf(drive.folderNamed("Plans").id), drive.noteFile("Plan").parents)
        assertEquals(listOf(boxFile.id), drive.noteFile("Loose").parents)

        b.synced()
        val onB = b.containers().single()
        assertEquals("Box" to ContainerColor.Blue, onB.name to onB.color)
        assertEquals(onB.id, b.folders().single().containerId)
        assertEquals(b.folders().single().id, b.note("Plan").folderId)
        assertEquals(null to onB.id, b.note("Loose").let { it.folderId to it.containerId })
        assertTrue(a.changesOfASync().isEmpty()) // nothing left to send either way
        assertTrue(b.changesOfASync().isEmpty())
    }

    @Test
    fun aFolderMovedInAndOutIsOneChangeAndItsNotesStayLive() = runBlocking {
        val plans = a.folder("Plans")
        a.note(plans, "One", "1")
        a.note(plans, "Two", "2")
        val box = a.container("Box")
        a.synced()
        b.synced()

        a.repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = box)
        val changes = a.changesOfASync()
        assertEquals(listOf("PATCH /drive/v3/files/${drive.folderNamed("Plans").id}"), changes)
        assertEquals(listOf(containerFile("Box").id), drive.folderNamed("Plans").parents)

        b.synced()
        assertEquals(b.containers().single().id, b.folders().single().containerId)
        assertEquals(2, b.liveNotes().size)
        assertTrue(b.repository.getTrashFlow().first().isEmpty())

        b.repository.pasteFolder(b.folders().single().id, isCut = true, copySuffix = "(copie)", containerId = null)
        assertEquals(1, b.changesOfASync().size)
        a.synced()
        assertNull(a.folders().single().containerId)
        assertEquals(listOf(drive.root()!!.id), drive.folderNamed("Plans").parents)
        assertEquals(2, a.liveNotes().size)
    }

    @Test
    fun aContainerMadeAndAFolderMovedIntoItGoInOneSync() = runBlocking {
        val plans = a.folder("Plans")
        a.note(plans, "One", "1")
        a.synced()
        b.synced()

        val box = a.container("Box")
        a.repository.pasteFolder(plans, isCut = true, copySuffix = "(copie)", containerId = box)
        val changes = a.changesOfASync()
        assertEquals(listOf("POST /drive/v3/files", "PATCH /drive/v3/files/${drive.folderNamed("Plans").id}"), changes)

        b.synced()
        assertEquals(b.containers().single().id, b.folders().single().containerId)
        assertEquals(1, b.liveNotes().size)
    }

    @Test
    fun aNoteMovedDirectlyIntoAContainerAndBackGoesAcross() = runBlocking {
        val plans = a.folder("Plans")
        val plan = a.note(plans, "Plan", "text")
        val box = a.container("Box")
        a.synced()
        b.synced()

        a.repository.pasteNote(plan, NotePlace.Container(box), isCut = true, copySuffix = "(copie)")
        assertEquals(1, a.changesOfASync().size)
        assertEquals(listOf(containerFile("Box").id), drive.noteFile("Plan").parents)
        b.synced()
        assertEquals(null to b.containers().single().id, b.note("Plan").let { it.folderId to it.containerId })

        val onB = b.note("Plan").id
        b.repository.pasteNote(onB, b.folders().single().id, isCut = true, copySuffix = "(copie)")
        b.synced()
        a.synced()
        assertEquals(plans to null, a.note("Plan").let { it.folderId to it.containerId })
        assertTrue(a.conflicts().isEmpty() && b.conflicts().isEmpty())
    }

    @Test
    fun aRenameAndAColourGoAcrossBothWays() = runBlocking {
        val box = a.container("Box")
        a.synced()
        b.synced()

        a.repository.renameContainer(box, "Projets")
        a.synced()
        b.synced()
        assertEquals("Projets", b.containers().single().name)

        b.repository.setContainerColor(b.containers().single().id, ContainerColor.Green)
        b.synced()
        a.synced()
        assertEquals("Projets" to ContainerColor.Green, a.containers().single().let { it.name to it.color })
        assertEquals("Green", containerFile("Projets").appProperties["color"])
    }

    @Test
    fun aDeletedContainerGoesToTheOtherCorbeilleAndARestoreThereBringsItBack() = runBlocking {
        val box = a.container("Box")
        a.note(a.folder("Plans", box), "Plan", "1")
        a.noteIn(box, "Loose", "2")
        a.synced()
        b.synced()

        a.repository.deleteContainer(box)
        a.synced()
        b.synced()
        assertNotNull(b.containers().single().deletedAt)
        assertEquals(setOf("Plan", "Loose"), b.repository.getTrashFlow().first().map { it.title }.toSet())

        b.repository.restoreNote(b.note("Plan").id)
        b.synced()
        a.synced()
        assertNull(a.containers().single().deletedAt)
        assertNull(a.folders().single().deletedAt)
        assertNull(a.note("Plan").deletedAt)
        assertTrue(a.note("Loose").deletedAt != null) // still in the Corbeille, as on B
    }

    @Test
    fun aContainerDeletedForGoodGoesFromDriveAndFromTheOtherDevice() = runBlocking {
        val box = a.container("Box")
        a.note(a.folder("Plans", box), "Plan", "1")
        a.noteIn(box, "Loose", "2")
        a.synced()
        b.synced()
        a.repository.deleteContainer(box)
        a.synced()
        b.synced()

        a.repository.emptyTrash()
        a.synced()
        assertTrue(drive.noteFiles().isEmpty())
        assertTrue(drive.isTrashed(containerFile("Box")))
        b.synced()
        assertTrue(b.notes().isEmpty())
        assertTrue(b.folders().isEmpty())
        assertTrue(b.containers().isEmpty())
        // Nothing comes back at the next syncs
        a.synced()
        b.synced()
        assertTrue(a.containers().isEmpty() && b.containers().isEmpty())
    }

    private suspend fun SyncDevice.notesShownIn(container: String): List<String> =
        repository.getNotesTreeFlow().first().containers.single { it.container.name == container }.notes.map { it.title }

    // A note put in a container the other device deleted meanwhile brings the container back on
    // both, holding that note: a live note under a deleted container would show nowhere
    @Test
    fun aNoteAddedToAContainerDeletedOnTheOtherDeviceBringsItBack() = runBlocking {
        val box = a.container("Box")
        a.noteIn(box, "Old", "1")
        a.synced()
        b.synced()

        a.repository.deleteContainer(box)
        a.synced()
        b.noteIn(b.containers().single().id, "New", "typed on B")
        b.synced()
        assertEquals(listOf("New"), b.notesShownIn("Box"))
        b.synced()
        a.synced()
        assertEquals(listOf("New"), a.notesShownIn("Box"))
        assertEquals("typed on B", a.note("New").content)
    }

    // Deleted for good on one device while the other, not synced yet, put a note in it: the
    // container is never deleted with that note, it goes back to Drive with it
    @Test
    fun aContainerDeletedForGoodKeepsTheNoteTheOtherDeviceJustPutInIt() = runBlocking {
        val box = a.container("Box")
        a.noteIn(box, "Old", "1")
        a.synced()
        b.synced()

        a.repository.deleteContainer(box)
        a.synced()
        a.repository.emptyTrash()
        a.synced()
        b.noteIn(b.containers().single().id, "New", "typed on B")
        b.synced()
        b.synced()
        a.synced()
        assertEquals(listOf("New"), b.notesShownIn("Box"))
        assertEquals(listOf("New"), a.notesShownIn("Box"))
        assertEquals("typed on B", a.note("New").content)
    }
}
