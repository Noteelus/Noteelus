package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A file of the note that Drive is bringing: the pane knows where it stands, asks for it when its
// note opens, and shows it once it is there
class AttachmentFromDrivePaneTest {

    private class BringingDrive : DriveSync {
        override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
        override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
        override fun start() {}
        override suspend fun syncNow() {}
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
        val asked = CopyOnWriteArrayList<Set<String>>()
        override fun fetchAttachments(names: Set<String>) {
            asked += names
        }
    }

    private val drive = BringingDrive()
    private val app = EditorTestApp(driveSync = drive)

    @AfterTest
    fun closeApp() = app.close()

    private suspend fun waitFor(what: String, condition: () -> Boolean) {
        withTimeoutOrNull(3_000) { while (!condition()) delay(10) }
        assertTrue(condition(), what)
    }

    private val attachment get() = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().singleOrNull()

    @Test
    fun aPictureOnItsWayIsAskedForAndShowsOnceItCame() = runBlocking {
        drive.attachments.value = mapOf("p.png" to AttachmentTransfer.Coming)
        val note = "![Le tram](p.png)"
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        waitFor("the pane shows it missing") { attachment?.uiState?.kind == NoteeAttachmentKind.Missing }
        assertEquals(drive.attachments, attachment!!.uiState.transfers)

        // Its note opened: the pane asks Drive for it, as Réessayer does
        attachment!!.uiState.onFetch!!(attachment!!.uiState.files.single())
        assertEquals(setOf("p.png"), drive.asked.last())

        // It came: the note is read again and shows the picture
        app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/p.png"] = byteArrayOf(1)
        drive.attachments.value = emptyMap()
        waitFor("the pane shows the picture") { attachment?.uiState?.kind == NoteeAttachmentKind.Gallery }
    }

    // Files coming and going read the note again while the owner types: nothing typed is lost
    @Test
    fun typingWhileFilesComeLosesNothing() = runBlocking {
        val note = "![Le tram](p.png)"
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        var text = note
        for (i in 0 until 30) {
            text += "$i"
            app.type(text)
            drive.attachments.value = if (i % 2 == 0) mapOf("p.png" to AttachmentTransfer.Coming, "q$i.png" to AttachmentTransfer.Failed) else emptyMap()
            delay(5)
        }
        app.waitForEditorText(text)
        app.waitForDatabaseText(notes[0].id, text)
    }
}
