package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerDrop
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerElementsOf
import com.melanoxy.noteelus.ui.components.fileTree.allRows
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_title_delete_note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.test.assertContains
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Several rows of the explorer taken together, as the user does it: each gesture and what is
// selected after it, the menu of the selection and its count, Supprimer asked once, Couper and
// Coller, the favourites, a drag of three rows, a mixed selection refused, Esc, the phone's mode
class ExplorerMultiSelectionTest {

    private val app = EditorTestApp()
    private val repository = app.noteRepository
    private val viewModel = app.sharedComponentViewModel
    private lateinit var tree: Tree<ExplorerElement>
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun inEnglish() = Locale.setDefault(Locale.US)

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
        app.close()
    }

    private suspend fun container(name: String): ContainerEntity =
        repository.getContainerById(repository.createContainer(name, ContainerColor.Blue)).first()!!

    private suspend fun folderIn(container: ContainerEntity?, name: String): FolderEntity =
        repository.getFolderById(repository.createFolder(FolderEntity(name = name, containerId = container?.id))).first()!!

    private suspend fun noteIn(folder: FolderEntity, title: String): NoteEntity {
        val id = repository.createNewNote(NotePlace.Folder(folder.id))
        repository.renameNote(id, title)
        return repository.getNoteById(id).first()!!
    }

    // The tree in the database, in the order shown: « Box(Inside(a,b),c) Loose(d) »
    private suspend fun outline(): String {
        val notesTree: NotesTree = repository.getNotesTreeFlow().first()
        fun FolderBranch.text() = "${folder.name}(${notes.joinToString(",") { it.title }})"
        return (notesTree.containers.map { branch ->
            "${branch.container.name}(${(branch.folders.map { it.text() } + branch.notes.map { it.title }).joinToString(",")})"
        } + notesTree.folders.map { it.text() }).joinToString(" ")
    }

    private fun explorer(width: Int = 800) = TestScene(width = width) {
        NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(viewModel.actionBarUiState) { tree = it } } }
    }

    private fun rows(): List<String> {
        var names = emptyList<String>()
        app.ui { names = tree.nodes.map { it.name } }
        return names
    }

    private fun highlighted(): String? {
        var name: String? = null
        app.ui { name = tree.selectedNodes.singleOrNull()?.name }
        return name
    }

    // The names of the rows selected together, in the tree's order
    private suspend fun selected(): List<String> {
        val keys = viewModel.explorerSelectionStateFlow.value
        return explorerElementsOf(repository.getNotesTreeFlow().first()).allRows().filter { it.key in keys }.map { it.name }
    }

    private suspend fun waitForSelection(vararg names: String) =
        app.waitUntil("the selection is ${names.toList()}, it is ${selected()}") { selected() == names.toList() }

    private fun text(value: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == value } == true }

    private fun TestScene.row(name: String): Rect = checkNotNull(boundsOf(text(name))) { "no row $name" }

    private fun TestScene.on(name: String) = row(name).center

    private fun TestScene.between(above: String, below: String): Offset {
        val top = row(above)
        return Offset(top.center.x, (top.bottom + row(below).top) / 2)
    }

    // A plain click, until the row is highlighted: the next click must come after it
    private suspend fun TestScene.clickRow(name: String) {
        clickOn(text(name))
        app.waitUntil("$name is highlighted") { highlighted() == name }
    }

    private fun TestScene.commandClick(name: String) = on(name).let { commandClickAt(it.x, it.y) }

    private fun TestScene.shiftClick(name: String) = on(name).let { shiftClickAt(it.x, it.y) }

    private suspend fun TestScene.open(vararg names: String) {
        for (name in names) {
            clickOn(text(name))
            app.waitUntil("$name opens, rows are ${rows()}") {
                var isOpen = false
                app.ui { isOpen = (tree.nodes.firstOrNull { it.name == name } as? BranchNode)?.isExpanded == true }
                isOpen
            }
            app.settle()
        }
    }

    private suspend fun TestScene.menuOn(name: String): List<String> {
        rightClickAt(on(name).x, on(name).y)
        app.waitUntil("the menu opens") { popupCount == 1 }
        return popupTexts.map { it.first }
    }

    // An entry of the open menu, never the row of the same name under it
    private suspend fun TestScene.choose(entry: String) {
        val bounds = checkNotNull(popupTexts.firstOrNull { it.first == entry }) { "no entry $entry in ${popupTexts.map { it.first }}" }.second
        clickAt(bounds.center.x, bounds.center.y)
        app.settle()
        clockMillis += 1_000
        app.waitUntil("the menu is gone") { popupCount == 0 }
    }

    private suspend fun waitForOutline(expected: String) =
        app.waitUntil("the tree is $expected, it is ${outline()}") { outline() == expected }

    // The last question asked: its title's argument, then a click on its confirm button
    private suspend fun confirmTheQuestion(): String? {
        app.waitUntil("a question is asked") { app.noteeManager.dialogs.isNotEmpty() }
        assertEquals(1, app.noteeManager.dialogs.size, "the question is asked once")
        val dialog = app.noteeManager.dialogs.single()
        withContext(Dispatchers.Main) { dialog.onConfirmation() }
        app.noteeManager.dialogs.clear()
        return dialog.dialogTitleArgument
    }

    // « Plans(A,B,C,D) Ideas(X,Y) », both open
    private suspend fun TestScene.twoOpenFolders() {
        val plans = folderIn(null, "Plans")
        listOf("A", "B", "C", "D").forEach { noteIn(plans, it) }
        val ideas = folderIn(null, "Ideas")
        listOf("X", "Y").forEach { noteIn(ideas, it) }
        app.waitUntil("the rows show") { rows() == listOf("Plans", "Ideas") }
        app.settle()
        open("Plans", "Ideas")
    }

    @Test
    fun commandClickTakesARowOrLeavesItAndAPlainClickGoesBackToOne() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            app.waitUntil("A is highlighted") { highlighted() == "A" }
            // The first one starts from the highlighted row, and opens nothing
            scene.commandClick("C")
            waitForSelection("A", "C")
            assertEquals("A", highlighted())
            scene.commandClick("A")
            waitForSelection("C")
            scene.commandClick("Y")
            waitForSelection("C", "Y")
            // A plain click: one row again, and that one is highlighted
            scene.clickRow("D")
            waitForSelection()
            app.waitUntil("D is highlighted") { highlighted() == "D" }
        }
    }

    @Test
    fun shiftClickTakesTheRowsFromTheLastOneClickedAcrossOpenFolders() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("C")
            scene.shiftClick("X")
            waitForSelection("C", "D", "Ideas", "X")
            // Upwards from the same row
            scene.shiftClick("B")
            waitForSelection("B", "C")
        }
    }

    @Test
    fun commandATakesTheRowsBesideTheLastOneClickedAndEscGoesBackToOne() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("B")
            scene.pressKey(Key.A, withCommandKey = true)
            waitForSelection("A", "B", "C", "D")
            scene.pressKey(Key.Escape)
            waitForSelection()
            // An open folder last clicked: its notes
            scene.commandClick("Ideas")
            scene.commandClick("Ideas")
            scene.pressKey(Key.A, withCommandKey = true)
            waitForSelection("X", "Y")
            scene.pressKey(Key.Escape)
            waitForSelection()
            // The owner's way: a click opens the folder, then Cmd+A takes all it holds
            scene.clickRow("Plans")
            app.waitUntil("Plans is closed") { "A" !in rows() }
            scene.clickRow("Plans")
            app.waitUntil("Plans is open") { "A" in rows() }
            scene.pressKey(Key.A, withCommandKey = true)
            waitForSelection("A", "B", "C", "D")
            // A closed folder last clicked: the rows beside it
            scene.clickRow("Ideas")
            app.waitUntil("Ideas is closed") { "X" !in rows() }
            scene.pressKey(Key.A, withCommandKey = true)
            waitForSelection("Plans", "Ideas")
        }
    }

    @Test
    fun theMenuOfSeveralRowsSaysHowManyAndSupprimerAsksOnce() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            scene.commandClick("B")
            scene.commandClick("Y")
            waitForSelection("A", "B", "Y")
            assertContains(scene.menuOn("B"), "Delete 3 notes")
            scene.choose("Delete 3 notes")
            assertEquals("3 notes", confirmTheQuestion())
            waitForOutline("Plans(C,D) Ideas(X)")
            waitForSelection()

            // Suppr with the keys in the explorer, kinds mixed
            scene.clickRow("C")
            scene.commandClick("Ideas")
            waitForSelection("C", "Ideas")
            assertEquals(listOf("Copy", "Cut", "Delete 2 items"), scene.menuOn("C"))
            scene.pressKey(Key.Escape)
            app.waitUntil("the menu is gone") { scene.clockMillis += 1_000; scene.popupCount == 0 }
            scene.commandClick("C")
            scene.commandClick("C")
            waitForSelection("C", "Ideas")
            scene.pressKey(Key.Backspace)
            assertEquals("2 items", confirmTheQuestion())
            waitForOutline("Plans(D)")
        }
    }

    // A folder and a note it holds: one row, which carries its note with it
    @Test
    fun aRowInsideAFolderSelectedTooIsCountedOnce() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            scene.commandClick("Ideas")
            scene.commandClick("X")
            waitForSelection("A", "Ideas", "X")
            assertEquals(listOf("Copy", "Cut", "Delete 2 items"), scene.menuOn("A"))
        }
    }

    // A filter that changes leaves nothing selected out of sight
    @Test
    fun theFavouritesFilterLeavesNoRowSelected() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            scene.commandClick("C")
            waitForSelection("A", "C")
            app.ui { viewModel.actionBarUiState.onToggleFavouritesOnly() }
            waitForSelection()
            app.ui { viewModel.actionBarUiState.onToggleFavouritesOnly() }
        }
    }

    // Coller with nothing highlighted: the notes have nowhere to go, so nothing is pasted, not even
    // the folder copied with them
    @Test
    fun collerOfNotesAndAFolderWithNoRowHighlightedPastesNone() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "A")
        folderIn(null, "Ideas")
        val keys = explorerElementsOf(repository.getNotesTreeFlow().first()).allRows()
            .filter { it.name == "A" || it.name == "Ideas" }.map { it.key }.toSet()
        app.ui { viewModel.onActionClick(ActionBarAction.SetExplorerSelection(keys)) }
        app.ui { viewModel.onActionClick(ActionBarAction.CopyExplorerSelectedItem) }
        app.waitUntil("both are copied") { viewModel.explorerClipboardStateFlow.value?.elements?.size == 2 }
        app.ui {
            viewModel.onActionClick(ActionBarAction.SetExplorerSelection(emptySet()))
            viewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(null))
            viewModel.onActionClick(ActionBarAction.PasteExplorerSelectedItem)
        }
        app.waitUntil("a word says so") { app.noteeManager.snackbars.isNotEmpty() }
        app.settle()
        assertEquals("Plans(A) Ideas()", outline())
    }

    @Test
    fun aRightClickOutOfTheSelectionGoesBackToThatRow() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            scene.commandClick("B")
            waitForSelection("A", "B")
            // The menu of one row, not the one of the two selected
            assertContains(scene.menuOn("X"), "Rename")
            waitForSelection()
            app.waitUntil("X is highlighted") { highlighted() == "X" }
        }
    }

    @Test
    fun couperThenCollerMovesTheRowsTogetherInTheirOrder() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("D")
            scene.commandClick("B")
            waitForSelection("B", "D")
            scene.menuOn("B")
            scene.choose("Cut")
            app.waitUntil("both are cut") { viewModel.explorerClipboardStateFlow.value?.elements?.map { it.name } == listOf("B", "D") }
            scene.clickOn(text("Ideas"))
            app.waitUntil("Ideas is highlighted") { highlighted() == "Ideas" }
            app.ui { viewModel.onActionClick(ActionBarAction.PasteExplorerSelectedItem) }
            waitForOutline("Plans(A,C) Ideas(X,Y,B,D)")
            app.waitUntil("the cut is over") { viewModel.explorerClipboardStateFlow.value == null }
        }
    }

    @Test
    fun theFavouritesOfTheSelection() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            scene.commandClick("C")
            assertContains(scene.menuOn("C"), "Add to favourites")
            scene.choose("Add to favourites")
            app.waitUntil("both are favourites") {
                repository.getFavoriteNotesFlow().first().map { it.title }.sorted() == listOf("A", "C")
            }
            app.waitUntil("the rows know it") {
                tree.nodes.filter { it.name == "A" || it.name == "C" }.all { (it.content as? com.melanoxy.noteelus.ui.components.fileTree.NoteElement)?.isFavorite == true }
            }
            assertContains(scene.menuOn("A"), "Remove from favourites")
            scene.choose("Remove from favourites")
            app.waitUntil("none is a favourite") { repository.getFavoriteNotesFlow().first().isEmpty() }
        }
    }

    @Test
    fun aDragOfThreeSelectedRowsCarriesThemAllInTheirOrder() = runBlocking {
        explorer().use { scene ->
            scene.twoOpenFolders()
            scene.clickRow("A")
            scene.commandClick("B")
            scene.commandClick("D")
            waitForSelection("A", "B", "D")
            scene.drag(listOf(scene.on("B"), scene.on("Ideas")), steps = 20)
            waitForOutline("Plans(C) Ideas(X,Y,A,B,D)")
            app.waitUntil("the rows show it, they are ${rows()}") { rows() == listOf("Plans", "C", "Ideas", "X", "Y", "A", "B", "D") }
            waitForSelection("A", "B", "D")
            // Between two rows: together, in their order
            scene.drag(listOf(scene.on("D"), scene.between("X", "Y")), steps = 20)
            waitForOutline("Plans(C) Ideas(X,A,B,D,Y)")
            // After a row: the first lands after it, each next after the one before
            app.ui {
                val carried = listOf("A", "B", "D").map { name -> tree.nodes.first { it.name == name }.content }
                val c = tree.nodes.first { it.name == "C" }.content
                viewModel.onActionClick(ActionBarAction.DropExplorerItems(carried, ExplorerDrop.Beside(c, isAfter = true)))
            }
            waitForOutline("Plans(C,A,B,D) Ideas(X,Y)")
        }
    }

    @Test
    fun aTargetThatCannotTakeOneOfThemTakesNone() = runBlocking {
        val box = container("Box")
        val plans = folderIn(null, "Plans")
        noteIn(plans, "A")
        folderIn(null, "Ideas")
        folderIn(null, "Other")
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Box", "Plans", "Ideas", "Other") }
            app.settle()
            scene.open("Plans")
            scene.clickRow("A")
            scene.commandClick("Ideas")
            waitForSelection("A", "Ideas")
            // A folder goes in no folder: neither moves
            scene.drag(listOf(scene.on("A"), scene.on("Ideas")), steps = 20)
            app.settle()
            assertEquals("Box() Plans(A) Ideas() Other()", outline())
            // Nor onto another folder, which would take the note alone
            scene.drag(listOf(scene.on("A"), scene.on("Other")), steps = 20)
            app.settle()
            assertEquals("Box() Plans(A) Ideas() Other()", outline())
            waitForSelection("A", "Ideas")
            // Déplacer says so, and moves nothing
            app.noteeManager.snackbars.clear()
            app.ui {
                val other = tree.nodes.first { it.name == "Other" }.content
                viewModel.onActionClick(ActionBarAction.MoveExplorerSelectionInto(other))
            }
            app.waitUntil("a word says so") { app.noteeManager.snackbars.isNotEmpty() }
            assertEquals("Box() Plans(A) Ideas() Other()", outline())
            // A container takes them both
            scene.drag(listOf(scene.on("A"), scene.on("Box")), steps = 20)
            waitForOutline("Box(Ideas(),A) Plans() Other()")
            assertEquals(box.id, repository.getAllFoldersFlow().first().single { it.name == "Ideas" }.containerId)
        }
    }

    @Test
    fun thePhonesSelectionModeStartsFromTheRowsMenuAndBackLeavesIt() = runBlocking {
        explorer(width = 400).use { scene ->
            scene.twoOpenFolders()
            // A long press that lifts: the row's menu, with Sélectionner
            scene.touch(listOf(scene.on("A")), isLongPress = true)
            app.waitUntil("the menu opens") { scene.popupCount == 1 }
            assertTrue("Select" in scene.popupTexts.map { it.first })
            scene.choose("Select")
            app.waitUntil("the mode is on") { viewModel.explorerPickingStateFlow.value }
            waitForSelection("A")
            // A tap takes a row or leaves it, and opens nothing
            scene.touch(listOf(scene.on("C")))
            scene.touch(listOf(scene.on("Y")))
            waitForSelection("A", "C", "Y")
            scene.touch(listOf(scene.on("A")))
            waitForSelection("C", "Y")
            app.waitUntil("the bar says how many") { scene.boundsOf(text("2 notes")) != null }
            // Back leaves the mode, through the bar's own back handler
            scene.back()
            app.waitUntil("the mode is off") { !viewModel.explorerPickingStateFlow.value }
            waitForSelection()

            // Again, then Déplacer into Plans
            scene.touch(listOf(scene.on("X")), isLongPress = true)
            app.waitUntil("the menu opens") { scene.popupCount == 1 }
            scene.choose("Select")
            scene.touch(listOf(scene.on("Y")))
            waitForSelection("X", "Y")
            scene.clickOn(text("Move"))
            app.waitUntil("the places show") { scene.popupCount == 1 }
            scene.choose("Plans")
            waitForOutline("Plans(A,B,C,D,X,Y) Ideas()")
            app.waitUntil("the mode is off") { !viewModel.explorerPickingStateFlow.value }

            // Then Supprimer from the bar
            app.waitUntil("Plans shows its notes, rows are ${rows()}") { "X" in rows() }
            app.settle()
            scene.touch(listOf(scene.on("A")), isLongPress = true)
            app.waitUntil("the menu opens") { scene.popupCount == 1 }
            scene.choose("Select")
            scene.touch(listOf(scene.on("B")))
            waitForSelection("A", "B")
            scene.clickOn(text("Delete"))
            assertEquals("2 notes", confirmTheQuestion())
            waitForOutline("Plans(C,D,X,Y) Ideas()")
            app.waitUntil("the mode is off") { !viewModel.explorerPickingStateFlow.value }

            // One row selected, then Supprimer: the question a note asks alone, and the mode ends
            app.waitUntil("Plans shows its notes, rows are ${rows()}") { "C" in rows() && "A" !in rows() }
            app.settle()
            scene.touch(listOf(scene.on("C")), isLongPress = true)
            app.waitUntil("the menu opens") { scene.popupCount == 1 }
            scene.choose("Select")
            waitForSelection("C")
            scene.clickOn(text("Delete"))
            app.waitUntil("a question is asked") { app.noteeManager.dialogs.isNotEmpty() }
            assertEquals(Res.string.dialog_box_title_delete_note, app.noteeManager.dialogs.single().dialogTitleResourceId)
            confirmTheQuestion()
            waitForOutline("Plans(D,X,Y) Ideas()")
            app.waitUntil("the mode is off") { !viewModel.explorerPickingStateFlow.value }
            waitForSelection()
        }
    }
}
