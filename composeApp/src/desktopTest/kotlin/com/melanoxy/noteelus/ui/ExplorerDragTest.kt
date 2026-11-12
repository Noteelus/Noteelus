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
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Rows of the explorer dragged by the pointer, as the user does it: each move's result in the
// database and its order, the ones refused, a closed folder that opens, Esc, the sort, a finger
class ExplorerDragTest {

    private val app = EditorTestApp()
    private val repository = app.noteRepository
    private lateinit var tree: Tree<ExplorerElement>

    @AfterTest
    fun tearDown() = app.close()

    private suspend fun container(name: String): ContainerEntity =
        repository.getContainerById(repository.createContainer(name, ContainerColor.Blue)).first()!!

    private suspend fun folderIn(container: ContainerEntity?, name: String): FolderEntity =
        repository.getFolderById(repository.createFolder(FolderEntity(name = name, containerId = container?.id))).first()!!

    private suspend fun noteIn(place: NotePlace, title: String): NoteEntity {
        val id = repository.createNewNote(place)
        repository.renameNote(id, title)
        return repository.getNoteById(id).first()!!
    }

    private suspend fun noteIn(folder: FolderEntity, title: String) = noteIn(NotePlace.Folder(folder.id), title)

    // The tree in the database, in the order shown: « Box(Inside(a,b),c) Loose(d) »
    private suspend fun outline(): String {
        val notesTree: NotesTree = repository.getNotesTreeFlow().first()
        fun FolderBranch.text() = "${folder.name}(${notes.joinToString(",") { it.title }})"
        return (notesTree.containers.map { branch ->
            "${branch.container.name}(${(branch.folders.map { it.text() } + branch.notes.map { it.title }).joinToString(",")})"
        } + notesTree.folders.map { it.text() }).joinToString(" ")
    }

    private fun explorer(width: Int = 800) = TestScene(width = width) {
        NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) { tree = it } } }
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

    private fun text(value: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == value } == true }

    private fun TestScene.row(name: String): Rect = checkNotNull(boundsOf(text(name))) { "no row $name" }

    private fun TestScene.on(name: String) = row(name).center

    // The line between two rows, at the name's left
    private fun TestScene.between(above: String, below: String): Offset {
        val top = row(above)
        return Offset(top.center.x, (top.bottom + row(below).top) / 2)
    }

    private fun TestScene.dragTo(from: String, to: Offset) = drag(listOf(on(from), to), steps = 20)

    // Opens these rows, one after the other, with a click on each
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

    private suspend fun waitForOutline(expected: String) =
        app.waitUntil("the tree is $expected, it is ${outline()}") { outline() == expected }

    // The explorer shows the rows a moment after the database has them
    private suspend fun waitForRows(vararg expected: String) =
        app.waitUntil("the rows are ${expected.toList()}, they are ${rows()}") { rows() == expected.toList() }

    @Test
    fun aNoteDroppedOntoAnotherFolderGoesLastThereAndIsHighlightedThere() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "Plan")
        val ideas = folderIn(null, "Ideas")
        noteIn(ideas, "First")
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Plans", "Ideas") }
            app.settle()
            scene.open("Plans")
            scene.dragTo("Plan", scene.on("Ideas"))
            waitForOutline("Plans() Ideas(First,Plan)")
            app.waitUntil("the note is highlighted where it landed, rows are ${rows()}") {
                highlighted() == "Plan" && rows() == listOf("Plans", "Ideas", "First", "Plan")
            }
        }
    }

    @Test
    fun aCutRowMovedByADragNoLongerWaitsForColler() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "Plan")
        folderIn(null, "Ideas")
        val viewModel = app.sharedComponentViewModel
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Plans", "Ideas") }
            app.settle()
            scene.open("Plans")
            scene.clickOn(text("Plan"))
            app.waitUntil("Plan is highlighted") { highlighted() == "Plan" }
            app.ui { viewModel.actionBarUiState.onActionClick(ActionBarAction.CutExplorerSelectedItem) }
            app.waitUntil("Plan is cut") { viewModel.explorerClipboardStateFlow.value?.isCut == true }
            scene.dragTo("Plan", scene.on("Ideas"))
            waitForOutline("Plans() Ideas(Plan)")
            app.waitUntil("the cut is over") { viewModel.explorerClipboardStateFlow.value == null }
        }
    }

    @Test
    fun aNoteDroppedBetweenTwoRowsLandsThereInItsFolderOrAnother() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "A")
        noteIn(plans, "B")
        noteIn(plans, "C")
        val ideas = folderIn(null, "Ideas")
        noteIn(ideas, "X")
        noteIn(ideas, "Y")
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Plans", "Ideas") }
            app.settle()
            scene.open("Plans", "Ideas")
            scene.dragTo("C", scene.between("A", "B"))
            waitForOutline("Plans(A,C,B) Ideas(X,Y)")
            waitForRows("Plans", "A", "C", "B", "Ideas", "X", "Y")
            scene.dragTo("A", scene.between("X", "Y"))
            waitForOutline("Plans(C,B) Ideas(X,A,Y)")
            waitForRows("Plans", "C", "B", "Ideas", "X", "A", "Y")
            // Just under the folder's row: first in it
            scene.dragTo("Y", scene.between("Plans", "C"))
            waitForOutline("Plans(Y,C,B) Ideas(X,A)")
        }
    }

    @Test
    fun foldersAndContainersMoveAsTheirLevelsAllow() = runBlocking {
        val box = container("Box")
        val inside = folderIn(box, "Inside")
        noteIn(inside, "In")
        container("Shelf")
        folderIn(null, "Loose")
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Box", "Shelf", "Loose") }
            app.settle()
            // A folder onto a container, then out of it by the root's empty space
            scene.dragTo("Loose", scene.on("Shelf"))
            waitForOutline("Box(Inside(In)) Shelf(Loose())")
            app.waitUntil("Shelf opens to show it, rows are ${rows()}") { highlighted() == "Loose" }
            waitForRows("Box", "Shelf", "Loose")
            scene.dragTo("Loose", Offset(scene.on("Loose").x, 560f))
            waitForOutline("Box(Inside(In)) Shelf() Loose()")
            app.waitUntil("Loose is at the root, highlighted") { highlighted() == "Loose" && rows() == listOf("Box", "Shelf", "Loose") }
            app.settle()
            // A container between containers
            scene.dragTo("Shelf", Offset(scene.on("Box").x, scene.row("Box").top - 2f))
            waitForOutline("Shelf() Box(Inside(In)) Loose()")
            waitForRows("Shelf", "Box", "Loose")
            // A folder between the folders of a container
            scene.open("Box")
            scene.dragTo("Loose", scene.between("Box", "Inside"))
            waitForOutline("Shelf() Box(Loose(),Inside(In))")
        }
    }

    @Test
    fun whatCannotBeMovesNothing() = runBlocking {
        val box = container("Box")
        container("Shelf")
        val plans = folderIn(null, "Plans")
        noteIn(plans, "Plan")
        folderIn(null, "Ideas")
        val before = "Box() Shelf() Plans(Plan) Ideas()"
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Box", "Shelf", "Plans", "Ideas") }
            app.settle()
            scene.open("Plans")
            // A note onto its own folder, onto itself, onto the root's empty space
            scene.dragTo("Plan", scene.on("Plans"))
            scene.dragTo("Plan", Offset(scene.on("Plan").x, scene.on("Plan").y + 3f))
            scene.dragTo("Plan", Offset(scene.on("Plan").x, 560f))
            // A drop out of the list
            scene.drag(listOf(scene.on("Plan"), Offset(scene.on("Plan").x, 560f), Offset(790f, 560f)))
            app.settle()
            assertEquals(before, outline())
            assertEquals(box.name, repository.getAllContainersFlow().first().first().name)
        }
    }

    @Test
    fun aClosedFolderOpensWhenThePointerRestsOnItAndEscMovesNothing() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "Plan")
        val ideas = folderIn(null, "Ideas")
        noteIn(ideas, "First")
        noteIn(ideas, "Second")
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Plans", "Ideas") }
            app.settle()
            scene.open("Plans")
            val start = scene.on("Plan")
            val ideasRow = scene.on("Ideas")
            scene.press(start)
            scene.moveHeld(start, ideasRow, steps = 20)
            app.waitUntil("Ideas opens under the pointer, rows are ${rows()}") { "Second" in rows() }
            // Then Esc: the rest of the gesture lands nowhere
            scene.pressKey(Key.Escape)
            scene.moveHeld(ideasRow, scene.between("First", "Second"), steps = 5)
            scene.release(scene.between("First", "Second"))
            app.settle()
            assertEquals("Plans(Plan) Ideas(First,Second)", outline())

            // Again, dropped between the notes the folder showed
            scene.press(scene.on("Plan"))
            scene.moveHeld(scene.on("Plan"), scene.between("First", "Second"), steps = 20)
            scene.release(scene.between("First", "Second"))
            waitForOutline("Plans() Ideas(First,Plan,Second)")
        }
    }

    @Test
    fun underNomADropBetweenRowsTurnsToTheManualOrderAndADropOntoAFolderKeepsNom() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "Beta")
        noteIn(plans, "Alpha")
        val ideas = folderIn(null, "Ideas")
        noteIn(ideas, "Gamma")
        app.userPreferencesRepository.setSortMode(SortMode.Name)
        explorer().use { scene ->
            app.waitUntil("the rows show sorted") { rows() == listOf("Ideas", "Plans") }
            app.settle()
            scene.open("Ideas", "Plans")
            app.waitUntil("sorted by name") { rows() == listOf("Ideas", "Gamma", "Plans", "Alpha", "Beta") }
            scene.dragTo("Gamma", scene.on("Plans"))
            waitForOutline("Ideas() Plans(Alpha,Beta,Gamma)")
            waitForRows("Ideas", "Plans", "Alpha", "Beta", "Gamma")
            assertEquals(SortMode.Name, app.userPreferencesRepository.userPreferencesFlow.first().sortMode)

            scene.dragTo("Gamma", scene.between("Plans", "Alpha"))
            waitForOutline("Ideas() Plans(Gamma,Alpha,Beta)")
            assertEquals(SortMode.Manual, app.userPreferencesRepository.userPreferencesFlow.first().sortMode)
        }
    }

    @Test
    fun theOpenNoteMovedKeepsItsPlaceInTheEditor() = runBlocking {
        val plans = folderIn(null, "Plans")
        val plan = noteIn(plans, "Plan")
        val box = container("Box")
        explorer().use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Box", "Plans") }
            app.settle()
            scene.open("Plans")
            scene.clickOn(text("Plan"))
            app.waitUntil("the note opens") { repository.noteEditorSession.editorStateFlow.value.noteId == plan.id }
            scene.dragTo("Plan", scene.on("Box"))
            waitForOutline("Box(Plan) Plans()")
            app.waitUntil("the editor knows the note's new place") {
                repository.noteEditorSession.editorStateFlow.value.let { it.noteId == plan.id && it.containerId == box.id && it.folderId == null }
            }
        }
    }

    @Test
    fun aFingerDragsAfterALongPressAndALongPressAloneOpensTheMenu() = runBlocking {
        val plans = folderIn(null, "Plans")
        noteIn(plans, "Plan")
        folderIn(null, "Ideas")
        explorer(width = 400).use { scene ->
            app.waitUntil("the rows show") { rows() == listOf("Plans", "Ideas") }
            app.settle()
            scene.open("Plans")
            // A plain touch that moves scrolls, and moves nothing
            scene.touch(listOf(scene.on("Plan"), scene.on("Ideas")))
            app.settle()
            assertEquals("Plans(Plan) Ideas()", outline())
            // A long press, then the move
            scene.touch(listOf(scene.on("Plan"), scene.on("Ideas")), isLongPress = true)
            waitForOutline("Plans() Ideas(Plan)")
            // A long press that lifts where it went down: the row's menu, and nothing moves
            app.waitUntil("Ideas shows its note") { "Plan" in rows() }
            app.settle()
            scene.touch(listOf(scene.on("Ideas")), isLongPress = true)
            app.waitUntil("the row's menu opens") { scene.popupCount == 1 }
            assertEquals("Plans() Ideas(Plan)", outline())
        }
    }
}
