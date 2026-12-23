package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.PaneInsertKind
import com.melanoxy.noteelus.ui.screens.editor.EditorEvent
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.note_link_picker_title
import com.melanoxy.noteelus.core.resources.toolbar_word_title
import org.jetbrains.compose.resources.getString
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Where « Insérer » of the pane sends each kind, and where the keys are afterwards: in the pane
// when it is alone on the screen (a phone, the desktop's mode Rendu), in the editor beside it
// otherwise; a file and a link to a note through the toolbar's own pickers, written under the block
class PaneInsertRouteTest {

    private val files = Files.createTempDirectory("insert").toFile()
    private val app = EditorTestApp().apply { fileStorageManager.folder = files.path }
    private val session = app.noteRepository.noteEditorSession
    private val scene = TestScene {
        NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
    }
    private val editorShown = AtomicInteger()
    private val editorFocused = AtomicInteger()
    private val note = "Avant\n\nAprès"

    @AfterTest
    fun close() {
        scene.close()
        app.close()
        files.deleteRecursively()
    }

    private suspend fun open() {
        val (folder, opened) = app.folder("Folder", "Note" to note, "Autre" to "une autre")
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(note)
        repeat(3) { app.settle(); scene.renderFrame() }
    }

    private suspend fun insertUnderAvant(kind: PaneInsertKind, isThePaneAlone: Boolean) {
        // Once the pane shows the note as it is now: a place chosen in an older text writes nothing
        fun avantKey() = app.renderedItems.firstOrNull { it is CompositionItem.Text && it.text.text == "Avant" }?.key
        app.waitUntil("the pane is built from the note as it is") {
            scene.renderFrame()
            avantKey()?.let { app.compositionViewModel.placeAfter(it)?.text } == app.editorText
        }
        val avant = avantKey()!!
        app.ui {
            insertFromThePane(
                avant, kind, isThePaneAlone, app.compositionViewModel, app.editorViewModel,
                showTheEditor = { editorShown.incrementAndGet() },
                focusTheEditor = { editorFocused.incrementAndGet() },
            )
        }
    }

    private suspend fun typed(text: String, then: String) {
        repeat(3) { app.settle(); scene.renderFrame() }
        scene.typeText(text)
        app.waitForEditorText(then)
    }

    // The desktop's mode Rendu, as a phone: the editor is out of sight, and stays there
    @Test
    fun aloneThePaneGivesTheCaretToTheTextOfTheNewBlock() = runBlocking {
        open()
        val word = getString(Res.string.toolbar_word_title)
        insertUnderAvant(PaneInsertKind.Heading2, isThePaneAlone = true)
        app.waitUntil("the title has the caret, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == word }
        typed("X", "Avant\n\n## X\n\nAprès")
        assertEquals(0 to 0, editorShown.get() to editorFocused.get(), "the editor was shown or given the keys")
    }

    @Test
    fun aloneThePaneGivesTheCaretToTheFirstItemOfEachList() = runBlocking {
        open()
        for ((kind, mark) in listOf(PaneInsertKind.BulletList to "- ", PaneInsertKind.NumberedList to "1. ", PaneInsertKind.Checklist to "- [ ] ")) {
            insertUnderAvant(kind, isThePaneAlone = true)
            app.waitForEditorText("Avant\n\n$mark\n\nAprès")
            app.waitUntil("the item of $kind has the caret, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "" }
            typed("X", "Avant\n\n${mark}X\n\nAprès")
            repeat(2) { app.ui { session.undo(app.bufferId) } }
            app.waitForEditorText(note)
            repeat(3) { app.settle(); scene.renderFrame() }
        }
        assertEquals(0 to 0, editorShown.get() to editorFocused.get())
    }

    // A quote or a table has no text typed at once: it is written, and the keys stay where they were
    @Test
    fun aloneThePaneWritesTheOtherKindsAndLeavesTheEditorOutOfSight() = runBlocking {
        open()
        insertUnderAvant(PaneInsertKind.Quote, isThePaneAlone = true)
        app.waitForEditorText("Avant\n\n>\n\nAprès")
        assertEquals(0 to 0, editorShown.get() to editorFocused.get())
    }

    @Test
    fun besideTheEditorTheKeysGoToTheEditor() = runBlocking {
        open()
        // A paragraph is typed in the editor, which is shown where one view shows at a time
        insertUnderAvant(PaneInsertKind.Text, isThePaneAlone = false)
        app.waitUntil("the editor was shown and given the keys") { editorShown.get() == 1 && editorFocused.get() == 1 }
        // The line is written once its words are read, a moment after the click
        app.waitForEditorText("Avant\n\n\n\nAprès")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)

        // The others show in the pane, the editor selecting what the toolbar would
        insertUnderAvant(PaneInsertKind.Heading1, isThePaneAlone = false)
        val word = getString(Res.string.toolbar_word_title)
        app.waitForEditorText("Avant\n\n# $word\n\nAprès")
        app.waitUntil("the editor was given the keys") { editorFocused.get() == 2 }
        assertEquals(1, editorShown.get())
        val selection = session.editorStateFlow.value.textFieldValue.selection
        assertEquals(word, app.editorText.substring(selection.min, selection.max))
    }

    @Test
    fun aFileGoesThroughTheToolbarsPickerAndIsWrittenUnderTheBlock() = runBlocking {
        open()
        val event = async { withTimeout(3_000) { app.editorViewModel.editorUiState.editorEventSharedFlow.first() } }
        app.settle()
        insertUnderAvant(PaneInsertKind.File, isThePaneAlone = true)
        assertEquals(EditorEvent.OpenPickerFiles, event.await())
        assertEquals(emptyList(), app.noteeManager.dialogs, "the paperclip asks no legend")
        assertEquals(note, app.editorText, "nothing is written before a file is chosen")

        app.joinFiles(files.resolve("devis.pdf").apply { writeText("devis") })
        app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
        val stored = app.joinedFiles().single().filePath.substringAfterLast('/')
        app.waitForEditorText("Avant\n\n![devis]($stored)\n\nAprès")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    @Test
    fun aLinkToANoteGoesThroughTheToolbarsPickerAndIsWrittenUnderTheBlock() = runBlocking {
        open()
        insertUnderAvant(PaneInsertKind.NoteLink, isThePaneAlone = true)
        app.waitUntil("the picker of the notes is open") { app.noteeManager.dialogs.lastOrNull()?.dialogTitleResourceId == Res.string.note_link_picker_title }
        assertEquals(note, app.editorText, "nothing is written before a note is chosen")

        app.confirmDialog()
        val other = app.liveNotes().single { it.title == "Autre" }
        app.waitForEditorText("Avant\n\n::note[Autre]{autre=${other.uuid}}\n\nAprès")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    // The note changed while the picker was open: the line goes at the cursor, as from the toolbar,
    // never at a place of the older text
    @Test
    fun aLinkChosenAfterTheNoteChangedIsWrittenAtTheCursor() = runBlocking {
        open()
        insertUnderAvant(PaneInsertKind.NoteLink, isThePaneAlone = true)
        app.waitUntil("the picker of the notes is open") { app.noteeManager.dialogs.isNotEmpty() }
        app.ui { session.edit(app.bufferId) { it.copy(text = "Tout autre", selection = androidx.compose.ui.text.TextRange(10)) } }

        app.confirmDialog()
        val other = app.liveNotes().single { it.title == "Autre" }
        // As the toolbar's button writes it at the end of a note
        app.waitForEditorText("Tout autre\n\n::note[Autre]{autre=${other.uuid}}\n\n")
    }
}
