package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerEvent
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerTree
import com.melanoxy.noteelus.ui.components.fileTree.explorerElementsOf
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.snackbar_no_item_selected_in_explorer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val ROW_HEIGHT = 32f
private const val INDENT = 16f
private const val TOGGLE_X = 11f
private const val NAME_X = 40f
private const val DOUBLE_CLICK_GAP_MILLIS = 100L

// Loss 9: the explorer tree with real pointer events, to see Trash act on what is highlighted
class ExplorerSelectionTest {

    private val app = EditorTestApp()
    private lateinit var tree: Tree<ExplorerElement>
    private val actionBarUiState = app.sharedComponentViewModel.actionBarUiState
    private val screen = TestScene {
        val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
        val notesTree = spacesTree.activeBranch()?.tree ?: NotesTree()
        tree = ExplorerTree(explorerElementsOf(notesTree))
        BonsaiContent(Modifier, tree, actionBarUiState)
    }

    private val highlight get() = onMainThread { tree.selectedNodes.map { it.name } }
    private val rows get() = onMainThread { tree.nodes.map { it.name } }
    private val dialogNames get() = app.noteeManager.dialogs.map { it.dialogTextArgument }

    // The tree changes on the main thread, so it is read there: going through its list on the
    // test thread while it changes throws a ConcurrentModificationException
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

    private fun rowY(row: Int) = ROW_HEIGHT * row + ROW_HEIGHT / 2

    private fun clickName(row: Int, depth: Int = 0) = screen.clickAt(NAME_X + depth * INDENT, rowY(row))

    private fun longPressName(row: Int, depth: Int = 0) =
        screen.longPressAt(NAME_X + depth * INDENT, rowY(row))

    private fun clickToggle(row: Int) = screen.clickAt(TOGGLE_X, rowY(row))

    private suspend fun waitForRows(vararg names: String) {
        app.waitUntil("the rows are ${names.toList()}, they are $rows") { rows == names.toList() }
    }

    private suspend fun waitForHighlight(vararg names: String) {
        app.waitUntil("the highlight is ${names.toList()}, it is $highlight") {
            highlight == names.toList()
        }
        app.settle() // lets the ViewModel follow it
    }

    private fun assertTrashFindsNothing() {
        val snackbarsBefore = app.noteeManager.snackbars.size
        val dialogsBefore = app.noteeManager.dialogs.size
        app.ui { app.clickTrash() }
        assertEquals(dialogsBefore, app.noteeManager.dialogs.size)
        assertEquals(
            listOf<NativeText>(NativeText.ResourceText(Res.string.snackbar_no_item_selected_in_explorer)),
            app.noteeManager.snackbars.drop(snackbarsBefore)
        )
    }

    private suspend fun folderWithTwoNotes(): FolderEntity {
        val (folder, _) = app.folder("Folder", "First" to "one", "Second" to "two")
        waitForRows("Folder")
        clickToggle(0)
        waitForRows("Folder", "First", "Second")
        return folder
    }

    @Test
    fun aClickHighlightsAndTrashNamesIt() = runBlocking {
        folderWithTwoNotes()

        clickName(2, depth = 1)
        waitForHighlight("Second")

        app.ui { app.clickTrash() }
        assertEquals(listOf<String?>("Second"), dialogNames)
    }

    @Test
    fun clickingTheHighlightedRowAgainKeepsItHighlighted() = runBlocking {
        folderWithTwoNotes()
        clickName(1, depth = 1)
        waitForHighlight("First")

        clickName(1, depth = 1)
        app.settle()
        app.settle() // past the wait for a double click

        waitForHighlight("First")
        app.ui { app.clickTrash() }
        assertEquals(listOf<String?>("First"), dialogNames)
    }

    @Test
    fun aLongPressMovesTheHighlightInsteadOfAddingOne() = runBlocking {
        folderWithTwoNotes()
        clickName(1, depth = 1)
        waitForHighlight("First")

        longPressName(2, depth = 1)

        waitForHighlight("Second")
        app.ui { app.clickTrash() }
        assertEquals(listOf<String?>("Second"), dialogNames)
    }

    @Test
    // The rows have no double click, so that a click acts at once: a double click is two clicks,
    // the row stays highlighted and nothing is deleted
    fun aDoubleClickLeavesTheRowHighlighted() = runBlocking {
        folderWithTwoNotes()
        clickName(1, depth = 1)
        waitForHighlight("First")

        clickName(2, depth = 1)
        delay(DOUBLE_CLICK_GAP_MILLIS)
        clickName(2, depth = 1)

        waitForHighlight("Second")
        assertEquals(listOf("First", "Second"), app.liveNotes().map { it.title })
    }

    @Test
    fun aRenamedElementStaysHighlightedAndTrashNamesItsNewName() = runBlocking {
        val (_, notes) = app.folder("Folder", "Old name" to "text")
        waitForRows("Folder")
        clickToggle(0)
        waitForRows("Folder", "Old name")
        clickName(1, depth = 1)
        waitForHighlight("Old name")

        app.noteRepository.renameNote(notes[0].id, "New name")

        waitForRows("Folder", "New name")
        waitForHighlight("New name")
        app.ui { app.clickTrash() }
        assertEquals(listOf<String?>("New name"), dialogNames)
    }

    @Test
    fun renamingAFolderKeepsItOpen() = runBlocking {
        val folder = folderWithTwoNotes()

        app.noteRepository.renameFolder(folder.id, "Renamed")

        waitForRows("Renamed", "First", "Second")
    }

    @Test
    fun collapsingAFolderOverItsHighlightedNoteLeavesTrashWithNothing() = runBlocking {
        folderWithTwoNotes()
        clickName(1, depth = 1)
        waitForHighlight("First")

        clickToggle(0)

        waitForRows("Folder")
        waitForHighlight()
        assertTrashFindsNothing()
    }

    @Test
    fun deletingTheHighlightedElementLeavesTrashWithNothing() = runBlocking {
        folderWithTwoNotes()
        clickName(1, depth = 1)
        waitForHighlight("First")

        app.ui { app.clickTrashAndConfirm() }

        waitForRows("Folder", "Second")
        waitForHighlight()
        assertTrashFindsNothing()
    }

    @Test
    fun twoNotesWithTheSameTitleKeepTheirOwnRows() = runBlocking {
        app.folder("Folder", "Same" to "first text", "Same" to "second text")
        waitForRows("Folder")
        clickToggle(0)
        waitForRows("Folder", "Same", "Same")
        clickName(1, depth = 1)
        waitForHighlight("Same")
        app.ui { app.clickTrashAndConfirm() }
        waitForRows("Folder", "Same")

        // The row left must be the second note: the click opens it and Trash deletes it
        clickName(1, depth = 1)
        app.waitForEditorText("second text")
        waitForHighlight("Same")
        app.ui { app.clickTrashAndConfirm() }

        app.waitUntil("both notes are gone") { app.liveNotes().isEmpty() }
    }

    @Test
    fun theDrawerButtonClearsTheHighlightToo() = runBlocking {
        val event = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            actionBarUiState.explorerEventSharedFlow.first()
        }

        app.ui { actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked) }

        assertEquals(ExplorerEvent.UnselectNode, withTimeout(3_000) { event.await() })
    }

    @Test
    fun aTapOnAFolderRowOpensAndClosesIt() = runBlocking {
        app.folder("Folder", "First" to "one", "Second" to "two")
        waitForRows("Folder")

        // First tap opens the folder
        clickName(0)
        waitForRows("Folder", "First", "Second")

        // Second tap closes the folder
        clickName(0)
        waitForRows("Folder")
    }

    @Test
    fun aTapOnANoteRowDoesNotChangeTheRows() = runBlocking {
        folderWithTwoNotes()

        clickName(1, depth = 1)
        app.settle()
        waitForRows("Folder", "First", "Second")

        clickName(2, depth = 1)
        app.settle()
        waitForRows("Folder", "First", "Second")
    }
}
