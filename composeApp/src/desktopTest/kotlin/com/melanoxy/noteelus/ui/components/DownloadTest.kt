package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipInputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

// Télécharger note and Télécharger dossier, from the click to the bytes the save dialog is given
class DownloadTest {

    // What the repository reads as the notes of a folder, for a test to change
    @Volatile
    private var notesOfAFolder: (List<NoteEntity>) -> List<NoteEntity> = { it }
    private val app = EditorTestApp(
        autosaveDebounceMillis = 60_000, // only a flush writes the text
        repositoryNoteDao = { noteDao ->
            object : NoteDao by noteDao {
                override fun getNotesAssociatedWithAFolderFlow(folderId: Long) =
                    noteDao.getNotesAssociatedWithAFolderFlow(folderId).map { notesOfAFolder(it) }
            }
        },
    )
    private val realLocale = Locale.getDefault()
    private val realDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    // What a coroutine of the ViewModel threw, where no caller sees it
    private val uncaught = CopyOnWriteArrayList<Throwable>()

    @BeforeTest
    fun recordWhatIsThrownInFrench() {
        Locale.setDefault(Locale.FRANCE)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught += throwable }
    }

    @AfterTest
    fun restore() {
        app.close()
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        Locale.setDefault(realLocale)
    }

    private fun click(action: ActionBarAction) = app.ui { app.sharedComponentViewModel.onActionClick(action) }

    private suspend fun savedFile(): RecordingFileSaver.SavedFile {
        app.waitUntil("a file is given to the save dialog") { app.fileSaver.files.isNotEmpty() }
        return app.fileSaver.files.single()
    }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    private suspend fun waitForSnackbar(text: String) {
        app.waitUntil("the snackbar says '$text', it says ${snackbars()}") { snackbars() == listOf(text) }
    }

    // ---- TÉLÉCHARGER NOTE ----

    @Test
    fun aNoteIsSavedUnderItsTitleWithTheKeysJustTyped() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Idées: été/hiver" to "début")
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("début")
        app.type("début\r\nfin 🚀")

        click(ActionBarAction.DownloadCurrentNote)

        val file = savedFile()
        assertEquals("Idées- été-hiver", file.baseName)
        assertEquals("md", file.extension)
        assertContentEquals("début\r\nfin 🚀".encodeToByteArray(), file.bytes)
        waitForSnackbar("Note enregistrée")
        // Saved on the way: the note in the app is the note in the file
        assertEquals("début\r\nfin 🚀", app.databaseText(notes.single().id))
    }

    @Test
    fun anEmptyDraftIsSavedAsSansTitre() = runBlocking {
        click(ActionBarAction.DownloadCurrentNote)

        val file = savedFile()
        assertEquals("Sans titre", file.baseName)
        assertEquals("md", file.extension)
        assertContentEquals(ByteArray(0), file.bytes)
        waitForSnackbar("Note enregistrée")
    }

    // The save on the way makes a draft with text a note, so the file has the note's title
    @Test
    fun aDraftWithTextIsSavedAsTheNoteItBecomes() = runBlocking {
        app.type("écrit sans note ouverte")

        click(ActionBarAction.DownloadCurrentNote)

        val file = savedFile()
        val note = app.liveNotes().single()
        assertEquals("Note 1", note.title)
        assertEquals("Note 1", file.baseName)
        assertContentEquals("écrit sans note ouverte".encodeToByteArray(), file.bytes)
    }

    @Test
    fun aCancelledDialogSaysNothing() = runBlocking {
        app.fileSaver.answer = { false }
        val (folder, notes) = app.folder("Dossier", "Note" to "texte")
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("texte")

        click(ActionBarAction.DownloadCurrentNote)

        savedFile()
        app.settle()
        assertEquals(emptyList(), snackbars())
    }

    @Test
    fun aFailedSaveSaysSo() = runBlocking {
        app.fileSaver.answer = { throw IOException("Disque plein") }

        click(ActionBarAction.DownloadCurrentNote)

        waitForSnackbar("Le fichier n'a pas pu être enregistré")
        assertEquals(emptyList(), uncaught.toList())
    }

    // ---- TÉLÉCHARGER DOSSIER ----

    // Each file of the zip and its text, in their order
    private fun unzip(bytes: ByteArray): List<Pair<String, String>> {
        return ZipInputStream(bytes.inputStream()).use { input ->
            generateSequence { input.nextEntry }.map { it.name to input.readBytes().decodeToString() }.toList()
        }
    }

    @Test
    fun aFolderIsSavedAsAZipWithOneFilePerNote() = runBlocking {
        val (folder, notes) = app.folder(
            "Projets: 2026",
            "Plan" to "premier plan", "Plan" to "second plan", "Idées" to "", "Ancienne" to "effacée"
        )
        app.noteRepository.deleteNote(notes.single { it.title == "Ancienne" }.id)
        val firstPlan = notes.single { it.content == "premier plan" }
        app.ui { app.clickNote(folder, firstPlan) }
        app.waitForEditorText("premier plan")
        app.type("premier plan, à jour")

        click(ActionBarAction.DownloadCurrentFolder)

        val file = savedFile()
        assertEquals("Projets- 2026", file.baseName)
        assertEquals("zip", file.extension)
        assertEquals(
            listOf(
                "Projets- 2026/Plan.md" to "premier plan, à jour",
                "Projets- 2026/Plan (2).md" to "second plan",
                "Projets- 2026/Idées.md" to "",
            ),
            unzip(file.bytes)
        )
        waitForSnackbar("Dossier enregistré")
    }

    @Test
    fun aFolderInAContainerIsSavedWithItsOwnNotesOnly() = runBlocking {
        val box = app.noteRepository.createContainer("Boîte")
        val (folder, notes) = app.folder("Plans", "Plan" to "le plan")
        app.noteRepository.pasteFolder(folder.id, isCut = true, copySuffix = "(copie)", containerId = box)
        app.noteRepository.importNotes(NotePlace.Container(box), listOf("À part" to "dans la boîte"))
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("le plan")

        click(ActionBarAction.DownloadCurrentFolder)

        val file = savedFile()
        assertEquals("Plans", file.baseName)
        assertEquals(listOf("Plans/Plan.md" to "le plan"), unzip(file.bytes))
    }

    @Test
    fun aNoteDirectlyInAContainerDownloadsTheContainerWithItsFolders() = runBlocking {
        val box = app.noteRepository.createContainer("Boîte")
        val (folder, _) = app.folder("Plans", "Plan" to "le plan")
        app.noteRepository.pasteFolder(folder.id, isCut = true, copySuffix = "(copie)", containerId = box)
        app.noteRepository.importNotes(NotePlace.Container(box), listOf("À part" to "dans la boîte")) // opens it
        app.waitForEditorText("dans la boîte")

        click(ActionBarAction.DownloadCurrentFolder)

        val file = savedFile()
        assertEquals("Boîte", file.baseName)
        assertEquals(listOf("Boîte/Plans/Plan.md" to "le plan", "Boîte/À part.md" to "dans la boîte"), unzip(file.bytes))
        waitForSnackbar("Dossier enregistré")
    }

    @Test
    fun aFolderWithoutNotesSaysSoInsteadOfSaving() = runBlocking {
        val (folder, notes) = app.folder("Vide", "Effacée" to "texte")
        app.noteRepository.deleteNote(notes.single().id)
        app.ui { app.clickFolder(folder) }
        app.waitUntil("the folder is open") { app.selectedFolderId == folder.id }

        click(ActionBarAction.DownloadCurrentFolder)

        waitForSnackbar("Ce dossier est vide")
        assertEquals(emptyList(), app.fileSaver.files.toList())
    }

    // A zip that cannot be made says so, as a failed save does. Here it would hold more files than
    // the format can count
    @Test
    fun aZipThatCannotBeMadeSaysSo() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Note" to "texte")
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("texte")
        notesOfAFolder = {
            (1..65_536).map { NoteEntity(folderId = folder.id, title = "Note $it", content = "") }
        }

        click(ActionBarAction.DownloadCurrentFolder)

        waitForSnackbar("Le fichier n'a pas pu être enregistré")
        assertEquals(emptyList(), app.fileSaver.files.toList())
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun withNoFolderOpenItAsksForOne() = runBlocking {
        click(ActionBarAction.DownloadCurrentFolder)

        waitForSnackbar("Veuillez sélectionner un dossier")
        assertEquals(emptyList(), app.fileSaver.files.toList())
    }

    // Exporter en image with no screen to draw the note, as here: it says at once that it failed,
    // and Télécharger, which waits for the same lock, runs right after
    @Test
    fun anExportWithNoScreenToDrawItFailsAndFreesTelecharger() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Note" to "du texte")
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("du texte")

        click(ActionBarAction.ExportCurrentNoteAsImage)
        app.waitUntil("the export preview opens") { app.sharedComponentViewModel.exportPreviewStateFlow.value != null }
        app.ui { app.sharedComponentViewModel.confirmNoteExport() }
        waitForSnackbar("Le fichier n'a pas pu être enregistré")
        click(ActionBarAction.DownloadCurrentNote)
        assertEquals("md", savedFile().extension)
    }
}
