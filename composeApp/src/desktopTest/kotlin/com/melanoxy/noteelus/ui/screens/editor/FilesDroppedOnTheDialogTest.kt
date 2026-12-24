package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.testing.core.dragFilesTo
import com.melanoxy.noteelus.testing.core.dragLeaves
import com.melanoxy.noteelus.testing.core.dropFilesAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_dialog_close
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_add_new_files
import com.melanoxy.noteelus.core.resources.dialog_box_title_add_files
import com.melanoxy.noteelus.core.resources.dialog_box_hint_legend
import com.melanoxy.noteelus.core.resources.dialog_box_text_file_drop
import com.melanoxy.noteelus.core.resources.dialog_box_text_file_supported_or_dropped
import com.melanoxy.noteelus.core.resources.snackbar_join_file_failed
import com.melanoxy.noteelus.core.resources.toolbar_media
import com.melanoxy.noteelus.core.resources.toolbar_undo
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// Files dragged from the Finder or the Explorer onto « Joindre des fichiers »: through the real App,
// with the drag sent to the scene as the window sends it (DraggedFiles.kt). What is dropped on the
// open dialog is what « Ajouter de nouveaux fichiers » would have given back, so the tests compare
// with the picker's own result and with what the picker's tests say (NoteDataLossTest)
class FilesDroppedOnTheDialogTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val files = createTempDirectory().toFile()

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
        files.deleteRecursively()
    }

    private fun fileNamed(name: String, content: String = name): File =
        createTempDirectory(files.toPath()).toFile().resolve(name).apply { writeText(content) }

    private fun scene() = TestScene { App(AppConfiguration(800.dp, 600.dp)) }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private val joinFailed = listOf<NativeText>(NativeText.ResourceText(Res.string.snackbar_join_file_failed))

    // A note, open, and the dialog of the toolbar's Média button over it, to the end of its animation
    private suspend fun TestScene.openTheDialog(content: String = "Texte"): Long {
        val (_, notes) = app.folder("Projets", "Note" to content)
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.waitForEditorText(content)
        showTheDialog()
        return notes.single().id
    }

    private suspend fun TestScene.showTheDialog() {
        app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
        val add = getString(Res.string.dialog_box_confirm_add_new_files)
        app.waitUntil("the dialog is shown") { boundsOf(hasText(add)) != null }
        showTheAnimationsToTheEnd()
    }

    private suspend fun TestScene.showTheAnimationsToTheEnd() {
        app.settle()
        clockMillis += 5_000
        app.settle()
        renderFrame()
    }

    private suspend fun TestScene.isDialogShown() = boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))) != null

    private suspend fun TestScene.saysFormats() = texts.any { it.first == getString(Res.string.dialog_box_text_file_supported_or_dropped) }

    private suspend fun TestScene.saysDrop() = texts.any { it.first == getString(Res.string.dialog_box_text_file_drop) }

    // The description, typed in the dialog's field as the owner types it
    private suspend fun TestScene.typeDescription(text: String) {
        val label = getString(Res.string.dialog_box_hint_legend)
        clickOn { it.config.getOrNull(SemanticsProperties.EditableText) != null && it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == label } == true }
        typeText(text)
        app.settle()
    }

    private suspend fun storedNames(): Map<String, String> =
        app.joinedFiles().associate { it.fileName to it.filePath.substringAfterLast('/') }

    private fun undo() = app.ui {
        app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_undo }.action!!()
    }

    // The stored names are made at random: a note is compared with another by the names the files had
    private fun withTheNamesTheFilesHad(text: String) = text.replace(Regex("""\]\([^)]*\)"""), "]()")

    // The middle of the dialog, and the corners of the window it covers
    private val middle = Offset(400f, 300f)
    private val corners = listOf(Offset(3f, 3f), Offset(797f, 3f), Offset(3f, 597f), Offset(797f, 597f))

    @Test
    fun aFileDroppedOnTheOpenDialogIsAttachedWithTheDescriptionTypedAndTheDialogCloses() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            screen.typeDescription("Ma facture")

            assertTrue(screen.dropFilesAt(listOf(fileNamed("devis.pdf", "pdf")), middle.x, middle.y), "the dialog takes the drop")

            app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
            val joined = app.joinedFiles().single()
            assertEquals("Ma facture", joined.fileDescription)
            assertEquals("pdf", app.fileStorageManager.files.getValue(joined.filePath).decodeToString())
            app.waitForEditorText("![devis](${storedNames().getValue("devis.pdf")})\nTexte")
            screen.showTheAnimationsToTheEnd()
            assertFalse(screen.isDialogShown(), "the dialog closes as after the picker")

            // One step takes it back
            undo()
            app.waitForEditorText("Texte")
        }
    }

    // Several at once: the text is the one the picker writes for the same files, and Annuler takes
    // them back in one step
    @Test
    fun severalFilesDroppedTogetherAreWrittenAsThePickerWritesThemInOneStep() = runBlocking {
        scene().use { screen ->
            val dropped = listOf(fileNamed("a.png"), fileNamed("b.JPG"), fileNamed("son.mp3"), fileNamed("devis.pdf"))
            screen.openTheDialog("Texte")
            assertTrue(screen.dropFilesAt(dropped, middle.x, middle.y))
            app.waitUntil("the four are stored") { app.joinedFiles().size == 4 }
            app.waitUntil("the four are written") { app.editorText.count { it == '!' } == 4 }
            val byDrop = app.editorText
            assertTrue(byDrop.endsWith("Texte"), byDrop)

            undo()
            app.waitForEditorText("Texte")
            // The same four files, brought back by the picker
            app.ui { app.joinFiles(*dropped.toTypedArray()) }
            app.waitUntil("the four are written by the picker") { app.editorText.count { it == '!' } == 4 }
            assertEquals(withTheNamesTheFilesHad(app.editorText), withTheNamesTheFilesHad(byDrop))
            // The very bytes of the four the drop stored: no second copy, the picker's lines name
            // those files (docs/design/note-files.md)
            assertEquals(4, app.joinedFiles().size)
        }
    }

    // The dialog covers the note: wherever the window is hit, it is the dialog that takes the files
    @Test
    fun theWholeWindowTakesTheDropWhileTheDialogIsOpen() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            val dragged = listOf(fileNamed("a.png"))
            for (corner in corners) {
                assertTrue(screen.dragFilesTo(dragged, corner.x, corner.y), "refused at $corner")
            }
            screen.dragLeaves()
            assertTrue(screen.dropFilesAt(dragged, corners[3].x, corners[3].y))
            app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
            app.waitUntil("the file is written") { app.editorText.startsWith("![a](") }
        }
    }

    // While files are over the window the dialog says it takes them, in place of its formats line,
    // and goes back as they leave, or as they are dropped
    @Test
    fun theDialogShowsItWillTakeTheFilesWhileTheyAreOverIt() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            assertTrue(screen.saysFormats())
            assertFalse(screen.saysDrop())

            val dragged = listOf(fileNamed("a.png"))
            screen.dragFilesTo(dragged, 100f, 100f)
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.saysDrop(), "the dialog says it takes them")
            assertFalse(screen.saysFormats())

            screen.dragLeaves()
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.saysFormats(), "back as it was")
            assertFalse(screen.saysDrop())
        }
    }

    // What the picker says of a file it cannot read: one message, the others kept
    @Test
    fun aFolderAndAFileThatCannotBeReadSayWhatThePickerSaysAndTheOthersAreKept() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            val folder = createTempDirectory(files.toPath()).toFile()
            val gone = fileNamed("gone.png").apply { delete() }
            assertTrue(screen.dropFilesAt(listOf(folder, gone, fileNamed("kept.txt", "text")), middle.x, middle.y))

            app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
            assertEquals("kept.txt", app.joinedFiles().single().fileName)
            app.waitForEditorText("![kept](${storedNames().getValue("kept.txt")})\nTexte")
            app.waitUntil("the failure is shown") { app.noteeManager.snackbars == joinFailed }
        }
    }

    @Test
    fun aFileThatCannotBeWrittenIsReportedAsForThePicker() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            app.fileStorageManager.writeFailure = Exception("disk full")
            assertTrue(screen.dropFilesAt(listOf(fileNamed("a.txt")), middle.x, middle.y))
            app.waitUntil("the failure is shown") { app.noteeManager.snackbars == joinFailed }
            app.settle()
            assertEquals(emptyList(), app.joinedFiles())
            assertEquals("Texte", app.editorText)
        }
    }

    // A note of an encrypted container: the file is sealed at once, never plain; and once the
    // container locks the dialog goes with the key, and nothing it could take is left
    @Test
    fun aNoteOfAnEncryptedContainerSealsTheFileAndALockClosesTheDialogBeforeAnyDrop() = runBlocking {
        val vault = checkNotNull(app.vault)
        val containerId = app.noteRepository.createContainer("Coffre")
        vault.encrypt(containerId, "pain-et-lait".toCharArray())
        val noteId = app.noteRepository.createNote(NotePlace.Container(containerId), "Codes", "texte", Uuid.random().toString())
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(noteId)
            app.waitForEditorText("texte")
            screen.showTheDialog()
            assertTrue(screen.dropFilesAt(listOf(fileNamed("photo.png", "pixels")), middle.x, middle.y))
            app.waitUntil("the file is written sealed") { app.editorText.startsWith("![photo](") }
            assertEquals(emptyList(), app.joinedFiles(), "no clear row for a sealed file")
            assertTrue(app.fileStorageManager.files.isEmpty(), "never plain on the disk")

            screen.showTheDialog()
            assertTrue(vault.lock(containerId))
            app.waitUntil("the dialog goes with the key") { !screen.isDialogShown() }
            assertFalse(screen.dropFilesAt(listOf(fileNamed("late.png")), middle.x, middle.y), "nothing takes it")
            app.settle()
            assertEquals(emptyList(), app.joinedFiles())
            assertTrue(app.fileStorageManager.files.isEmpty())
        }
    }

    // The app's lock closes the dialog and nothing takes the files behind it
    @Test
    fun aLockedAppTakesNoFiles() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        scene().use { screen ->
            screen.openTheDialog("Texte")
            assertTrue(lock.setPassword("bon", lockNow = true))
            app.waitUntil("the dialog goes") { !screen.isDialogShown() }
            assertFalse(screen.dropFilesAt(listOf(fileNamed("a.png")), middle.x, middle.y))
            app.settle()
            assertEquals("Texte", app.editorText)
            assertEquals(emptyList(), app.joinedFiles())
        }
    }

    // The dialogs of other questions take no files: the window refuses them as it always did
    @Test
    fun theOtherDialogsTakeNoFiles() = runBlocking {
        scene().use { screen ->
            app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
            app.ui { app.sharedComponentViewModel.actionBarUiState.onActionClick(ActionBarAction.CreateNewFolder) }
            app.waitUntil("the dialog is shown") { screen.texts.isNotEmpty() }
            screen.showTheAnimationsToTheEnd()
            assertFalse(screen.dragFilesTo(listOf(fileNamed("a.png")), middle.x, middle.y))
            assertFalse(screen.dropFilesAt(listOf(fileNamed("a.png")), middle.x, middle.y))
            app.settle()
            assertEquals(emptyList(), app.joinedFiles())
        }
    }

    // With the dialog closed, the note takes the files as it did: at the line the pointer is on, as
    // a block of its own; and the places that took nothing take nothing
    @Test
    fun withTheDialogClosedTheNoteTakesTheDropAsBefore() = runBlocking {
        scene().use { screen ->
            val (_, notes) = app.folder("Projets", "Note" to "Un\nDeux")
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Un\nDeux")
            app.settle()
            val field = checkNotNull(screen.boundsOf { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Un\nDeux" }) { "no editor on the screen" }
            assertFalse(screen.isDialogShown())

            assertTrue(screen.dropFilesAt(listOf(fileNamed("photo.png", "pixels")), field.center.x, field.center.y), "the note takes it")
            app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
            app.waitUntil("the file is written, as a block of its own: '${app.editorText}'") { app.editorText.contains("![photo](") }
            assertEquals(emptyList<NativeText>(), app.noteeManager.snackbars)
            // Not a dialog's drop: nothing was asked
            assertEquals(emptyList(), app.noteeManager.dialogs)
        }
    }

    // Clicking beside the dialog closes it, as it always did: the whole window takes the files, and
    // still the click
    @Test
    fun aClickOutsideTheDialogStillClosesItAndOneInsideDoesNot() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            // On its title and on its hint, then in its description field: it stays
            screen.clickOn(hasText(getString(Res.string.dialog_box_title_add_files)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_text_file_supported_or_dropped)))
            screen.typeDescription("Ma facture")
            app.settle()
            assertTrue(screen.isDialogShown(), "a click inside closed it")

            screen.clickAt(corners[0].x, corners[0].y)
            app.waitUntil("the dialog closes") { !screen.isDialogShown() }
            assertEquals(emptyList(), app.joinedFiles())
        }
    }

    // « Annuler » closes it as it did, and the window takes no files at a corner again
    @Test
    fun annulerClosesTheDialogAndTheWindowTakesNoFilesAtItsCornerAgain() = runBlocking {
        scene().use { screen ->
            screen.openTheDialog("Texte")
            assertTrue(screen.dragFilesTo(listOf(fileNamed("a.png")), corners[0].x, corners[0].y))
            screen.dragLeaves()
            val closeLabel = getString(Res.string.a11y_dialog_close)
            screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { desc -> desc == closeLabel } == true
            }
            app.waitUntil("the dialog closes") { !screen.isDialogShown() }
            assertFalse(screen.dragFilesTo(listOf(fileNamed("a.png")), corners[0].x, corners[0].y))
            screen.dragLeaves()
            assertEquals(emptyList(), app.joinedFiles())
        }
    }

    // Opened from the pane's + under a block, the dialog writes a dropped file where the picker would
    // have: a block of its own under that one, one step for Annuler
    @Test
    fun aFileDroppedOnTheDialogOfThePanesPlusIsWrittenWhereThePlusAsked() = runBlocking {
        scene().use { screen ->
            val note = "Avant\n\nAprès"
            val (_, notes) = app.folder("Projets", "Note" to note)
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText(note)
            fun avantKey() = app.renderedItems.firstOrNull { it is CompositionItem.Text && it.text.text == "Avant" }?.key
            app.waitUntil("the pane is built from the note as it is") {
                screen.renderFrame()
                avantKey()?.let { app.compositionViewModel.placeAfter(it)?.text } == app.editorText
            }
            val place = checkNotNull(app.compositionViewModel.placeAfter(checkNotNull(avantKey())))
            app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
            app.ui { app.editorViewModel.joinFilesAsABlock(place) }
            app.waitUntil("the dialog is shown") { screen.boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))) != null }
            screen.showTheAnimationsToTheEnd()

            assertTrue(screen.dropFilesAt(listOf(fileNamed("devis.pdf")), middle.x, middle.y))
            app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
            app.waitForEditorText("Avant\n\n![devis](${storedNames().getValue("devis.pdf")})\n\nAprès")
            undo()
            app.waitForEditorText(note)
        }
    }

    // « Ajouter une image à côté »: the dropped picture goes to the gallery that asked, as a picked
    // one does, and a file that is no picture goes on to the note
    @Test
    fun picturesDroppedOnTheDialogOfAGalleryGoBesideItAndTheOthersToTheNote() = runBlocking {
        scene().use { screen ->
            val note = "Texte"
            val (_, notes) = app.folder("Projets", "Note" to note)
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText(note)
            app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
            val beside = mutableListOf<List<String>>()
            app.ui { app.editorViewModel.joinFilesBeside { embeds -> beside += embeds; true } }
            app.waitUntil("the dialog is shown") { screen.boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))) != null }
            screen.showTheAnimationsToTheEnd()

            assertTrue(screen.dropFilesAt(listOf(fileNamed("n.png"), fileNamed("devis.pdf")), middle.x, middle.y))
            app.waitUntil("both are stored") { app.joinedFiles().size == 2 }
            val names = storedNames()
            app.waitForEditorText("![devis](${names.getValue("devis.pdf")})\nTexte")
            assertEquals(listOf(listOf("![n](${names.getValue("n.png")})")), beside)
        }
    }
}
