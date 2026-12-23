package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_text_delete_folder
import noteelus.composeapp.generated.resources.dialog_box_text_delete_note
import noteelus.composeapp.generated.resources.snackbar_join_file_failed
import noteelus.composeapp.generated.resources.snackbar_no_item_selected_in_explorer
import noteelus.composeapp.generated.resources.toolbar_undo
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

val NASTY_VARIABLE_VALUES = listOf(
    "\"", "\"\"", ";", "}", "{", "}{", "%", "%%", "%22", "%25", "%2522", "%7D", "%257D", "\\", "\\\"",
    "=", "a=b", "\";x=\"", "\"}", "\"};@var-edit-str{\"x\";y=\"1\"}", " spaces around ", "   ",
    "one\ntwo", "\uD83D\uDE00", "$", "\${x}", "# title", "| quote", "---", "@var-edit-str{", "",
    "}::var[x]{y=1}", "::var[", "]",
)

// One test per loss of the "Pertes de données" table in docs/AUDIT-2026-11.md, through the real
// ViewModels. Loss 2 needs a real text field, it is in NoteTextFieldTest.
class NoteDataLossTest {

    // A note this test loads slowly: a key typed during its load then always comes before it
    @Volatile
    private var slowNoteId: Long? = null

    private val app = EditorTestApp(
        repositoryNoteDao = { noteDao ->
            object : NoteDao by noteDao {
                override fun getNoteById(id: Long): Flow<NoteEntity?> {
                    return noteDao.getNoteById(id).onStart { if (id == slowNoteId) delay(500) }
                }
            }
        }
    )
    // The files the tests join
    private val files = createTempDirectory().toFile()

    @AfterTest
    fun closeApp() {
        app.close()
        files.deleteRecursively()
    }

    @Test
    fun loss1_aKeystrokeDuringANoteLoadStaysInTheNoteItWasTypedIn() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "body of ONE", "Two" to "body of TWO")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("body of ONE")
        app.waitForTabs(2)
        val fieldOfNoteOne = app.composedEditorField()
        slowNoteId = notes[1].id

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
        val (folder, notes) = app.folder("Folder", "Note" to "::var[Age]{age=42}")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }

        app.ui { app.openVariable!!.uiState.onValueChange("43") }

        app.waitForDatabaseText(notes[0].id, "::var[Age]{age=43}")
    }

    @Test
    fun loss6_aVariableEditFromANoteNoLongerOpenIsDropped() = runBlocking {
        val field = "::var[Age]{age=42}"
        val (folder, notes) = app.folder("Folder", "One" to field, "Two" to "second note, a bit longer")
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
        assertEquals(field, app.databaseText(notes[0].id))
    }

    // Here the other note holds the same field line at the same place, so only the note the field
    // was read from can stop its write
    @Test
    fun loss6_aVariableEditFromANoteNoLongerOpenIsDroppedEvenOnTheSameLine() = runBlocking {
        val field = "::var[Age]{age=42}"
        val (folder, notes) = app.folder("Folder", "One" to field, "Two" to field)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }
        val variableOfNoteOne = app.openVariable!!
        app.waitForTabs(2)
        app.ui { app.clickTab(1) }
        app.waitUntil("note Two is open") { app.openNoteId == notes[1].id }
        app.settle()

        app.ui { variableOfNoteOne.uiState.onValueChange("43") }
        app.settle()

        assertEquals(field, app.editorText)
        assertEquals(field, app.databaseText(notes[1].id))
        assertEquals(field, app.databaseText(notes[0].id))
    }

    @Test
    fun loss7_textTypedWithNothingOpenBecomesANoteInANewFolder() = runBlocking {
        app.type("draft")

        app.waitUntil("the draft is in a live note") { app.liveNotes().isNotEmpty() }
        val note = app.liveNotes().single()
        assertEquals("draft", note.content)
        assertEquals("Note 1", note.title)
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
        val (folder, notes) = app.folder("Folder", "Note" to "$before::var[Age]{age=42}$after")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }

        app.ui { app.openVariable!!.uiState.onValueChange("43") }

        app.waitForDatabaseText(notes[0].id, "$before::var[Age]{age=43}$after")
    }

    @Test
    fun loss10_anEmojiInsideAndAfterAVariableSurvivesAKeystroke() = runBlocking {
        // A directive is a field only alone on its line
        val after = "\n\uD83C\uDDEB\uD83C\uDDF7 the end"
        val (folder, notes) = app.folder("Folder", "Note" to "::var[\uD83D\uDE00]{age=\"4\uD83D\uDE002\"}$after")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "4\uD83D\uDE002" }

        app.ui { app.openVariable!!.uiState.onValueChange("43") }

        app.waitForDatabaseText(notes[0].id, "::var[\uD83D\uDE00]{age=\"43\"}$after")
    }

    @Test
    fun loss10_aTitleAfterAnEmojiIsRendered() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "\uD83D\uDE00\n# Title")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(notes[0].content)

        app.waitUntil("the title is rendered") {
            app.renderedItems.filterIsInstance<CompositionItem.Title>().map { it.uiState.title.text } == listOf("Title")
        }
    }

    private suspend fun assertVariableEditKeepsTheNote(value: String) {
        val (folder, notes) = app.folder("Folder", "Note" to "before\n::var[Age]{age=\"42\"}\nafter")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }

        app.ui { app.openVariable!!.uiState.onValueChange(value) }

        app.waitUntil("the field shows '$value', the note holds '${app.editorText}'") {
            app.openVariable?.uiState?.value == value
        }
        assertEquals("age", app.openVariable!!.uiState.name)
        assertTrue(app.editorText.startsWith("before\n::var[Age]{age=\""), app.editorText)
        assertTrue(app.editorText.endsWith("\"}\nafter"), app.editorText)
    }

    @Test
    fun loss11_aQuoteInAValueKeepsTheField() = runBlocking {
        assertVariableEditKeepsTheNote("say \"hi\"")
    }

    @Test
    fun loss11_aSemicolonInAValueKeepsTheField() = runBlocking {
        assertVariableEditKeepsTheNote("a;b")
    }

    @Test
    fun loss11_aClosingBraceInAValueKeepsTheField() = runBlocking {
        assertVariableEditKeepsTheNote("a}b")
    }

    @Test
    fun loss11_everyStepOfATypedValueKeepsTheField() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "before\n::var[Age]{age=\"\"}\nafter")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "" }

        NASTY_VARIABLE_VALUES.forEach { value ->
            app.ui { app.openVariable!!.uiState.onValueChange(value) }
            // A directive holds one line: a line break is written as a space
            val shown = value.replace('\n', ' ')
            app.waitUntil("the field shows '$shown', the note holds '${app.editorText}'") {
                app.openVariable?.uiState?.value == shown
            }
            assertEquals(1, app.renderedItems.count { it is CompositionItem.Variable }, app.editorText)
            assertTrue(app.editorText.startsWith("before\n::var[Age]{age=\""), app.editorText)
            assertTrue(app.editorText.endsWith("\"}\nafter"), app.editorText)
        }

        app.waitForDatabaseText(notes[0].id, app.editorText)
    }

    @Test
    fun loss11_aSavedValueComesBackTheSame() = runBlocking {
        val (folder, notes) = app.folder(
            "Folder",
            "One" to "::var[Age]{age=\"42\"}",
            "Two" to "second"
        )
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }
        app.waitForTabs(2)
        val value = "\";}%{\"}"

        app.ui { app.openVariable!!.uiState.onValueChange(value) }
        app.waitUntil("the field shows the value") { app.openVariable?.uiState?.value == value }
        app.ui { app.clickTab(1) }
        app.waitForEditorText("second")
        app.ui { app.clickTab(0) }

        // The field from before the switch is still shown until the note is parsed again
        app.waitUntil("the value is back") {
            app.openVariable?.key?.startsWith("${app.bufferId}:") == true && app.openVariable?.uiState?.value == value
        }
    }

    @Test
    fun loss11_twoEditsInOneFrameEndOnTheLastValue() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "::var[Age]{age=4}\nafter")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "4" }
        val fieldAsComposed = app.openVariable!!

        app.ui {
            fieldAsComposed.uiState.onValueChange("43")
            fieldAsComposed.uiState.onValueChange("4321")
        }

        app.waitForEditorText("::var[Age]{age=4321}\nafter")
    }

    @Test
    fun loss11_aFieldWhoseLineIsGoneWritesNothing() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "before\n::var[Age]{age=42}")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }
        val fieldOfTheOldLine = app.openVariable!!

        app.type("a")
        app.ui { fieldOfTheOldLine.uiState.onValueChange("43") }
        app.settle()

        assertEquals("a", app.editorText)
    }

    @Test
    fun loss11_aFieldNeverWritesOverAnotherVariable() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "::var[Age]{age=42}\nafter")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the variable is rendered") { app.openVariable?.uiState?.value == "42" }
        val fieldOfTheOldLine = app.openVariable!!
        val newText = "::var[Size]{size=7}\nafter"

        app.type(newText)
        app.ui { fieldOfTheOldLine.uiState.onValueChange("43") }
        app.settle()

        assertEquals(newText, app.editorText)
    }

    // A folder of its own, so that two files can have one name
    private fun fileNamed(name: String, content: String): File {
        val file = createTempDirectory(files.toPath()).toFile().resolve(name)
        file.writeText(content)
        return file
    }

    private val joinFailed: List<NativeText> =
        listOf(NativeText.ResourceText(Res.string.snackbar_join_file_failed))

    @Test
    fun loss12_twoFilesWithOneNameAreBothKept() = runBlocking {
        app.ui { app.joinFiles(fileNamed("photo.png", "first"), fileNamed("photo.png", "second")) }

        app.waitUntil("both files are joined") { app.joinedFiles().size == 2 }
        val joinedFiles = app.joinedFiles()
        assertEquals(listOf("photo.png", "photo.png"), joinedFiles.map { it.fileName })
        assertEquals(listOf("png", "png"), joinedFiles.map { it.fileExtension })
        assertEquals(2, joinedFiles.map { it.filePath }.toSet().size)
        assertEquals(
            listOf("first", "second"),
            joinedFiles.map { app.fileStorageManager.files.getValue(it.filePath).decodeToString() }
        )
    }

    @Test
    fun aFileThatCannotBeReadIsReportedAndTheOthersAreJoined() = runBlocking {
        val gone = fileNamed("gone.txt", "text")
        gone.delete()

        app.ui { app.joinFiles(gone, fileNamed("kept.txt", "text")) }

        app.waitUntil("the second file is joined") { app.joinedFiles().size == 1 }
        assertEquals("kept.txt", app.joinedFiles().single().fileName)
        app.waitUntil("the failure is shown") { app.noteeManager.snackbars == joinFailed }
    }

    @Test
    fun joinedFilesAreWrittenIntoTheOpenNoteAndFailedOnesAreSkipped() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the note is open") { app.openNoteId == notes[0].id }
        val gone = fileNamed("gone.png", "x")
        gone.delete()

        app.ui { app.joinFiles(fileNamed("My photo.png", "x"), gone) }

        app.waitUntil("the file is joined") { app.joinedFiles().size == 1 }
        val storedName = app.joinedFiles().single().filePath.substringAfterLast('/')
        app.waitForEditorText("![My photo]($storedName)")
        app.waitUntil("the failure is shown") { app.noteeManager.snackbars == joinFailed }
    }

    // Annuler takes back every file joined together at once, as the user chose them at once
    @Test
    fun filesJoinedTogetherAreOneUndoStep() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("text")

        app.ui { app.joinFiles(fileNamed("a.png", "x"), fileNamed("b.pdf", "y")) }
        app.waitUntil("both files are written") { app.editorText.count { it == '!' } == 2 }

        app.ui {
            app.editorViewModel.editorUiState.toolbarItemList.value
                .single { it.labelResourceId == Res.string.toolbar_undo }.action!!()
        }
        app.waitForEditorText("text")
    }

    // The files are written into the note the user joined them to: another one opened while they
    // were saved is left as it is
    @Test
    fun aJoinThatEndsAfterAnotherNoteOpenedLeavesThatNoteAlone() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "first", "Two" to "second")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("first")
        val saving = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            saving.complete(Unit)
            release.await()
        }

        app.ui { app.joinFiles(fileNamed("a.png", "x")) }
        saving.await()
        app.ui { app.clickNote(folder, notes[1]) }
        app.waitForEditorText("second")
        release.complete(Unit)

        app.waitUntil("the file is joined") { app.joinedFiles().size == 1 }
        app.settle()
        assertEquals("second", app.editorText)
        assertEquals("second", app.databaseText(notes[1].id))
    }

    @Test
    fun aFileThatCannotBeWrittenIsReported() = runBlocking {
        app.fileStorageManager.writeFailure = Exception("disk full")

        app.ui { app.joinFiles(fileNamed("file.txt", "text")) }

        app.waitUntil("the failure is shown") { app.noteeManager.snackbars == joinFailed }
        assertEquals(emptyList(), app.joinedFiles())
    }

    @Test
    fun aFileTooBigForMemoryIsReported() = runBlocking {
        app.fileStorageManager.writeFailure = OutOfMemoryError("too big")

        app.ui { app.joinFiles(fileNamed("file.txt", "text")) }

        app.waitUntil("the failure is shown") { app.noteeManager.snackbars == joinFailed }
    }

    @Test
    fun leavingTheScreenDuringAJoinIsNotAFailure() = runBlocking {
        val joinStarted = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            joinStarted.complete(Unit)
            awaitCancellation()
        }
        app.ui { app.joinFiles(fileNamed("file.txt", "text")) }
        joinStarted.await()

        app.ui { app.clearViewModels() }
        app.settle()

        assertEquals(emptyList(), app.noteeManager.snackbars)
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
        val newNote = app.liveNotes().single { it.title == "Note 3" }
        assertEquals(newNote.id, app.openNoteId)
    }
}
