package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_text_delete_folder
import noteelus.composeapp.generated.resources.dialog_box_text_delete_note
import noteelus.composeapp.generated.resources.snackbar_no_item_selected_in_explorer
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// One test per loss of the "Pertes de données" table in docs/AUDIT-2026-11.md, through the real
// ViewModels. Loss 2 needs a real text field, it is in NoteTextFieldTest.
class NoteDataLossTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    @Test
    fun loss1_aKeystrokeDuringANoteLoadStaysInTheNoteItWasTypedIn() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "body of ONE", "Two" to "body of TWO")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("body of ONE")
        app.waitForTabs(2)
        val fieldOfNoteOne = app.composedEditorField()

        // In one task: the key event is handled before the second note has loaded
        app.ui {
            app.clickTab(1)
            fieldOfNoteOne("body of ONEx")
        }

        app.waitForEditorText("body of TWO")
        app.settle()
        assertEquals("body of TWO", app.databaseText(notes[1].id))
        app.waitForDatabaseText(notes[0].id, "body of ONEx")
    }

    @Test
    fun loss3_clickingTheOpenFolderAgainKeepsAutosaveWorking() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text of the note")
        app.ui { app.clickFolder(folder) }
        app.waitForEditorText("text of the note")

        app.ui { app.clickFolder(folder) }
        app.settle()

        assertEquals("text of the note", app.editorText)
        assertEquals(notes[0].id, app.openNoteId)
        app.type("typed after the second click")
        app.waitForDatabaseText(notes[0].id, "typed after the second click")
    }

    @Test
    fun loss4_textTypedAfterDeletingTheOpenFolderIsKept() = runBlocking {
        val (folder, _) = app.folder("Deleted", "First" to "first text", "Second" to "second text")
        app.ui { app.clickFolder(folder) }
        app.waitForEditorText("first text")

        app.ui { app.clickTrashAndConfirm() }
        app.waitForEditorText("")
        app.settle()

        app.type("typed after the delete")
        app.waitUntil("the text is in a live note") {
            app.liveNotes().any { it.content == "typed after the delete" }
        }
    }

    @Test
    fun loss4_deletingTheOpenFolderClosesItsNote() = runBlocking {
        val (folder, _) = app.folder("Deleted", "First" to "first text", "Second" to "second text")
        app.ui { app.clickFolder(folder) }
        app.waitForEditorText("first text")

        app.ui { app.clickTrashAndConfirm() }
        app.waitForEditorText("")
        app.settle()

        assertNull(app.openNoteId)
        assertNull(app.selectedFolderId)
    }

    @Test
    fun loss5_replaceAllReachesTheDatabase() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo bar foo", "Two" to "second")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo bar foo")
        app.waitForTabs(2)

        app.ui {
            app.search("foo")
            app.replaceBy("QQ")
            app.clickReplaceAll()
        }

        app.waitForDatabaseText(notes[0].id, "QQ bar QQ")
        app.ui { app.clickTab(1) }
        app.waitForEditorText("second")
        app.ui { app.clickTab(0) }
        app.waitForEditorText("QQ bar QQ")
    }

    @Test
    fun loss5_replaceReachesTheDatabase() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo bar foo", "Two" to "second")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo bar foo")
        app.waitForTabs(2)

        app.ui {
            app.search("foo")
            app.replaceBy("QQ")
            app.clickReplace()
        }

        app.waitForDatabaseText(notes[0].id, "QQ bar foo")
        app.ui { app.clickTab(1) }
        app.waitForEditorText("second")
        app.ui { app.clickTab(0) }
        app.waitForEditorText("QQ bar foo")
    }

    @Test
    fun loss6_aVariableEditedInTheRenderedPaneReachesTheDatabase() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "@var-edit-str{\"Age\";age=\"42\"}")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }

        app.ui { app.openVariable!!.uiState.onValueChange("43") }

        app.waitForDatabaseText(notes[0].id, "@var-edit-str{\"Age\";age=\"43\"}")
    }

    @Test
    fun loss6_aVariableEditFromANoteNoLongerOpenIsDropped() = runBlocking {
        val tag = "@var-edit-str{\"Age\";age=\"42\"}"
        val (folder, notes) = app.folder("Folder", "One" to tag, "Two" to "second note, a bit longer")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }
        val variableOfNoteOne = app.openVariable!!
        app.waitForTabs(2)
        app.ui { app.clickTab(1) }
        app.waitForEditorText("second note, a bit longer")

        app.ui { variableOfNoteOne.uiState.onValueChange("43") }
        app.settle()

        assertEquals("second note, a bit longer", app.editorText)
        assertEquals("second note, a bit longer", app.databaseText(notes[1].id))
        assertEquals(tag, app.databaseText(notes[0].id))
    }

    @Test
    fun loss7_textTypedWithNothingOpenBecomesANoteInANewFolder() = runBlocking {
        app.type("draft")

        app.waitUntil("the draft is in a live note") { app.liveNotes().isNotEmpty() }
        val note = app.liveNotes().single()
        assertEquals("draft", note.content)
        assertEquals("Notee 1", note.title)
        assertEquals(listOf("Notes"), app.liveFolders().map { it.name })
        assertEquals(note.id, app.openNoteId)
        assertEquals(note.folderId, app.selectedFolderId)
        assertEquals("draft", app.editorText)
    }

    @Test
    fun loss7_textTypedInAnEmptyFolderBecomesANoteOfThatFolder() = runBlocking {
        val (folder, _) = app.folder("Empty")
        app.ui { app.clickFolder(folder) }
        app.settle()

        app.type("first words")

        app.waitUntil("the draft is in a live note") { app.liveNotes().isNotEmpty() }
        val note = assertNotNull(app.liveNotes().singleOrNull())
        assertEquals("first words", note.content)
        assertEquals(folder.id, note.folderId)
        assertEquals(note.id, app.openNoteId)
    }

    @Test
    fun loss9_trashAsksFirstAndNamesWhatItDeletes() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Doomed" to "text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("text")

        app.ui { app.clickTrash() }
        app.settle()

        assertEquals(listOf("Doomed"), app.liveNotes().map { it.title })
        val dialog = app.noteeManager.dialogs.single()
        assertEquals(Res.string.dialog_box_text_delete_note, dialog.dialogTextResourceId)
        assertContains(getString(dialog.dialogTextResourceId!!, dialog.dialogTextArgument!!), "Doomed")

        app.ui { app.confirmDialog() }
        app.waitUntil("the note is gone") { app.liveNotes().isEmpty() }
    }

    @Test
    fun loss9_trashOnAFolderSaysItsNotesGoWithIt() = runBlocking {
        val (folder, notes) = app.folder("Doomed", "Note" to "text")
        app.ui { app.clickFolder(folder) }
        app.waitForEditorText("text")

        app.ui { app.clickTrash() }
        app.settle()

        assertEquals(listOf(notes[0].id), app.liveNotes().map { it.id })
        val dialog = app.noteeManager.dialogs.single()
        assertEquals(Res.string.dialog_box_text_delete_folder, dialog.dialogTextResourceId)
        assertContains(getString(dialog.dialogTextResourceId!!, dialog.dialogTextArgument!!), "Doomed")

        app.ui { app.confirmDialog() }
        app.waitUntil("the folder is gone") { app.liveFolders().isEmpty() }
    }

    @Test
    fun loss9_cancellingKeepsTheElementAndItsSelection() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Kept" to "text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("text")

        app.ui { app.clickTrash() } // the cancel button only closes the dialog
        app.settle()
        app.ui { app.clickTrash() }
        app.settle()

        assertEquals(listOf("Kept"), app.liveNotes().map { it.title })
        assertEquals(listOf("Kept", "Kept"), app.noteeManager.dialogs.map { it.dialogTextArgument })
    }

    @Test
    fun loss9_theDialogDeletesWhatItNamedEvenIfTheSelectionMoved() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Named" to "one", "Other" to "two")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("one")
        app.ui { app.clickTrash() }

        app.ui { app.clickNote(folder, notes[1]) }
        app.waitForEditorText("two")
        app.ui { app.confirmDialog() }

        app.waitUntil("the named note is gone") { app.liveNotes().map { it.title } == listOf("Other") }
        assertEquals(notes[1].id, app.openNoteId)
    }

    @Test
    fun loss9_trashWithNothingSelectedAsksNothing() = runBlocking {
        app.folder("Folder", "Note" to "text")

        app.ui { app.clickTrash() }
        app.settle()

        assertEquals(emptyList(), app.noteeManager.dialogs)
        assertEquals(
            listOf<NativeText>(NativeText.ResourceText(Res.string.snackbar_no_item_selected_in_explorer)),
            app.noteeManager.snackbars
        )
        assertEquals(listOf("Note"), app.liveNotes().map { it.title })
    }

    @Test
    fun loss10_anEmojiBeforeAVariableSurvivesAKeystroke() = runBlocking {
        val before = "hello \uD83D\uDE00\n\n"
        val after = "\nthe end"
        val (folder, notes) = app.folder("Folder", "Note" to "$before@var-edit-str{\"Age\";age=\"42\"}$after")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }

        app.ui { app.openVariable!!.uiState.onValueChange("43") }

        app.waitForDatabaseText(notes[0].id, "$before@var-edit-str{\"Age\";age=\"43\"}$after")
    }

    @Test
    fun loss10_anEmojiInsideAndAfterAVariableSurvivesAKeystroke() = runBlocking {
        val after = " \uD83C\uDDEB\uD83C\uDDF7 the end"
        val (folder, notes) = app.folder("Folder", "Note" to "@var-edit-str{\"\uD83D\uDE00\";age=\"4\uD83D\uDE002\"}$after")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "4\uD83D\uDE002" }

        app.ui { app.openVariable!!.uiState.onValueChange("43") }

        app.waitForDatabaseText(notes[0].id, "@var-edit-str{\"\uD83D\uDE00\";age=\"43\"}$after")
    }

    @Test
    fun loss10_aTitleAfterAnEmojiIsRendered() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "\uD83D\uDE00\n# Title")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(notes[0].content)

        app.waitUntil("the title is rendered") {
            app.renderedItems.filterIsInstance<CompositionItem.Title>().map { it.uiState.title } == listOf(" Title")
        }
    }

    @Test
    fun aPendingSaveSurvivesClearingTheViewModels() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("text")

        app.type("typed just before the screen went away")
        app.clearViewModels()

        app.waitForDatabaseText(notes[0].id, "typed just before the screen went away")
    }

    // On the real threads: the rule behind all of this, a note never gets the text of another
    @Test
    fun switchingTabsWhileTypingNeverMixesTwoNotes() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "1", "Two" to "2")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("1")
        app.waitForTabs(2)

        repeat(300) { round ->
            app.ui {
                val fieldBeforeTheClick = app.composedEditorField()
                val textBeforeTheClick = app.editorText
                app.clickTab(round % 2)
                fieldBeforeTheClick(textBeforeTheClick + textBeforeTheClick.first())
            }
            delay(round % 4L)
        }
        app.ui { app.clickTab(0) }
        app.ui { app.clickTab(1) }
        app.noteRepository.noteEditorSession.flush() // runs after every open still queued

        assertEquals(setOf('1'), app.databaseText(notes[0].id)!!.toSet())
        assertEquals(setOf('2'), app.databaseText(notes[1].id)!!.toSet())
        assertEquals(setOf('2'), app.editorText.toSet())
        assertEquals(notes[1].id, app.openNoteId)
    }

    @Test
    fun deletingTheLastNoteOfAFolderOpensNothing() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Only" to "only text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("only text")

        app.ui { app.clickTrashAndConfirm() }

        app.waitUntil("no note is open") { app.openNoteId == null }
        app.waitForEditorText("")
        assertEquals(folder.id, app.selectedFolderId)
    }

    @Test
    fun aNewNoteOpensAtOnce() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "one", "Two" to "two")
        app.ui { app.clickNote(folder, notes[1]) }
        app.waitForEditorText("two")
        app.waitForTabs(2)

        app.ui { app.clickNewNote() }

        app.waitForTabs(3)
        app.waitForEditorText("")
        val newNote = app.liveNotes().single { it.title == "Notee 3" }
        assertEquals(newNote.id, app.openNoteId)
    }
}
