package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.services.ClipboardSharer
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteSharer
import kotlinx.coroutines.runBlocking
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Partager, from the click to what the share sheet, or the Mac's clipboard, is given
class ShareTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000) // only a flush writes the text
    private val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    private var clipboardBefore: Transferable? = null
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
        clipboardBefore?.let { clipboard.setContents(it, null) }
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        Locale.setDefault(realLocale)
    }

    // The Mac's real clipboard, for a test to read back. What it held is put back after the test
    private fun useTheClipboard() {
        clipboardBefore = clipboard.getContents(null)
        app.noteSharer.passOnTo = ClipboardSharer()
    }

    private fun clickShare() = app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ShareCurrentNote) }

    private suspend fun sharedText(): RecordingNoteSharer.SharedText {
        app.waitUntil("a text is given to the share sheet") { app.noteSharer.shared.isNotEmpty() }
        return app.noteSharer.shared.single()
    }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    private suspend fun waitForSnackbar(text: String) {
        app.waitUntil("the snackbar says '$text', it says ${snackbars()}") { snackbars() == listOf(text) }
    }

    // A folder with one note, open in the editor, then the whole text typed over
    private suspend fun openNoteAndType(title: String, typed: String): Long {
        val (folder, notes) = app.folder("Dossier", title to "début")
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText("début")
        app.type(typed)
        return notes.single().id
    }

    @Test
    fun aNoteIsSharedWithItsTitleAndTheKeysJustTyped() = runBlocking {
        val noteId = openNoteAndType("Idées: été/hiver", "début\r\nfin 🚀")

        clickShare()

        val shared = sharedText()
        assertEquals("Idées: été/hiver", shared.subject) // the title as it is, not a file name
        assertEquals("début\r\nfin 🚀", shared.text)
        // Saved on the way: the note in the app is the note shared
        assertEquals("début\r\nfin 🚀", app.databaseText(noteId))
        // The share sheet is on the screen: nothing more to say
        app.settle()
        assertEquals(emptyList(), snackbars())
    }

    // The save on the way makes a draft with text a note, so the subject is the note's title
    @Test
    fun aDraftWithTextIsSharedAsTheNoteItBecomes() = runBlocking {
        app.type("écrit sans note ouverte")

        clickShare()

        val shared = sharedText()
        assertEquals("Notee 1", app.liveNotes().single().title)
        assertEquals("Notee 1", shared.subject)
        assertEquals("écrit sans note ouverte", shared.text)
    }

    @Test
    fun onTheMacTheTextIsCopiedAsItIs() = runBlocking {
        useTheClipboard()
        openNoteAndType("Note", "début\r\nfin 🚀")

        clickShare()

        waitForSnackbar("Copié")
        assertEquals("début\r\nfin 🚀", clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test
    fun inEnglishTheMacSaysCopied() = runBlocking {
        Locale.setDefault(Locale.US)
        useTheClipboard()
        openNoteAndType("Note", "texte")

        clickShare()

        waitForSnackbar("Copied")
    }

    // Nothing to share: on the Mac, the clipboard keeps what it held
    @Test
    fun aBlankNoteIsNotSharedAndSaysSo() = runBlocking {
        openNoteAndType("Note", " \r\n\t ")

        clickShare()

        waitForSnackbar("Cette note est vide")
        assertEquals(emptyList(), app.noteSharer.shared.toList())
    }

    @Test
    fun anEmptyDraftIsNotSharedAndSaysSo() = runBlocking {
        clickShare()

        waitForSnackbar("Cette note est vide")
        assertEquals(emptyList(), app.noteSharer.shared.toList())
    }

    @Test
    fun aShareSheetThatCannotOpenSaysSo() = runBlocking {
        app.noteSharer.answer = { throw IllegalStateException("No window to show the share sheet") }
        openNoteAndType("Note", "texte")

        clickShare()

        waitForSnackbar("La note n'a pas pu être partagée")
        assertEquals(emptyList(), uncaught.toList())
    }
}
