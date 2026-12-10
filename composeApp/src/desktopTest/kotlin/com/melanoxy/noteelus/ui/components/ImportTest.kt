package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Importer, from the click to the notes in the database and the tab that opens
class ImportTest {

    // Called before each note the repository inserts, for a test to hold one there
    @Volatile
    private var beforeInsert: suspend (NoteEntity) -> Unit = {}
    private val app = EditorTestApp(
        autosaveDebounceMillis = 60_000, // only a save the import makes writes the text
        repositoryNoteDao = { noteDao ->
            object : NoteDao by noteDao {
                override suspend fun insertLast(noteEntity: NoteEntity): Long {
                    beforeInsert(noteEntity)
                    return noteDao.insertLast(noteEntity)
                }
            }
        },
    )
    private val files = createTempDirectory().toFile() // the files the dialog gives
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
        files.deleteRecursively()
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        Locale.setDefault(realLocale)
    }

    // A folder of its own, so that two files can have one name
    private fun file(name: String, bytes: ByteArray): PlatformFile {
        val file = createTempDirectory(files.toPath()).toFile().resolve(name)
        file.writeBytes(bytes)
        return PlatformFile(file)
    }

    private fun file(name: String, text: String) = file(name, text.encodeToByteArray())

    // The files chosen in the dialog the click opens
    private fun pick(vararg picked: PlatformFile) {
        app.filePicker.answer = { picked.toList() }
    }

    private fun click(action: ActionBarAction) = app.ui { app.sharedComponentViewModel.onActionClick(action) }

    private fun clickImport() = click(ActionBarAction.ImportNote)

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    private suspend fun waitForSnackbar(text: String) {
        app.waitUntil("the snackbar says '$text', it says ${snackbars()}") { snackbars() == listOf(text) }
    }

    // The notes of the folder in the database, title to text, in their order
    private suspend fun notesOf(folder: FolderEntity): List<Pair<String, String>> {
        return app.liveNotes().filter { it.folderId == folder.id }.map { it.title to it.content }
    }

    private suspend fun noteTitled(title: String) = app.liveNotes().single { it.title == title }

    // A folder with one note, open in the editor
    private suspend fun openNote(title: String, text: String): Pair<FolderEntity, NoteEntity> {
        val (folder, notes) = app.folder("Dossier", title to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        return folder to notes.single()
    }

    // A folder without notes, open: what is typed there is a draft
    private suspend fun openEmptyFolder(): FolderEntity {
        val (folder, _) = app.folder("Dossier")
        app.ui { app.clickFolder(folder) }
        app.waitUntil("the folder is open") { app.selectedFolderId == folder.id }
        return folder
    }

    @Test
    fun aFileBecomesANoteOfTheOpenFolderAndOpens() = runBlocking {
        val (folder, _) = openNote("Ancienne", "déjà là")
        pick(file("Plan d'été.md", "# Plan\n- [ ] à faire 🚀\n"))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        assertEquals(
            listOf("Ancienne" to "déjà là", "Plan d'été" to "# Plan\n- [ ] à faire 🚀\n"),
            notesOf(folder)
        )
        val imported = noteTitled("Plan d'été")
        assertEquals(imported.id, app.openNoteId)
        app.waitForEditorText("# Plan\n- [ ] à faire 🚀\n")
        app.waitUntil("its tab is the selected one, it is ${app.selectedTab}") {
            app.selectedTab?.noteId == imported.id && app.selectedTab?.title == "Plan d'été"
        }
        assertEquals(
            listOf(listOf("md", "markdown", "txt", "json", "docx", "odt", "rtf", "html", "htm", "pdf", "zip")),
            app.filePicker.requests.toList()
        )
    }

    @Test
    fun severalFilesBecomeNotesInTheirOrderAndTheLastOneOpens() = runBlocking {
        val folder = openEmptyFolder()
        pick(file("Un.md", "un"), file("Deux.txt", "deux"), file("Trois.MD", "trois"))

        clickImport()

        waitForSnackbar("Notes importées : 3")
        assertEquals(listOf("Un" to "un", "Deux" to "deux", "Trois" to "trois"), notesOf(folder))
        val last = noteTitled("Trois")
        assertEquals(last.id, app.openNoteId)
        app.waitForEditorText("trois")
        app.waitForTabs(3)
        app.waitUntil("the tab of the last one is selected, it is ${app.selectedTab}") {
            app.selectedTab?.noteId == last.id
        }
    }

    // A BOM further in is text, and so is everything but the line ends. A .md is Markdown, which the
    // app reads: it comes in as it is (a .txt is plain text, shown as typed: the next test)
    @Test
    fun onlyTheBomAndTheLineEndsOfOtherSystemsChange() = runBlocking {
        val folder = openEmptyFolder()
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val text = "# Titre\r\n**gras**\tet  espaces  \r\rfin\r\r\nsuite\r\n\uFEFFmilieu\n\n"
        pick(file("Windows.md", bom + text.encodeToByteArray()))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        val imported = "# Titre\n**gras**\tet  espaces  \n\nfin\n\nsuite\n\uFEFFmilieu\n\n"
        assertEquals(listOf("Windows" to imported), notesOf(folder))
        // The database drops a leading BOM by itself: the editor shows what the import kept
        app.waitForEditorText(imported)
    }

    // A .txt is plain text: what it says is shown as typed, so the marks of the app's syntax in it are
    // escaped (a decision to confirm with the owner: docs/design/import-formats.md)
    @Test
    fun aTxtIsPlainTextShownAsTyped() = runBlocking {
        val folder = openEmptyFolder()
        pick(file("Notes.txt", "# Titre\r\n**gras** et 2*3 | 5 \$\r\n\r\nfin\r\n"))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        assertEquals(listOf("Notes" to "\\# Titre\n\\*\\*gras\\*\\* et 2\\*3 \\| 5 \\$\n\nfin"), notesOf(folder))
    }

    @Test
    fun aTitleIsTheFileNameWithoutItsExtensionAndKeepsItsCharacters() = runBlocking {
        val folder = openEmptyFolder()
        pick(
            file("Idées: été? <2026> 👩‍💻.md", "a"),
            file(" . Plan .md", "b"),
            file("archive.tar.txt", "c"),
            file(".md", "d"),
        )

        clickImport()

        waitForSnackbar("Notes importées : 4")
        assertEquals(
            listOf("Idées: été? <2026> 👩‍💻", "Plan", "archive.tar", "Sans titre"),
            notesOf(folder).map { it.first }
        )
    }

    @Test
    fun aFileThatCannotBeReadIsLeftOutAndNamed() = runBlocking {
        val folder = openEmptyFolder()
        val gone = file("Effacé.md", "texte").also { it.file.delete() } // gone since it was picked
        // « déjà » in Latin-1: read as Windows-1252 rather than UTF-8
        val latin1 = byteArrayOf('d'.code.toByte(), 0xE9.toByte(), 'j'.code.toByte(), 0xE0.toByte())
        pick(gone, file("Latin-1.txt", latin1), file("Photo.jpg", "pas une note"), file("Bonne.md", "lue"))

        clickImport()

        waitForSnackbar("Notes importées : 2. Fichiers non importés : Effacé.md, Photo.jpg")
        assertEquals(listOf("Latin-1" to "déjà", "Bonne" to "lue"), notesOf(folder))
        assertEquals(noteTitled("Bonne").id, app.openNoteId)
        assertEquals(emptyList(), uncaught.toList())
    }

    @Test
    fun withNothingReadItNamesTheFilesAndLeavesTheOpenNote() = runBlocking {
        val (folder, note) = openNote("Ancienne", "déjà là")
        pick(file("Image.png", "pas une note"))

        clickImport()

        waitForSnackbar("Fichiers non importés : Image.png")
        assertEquals(listOf("Ancienne" to "déjà là"), notesOf(folder))
        assertEquals(note.id, app.openNoteId)
    }

    @Test
    fun anEmptyFileBecomesAnEmptyNote() = runBlocking {
        val (folder, _) = openNote("Ancienne", "déjà là")
        pick(file("Vide.md", ""))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        assertEquals(listOf("Ancienne" to "déjà là", "Vide" to ""), notesOf(folder))
        assertEquals(noteTitled("Vide").id, app.openNoteId)
        assertEquals("", app.editorText)
    }

    // Changed by lot K6, by design: the dialog opens whatever is open, since a zip may hold an
    // encrypted container, which needs no folder; the folder is asked for once the files chosen hold a note
    @Test
    fun withNoFolderOpenItAsksForOneOnceTheNotesAreChosen() = runBlocking {
        pick(file("Plan.md", "texte"))

        clickImport()

        waitForSnackbar("Veuillez sélectionner un dossier")
        app.settle()
        assertEquals(
            listOf(listOf("md", "markdown", "txt", "json", "docx", "odt", "rtf", "html", "htm", "pdf", "zip")),
            app.filePicker.requests.toList()
        )
        assertEquals(emptyList(), app.liveNotes())
    }

    @Test
    fun aClosedDialogSaysNothing() = runBlocking {
        val folder = openEmptyFolder()

        clickImport()

        app.waitUntil("the dialog is opened") { app.filePicker.requests.isNotEmpty() }
        app.settle()
        assertEquals(emptyList(), snackbars())
        assertEquals(emptyList(), notesOf(folder))
    }

    @Test
    fun aDialogThatFailsSaysSo() = runBlocking {
        openEmptyFolder()
        app.filePicker.answer = { throw IllegalStateException("FileKit is not initialized") }

        clickImport()

        waitForSnackbar("Les fichiers n'ont pas pu être ouverts")
        assertEquals(emptyList(), uncaught.toList())
    }

    // Deleted while the dialog is up, or while the files are read: the notes would be hidden in it
    @Test
    fun aFolderDeletedDuringTheImportGetsNothing() = runBlocking {
        val folder = openEmptyFolder()
        val plan = file("Plan.md", "plan")
        app.filePicker.answer = {
            app.noteRepository.deleteFolder(folder.id)
            listOf(plan)
        }

        clickImport()

        waitForSnackbar("Ce dossier a été supprimé, rien n'a été importé")
        assertEquals(emptyList(), app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first())
        assertEquals(null, app.openNoteId)
        assertEquals("", app.editorText)
    }

    // The system shows one dialog at a time, and iOS would lose the first under a second: while one
    // is up, Importer and Télécharger do nothing
    @Test
    fun whileADialogIsUpTheNextOneDoesNotOpen() = runBlocking {
        openEmptyFolder()
        val plan = file("Plan.md", "plan")
        val dialogClosed = CompletableDeferred<Unit>()
        app.filePicker.answer = { dialogClosed.await(); listOf(plan) }
        clickImport()
        app.waitUntil("the dialog is opened") { app.filePicker.requests.isNotEmpty() }

        clickImport()
        click(ActionBarAction.DownloadCurrentNote)
        click(ActionBarAction.DownloadCurrentFolder)

        app.settle()
        assertEquals(1, app.filePicker.requests.size)
        assertEquals(emptyList(), app.fileSaver.files.toList())
        dialogClosed.complete(Unit)
        waitForSnackbar("Notes importées : 1")
        // Once it is closed, a click opens the next one
        click(ActionBarAction.DownloadCurrentNote)
        app.waitUntil("the save dialog is opened") { app.fileSaver.files.isNotEmpty() }
    }

    // The imported note replaces the open one in the editor: the keys typed there are saved first
    @Test
    fun keysJustTypedInTheOpenNoteAreSaved() = runBlocking {
        val (_, note) = openNote("Ancienne", "déjà là")
        app.type("déjà là, et plus")
        pick(file("Plan.md", "plan"))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        assertEquals("déjà là, et plus", app.databaseText(note.id))
        app.waitForEditorText("plan")
    }

    // A save of the draft is being written when the import comes: in the session's order, the
    // import waits for it and finds a note, which it does not save a second time
    @Test
    fun anImportWaitsForTheSaveBeingWritten() = runBlocking {
        val folder = openEmptyFolder()
        val draftInserts = Channel<Unit>(Channel.UNLIMITED)
        val draftWritten = CompletableDeferred<Unit>()
        beforeInsert = { note ->
            if (note.content == "brouillon") {
                draftInserts.send(Unit)
                draftWritten.await()
            }
        }
        app.type("brouillon")
        val save = launch(Dispatchers.Default) { app.noteRepository.noteEditorSession.flush() }
        draftInserts.receive() // the save holds in the draft's insert
        pick(file("Plan.md", "plan"))

        clickImport()

        // Out of the order, the import would save the draft too, and get held there as well
        withTimeoutOrNull(1_000) { draftInserts.receive() }
        draftWritten.complete(Unit)
        save.join()
        waitForSnackbar("Notes importées : 1")
        assertEquals(listOf("Note 1" to "brouillon", "Plan" to "plan"), notesOf(folder))
    }

    @Test
    fun aDraftTypedInTheOpenFolderIsKeptAsANote() = runBlocking {
        val folder = openEmptyFolder()
        app.type("brouillon")
        pick(file("Plan.md", "plan"))

        clickImport()

        waitForSnackbar("Notes importées : 1")
        assertEquals(listOf("Plan" to "plan", "Note 2" to "brouillon"), notesOf(folder))
        assertEquals(noteTitled("Plan").id, app.openNoteId)
        app.waitForEditorText("plan")
    }
}
