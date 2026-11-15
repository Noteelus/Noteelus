package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.BonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.fades
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_new_note
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Containers through the explorer: its bar, its rows' menus, Copier, Couper and Coller, the
// search, the favourites filter and the sorts inside each level
class ExplorerContainerTest {

    private val app = EditorTestApp()
    private val viewModel = app.sharedComponentViewModel
    private val repository = app.noteRepository
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
        app.close()
    }

    // ---- WHAT THE USER DOES ----

    private suspend fun container(name: String, color: ContainerColor = ContainerColor.Grey): ContainerEntity =
        repository.getContainerById(repository.createContainer(name, color)).first()!!

    private suspend fun folderIn(container: ContainerEntity?, name: String): FolderEntity =
        repository.getFolderById(repository.createFolder(FolderEntity(name = name, containerId = container?.id))).first()!!

    private suspend fun noteIn(place: NotePlace, title: String): NoteEntity {
        val id = repository.createNewNote(place)
        repository.renameNote(id, title)
        return repository.getNoteById(id).first()!!
    }

    private fun element(container: ContainerEntity) = ContainerElement(container.id, container.name, emptyList(), container)
    private fun element(folder: FolderEntity) = FolderElement(folder.id, folder.name, emptyList(), folder)
    private fun element(note: NoteEntity, folder: FolderEntity? = null) = NoteElement(note.id, note.title, folder, note)

    private fun highlight(element: ExplorerElement?) = app.ui { viewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(element)) }

    private suspend fun click(action: ActionBarAction) {
        app.noteeManager.snackbars.clear()
        app.ui { viewModel.onActionClick(action) }
        app.settle()
    }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    // The last dialog's own fields, drawn alone: its name typed, then a colour dot clicked
    private suspend fun fillTheDialog(name: String, colorName: String? = null) {
        app.waitUntil("a dialog is shown") { app.noteeManager.dialogs.isNotEmpty() }
        val dialog = app.noteeManager.dialogs.last()
        TestScene { NoteeTheme { dialog.additionalContent!!() } }.use { scene ->
            app.settle()
            val field = scene.textFields.single().second
            scene.clickAt(field.x, field.y)
            app.settle()
            scene.typeText(name)
            colorName?.let { scene.clickOn(described(it)) }
            app.settle()
        }
        withContext(Dispatchers.Main) { dialog.onConfirmation() }
        app.noteeManager.dialogs.clear()
        app.settle()
    }

    private fun described(name: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true }

    private fun text(value: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == value } == true }

    private fun SemanticsNode.isSelected() = config.getOrNull(SemanticsProperties.Selected) == true
    private fun SemanticsNode.isDisabled() = config.contains(SemanticsProperties.Disabled)

    private suspend fun liveContainers() = repository.getAllContainersFlow().first()

    // ---- THE BAR ----

    @Test
    fun nouveauConteneurMakesAContainerWithTheNameAndTheColourChosen() = runBlocking {
        click(ActionBarAction.CreateNewContainer)
        fillTheDialog("Work", colorName = "Green")

        val made = liveContainers().single()
        assertEquals("Work", made.name)
        assertEquals(ContainerColor.Green, made.color)
    }

    @Test
    fun withAContainerHighlightedNouveauDossierAndNouvelleNoteGoInIt() = runBlocking {
        val work = container("Work")
        highlight(element(work))

        click(ActionBarAction.CreateNewFolder)
        fillTheDialog("Plans")
        click(ActionBarAction.CreateNewNote)

        val tree = repository.getNotesTreeFlow().first()
        assertEquals(listOf("Plans"), tree.containers.single().folders.map { it.folder.name })
        assertEquals(1, tree.containers.single().notes.size, "the note is directly in the container")
        assertEquals(emptyList(), tree.folders)
    }

    @Test
    fun aFolderHighlightedInAContainerTakesTheNewFolderBesideIt() = runBlocking {
        val work = container("Work")
        val plans = folderIn(work, "Plans")
        highlight(element(plans).copy(container = work))

        click(ActionBarAction.CreateNewFolder)
        fillTheDialog("Ideas")

        assertEquals(listOf("Plans", "Ideas"), repository.getNotesTreeFlow().first().containers.single().folders.map { it.folder.name })
    }

    // ---- COPIER, COUPER, COLLER ----

    @Test
    fun couperAndCollerMoveAFolderIntoAContainerThenBackToTheRoot() = runBlocking {
        val work = container("Work")
        val loose = folderIn(null, "Loose")
        noteIn(NotePlace.Folder(loose.id), "Inside")
        val other = folderIn(null, "Other")

        highlight(element(loose))
        click(ActionBarAction.CutExplorerSelectedItem)
        highlight(element(work))
        click(ActionBarAction.PasteExplorerSelectedItem)

        var tree = repository.getNotesTreeFlow().first()
        assertEquals(listOf("Loose"), tree.containers.single().folders.map { it.folder.name })
        assertEquals(listOf("Inside"), tree.containers.single().folders.single().notes.map { it.title })
        assertEquals(listOf("Other"), tree.folders.map { it.folder.name })

        highlight(element(repository.getFolderById(loose.id).first()!!).copy(container = work))
        click(ActionBarAction.CutExplorerSelectedItem)
        highlight(element(other))
        click(ActionBarAction.PasteExplorerSelectedItem)

        tree = repository.getNotesTreeFlow().first()
        assertEquals(emptyList(), tree.containers.single().folders)
        assertEquals(setOf("Loose", "Other"), tree.folders.map { it.folder.name }.toSet())
        assertEquals(emptyList(), snackbars())
    }

    @Test
    fun couperAndCollerMoveANoteDirectlyIntoAContainerThenIntoAnotherOnesFolder() = runBlocking {
        val work = container("Work")
        val home = container("Home")
        val recipes = folderIn(home, "Recipes")
        val loose = folderIn(null, "Loose")
        val note = noteIn(NotePlace.Folder(loose.id), "Soup")

        highlight(element(note, loose))
        click(ActionBarAction.CutExplorerSelectedItem)
        highlight(element(work))
        click(ActionBarAction.PasteExplorerSelectedItem)

        var moved = repository.getNoteById(note.id).first()!!
        assertEquals(work.id, moved.containerId)
        assertNull(moved.folderId)

        highlight(element(moved))
        click(ActionBarAction.CutExplorerSelectedItem)
        highlight(element(recipes).copy(container = home))
        click(ActionBarAction.PasteExplorerSelectedItem)

        moved = repository.getNoteById(note.id).first()!!
        assertEquals(recipes.id, moved.folderId)
        assertNull(moved.containerId)
        assertEquals(note.uuid, moved.uuid)
    }

    @Test
    fun copierOnAContainerCopiesItWithAllItHoldsAsItsCopie() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        val work = container("Travail", ContainerColor.Coral)
        noteIn(NotePlace.Folder(folderIn(work, "Projets").id), "Plan")
        noteIn(NotePlace.Container(work.id), "Idée")

        highlight(element(work))
        click(ActionBarAction.CopyExplorerSelectedItem)
        click(ActionBarAction.PasteExplorerSelectedItem)

        val copy = repository.getNotesTreeFlow().first().containers.last()
        assertEquals("Travail (copie)", copy.container.name)
        assertEquals(ContainerColor.Coral, copy.container.color)
        assertEquals(listOf("Projets"), copy.folders.map { it.folder.name })
        assertEquals(listOf("Plan"), copy.folders.single().notes.map { it.title })
        assertEquals(listOf("Idée"), copy.notes.map { it.title })
    }

    // ---- RENAME, MOVE, DELETE ----

    @Test
    fun renommerAndMonterActOnTheContainer() = runBlocking {
        container("First")
        val second = container("Second")

        highlight(element(second))
        click(ActionBarAction.EditExplorerSelectedItem)
        fillTheDialog(" box") // typed after the name the field starts with
        click(ActionBarAction.MoveExplorerSelectedItemUp)

        assertEquals(listOf("Second box", "First"), liveContainers().map { it.name })
    }

    @Test
    fun supprimerAsksFirstSayingHowManyNotesGoToTheCorbeille() = runBlocking {
        val work = container("Work")
        noteIn(NotePlace.Folder(folderIn(work, "Plans").id), "One")
        noteIn(NotePlace.Container(work.id), "Two")

        highlight(element(work))
        click(ActionBarAction.DeleteExplorerSelectedItem)
        app.waitUntil("the question is asked") { app.noteeManager.dialogs.isNotEmpty() }
        assertEquals("“Work” and its 2 notes will go to the Trash.", app.noteeManager.dialogs.single().dialogTextArgument)
        assertEquals(1, liveContainers().size, "nothing is deleted before the answer")

        app.confirmDialog()
        app.waitUntil("the container is gone") { liveContainers().isEmpty() }
        assertEquals(setOf("One", "Two"), repository.getTrashFlow().first().map { it.title }.toSet())
    }

    // ---- THE TREE ON THE SCREEN ----

    private fun explorerScene(onTree: (Tree<ExplorerElement>) -> Unit) = TestScene {
        NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(viewModel.actionBarUiState) { onTree(it) } } }
    }

    private fun rowsOf(tree: Tree<ExplorerElement>): List<String> {
        var names = emptyList<String>()
        app.ui { names = tree.nodes.map { it.name } }
        return names
    }

    @Test
    fun theSearchAndTheFavouritesShowANoteUnderItsContainerAndFolder() = runBlocking {
        val home = container("Home")
        val recipes = folderIn(home, "Recipes")
        val soup = noteIn(NotePlace.Folder(recipes.id), "Été soup")
        noteIn(NotePlace.Container(home.id), "Shopping")
        noteIn(NotePlace.Folder(folderIn(null, "Loose").id), "Other")
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { screen ->
            app.waitUntil("the rows show, they are ${rowsOf(tree)}") { rowsOf(tree) == listOf("Home", "Loose") }

            val search = screen.textFields.single().second
            screen.clickAt(search.x, search.y)
            screen.typeText("ete")
            app.waitUntil("the note found shows under its container and folder, rows are ${rowsOf(tree)}") {
                rowsOf(tree) == listOf("Home", "Recipes", "Été soup")
            }

            screen.pressKey(androidx.compose.ui.input.key.Key.Escape)
            repository.setFavorite(soup.id, true)
            app.ui { viewModel.actionBarUiState.onToggleFavouritesOnly() }
            app.waitUntil("only the favourite shows, rows are ${rowsOf(tree)}") {
                rowsOf(tree) == listOf("Home", "Recipes", "Été soup")
            }
        }
    }

    @Test
    fun nomSortsEachLevelOnItsOwnAndAContainerOpensAsAFolder() = runBlocking {
        val zeta = container("Zeta")
        container("Alpha")
        folderIn(zeta, "b folder")
        folderIn(zeta, "a folder")
        noteIn(NotePlace.Container(zeta.id), "A note")
        folderIn(null, "Root")
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { screen ->
            app.waitUntil("the rows show") { rowsOf(tree) == listOf("Zeta", "Alpha", "Root") }
            app.settle() // the open rows of last time are put back first

            screen.clickOn(text("Zeta"))
            app.waitUntil("the container opens, rows are ${rowsOf(tree)}") {
                rowsOf(tree) == listOf("Zeta", "b folder", "a folder", "A note", "Alpha", "Root")
            }
            app.waitUntil("the open container is remembered by its kind") {
                app.userPreferencesRepository.userPreferencesFlow.first().explorerOpenFolderIds == "c${zeta.id}"
            }

            app.userPreferencesRepository.setSortMode(com.melanoxy.noteelus.data.local.domain.model.SortMode.Name)
            app.waitUntil("each level is sorted, rows are ${rowsOf(tree)}") {
                rowsOf(tree) == listOf("Alpha", "Zeta", "a folder", "b folder", "A note", "Root")
            }
        }
    }

    @Test
    fun aRightClickOnAContainerOpensItsMenuAndADotChangesItsColour() = runBlocking {
        val work = container("Work", ContainerColor.Green)
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { screen ->
            app.waitUntil("the row shows") { rowsOf(tree) == listOf("Work") }
            val row = screen.boundsOf(text("Work"))!!

            // On the Mac a long press only selects, as before: the menu is a right click's
            screen.longPressAt(row.center.x, row.center.y)
            app.settle()
            assertEquals(0, screen.popupCount, "a long press opens no menu on the desktop")

            screen.rightClickAt(row.center.x, row.center.y)
            app.waitUntil("the menu opens") { screen.popupCount == 1 }
            assertEquals(
                listOf("Rename", "Colour", "New folder", "New note", "Copy", "Cut", "Paste", "Delete"),
                screen.popupTexts.map { it.first },
            )
            assertNotNull(screen.boundsOf { described("Green")(it) && it.isSelected() }, "the container's own colour is ringed")
            assertNull(screen.boundsOf { described("Coral")(it) && it.isSelected() }, "and no other")
            assertNotNull(screen.boundsOf { text("Paste")(it) && it.isDisabled() }, "Paste is greyed while nothing was copied")

            screen.clickOn(text("Copy"))
            app.waitUntil("the container is copied") { viewModel.explorerClipboardStateFlow.value?.element?.key == "c${work.id}" }
            screen.clockMillis += 1_000 // the menu's fade ends
            app.settle()
            screen.rightClickAt(row.center.x, row.center.y)
            app.waitUntil("the menu opens again with Paste offered") {
                screen.boundsOf { text("Paste")(it) && !it.isDisabled() } != null
            }

            screen.clickOn(described("Violet"))
            app.waitUntil("the colour is stored") { repository.getContainerById(work.id).first()!!.color == ContainerColor.Violet }
        }
    }

    @Test
    fun aRightClickOnAFolderOffersWhatAFolderCanDoAndItsNewNoteGoesInIt() = runBlocking {
        val plans = folderIn(null, "Plans")
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { screen ->
            app.waitUntil("the row shows") { rowsOf(tree) == listOf("Plans") }
            val row = screen.boundsOf(text("Plans"))!!
            screen.rightClickAt(row.center.x, row.center.y)
            app.waitUntil("the menu opens") { screen.popupCount == 1 }
            assertEquals(
                listOf("Rename", "New note", "Copy", "Cut", "Paste", "Delete"),
                screen.popupTexts.map { it.first },
            )

            screen.clickOn(text("New note"))
            app.waitUntil("the note is made in the folder") {
                repository.getNotesAssociatedWithAFolderFlow(plans.id).first().size == 1
            }
        }
    }

    // A container and a folder can have the same id: only the one stored as open opens. A folder
    // in a container opens once the container is open
    @Test
    fun theOpenContainersAndFoldersComeBackByTheirKind() = runBlocking {
        val work = container("Work")
        val plans = folderIn(work, "Plans")
        noteIn(NotePlace.Folder(plans.id), "Deep")
        val ideas = folderIn(work, "Ideas")
        noteIn(NotePlace.Folder(ideas.id), "Bright")
        assertEquals(work.id, plans.id, "the ids of the two kinds start at the same number")
        app.userPreferencesRepository.setExplorerOpenFolderIds(folderIds = setOf(ideas.id), containerIds = setOf(work.id))
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { _ ->
            app.waitUntil("the container and its open folder show, rows are ${rowsOf(tree)}") {
                rowsOf(tree) == listOf("Work", "Plans", "Ideas", "Bright")
            }
        }
    }

    @Test
    fun montrerLaNoteOuverteOpensItsContainerAndFolderToIt() = runBlocking {
        val work = container("Work")
        val plans = folderIn(work, "Plans")
        val note = noteIn(NotePlace.Folder(plans.id), "Deep")
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { _ ->
            app.waitUntil("the row shows") { rowsOf(tree) == listOf("Work") }
            repository.noteEditorSession.openNote(note.id)
            app.settle()

            click(ActionBarAction.FocusSelectedExplorerElementOnExplorer)
            app.waitUntil("the note is shown and highlighted, rows are ${rowsOf(tree)}") {
                var highlighted = emptyList<String>()
                app.ui { highlighted = tree.selectedNodes.map { it.name } }
                rowsOf(tree) == listOf("Work", "Plans", "Deep") && highlighted == listOf("Deep")
            }
        }
    }

    @Test
    fun montrerLaNoteOuverteOpensTheContainerOfANoteKeptDirectlyInIt() = runBlocking {
        val work = container("Work")
        folderIn(work, "Plans")
        val note = noteIn(NotePlace.Container(work.id), "Loose")
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { _ ->
            app.waitUntil("the row shows") { rowsOf(tree) == listOf("Work") }
            repository.noteEditorSession.openNote(note.id)
            app.settle()

            click(ActionBarAction.FocusSelectedExplorerElementOnExplorer)
            app.waitUntil("the note is shown and highlighted, rows are ${rowsOf(tree)}") {
                var highlighted = emptyList<String>()
                app.ui { highlighted = tree.selectedNodes.map { it.name } }
                rowsOf(tree) == listOf("Work", "Plans", "Loose") && highlighted == listOf("Loose")
            }
        }
    }

    // The container's colour runs down all it holds and nowhere else; its box takes the colour too
    @Test
    fun theBarOfTheColourRunsDownAllTheContainerHoldsAndAllOfItFadesOnceCut() = runBlocking {
        val work = container("Work", ContainerColor.Coral)
        noteIn(NotePlace.Folder(folderIn(work, "Plans").id), "Deep")
        noteIn(NotePlace.Container(work.id), "Loose")
        noteIn(NotePlace.Folder(folderIn(null, "Root").id), "Other")
        app.userPreferencesRepository.setExplorerOpenFolderIds(
            folderIds = repository.getNotesTreeFlow().first().let { t -> (t.containers.single().folders + t.folders).map { it.folder.id }.toSet() },
            containerIds = setOf(work.id),
        )
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { _ ->
            app.waitUntil("every row shows, they are ${rowsOf(tree)}") {
                rowsOf(tree) == listOf("Work", "Plans", "Deep", "Loose", "Root", "Other")
            }
            // The explorer's own style, read where it is made
            lateinit var style: BonsaiStyle<ExplorerElement>
            TestScene { NoteeTheme { style = ExplorerBonsaiStyle() } }.use { app.settle() }
            val coral = containerSwatchOf(ContainerColor.Coral)
            var bars = emptyList<Any?>()
            var tints = emptyList<Any?>()
            app.ui {
                bars = tree.nodes.map { style.nodeBarColor(it) }
                tints = tree.nodes.map { style.nodeIconTint(it) }
            }
            assertEquals(listOf(null, coral, coral, coral, null, null), bars)
            assertEquals(listOf(coral, null, null, null, null, null), tints)

            highlight(element(work))
            click(ActionBarAction.CutExplorerSelectedItem)
            val clipboard = viewModel.explorerClipboardStateFlow.value
            var faded = emptyList<Boolean>()
            app.ui { faded = tree.nodes.map { clipboard.fades(it.content) } }
            assertEquals(listOf(true, true, true, true, false, false), faded)
        }
    }

    // ---- ONE STORY, ROW BY ROW ----

    // A right click on the row, a choice in its menu, then the menu fades out before the next one
    private suspend fun TestScene.choose(row: String, choice: (SemanticsNode) -> Boolean) {
        val bounds = checkNotNull(boundsOf(text(row))) { "no row $row" }
        rightClickAt(bounds.center.x, bounds.center.y)
        app.waitUntil("the menu of $row opens") { popupCount == 1 }
        clickOn(choice)
        app.settle() // the fade starts at the time of the frames, which stands still until moved
        clockMillis += 1_000
        app.waitUntil("the menu of $row is gone") { popupCount == 0 }
    }

    // A container made, coloured and filled, a note cut out of it, the container deleted, then a
    // note back from the Corbeille: the rows shown are right after each step. A note is never at
    // the root itself, so « the root » is a folder there
    @Test
    fun aContainerMadeFilledEmptiedDeletedAndRestoredShowsTheRightRowsAtEachStep() = runBlocking {
        val inbox = folderIn(null, "Inbox")
        lateinit var tree: Tree<ExplorerElement>
        explorerScene { tree = it }.use { screen ->
            suspend fun assertRows(step: String, vararg rows: String) =
                app.waitUntil("$step: the rows are ${rows.toList()}, they are ${rowsOf(tree)}") { rowsOf(tree) == rows.toList() }
            assertRows("at first", "Inbox")
            app.settle() // the open rows of last time are put back first

            click(ActionBarAction.CreateNewContainer)
            fillTheDialog("Work")
            assertRows("a new container comes before the root's folders", "Work", "Inbox")
            val work = liveContainers().single()

            screen.choose("Work", described("Violet"))
            app.waitUntil("the colour is stored") { repository.getContainerById(work.id).first()!!.color == ContainerColor.Violet }

            screen.choose("Work", text("New folder"))
            fillTheDialog("Plans")
            screen.clickOn(text("Work"))
            assertRows("the container opens on its folder", "Work", "Plans", "Inbox")

            screen.choose("Plans", text("New note"))
            screen.choose("Plans", text("New note"))
            screen.clickOn(text("Plans"))
            assertRows("the folder opens on its two notes", "Work", "Plans", "Note 1", "Note 2", "Inbox")
            val (first, second) = repository.getNotesTreeFlow().first().containers.single().folders.single().notes

            screen.choose("Note 1", text("Cut"))
            screen.choose("Inbox", text("Paste"))
            app.waitUntil("the note is in Inbox") { repository.getNoteById(first.id).first()!!.folderId == inbox.id }
            screen.clickOn(text("Inbox"))
            assertRows("the note left Plans for Inbox", "Work", "Plans", "Note 2", "Inbox", "Note 1")

            screen.choose("Work", text("Delete"))
            app.waitUntil("the question is asked") { app.noteeManager.dialogs.isNotEmpty() }
            app.confirmDialog()
            app.noteeManager.dialogs.clear()
            assertRows("the container went with all it held", "Inbox", "Note 1")
            assertEquals(listOf(second.id), repository.getTrashFlow().first().map { it.noteId })

            // As « Restaurer » in Réglages' Corbeille does
            assertTrue(repository.restoreNote(second.id))
            app.waitUntil("the container is back, rows are ${rowsOf(tree)}") { "Work" in rowsOf(tree) }
            click(ActionBarAction.ExpandAllExplorerItems)
            assertRows("the note is back in its folder and container", "Work", "Plans", "Note 2", "Inbox", "Note 1")
            assertEquals(ContainerColor.Violet, liveContainers().single().color, "the container is the same one, its colour kept")
            assertEquals(emptyList(), repository.getTrashFlow().first())
        }
    }

    @Test
    fun nouveauConteneurAutoFocusesTheNameFieldAndEnterConfirms() = runBlocking {
        TestScene { NoteeTheme { App(AppConfiguration(800.dp, 600.dp)) } }.use { screen ->
            app.waitUntil("App listens to events") { app.noteeManager.isListenedTo }
            app.ui { viewModel.onActionClick(ActionBarAction.CreateNewContainer) }
            app.waitUntil("the container name field has focus without clicking") { screen.focusedFieldText != null }
            screen.typeText("Voyages")
            app.waitUntil("typed text reached the field") { screen.focusedFieldText == "Voyages" }
            screen.pressKey(Key.Enter)
            app.waitUntil("Enter creates the container") { liveContainers().any { it.name == "Voyages" } }
        }
    }

    @Test
    fun tabBarPlusCreatesANoteDirectlyInTheOpenNotesContainer() = runBlocking {
        val myNotes = container("MyNotes")
        noteIn(NotePlace.Container(myNotes.id), "Favoris web")
        val idea = noteIn(NotePlace.Container(myNotes.id), "Idea Noteelus")
        val newNoteLabel = getString(Res.string.action_item_new_note)

        TestScene(1000, 700) { NoteeTheme { App(AppConfiguration(1000.dp, 700.dp)) } }.use { screen ->
            app.waitUntil("App listens to events") { app.noteeManager.isListenedTo }
            app.ui { app.noteeManager.setLayoutMode(LayoutMode.Advanced) }
            repository.noteEditorSession.openNote(idea.id)
            app.settle()
            app.waitUntil("tab shows open container note", 2_000) {
                screen.boundsOf(text("Idea Noteelus")) != null
            }

            app.noteeManager.snackbars.clear()
            val tabBounds = checkNotNull(screen.boundsOf(text("Idea Noteelus")))
            screen.hoverAt(tabBounds.right + 28f, tabBounds.center.y)
            app.waitUntil("tab bar + button appears", 2_000) {
                screen.boundsOf(described(newNoteLabel)) != null
            }
            screen.clickOn(described(newNoteLabel))

            app.waitUntil("new note is created inside MyNotes", 2_000) {
                val notesInContainer = repository.getNotesTreeFlow().first()
                    .containers.single { it.container.id == myNotes.id }
                    .notes
                notesInContainer.size == 3
            }
            val notesInContainer = repository.getNotesTreeFlow().first()
                .containers.single { it.container.id == myNotes.id }
                .notes
            assertEquals(3, notesInContainer.size)
            assertTrue(notesInContainer.all { it.containerId == myNotes.id && it.folderId == null })
            assertTrue(snackbars().isEmpty(), "Expected no error snackbar, got ${snackbars()}")
        }
    }
}
