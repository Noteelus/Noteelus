package com.melanoxy.noteelus.ui

import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerClipboard
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.fades
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Copier, Couper and Coller of the explorer's toolbar, from the click to the database
class ExplorerClipboardTest {

    private val app = EditorTestApp()
    private val viewModel = app.sharedComponentViewModel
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

    private fun folderElement(folder: FolderEntity) = FolderElement(folder.id, folder.name, emptyList(), folder)
    private fun noteElement(folder: FolderEntity, note: NoteEntity) = NoteElement(note.id, note.title, folder, note)

    // The highlight of the explorer, which Copier, Couper and Coller act on
    private fun highlight(element: ExplorerElement?) = viewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(element))

    private suspend fun click(action: ActionBarAction) {
        app.noteeManager.snackbars.clear()
        app.ui { viewModel.onActionClick(action) }
        app.settle()
    }

    private suspend fun copier() = click(ActionBarAction.CopyExplorerSelectedItem)
    private suspend fun couper() = click(ActionBarAction.CutExplorerSelectedItem)
    private suspend fun coller() = click(ActionBarAction.PasteExplorerSelectedItem)

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }
    private suspend fun titlesOf(folder: FolderEntity) = app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first().map { it.title }

    @Test
    fun copierThenCollerOnAFolderCopiesTheNoteThereAsItsCopy() = runBlocking {
        val (from, notes) = app.folder("From", "Recipe" to "eggs")
        val (to, _) = app.folder("To", "Other" to "text")

        highlight(noteElement(from, notes.single()))
        copier()
        highlight(folderElement(to))
        coller()

        assertEquals(listOf("Other", "Recipe (copy)"), titlesOf(to))
        assertEquals(listOf("Recipe"), titlesOf(from))
        assertEquals(emptyList(), snackbars())
    }

    @Test
    fun inFrenchTheCopyIsCalledCopie() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        val (folder, notes) = app.folder("Dossier", "Recette" to "œufs")

        highlight(noteElement(folder, notes.single()))
        copier()
        coller() // the selected note's folder

        assertEquals(listOf("Recette", "Recette (copie)"), titlesOf(folder))
    }

    // The first folder takes the id the note gets, so a target read from the note's own id would
    // put the copy there
    @Test
    fun collerOnANoteGoesIntoThatNotesFolder() = runBlocking {
        val (other, _) = app.folder("Other")
        val (folder, _) = app.folder("Folder")
        val (to, notes) = app.folder("To", "Recipe" to "eggs")
        val note = notes.single()
        assertEquals(other.id, note.id)

        highlight(noteElement(to, note))
        copier()
        coller()

        assertEquals(listOf("Recipe", "Recipe (copy)"), titlesOf(to))
        assertEquals(emptyList(), titlesOf(other))
        assertEquals(emptyList(), titlesOf(folder))
    }

    @Test
    fun aCopyCanBePastedAgainAndDoesNotFade() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        val element = noteElement(folder, notes.single())

        highlight(element)
        copier()
        coller()
        coller()

        assertEquals(listOf("Note", "Note (copy)", "Note (copy)"), titlesOf(folder))
        assertFalse(viewModel.explorerClipboardStateFlow.value.fades(element))
    }

    @Test
    fun couperFadesTheNoteUntilCollerMovesItThenTheClipboardIsEmpty() = runBlocking {
        val (from, notes) = app.folder("From", "Moved" to "text")
        val (to, _) = app.folder("To")
        val element = noteElement(from, notes.single())

        highlight(element)
        couper()
        assertTrue(viewModel.explorerClipboardStateFlow.value.fades(element))

        highlight(folderElement(to))
        coller()

        val moved = app.noteDao.getNoteById(notes.single().id).first()!!
        assertEquals(to.id, moved.folderId)
        assertEquals(notes.single().uuid, moved.uuid)
        assertNull(viewModel.explorerClipboardStateFlow.value)

        coller()
        assertEquals(listOf("Copy or cut a note or a folder first"), snackbars())
    }

    @Test
    fun anotherCopierEndsTheFadeOfTheCutNote() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Cut" to "a", "Copied" to "b")
        val cut = noteElement(folder, notes[0])

        highlight(cut)
        couper()
        highlight(noteElement(folder, notes[1]))
        copier()

        assertFalse(viewModel.explorerClipboardStateFlow.value.fades(cut))
    }

    @Test
    fun aCutNotePastedInItsOwnFolderSaysItIsAlreadyThere() = runBlocking {
        val (folder, notes) = app.folder("Folder", "First" to "a", "Second" to "b")
        val before = app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first()

        highlight(noteElement(folder, notes[0]))
        couper()
        highlight(folderElement(folder))
        coller()

        assertEquals(before, app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first())
        assertEquals(listOf("It is already there: nothing moved"), snackbars())
    }

    @Test
    fun collerWithNothingCopiedOrNowhereToPasteSaysSo() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")

        highlight(folderElement(folder))
        coller()
        assertEquals(listOf("Copy or cut a note or a folder first"), snackbars())

        highlight(null)
        copier()
        assertEquals(listOf("No item selected in explorer"), snackbars())

        highlight(noteElement(folder, notes.single()))
        copier()
        highlight(null)
        coller()
        assertEquals(listOf("No item selected in explorer"), snackbars())
        assertEquals(listOf("Note"), titlesOf(folder))
    }

    @Test
    fun aNoteCutThenPutInTheCorbeilleIsNotPasted() = runBlocking {
        val (from, notes) = app.folder("From", "Trashed" to "text")
        val (to, _) = app.folder("To")

        highlight(noteElement(from, notes.single()))
        couper()
        app.noteRepository.deleteNote(notes.single().id)
        highlight(folderElement(to))
        coller()

        assertEquals(emptyList(), titlesOf(to))
        assertEquals(listOf("What was copied is no longer there"), snackbars())
        assertNull(viewModel.explorerClipboardStateFlow.value)
    }

    @Test
    fun aCopiedFolderComesLastWithItsNotesWhateverIsSelected() = runBlocking {
        // Folders of the shown space, as every folder made in the app
        val space = app.noteRepository.activeSpaceIdFlow.value
        val (work, _) = app.folder("Work", "Plan" to "a", "Ideas" to "b", spaceId = space)
        val (other, _) = app.folder("Other", spaceId = space)

        highlight(folderElement(work))
        copier()
        highlight(folderElement(other))
        coller()

        val folders = app.liveFolders()
        assertEquals(listOf("Work", "Other", "Work (copy)"), folders.map { it.name })
        assertEquals(listOf("Plan", "Ideas"), titlesOf(folders.last()))
        assertEquals(emptyList(), titlesOf(other))
    }

    @Test
    fun aCutFolderFadesWithItsNotesAndStaysWhereItIs() = runBlocking {
        // Folders of the shown space, as every folder made in the app
        val space = app.noteRepository.activeSpaceIdFlow.value
        val (work, notes) = app.folder("Work", "Plan" to "a", spaceId = space)
        val (other, _) = app.folder("Other", spaceId = space)

        highlight(folderElement(work))
        couper()
        val clipboard = viewModel.explorerClipboardStateFlow.value
        assertTrue(clipboard.fades(folderElement(work)))
        assertTrue(clipboard.fades(noteElement(work, notes.single())))
        assertFalse(clipboard.fades(folderElement(other)))

        highlight(folderElement(other))
        coller()

        assertEquals(listOf("Work", "Other"), app.liveFolders().map { it.name })
        assertEquals(listOf("It is already there: nothing moved"), snackbars())
    }

    // The darkest pixel of a row's name: its text, lighter while the row is faded
    private fun darkestOf(screen: TestScene, name: String): Int {
        val bounds = checkNotNull(screen.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true
        })
        val image = ImageIO.read(ByteArrayInputStream(screen.png()))
        var darkest = Int.MAX_VALUE
        for (x in bounds.left.toInt() until bounds.right.toInt()) {
            for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                val rgb = image.getRGB(x, y)
                darkest = minOf(darkest, (rgb shr 16 and 0xFF) + (rgb shr 8 and 0xFF) + (rgb and 0xFF))
            }
        }
        return darkest
    }

    @Test
    fun theCutRowIsDrawnFadedUntilAnotherItemIsCopied() = runBlocking {
        val (work, _) = app.folder("Work", "Plan" to "a")
        val (other, _) = app.folder("Other")
        TestScene {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) { ExplorerContent(viewModel.actionBarUiState) }
            }
        }.use { screen ->
            app.waitUntil("the folders show") {
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Other" } == true } != null
            }
            app.settle()
            val plain = darkestOf(screen, "Work")
            assertEquals(plain, darkestOf(screen, "Other"))

            highlight(folderElement(work))
            couper()
            assertTrue(darkestOf(screen, "Work") > plain, "the cut folder is faded")
            assertEquals(plain, darkestOf(screen, "Other"))

            highlight(folderElement(other))
            copier()
            assertEquals(plain, darkestOf(screen, "Work"))
        }
    }

    // A note and a folder can have the same id: only the one cut fades
    @Test
    fun aCutRowIsToldByItsKindAsWellAsItsId() {
        val folder = FolderEntity(id = 3, name = "Folder 3")
        val otherFolder = FolderEntity(id = 9, name = "Folder 9")
        val note = NoteEntity(id = 3, folderId = otherFolder.id, title = "Note 3", content = "")
        val cutNote = ExplorerClipboard(noteElement(otherFolder, note), isCut = true)
        val cutFolder = ExplorerClipboard(folderElement(folder), isCut = true)

        assertTrue(cutNote.fades(noteElement(otherFolder, note)))
        assertFalse(cutNote.fades(folderElement(folder)))
        assertFalse(cutNote.fades(folderElement(otherFolder)))
        assertTrue(cutFolder.fades(folderElement(folder)))
        assertFalse(cutFolder.fades(noteElement(otherFolder, note)))
        assertFalse(ExplorerClipboard(noteElement(otherFolder, note), isCut = false).fades(noteElement(otherFolder, note)))
    }

    // An attachment is a file named in the note's text, which no deletion removes: the copy still
    // shows it once its source has left the Corbeille for good
    @Test
    fun aCopiedNoteKeepsItsAttachmentWhenItsSourceIsDeletedForever() = runBlocking {
        val path = app.fileStorageManager.saveFile("cat.png", byteArrayOf(1, 2, 3))
        val name = path.substringAfterLast('/')
        val (folder, notes) = app.folder("Folder", "Photo" to "![cat]($name)")

        highlight(noteElement(folder, notes.single()))
        copier()
        coller()
        app.noteRepository.deleteNote(notes.single().id)
        app.noteRepository.emptyTrash()

        val copy = app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first().single()
        assertEquals("![cat]($name)", copy.content)
        assertTrue(app.fileStorageManager.fileExists(path))
    }

    // Dupliquer, from a note's row or its tab: the copy is beside the note, it opens, and its row is
    // the highlighted one, the one the explorer's tools then act on
    @Test
    fun dupliquerCopiesTheNoteBesideItOpensTheCopyAndHighlightsIt() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Recette" to "œufs", "Autre" to "texte")
        val (_, others) = app.folder("Ailleurs", "Loin" to "texte")
        // Another row is highlighted, as when the menu of a tab asks
        highlight(noteElement(folder, notes[1]))
        app.noteRepository.noteEditorSession.openNote(others.single().id)

        click(ActionBarAction.DuplicateNote(notes[0].id))

        assertEquals(listOf("Recette", "Autre", "Recette (copy)"), titlesOf(folder))
        val copy = app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first().last()
        assertEquals("œufs", copy.content)
        app.waitUntil("the copy is the open note") { app.openNoteId == copy.id }
        assertEquals(emptyList(), snackbars())

        // Copier then Coller act on the highlighted row: the copy, no longer « Autre »
        copier()
        coller()
        assertEquals(listOf("Recette", "Autre", "Recette (copy)", "Recette (copy) (copy)"), titlesOf(folder))
    }

    @Test
    fun dupliquerOnANoteDeletedSinceSaysSoAndOpensNothing() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Recette" to "œufs", "Autre" to "texte")
        app.noteRepository.noteEditorSession.openNote(notes[1].id)
        app.noteRepository.deleteNote(notes[0].id)

        click(ActionBarAction.DuplicateNote(notes[0].id))

        assertEquals(listOf("Autre"), titlesOf(folder))
        assertEquals(listOf("What was copied is no longer there"), snackbars())
        assertEquals(notes[1].id, app.openNoteId)
    }
}
