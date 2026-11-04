package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

// Télécharger note and Télécharger dossier, from the click to the bytes the save dialog is given
class DownloadTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000) // only a flush writes the text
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
        assertEquals("Notee 1", note.title)
        assertEquals("Notee 1", file.baseName)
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
}
