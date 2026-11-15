package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_sort_by_date
import noteelus.composeapp.generated.resources.explorer_sort_by_name
import noteelus.composeapp.generated.resources.explorer_tool_move_down
import noteelus.composeapp.generated.resources.explorer_tool_move_up
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExplorerSortTest {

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

    private suspend fun clickNom() {
        val label = getString(Res.string.explorer_sort_by_name)
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
        }
    }

    private suspend fun clickDate() {
        val label = getString(Res.string.explorer_sort_by_date)
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
        }
    }

    private suspend fun clickMoveUp() {
        val label = getString(Res.string.explorer_tool_move_up)
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }
    }

    private suspend fun clickMoveDown() {
        val label = getString(Res.string.explorer_tool_move_down)
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }
    }

    private fun clickRow(name: String) {
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == name } == true
        }
    }

    private suspend fun isSideLit(labelResource: StringResource): Boolean {
        val label = getString(labelResource)
        var isSelected = false
        screen.boundsOf { node ->
            val matches = node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
            if (matches) {
                isSelected = node.config.getOrNull(SemanticsProperties.Selected) == true ||
                    node.parent?.config?.getOrNull(SemanticsProperties.Selected) == true
            }
            matches
        }
        return isSelected
    }

    private suspend fun waitForRows(vararg names: String) {
        app.waitUntil("the rows are ${names.toList()}, they are $rows") { rows == names.toList() }
    }

    // A click opens a folder only when its row is a branch, and it is one once the tree holds a note of
    // it. The tree is made of several database flows: it can show the folder before its notes, and a
    // click on that row opens nothing, then or when the notes arrive
    private suspend fun waitForTheFolderToHoldItsNotes(name: String) {
        app.waitUntil("'$name' is a branch holding its notes, the tree has ${rows}") {
            var isBranch = false
            app.ui { isBranch = tree.nodes.firstOrNull { it.name == name } is BranchNode<*> }
            isBranch
        }
    }

    private suspend fun waitForHighlight(vararg names: String) {
        app.waitUntil("the highlight is ${names.toList()}, it is $highlight") {
            highlight == names.toList()
        }
        app.settle()
    }

    private suspend fun createFolder(name: String, created: Long = 0): FolderEntity {
        val folderId = app.noteRepository.createFolder(
            FolderEntity(name = name, creationInstant = Instant.fromEpochMilliseconds(created))
        )
        return app.database.folderDao().getFolderById(folderId).first()!!
    }

    private suspend fun createNote(folderId: Long, title: String, created: Long = 0): NoteEntity {
        val noteId = app.database.noteDao().insertLast(
            NoteEntity(
                folderId = folderId,
                title = title,
                content = "content of $title",
                creationInstant = Instant.fromEpochMilliseconds(created)
            )
        )
        return app.database.noteDao().getNoteById(noteId).first()!!
    }

    private suspend fun sortMode(): SortMode {
        return app.userPreferencesRepository.userPreferencesFlow.first().sortMode
    }

    // 1. Nom orders « b », « À », « a » as « a », « À », « b », whatever the order of creation.
    @Test
    fun nomOrdersIgnoringCaseAndAccentsWhateverTheOrderOfCreation() = runBlocking {
        val folder = createFolder("Folder")
        createNote(folder.id, "b", created = 1000)
        createNote(folder.id, "a", created = 2000)
        createNote(folder.id, "À", created = 3000)

        waitForRows("Folder")
        waitForTheFolderToHoldItsNotes("Folder")
        clickRow("Folder")
        waitForRows("Folder", "b", "a", "À")

        clickNom()

        waitForRows("Folder", "a", "À", "b")
        assertEquals(SortMode.Name, sortMode())
    }

    // 2. Date shows the newest created first.
    @Test
    fun dateShowsTheNewestCreatedFirst() = runBlocking {
        val folder = createFolder("Folder")
        createNote(folder.id, "old", created = 1000)
        createNote(folder.id, "new", created = 3000)
        createNote(folder.id, "mid", created = 2000)

        waitForRows("Folder")
        waitForTheFolderToHoldItsNotes("Folder")
        clickRow("Folder")
        waitForRows("Folder", "old", "new", "mid")

        clickDate()

        waitForRows("Folder", "new", "mid", "old")
        assertEquals(SortMode.Date, sortMode())
    }

    // 3. The lit side follows the mode, and neither side is lit in Manual.
    @Test
    fun theLitSideFollowsTheModeAndNeitherSideIsLitInManual() = runBlocking {
        createFolder("Folder")
        waitForRows("Folder")

        // In Manual mode initially, neither side is lit
        assertEquals(SortMode.Manual, sortMode())
        assertFalse(isSideLit(Res.string.explorer_sort_by_name), "Nom should not be lit in Manual")
        assertFalse(isSideLit(Res.string.explorer_sort_by_date), "Date should not be lit in Manual")

        // Clicking Nom lights up Nom and unlights Date
        clickNom()
        app.waitUntil("Nom is lit") { isSideLit(Res.string.explorer_sort_by_name) }
        assertTrue(isSideLit(Res.string.explorer_sort_by_name), "Nom should be lit")
        assertFalse(isSideLit(Res.string.explorer_sort_by_date), "Date should not be lit")
        assertEquals(SortMode.Name, sortMode())

        // Clicking Date lights up Date and unlights Nom
        clickDate()
        app.waitUntil("Date is lit") { isSideLit(Res.string.explorer_sort_by_date) }
        assertFalse(isSideLit(Res.string.explorer_sort_by_name), "Nom should not be lit")
        assertTrue(isSideLit(Res.string.explorer_sort_by_date), "Date should be lit")
        assertEquals(SortMode.Date, sortMode())

        // Switching back to Manual turns both off
        app.userPreferencesRepository.setSortMode(SortMode.Manual)
        app.waitUntil("Neither side is lit") {
            !isSideLit(Res.string.explorer_sort_by_name) && !isSideLit(Res.string.explorer_sort_by_date)
        }
        assertFalse(isSideLit(Res.string.explorer_sort_by_name), "Nom should be off in Manual")
        assertFalse(isSideLit(Res.string.explorer_sort_by_date), "Date should be off in Manual")
    }

    // 4. Monter and Descendre change the order shown and persist (the positions in the database).
    @Test
    fun monterAndDescendreChangeTheOrderShownAndPersist() = runBlocking {
        val folder = createFolder("Folder")
        createNote(folder.id, "N1")
        createNote(folder.id, "N2")
        createNote(folder.id, "N3")

        waitForRows("Folder")
        waitForTheFolderToHoldItsNotes("Folder")
        clickRow("Folder")
        waitForRows("Folder", "N1", "N2", "N3")

        // Select N2 and move up
        clickRow("N2")
        waitForHighlight("N2")
        clickMoveUp()

        waitForRows("Folder", "N2", "N1", "N3")
        waitForHighlight("N2")

        // Verify persistence in DB
        val notesAfterUp = app.database.noteDao().getNotesAssociatedWithAFolderFlow(folder.id).first()
        assertEquals(listOf("N2", "N1", "N3"), notesAfterUp.map { it.title })

        // Move N2 down
        clickMoveDown()

        waitForRows("Folder", "N1", "N2", "N3")
        waitForHighlight("N2")

        val notesAfterDown = app.database.noteDao().getNotesAssociatedWithAFolderFlow(folder.id).first()
        assertEquals(listOf("N1", "N2", "N3"), notesAfterDown.map { it.title })
    }

    // 5. A move under Nom leaves the order as shown and turns the selector off.
    @Test
    fun aMoveUnderNomLeavesTheOrderAsShownAndTurnsTheSelectorOff() = runBlocking {
        val folder = createFolder("Folder")
        createNote(folder.id, "c")
        createNote(folder.id, "a")
        createNote(folder.id, "b")

        waitForRows("Folder")
        waitForTheFolderToHoldItsNotes("Folder")
        clickRow("Folder")
        waitForRows("Folder", "c", "a", "b")

        clickNom()
        waitForRows("Folder", "a", "b", "c")
        assertTrue(isSideLit(Res.string.explorer_sort_by_name))

        // Select "b" and move up -> "b" swaps with "a"
        clickRow("b")
        waitForHighlight("b")
        clickMoveUp()

        waitForRows("Folder", "b", "a", "c")
        waitForHighlight("b")

        // Mode is now Manual and selector is off
        assertEquals(SortMode.Manual, sortMode())
        assertFalse(isSideLit(Res.string.explorer_sort_by_name))
        assertFalse(isSideLit(Res.string.explorer_sort_by_date))

        // Persisted positions in database match what is shown
        val notesInDb = app.database.noteDao().getNotesAssociatedWithAFolderFlow(folder.id).first()
        assertEquals(listOf("b", "a", "c"), notesInDb.map { it.title })
    }

    // 6. A move at the top or the bottom does nothing.
    @Test
    fun aMoveAtTheTopOrTheBottomDoesNothing() = runBlocking {
        val folder = createFolder("Folder")
        createNote(folder.id, "Top")
        createNote(folder.id, "Bottom")

        waitForRows("Folder")
        waitForTheFolderToHoldItsNotes("Folder")
        clickRow("Folder")
        waitForRows("Folder", "Top", "Bottom")

        clickNom()
        waitForRows("Folder", "Bottom", "Top")
        assertEquals(SortMode.Name, sortMode())

        // Move top row up -> does nothing
        clickRow("Bottom")
        waitForHighlight("Bottom")
        clickMoveUp()

        waitForRows("Folder", "Bottom", "Top")
        assertEquals(SortMode.Name, sortMode())
        assertTrue(isSideLit(Res.string.explorer_sort_by_name))

        // Move bottom row down -> does nothing
        clickRow("Top")
        waitForHighlight("Top")
        clickMoveDown()

        waitForRows("Folder", "Bottom", "Top")
        assertEquals(SortMode.Name, sortMode())
        assertTrue(isSideLit(Res.string.explorer_sort_by_name))
    }

    // 7. A folder moves among folders.
    @Test
    fun aFolderMovesAmongFolders() = runBlocking {
        createFolder("F1")
        createFolder("F2")
        createFolder("F3")

        waitForRows("F1", "F2", "F3")

        // Select F2 and move up
        clickRow("F2")
        waitForHighlight("F2")
        clickMoveUp()

        waitForRows("F2", "F1", "F3")
        waitForHighlight("F2")

        val foldersAfterUp = app.database.folderDao().getAllFoldersFlow().first()
        assertEquals(listOf("F2", "F1", "F3"), foldersAfterUp.map { it.name })

        // Move F2 down
        clickMoveDown()

        waitForRows("F1", "F2", "F3")
        waitForHighlight("F2")

        // Move F2 down again
        clickMoveDown()

        waitForRows("F1", "F3", "F2")
        waitForHighlight("F2")

        val foldersAfterDown = app.database.folderDao().getAllFoldersFlow().first()
        assertEquals(listOf("F1", "F3", "F2"), foldersAfterDown.map { it.name })
    }

    // 8. The tabs follow the sort.
    @Test
    fun theTabsFollowTheSort() = runBlocking {
        val folder = createFolder("Folder")
        val b = createNote(folder.id, "b", created = 1000)
        val a = createNote(folder.id, "a", created = 3000)
        val c = createNote(folder.id, "c", created = 2000)

        // Open the folder
        app.noteRepository.noteEditorSession.openNote(b.id)
        app.waitUntil("tabs are loaded") { app.tabs.tabListStateFlow.value.size == 3 }

        // In Manual mode, tabs follow position order: b, a, c
        assertEquals(listOf("b", "a", "c"), app.tabs.tabListStateFlow.value.map { it.title })

        // Change to Nom -> tabs become a, b, c
        clickNom()
        app.waitUntil("tabs follow Name sort") {
            app.tabs.tabListStateFlow.value.map { it.title } == listOf("a", "b", "c")
        }
        assertEquals(listOf("a", "b", "c"), app.tabs.tabListStateFlow.value.map { it.title })

        // Change to Date -> tabs become newest first: a (3000), c (2000), b (1000)
        clickDate()
        app.waitUntil("tabs follow Date sort") {
            app.tabs.tabListStateFlow.value.map { it.title } == listOf("a", "c", "b")
        }
        assertEquals(listOf("a", "c", "b"), app.tabs.tabListStateFlow.value.map { it.title })

        // Create another folder with notes and select it
        val otherFolder = createFolder("Other")
        val z = createNote(otherFolder.id, "z", created = 1000)
        val y = createNote(otherFolder.id, "y", created = 5000)

        // Under Date sort, opening other folder should choose newest note first ("y")
        app.waitUntil("Other is in rows") { "Other" in rows }
        clickRow("Other")
        app.waitUntil("first note in Date sort opens") {
            app.openNoteId == y.id
        }
        assertEquals(y.id, app.openNoteId)
    }

    // The note a folder opens on is the first one shown, in the device's sort
    @Test
    fun aClickOnAnotherFolderOpensItsFirstNoteInTheSortShown() = runBlocking {
        val first = createFolder("F1")
        val x = createNote(first.id, "x")
        val second = createFolder("F2")
        createNote(second.id, "b", created = 1000)
        val a = createNote(second.id, "a", created = 2000)
        waitForRows("F1", "F2")
        waitForTheFolderToHoldItsNotes("F1")
        clickRow("F1")
        app.waitUntil("x is open") { app.openNoteId == x.id }
        // The editor opens x before the tree shows it under F1: a click aimed at F2 before then
        // ends on the row x pushes in its place, and is no click
        waitForRows("F1", "x", "F2")

        clickNom()
        // Nom is saved in the background: the folder reads the order when it is clicked
        app.waitUntil("Nom is saved") { sortMode() == SortMode.Name }
        clickRow("F2")

        app.waitUntil("a, the first by name, is open") { app.openNoteId == a.id }
    }

    // A click on the folder of the open note folds or unfolds it, and leaves that note open
    @Test
    fun aClickOnTheFolderOfTheOpenNoteKeepsThatNote() = runBlocking {
        val folder = createFolder("F")
        createNote(folder.id, "a")
        val b = createNote(folder.id, "b")
        waitForRows("F")
        waitForTheFolderToHoldItsNotes("F")
        clickRow("F")
        waitForRows("F", "a", "b")
        clickRow("b")
        app.waitUntil("b is open") { app.openNoteId == b.id }

        clickRow("F")
        app.settle()

        assertEquals(b.id, app.openNoteId)
    }
}
