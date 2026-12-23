package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.export_not_encrypted
import noteelus.composeapp.generated.resources.snackbar_folder_downloaded
import noteelus.composeapp.generated.resources.snackbar_note_downloaded
import org.jetbrains.compose.resources.getString
import java.io.IOException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipInputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    // ---- DOWNLOADING WITH MEDIA ----

    @Test
    fun aNoteWithMediaIsSavedAsAZipWithRelativeMediaFolder() = runBlocking {
        val imgName = "a7e29a01-9c12-432b-b4f2-9234567890ab.png"
        val vidName = "b8f30b12-1d23-443c-a5e3-1234567890cd.mp4"
        val imgBytes = byteArrayOf(1, 2, 3, 4)
        val vidBytes = byteArrayOf(9, 8, 7, 6, 5)
        val storage = app.fileStorageManager.getStoragePath()
        app.fileStorageManager.files["$storage/$imgName"] = imgBytes
        app.fileStorageManager.files["$storage/$vidName"] = vidBytes

        val raw = "Intro\r\n\r\n![Photo]($imgName){w=60%}\r\n![Clip]($vidName)"
        val (folder, notes) = app.folder("Dossier", "Voyage" to raw)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(raw)

        click(ActionBarAction.DownloadCurrentNote)

        val file = savedFile()
        assertEquals("Voyage", file.baseName)
        assertEquals("zip", file.extension)
        val entries = ZipArchive.of(file.bytes).entries.associate { it.path to it.bytes() }
        assertEquals(
            setOf("Voyage/Voyage.md", "Voyage/media/$imgName", "Voyage/media/$vidName"),
            entries.keys,
        )
        assertEquals(
            "Intro\r\n\r\n![Photo](media/$imgName){w=60%}\r\n![Clip](media/$vidName)",
            entries.getValue("Voyage/Voyage.md").decodeToString(),
        )
        assertContentEquals(imgBytes, entries.getValue("Voyage/media/$imgName"))
        assertContentEquals(vidBytes, entries.getValue("Voyage/media/$vidName"))
        waitForSnackbar("Note enregistrée")
    }

    @Test
    fun aFolderWithSharedAndMapMediaDeduplicatesMediaAndRewritesAllLinks() = runBlocking {
        val imgName = "c1d2e3f4-1111-4222-8333-444455556666.jpg"
        val mapImgName = "d2e3f4a5-2222-4333-8444-555566667777.jpg"
        val imgBytes = byteArrayOf(11, 22, 33)
        val mapImgBytes = byteArrayOf(44, 55, 66)
        val storage = app.fileStorageManager.getStoragePath()
        app.fileStorageManager.files["$storage/$imgName"] = imgBytes
        app.fileStorageManager.files["$storage/$mapImgName"] = mapImgBytes

        val note1 = "![Vue]($imgName){align=center}"
        val note2 = "![Vue]($imgName)\n\n```map\n- Paris\n  coords: 48.85,2.35\n  ![Arrêt]($mapImgName)\n```"
        val (folder, notes) = app.folder("Balade", "Jour 1" to note1, "Jour 2" to note2)
        app.ui { app.clickNote(folder, notes.first()) }
        app.waitForEditorText(note1)

        click(ActionBarAction.DownloadCurrentFolder)

        val file = savedFile()
        assertEquals("Balade", file.baseName)
        assertEquals("zip", file.extension)
        val archive = ZipArchive.of(file.bytes)
        assertEquals(4, archive.entries.size, "shared attachment must only appear once in media/")
        val entries = archive.entries.associate { it.path to it.bytes() }
        assertEquals(
            "![Vue](media/$imgName){align=center}",
            entries.getValue("Balade/Jour 1.md").decodeToString(),
        )
        assertEquals(
            "![Vue](media/$imgName)\n\n```map\n- Paris\n  coords: 48.85,2.35\n  ![Arrêt](media/$mapImgName)\n```",
            entries.getValue("Balade/Jour 2.md").decodeToString(),
        )
        assertContentEquals(imgBytes, entries.getValue("Balade/media/$imgName"))
        assertContentEquals(mapImgBytes, entries.getValue("Balade/media/$mapImgName"))
        waitForSnackbar("Dossier enregistré")
    }

    @OptIn(ExperimentalUuidApi::class)
    @Test
    fun aContainerWithMediaFolderCollisionAndEncryptedMediaDecryptsAndRewritesRelativePaths() = runBlocking {
        app.close()
        val vaultApp = EditorTestApp(withVault = true)
        try {
            val box = vaultApp.noteRepository.createContainer("Coffre")
            val (subMedia, _) = vaultApp.folder("media", "Sous" to "")
            vaultApp.noteRepository.pasteFolder(subMedia.id, isCut = true, copySuffix = "(copie)", containerId = box)
            val pass = charArrayOf('a', 'b', 'c', 'd', '1', '2', '3', '4')
            val vault = checkNotNull(vaultApp.vault)
            vault.encrypt(box, pass)
            vault.unlock(box, pass)

            val subNote = vaultApp.liveNotes().single { it.folderId == subMedia.id }
            val subImgBytes = byteArrayOf(7, 8, 9)
            val subImg = checkNotNull(vault.sealNewFile(subNote.id, "sub.png", subImgBytes))
            vaultApp.noteRepository.importNotes(NotePlace.Folder(subMedia.id), listOf("Carte" to "![Sub]($subImg)"))
            vaultApp.noteRepository.deleteNote(subNote.id)

            val directNoteId = vaultApp.noteRepository.createNote(NotePlace.Container(box), "Racine", "vide", Uuid.random().toString())
            val directImgBytes = byteArrayOf(10, 20, 30)
            val directImg = checkNotNull(vault.sealNewFile(directNoteId, "root.png", directImgBytes))
            vaultApp.noteRepository.noteEditorSession.openNote(directNoteId)
            vaultApp.waitForEditorText("vide")
            vaultApp.type("![Root]($directImg)")

            vaultApp.ui { vaultApp.sharedComponentViewModel.onActionClick(ActionBarAction.DownloadCurrentFolder) }
            vaultApp.waitUntil("container zip saved") { vaultApp.fileSaver.files.isNotEmpty() }
            val file = vaultApp.fileSaver.files.single()
            assertEquals("Coffre", file.baseName)
            assertEquals("zip", file.extension)

            val entries = ZipArchive.of(file.bytes).entries.associate { it.path to it.bytes() }
            assertTrue("Coffre/_media/$subImg" in entries, "subfolder named media must push media dir to _media: ${entries.keys}")
            assertTrue("Coffre/_media/$directImg" in entries)
            assertEquals("![Sub](../_media/$subImg)", entries.getValue("Coffre/media/Carte.md").decodeToString())
            assertEquals("![Root](_media/$directImg)", entries.getValue("Coffre/Racine.md").decodeToString())
            assertContentEquals(subImgBytes, entries.getValue("Coffre/_media/$subImg"))
            assertContentEquals(directImgBytes, entries.getValue("Coffre/_media/$directImg"))

            val expectedNotice = "${getString(Res.string.snackbar_folder_downloaded)}. ${getString(Res.string.export_not_encrypted)}"
            vaultApp.waitUntil("unencrypted notice snackbar shown") {
                vaultApp.noteeManager.snackbars.any { it.toTextString() == expectedNotice }
            }
        } finally {
            vaultApp.close()
        }
    }
}
