package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.EmailComposeResult
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.common.getString
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.snackbar_email_no_client
import noteelus.composeapp.generated.resources.snackbar_note_empty
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmailShareTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scene = TestScene {
        NoteSnapshotHost(
            snapshotter = app.noteSnapshotter,
            itemsOf = app.compositionViewModel::lightItemsOf,
            exportItemsOf = app.compositionViewModel::exportItemsOf,
        )
    }
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setup() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun tearDown() {
        scene.close()
        app.close()
        Locale.setDefault(realLocale)
    }

    private suspend fun openNote(title: String, content: String) {
        val (folder, notes) = app.folder("Dossier", title to content)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(content)
    }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    @Test
    fun emailDialogOpensWithNoteTitleAndAttachmentsAndPersistsPreferences() = runBlocking {
        app.fileStorageManager.saveFileNamed("att-one.txt", "hello world".encodeToByteArray())
        openNote("Note importante", "Contenu de test\n![Annexe](att-one.txt)")

        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailCurrentNote) }
        app.waitUntil("email dialog opens") { app.sharedComponentViewModel.emailNoteDialogStateFlow.value != null }
        val state = app.sharedComponentViewModel.emailNoteDialogStateFlow.value!!
        assertEquals("Note importante", state.subject)
        assertTrue(state.includeBody)
        assertTrue(state.includePdf)
        assertEquals(1, state.attachments.size)
        assertEquals("Annexe.txt", state.attachments[0].displayName)
        assertTrue(state.attachments[0].isSelected)
        assertTrue(state.attachments[0].isSelectable)

        app.ui {
            app.sharedComponentViewModel.updateEmailSubject("Objet personnalisé")
            app.sharedComponentViewModel.setEmailIncludePdf(false)
            app.sharedComponentViewModel.confirmEmailNote()
        }
        app.waitUntil("email draft is composed") { app.emailComposer.composed.isNotEmpty() }
        app.waitUntil("email dialog closes") { app.sharedComponentViewModel.emailNoteDialogStateFlow.value == null }

        val draft = app.emailComposer.composed.single()
        assertEquals("Objet personnalisé", draft.subject)
        assertNotNull(draft.plainBody)
        assertTrue(draft.plainBody.contains("Contenu de test"))
        assertNotNull(draft.htmlBody)
        assertEquals(1, draft.attachments.size)
        assertEquals("Annexe.txt", draft.attachments[0].fileName)
        assertEquals("hello world", draft.attachments[0].bytes.decodeToString())

        // Re-opening remembers includePdf = false
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailCurrentNote) }
        app.waitUntil("email dialog re-opens") { app.sharedComponentViewModel.emailNoteDialogStateFlow.value != null }
        assertFalse(app.sharedComponentViewModel.emailNoteDialogStateFlow.value!!.includePdf)
    }

    @Test
    fun emailDialogEmptyNoteShowsSnackbarAndDoesNotOpen() = runBlocking {
        openNote("Vide", "")
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailCurrentNote) }
        val expected = getString(Res.string.snackbar_note_empty)
        app.waitUntil("empty note snackbar") { snackbars().contains(expected) }
        assertNull(app.sharedComponentViewModel.emailNoteDialogStateFlow.value)
    }

    @Test
    fun emailDialogNoClientShowsSnackbar() = runBlocking {
        openNote("Sans mail", "Texte")
        app.emailComposer.nextResult = EmailComposeResult.NoEmailClient
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailCurrentNote) }
        app.waitUntil("email dialog opens") { app.sharedComponentViewModel.emailNoteDialogStateFlow.value != null }
        app.ui {
            app.sharedComponentViewModel.setEmailIncludePdf(false)
            app.sharedComponentViewModel.confirmEmailNote()
        }
        val expected = getString(Res.string.snackbar_email_no_client)
        app.waitUntil("no email client snackbar") { snackbars().contains(expected) }
        assertNull(app.sharedComponentViewModel.emailNoteDialogStateFlow.value)
    }

    @Test
    fun emailFromExportSendsGeneratedPdf() = runBlocking {
        openNote("Export PDF Mail", "Bonjour depuis Noteelus")
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ExportCurrentNoteAsPdf) }
        app.waitUntil("export preview ready") {
            val s = app.sharedComponentViewModel.exportPreviewStateFlow.value
            s != null && !s.isRendering && s.raster != null
        }

        app.ui { app.sharedComponentViewModel.emailNoteFromExport() }
        app.waitUntil("email draft from export composed") { app.emailComposer.composed.isNotEmpty() }
        app.waitUntil("export dialog closes") { app.sharedComponentViewModel.exportPreviewStateFlow.value == null }

        val draft = app.emailComposer.composed.single()
        assertEquals("Export PDF Mail", draft.subject)
        assertEquals(1, draft.attachments.size)
        assertEquals("application/pdf", draft.attachments[0].mimeType)
        assertTrue(draft.attachments[0].fileName.endsWith(".pdf"))
        assertTrue(draft.attachments[0].bytes.decodeToString(0, 4) == "%PDF")
    }

    @Test
    fun emailExplorerNoteOpensDialogEvenWhenNotCurrentlyOpen() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Autre note" to "Contenu d'une autre note")
        val targetNote = notes.single()
        val (_, openNotes) = app.folder("Ouvert", "Active" to "Note ouverte")
        app.ui { app.clickNote(folder, openNotes.single()) }
        app.waitForEditorText("Note ouverte")

        val noteElement = NoteElement(id = targetNote.id, name = targetNote.title, folderEntity = folder, noteEntity = targetNote)
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailExplorerElement(noteElement)) }
        app.waitUntil("email dialog opens for unselected note") { app.sharedComponentViewModel.emailNoteDialogStateFlow.value != null }

        val state = app.sharedComponentViewModel.emailNoteDialogStateFlow.value!!
        assertEquals(targetNote.id, state.noteId)
        assertEquals("Autre note", state.subject)
        assertEquals("Contenu d'une autre note", state.open.textFieldValue.text)
    }

    @Test
    fun emailExplorerFolderSendsZipAttachment() = runBlocking {
        val (folder, _) = app.folder("Voyage", "J1" to "Départ", "J2" to "Arrivée")
        val folderElement = FolderElement(id = folder.id, name = folder.name, children = emptyList(), folderEntity = folder)

        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailExplorerElement(folderElement)) }
        app.waitUntil("folder zip email composed") { app.emailComposer.composed.isNotEmpty() }

        val draft = app.emailComposer.composed.single()
        assertEquals("Voyage", draft.subject)
        assertEquals(1, draft.attachments.size)
        assertEquals("application/zip", draft.attachments[0].mimeType)
        assertTrue(draft.attachments[0].fileName.endsWith(".zip"))
        assertTrue(draft.attachments[0].bytes.isNotEmpty())
    }

    @Test
    fun emailExplorerContainerSendsZipAttachment() = runBlocking {
        val containerId = app.noteRepository.createContainer("Administratif")
        app.noteRepository.createNote(
            place = NotePlace.Container(containerId),
            title = "Impôts",
            content = "Déclaration 2026",
            uuid = "note-admin-1",
        )
        val container = ContainerEntity(id = containerId, name = "Administratif")
        val containerElement = ContainerElement(id = container.id, name = container.name, children = emptyList(), containerEntity = container)

        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.EmailExplorerElement(containerElement)) }
        app.waitUntil("container zip email composed") { app.emailComposer.composed.isNotEmpty() }

        val draft = app.emailComposer.composed.single()
        assertEquals("Administratif", draft.subject)
        assertEquals(1, draft.attachments.size)
        assertEquals("application/zip", draft.attachments[0].mimeType)
        assertTrue(draft.attachments[0].fileName.endsWith(".zip"))
        assertTrue(draft.attachments[0].bytes.isNotEmpty())
    }

    @Test
    fun emailFromExportWithoutClientDuringTheRenderingRendersThePreviewAgain() = runBlocking {
        openNote("Export PDF Mail", "Bonjour depuis Noteelus")
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ExportCurrentNoteAsPdf) }
        app.waitUntil("export preview ready") {
            val s = app.sharedComponentViewModel.exportPreviewStateFlow.value
            s != null && !s.isRendering && s.raster != null
        }
        app.emailComposer.nextResult = EmailComposeResult.NoEmailClient

        app.ui {
            app.sharedComponentViewModel.updateNoteExportOptions { it.copy(textScale = it.textScale + 0.1f) }
            app.sharedComponentViewModel.emailNoteFromExport()
        }
        val expected = getString(Res.string.snackbar_email_no_client)
        app.waitUntil("no email client snackbar") { snackbars().contains(expected) }

        app.waitUntil("the preview is drawn again") {
            val s = app.sharedComponentViewModel.exportPreviewStateFlow.value
            s != null && !s.isRendering && !s.isExporting && !s.previewFailed
        }
    }
}
