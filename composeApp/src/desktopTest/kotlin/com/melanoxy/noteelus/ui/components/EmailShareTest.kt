package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.services.EmailComposeResult
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.utils.getString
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
}
