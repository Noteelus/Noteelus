package com.melanoxy.noteelus.app.flows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_new_note
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MobileNewNoteDialogTest {

    private val app = EditorTestApp()
    private val mobileStore = ViewModelStore()
    private val mobileViewModel = ViewModelProvider.create(
        mobileStore,
        viewModelFactory {
            initializer { SharedComponentViewModel(isDesktop = false) }
        },
    )[SharedComponentViewModel::class]

    @AfterTest
    fun tearDown() {
        mobileStore.clear()
        app.close()
    }

    private fun dialogScene(activeDialog: MutableStateFlow<NoteeDialogBoxStateItem?>): TestScene =
        TestScene(width = 400, height = 720) {
            NoteeTheme {
                val scope = rememberCoroutineScope()
                Box(Modifier.fillMaxSize()) {
                    val item by activeDialog.collectAsState()
                    item?.let { dialog ->
                        NoteeDialogBox(
                            topCenterImageVector = dialog.topCenterImageVector,
                            dialogTitleResourceId = dialog.dialogTitleResourceId,
                            dialogTextResourceId = dialog.dialogTextResourceId,
                            dialogTextArgument = dialog.dialogTextArgument,
                            dismissTextResourceId = dialog.dismissTextResourceId,
                            onDismissRequest = {
                                activeDialog.value = null
                                scope.launch { dialog.onDismissRequest() }
                            },
                            confirmTextResourceId = dialog.confirmTextResourceId,
                            onConfirmation = {
                                activeDialog.value = null
                                scope.launch { dialog.onConfirmation() }
                            },
                            additionalButtonTextResourceId = dialog.additionalButtonTextResourceId,
                            onAdditionalButtonClicked = {
                                scope.launch { dialog.onAdditionalButtonClicked() }
                            },
                            additionalContent = dialog.additionalContent,
                            dialogTitleArgument = dialog.dialogTitleArgument,
                            isConfirmDestructive = dialog.isConfirmDestructive,
                        )
                    }
                }
            }
        }

    @Test
    fun mobileCreateNewNoteOpensDialogAndCreatesWithChosenTitle() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "One" to "one")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("one")
        app.noteeManager.dialogs.clear()

        val activeDialog = MutableStateFlow<NoteeDialogBoxStateItem?>(null)
        dialogScene(activeDialog).use { scene ->
            app.ui { mobileViewModel.onActionClick(ActionBarAction.CreateNewNote) }
            app.waitUntil("new note dialog is triggered on mobile") { app.noteeManager.dialogs.isNotEmpty() }
            assertEquals(1, app.liveNotes().size, "Note must not be created before confirming the dialog")
            val dialog = app.noteeManager.dialogs.last()
            assertEquals(Res.string.action_item_new_note, dialog.dialogTitleResourceId)

            activeDialog.value = dialog
            app.waitUntil("note name field auto-focuses") { scene.focusedFieldText != null }
            scene.typeText("Courses")
            app.waitUntil("typed title reaches field") { scene.focusedFieldText == "Courses" }
            scene.pressKey(Key.Enter)

            app.waitUntil("new note created with chosen title") {
                app.liveNotes().any { it.title == "Courses" }
            }
            val created = app.liveNotes().single { it.title == "Courses" }
            assertEquals(created.id, app.openNoteId)
            assertEquals(folder.id, created.folderId)
        }
    }

    @Test
    fun mobileCreateNewNoteBlankFallsBackToDefaultTitle() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "One" to "one")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("one")
        app.noteeManager.dialogs.clear()

        app.ui { mobileViewModel.onActionClick(ActionBarAction.CreateNewNote) }
        app.waitUntil("new note dialog is triggered") { app.noteeManager.dialogs.isNotEmpty() }
        assertEquals(1, app.liveNotes().size)

        app.confirmDialog()
        app.waitUntil("blank confirmation creates default-titled note") {
            app.liveNotes().any { it.title == "Note 2" }
        }
        val created = app.liveNotes().single { it.title == "Note 2" }
        assertEquals(created.id, app.openNoteId)
    }

    @Test
    fun mobileCreateNewNoteDismissDoesNotCreateNote() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "One" to "one")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("one")
        app.noteeManager.dialogs.clear()

        app.ui { mobileViewModel.onActionClick(ActionBarAction.CreateNewNote) }
        app.waitUntil("new note dialog is triggered") { app.noteeManager.dialogs.isNotEmpty() }
        app.noteeManager.dialogs.last().onDismissRequest()

        assertEquals(1, app.liveNotes().size)
        assertEquals(notes[0].id, app.openNoteId)
    }

    @Test
    fun mobileCreateNewNoteInOpensDialogForTargetPlace() = runBlocking {
        val (folderA, notesA) = app.folder("A", "One" to "one")
        val (folderB, _) = app.folder("B")
        app.ui { app.clickNote(folderA, notesA[0]) }
        app.waitForEditorText("one")
        app.noteeManager.dialogs.clear()

        val activeDialog = MutableStateFlow<NoteeDialogBoxStateItem?>(null)
        dialogScene(activeDialog).use { scene ->
            app.ui { mobileViewModel.onActionClick(ActionBarAction.CreateNewNoteIn(NotePlace.Folder(folderB.id))) }
            app.waitUntil("new note dialog is triggered for target place") { app.noteeManager.dialogs.isNotEmpty() }
            assertTrue(app.noteRepository.getNotesAssociatedWithAFolderFlow(folderB.id).first().isEmpty())

            val dialog = app.noteeManager.dialogs.last()
            assertEquals(Res.string.action_item_new_note, dialog.dialogTitleResourceId)
            activeDialog.value = dialog
            app.waitUntil("note name field auto-focuses") { scene.focusedFieldText != null }
            scene.typeText("Idées")
            app.waitUntil("typed title reaches field") { scene.focusedFieldText == "Idées" }
            scene.pressKey(Key.Enter)

            app.waitUntil("new note created in target folder B") {
                app.noteRepository.getNotesAssociatedWithAFolderFlow(folderB.id).first().any { it.title == "Idées" }
            }
            val created = app.noteRepository.getNotesAssociatedWithAFolderFlow(folderB.id).first().single { it.title == "Idées" }
            assertNotNull(created)
            assertEquals(created.id, app.openNoteId)
        }
    }
}
