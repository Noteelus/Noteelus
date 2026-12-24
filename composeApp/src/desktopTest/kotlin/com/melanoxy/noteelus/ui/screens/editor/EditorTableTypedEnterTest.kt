package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.editor.menu.ProvideNoteeContextMenus
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.toolbar_undo
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// An Enter a soft keyboard sends as a line end typed at the caret (no key event) does in a table
// what the Enter key does there, in one step of Annuler; elsewhere the line end is the field's own
class EditorTableTypedEnterTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private suspend fun openNote(text: String): TestScene {
        val (folder, notes) = app.folder("Dossier", "Projet" to text)
        val scene = TestScene(width = 800) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
                ProvideNoteeContextMenus {
                    EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                    )
                }
            }
        }.also { screen = it }
        app.ui { app.clickNote(folder, notes.first()) }
        app.waitForEditorText(text)
        app.waitUntil("the editor has a field") { scene.renderFrame(); scene.boundsOf { it.config.getOrNull(SemanticsProperties.EditableText) != null } != null }
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.settle()
        scene.renderFrame()
        return scene
    }

    private suspend fun caretAt(text: String, from: Int, to: Int = from) {
        app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, TextRange(from, to))) }
        app.waitForEditorText(text)
        app.settle()
        screen?.renderFrame()
    }

    // What a phone's keyboard sends for Enter when it sends no key: a line end committed at the caret
    // of the field that has the focus
    private fun commitAsAKeyboard(text: String) = SwingUtilities.invokeAndWait {
        val image = TestScene::class.java.getDeclaredField("scene").apply { isAccessible = true }.get(screen) as ImageComposeScene
        fun focused(node: SemanticsNode): SemanticsNode? =
            if (node.config.getOrNull(SemanticsProperties.Focused) == true) node else node.children.firstNotNullOfOrNull(::focused)
        val node = checkNotNull(image.semanticsOwners.firstNotNullOfOrNull { focused(it.unmergedRootSemanticsNode) }) { "No field has the focus" }
        checkNotNull(node.config.getOrNull(SemanticsActions.InsertTextAtCursor)?.action) { "The field takes no text" }(AnnotatedString(text))
    }

    private fun undo() = app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_undo }.action!!() }

    private val note = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\nAprès"

    // The key's own results, written by hand: a row under the caret's, never a split line
    @Test
    fun aTypedLineEndInABodyRowMakesARowUnderItAndTheLastEmptyRowLeavesTheTable() = runBlocking {
        val scene = openNote(note)
        caretAt(note, note.indexOf("12") + 2)
        commitAsAKeyboard("\n")
        val withEmptyRow = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\nAprès"
        app.waitForEditorText(withEmptyRow)
        assertEquals(withEmptyRow.indexOf("|  |  |") + 2, app.cursor)
        // A keyboard commits against the field as last composed: a second line end comes after the frame
        // that shows the first one, as a hand is slower than a frame
        scene.renderFrame()

        commitAsAKeyboard("\n")
        val leftTable = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n\n\nAprès"
        app.waitForEditorText(leftTable)
        assertEquals(leftTable.indexOf("\n\n\nAprès") + 2, app.cursor)

        // One step of Annuler each
        undo()
        app.waitForEditorText(withEmptyRow)
        undo()
        app.waitForEditorText(note)
        scene.renderFrame()
    }

    // In the middle of a cell the text is never split
    @Test
    fun aTypedLineEndInTheMiddleOfACellSplitsNothing() = runBlocking {
        openNote(note)
        caretAt(note, note.indexOf("Musée") + 2)
        commitAsAKeyboard("\n")
        val withEmptyRow = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\nAprès"
        app.waitForEditorText(withEmptyRow)
        assertEquals(withEmptyRow.indexOf("|  |  |") + 2, app.cursor)
    }

    // The header's and the delimiter line's make a new first row
    @Test
    fun aTypedLineEndOnTheHeaderOrTheDelimiterLineMakesANewFirstRow() = runBlocking {
        val firstRow = "Avant\n| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\nAprès"
        openNote(note)
        caretAt(note, note.indexOf("Quoi") + 4)
        commitAsAKeyboard("\n")
        app.waitForEditorText(firstRow)
        assertEquals(firstRow.indexOf("|  |  |") + 2, app.cursor)

        undo()
        app.waitForEditorText(note)
        caretAt(note, note.indexOf("|---|---|") + 3)
        commitAsAKeyboard("\n")
        app.waitForEditorText(firstRow)
        assertEquals(firstRow.indexOf("|  |  |") + 2, app.cursor)
    }

    // Outside a table, with a selection: the field's own way
    @Test
    fun outsideATableOrOverASelectionTheLineEndIsTheFieldsOwn() = runBlocking {
        openNote(note)
        caretAt(note, "Avant".length)
        commitAsAKeyboard("\n")
        app.waitForEditorText(note.replaceFirst("Avant\n", "Avant\n\n"))

        undo()
        app.waitForEditorText(note)
        caretAt(note, note.indexOf("12"), note.indexOf("12") + 2)
        commitAsAKeyboard("\n")
        app.waitForEditorText(note.replace("12", "\n"))
    }
}
