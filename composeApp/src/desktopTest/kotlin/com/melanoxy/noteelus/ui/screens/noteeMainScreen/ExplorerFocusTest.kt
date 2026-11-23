package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_menu_create
import noteelus.composeapp.generated.resources.explorer_tool_show_open_note
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ROW_HEIGHT = 32f
private const val INDENT = 16f

class ExplorerFocusTest {

    private val app = EditorTestApp()
    private lateinit var tree: Tree<ExplorerElement>
    private val actionBarUiState = app.sharedComponentViewModel.actionBarUiState
    private val screen = TestScene {
        NoteeTheme {
            Column(Modifier.fillMaxSize()) {
                ExplorerContent(actionBarUiState) { tree = it }
            }
        }
    }

    private val highlight get() = onMainThread { tree.selectedNodes.map { it.name } }
    private val rows get() = onMainThread { tree.nodes.map { it.name } }
    private val dialogNames get() = app.noteeManager.dialogs.map { it.dialogTextArgument }

    private fun onMainThread(read: () -> List<String>): List<String> {
        var names = emptyList<String>()
        app.ui { names = read() }
        return names
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private suspend fun clickFocusButton() {
        val createLabel = getString(Res.string.explorer_menu_create)
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(createLabel) == true
        }
        val focusLabel = getString(Res.string.explorer_tool_show_open_note)
        app.waitUntil("the focus menu item is open") {
            screen.boundsOf {
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == focusLabel } == true
            } != null
        }
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == focusLabel } == true
        }
    }

    private fun clickRow(name: String, depth: Int = 0) {
        val bounds = checkNotNull(screen.boundsOf {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == name } == true
        }) { "No row '$name' on screen" }
        screen.clickAt(bounds.left + 10f + depth * INDENT, bounds.center.y)
    }

    private suspend fun waitForRows(vararg names: String) {
        app.waitUntil("the rows are ${names.toList()}, they are $rows") { rows == names.toList() }
    }

    private suspend fun waitForHighlight(vararg names: String) {
        app.waitUntil("the highlight is ${names.toList()}, it is $highlight") {
            highlight == names.toList()
        }
        app.settle()
    }

    @Test
    fun focusOpensTheFolderOfTheOpenNoteAndSelectsTheNote() = runBlocking {
        app.folder("First folder", "Other" to "other")
        val (_, notes) = app.folder("Second folder", "First" to "one", "Target" to "two")
        waitForRows("First folder", "Second folder")

        app.noteRepository.noteEditorSession.openNote(notes[1].id)
        app.waitForEditorText("two")
        waitForRows("First folder", "Second folder")
        waitForHighlight()

        clickFocusButton()

        waitForRows("First folder", "Second folder", "First", "Target")
        waitForHighlight("Target")
        app.ui { app.clickTrash() }
        assertEquals(listOf<String?>("Target"), dialogNames)
    }

    @Test
    fun focusScrollsTheTreeToTheOpenNote() = runBlocking {
        repeat(25) { index ->
            app.folder("Folder $index", "Note $index" to "text $index")
        }
        val (_, targetNotes) = app.folder("Bottom folder", "Bottom note" to "bottom text")
        app.waitUntil("all folders are in the tree") { rows.size == 26 }

        app.noteRepository.noteEditorSession.openNote(targetNotes.single().id)
        app.waitForEditorText("bottom text")

        clickFocusButton()

        waitForHighlight("Bottom note")
        val noteBounds = screen.boundsOf {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Bottom note" } == true
        }
        assertTrue(noteBounds != null && noteBounds.bottom <= 600f && noteBounds.top >= 0f, "Bottom note should be scrolled into view, bounds=$noteBounds")
    }

    @Test
    fun focusWithADraftShowsTheCurrentFolder() = runBlocking {
        app.folder("Other folder", "Other note" to "other")
        val (draftFolder, _) = app.folder("Draft folder")
        waitForRows("Other folder", "Draft folder")

        // Selecting an empty folder leaves the editor on a draft in that folder
        app.noteRepository.noteEditorSession.selectFolder(draftFolder.id)
        app.waitUntil("draft folder is selected with no note id") {
            app.selectedFolderId == draftFolder.id && app.openNoteId == null
        }
        // Add a note in the database while the editor stays on the draft, so the closed folder can open
        app.addNoteToFolder(draftFolder.id, "Child note", "text")
        waitForRows("Other folder", "Draft folder")
        waitForHighlight()

        clickFocusButton()

        waitForRows("Other folder", "Draft folder", "Child note")
        waitForHighlight("Draft folder")
        app.ui { app.clickTrash() }
        assertEquals(listOf<String?>("Draft folder"), dialogNames)
    }

    @Test
    fun theTreeDoesNotFollowTheOpenNoteByItself() = runBlocking {
        val (folder1, notes1) = app.folder("Folder 1", "One" to "first", "Two" to "second")
        val (_, notes2) = app.folder("Folder 2", "Three" to "third")
        waitForRows("Folder 1", "Folder 2")

        // Opening a note in the session does not open its folder or select it in the tree
        app.noteRepository.noteEditorSession.openNote(notes2[0].id)
        app.waitForEditorText("third")
        app.settle()
        waitForRows("Folder 1", "Folder 2")
        waitForHighlight()

        // Opening Folder 1 and clicking One selects One; switching tabs to Two does not move the tree selection
        clickRow("Folder 1")
        waitForRows("Folder 1", "One", "Two", "Folder 2")
        clickRow("One", depth = 1)
        app.waitForEditorText("first")
        waitForHighlight("One")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("second")
        app.settle()
        waitForHighlight("One")

        // Only clicking the focus button moves the tree selection to the open note
        clickFocusButton()
        waitForHighlight("Two")
    }
}
