package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.data.notes.services.goneFileNames
import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.filekit.drop.ClipboardPaste
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// The owner's request of 13 November: the same picture or file added again is not copied again
// (docs/design/note-files.md). Each way a file comes into a note: the picker of « Joindre des
// fichiers », a drop, a paste. Android adds through the same two (its picker, its clipboard): it has
// no share target. The files are counted in the storage folder, not by their rows
class SameFileAddedTest {

    private val app = EditorTestApp()
    private val folder = createTempDirectory().toFile()

    @AfterTest
    fun close() {
        app.close()
        folder.deleteRecursively()
    }

    // Each call its own folder: the same name twice is two files of the disk
    private fun fileNamed(name: String, bytes: ByteArray): File =
        createTempDirectory(folder.toPath()).toFile().resolve(name).apply { writeBytes(bytes) }

    private fun storedFiles(): Map<String, ByteArray> =
        app.fileStorageManager.files.filterKeys { isAStoredName(it.substringAfterLast('/')) }.mapKeys { it.key.substringAfterLast('/') }

    // The (legend, stored name) of each stored embed of the open note, in order
    private fun embeds(): List<Pair<String, String>> =
        Regex("""!\[([^\]]*)]\(([^)]+)\)""")
            .findAll(app.editorText)
            .filter { isAStoredName(it.groupValues[2]) }
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()

    private suspend fun openNote(content: String = "Texte"): Long {
        val (_, notes) = app.folder("Projets ${System.nanoTime()}", "Note" to content)
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.waitForEditorText(content)
        return notes.single().id
    }

    private suspend fun waitForEmbeds(count: Int) = app.waitUntil("$count lines name a file") { embeds().size == count }

    private fun pick(file: File) = app.ui { app.joinFiles(file) }

    private fun drop(vararg files: File) = app.ui { app.editorViewModel.dropFiles(files.map { PlatformFile(it) }, null) }

    private fun pastePicture(name: String, png: ByteArray) = app.ui { app.editorViewModel.paste(ClipboardPaste.Picture(name, png)) }

    private val pixels = ByteArray(5_000) { (it * 7).toByte() }

    @Test
    fun theSameFilePickedTwiceIsOneFileAndTwoLinesEachWithItsName() = runBlocking {
        openNote()
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        pick(fileNamed("copie.png", pixels))
        waitForEmbeds(2)

        assertEquals(1, storedFiles().size)
        val (first, second) = embeds()
        assertEquals("photo" to "copie", first.first to second.first)
        assertEquals(first.second, second.second)
        assertTrue(pixels.contentEquals(storedFiles().getValue(first.second)))
        // One row: the first one's name and legend stay with the file
        assertEquals(listOf("photo.png"), app.joinedFiles().map { it.fileName })
    }

    @Test
    fun theSameFileAddedToAnotherNoteIsTheFileTheFirstNoteNames() = runBlocking {
        openNote()
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        val name = embeds().single().second

        openNote("Autre")
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)

        assertEquals(name, embeds().single().second)
        assertEquals(setOf(name), storedFiles().keys)
    }

    @Test
    fun theSameFileDroppedTwiceAndTwiceInOneDropIsOneFile() = runBlocking {
        openNote()
        drop(fileNamed("a.png", pixels))
        waitForEmbeds(1)
        drop(fileNamed("b.png", pixels))
        waitForEmbeds(2)
        drop(fileNamed("c.png", pixels), fileNamed("d.png", pixels))
        waitForEmbeds(4)

        assertEquals(1, storedFiles().size)
        assertEquals(1, embeds().map { it.second }.toSet().size)
        assertEquals(listOf("a", "b", "c", "d"), embeds().map { it.first })
    }

    @Test
    fun twoNewFilesOfTheSameBytesInOneDropAreOneFile() = runBlocking {
        openNote()
        drop(fileNamed("c.png", pixels), fileNamed("d.png", pixels))
        waitForEmbeds(2)

        assertEquals(1, storedFiles().size)
        assertEquals(1, embeds().map { it.second }.toSet().size)
    }

    @Test
    fun theSamePicturePastedTwiceIsOneFile() = runBlocking {
        openNote()
        pastePicture("2026-11-13 21.00.00.png", pixels)
        waitForEmbeds(1)
        pastePicture("2026-11-13 21.00.05.png", pixels)
        waitForEmbeds(2)

        assertEquals(1, storedFiles().size)
        assertEquals(1, embeds().map { it.second }.toSet().size)
    }

    // A picture picked, then the same pasted, then dropped: one file whichever way it came
    @Test
    fun theWaysMeetOnOneFile() = runBlocking {
        openNote()
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        pastePicture("2026-11-13 21.00.05.png", pixels)
        waitForEmbeds(2)
        drop(fileNamed("photo.png", pixels))
        waitForEmbeds(3)

        assertEquals(1, storedFiles().size)
    }

    @Test
    fun differentBytesOfTheSameSizeAndNameAreTwoFiles() = runBlocking {
        openNote()
        val other = pixels.copyOf().also { it[0] = (it[0] + 1).toByte() }
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        pick(fileNamed("photo.png", other))
        waitForEmbeds(2)

        assertEquals(2, storedFiles().size)
        assertNotEquals(embeds()[0].second, embeds()[1].second)
    }

    // A large file that differs in its last byte only: the comparison goes to its end, a piece at a
    // time, and never reads a file whole
    @Test
    fun aLargeFileThatDiffersInItsLastByteIsSeen() = runBlocking {
        openNote()
        val big = ByteArray(3 * 1024 * 1024 + 17) { (it % 251).toByte() }
        val bigButOne = big.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        drop(fileNamed("film.mp4", big))
        waitForEmbeds(1)
        drop(fileNamed("film.mp4", bigButOne))
        waitForEmbeds(2)
        drop(fileNamed("film.mp4", big))
        waitForEmbeds(3)

        assertEquals(2, storedFiles().size)
        val (a, b, c) = embeds().map { it.second }
        assertNotEquals(a, b)
        assertEquals(a, c)
        assertEquals(0, app.fileStorageManager.wholeReads.get())
    }

    // The same bytes under another extension are another file: the stored name keeps its
    // extension, which says how the file shows and which app opens it
    @Test
    fun theSameBytesUnderAnotherExtensionAreAnotherFile() = runBlocking {
        openNote()
        pick(fileNamed("devis.pdf", pixels))
        waitForEmbeds(1)
        pick(fileNamed("devis.bin", pixels))
        waitForEmbeds(2)
        pick(fileNamed("DEVIS.PDF", pixels))
        waitForEmbeds(3)

        assertEquals(2, storedFiles().size)
        assertEquals(embeds()[0].second, embeds()[2].second)
    }

    // A width and a framing are the line's, never the file's: two lines naming one file keep their own
    @Test
    fun twoLinesOfOneFileKeepTheirOwnWidthAndFraming() = runBlocking {
        openNote()
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId) { it.copy(text = it.text + "\n\nMilieu\n\n", selection = androidx.compose.ui.text.TextRange(it.text.length + 10)) } }
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(2)
        val name = embeds()[0].second
        assertEquals(name, embeds()[1].second)

        app.waitUntil("the pane shows both pictures") { app.renderedItems.count { it is CompositionItem.Attachment } == 2 }
        val (first, second) = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().map { it.uiState }
        app.ui { assertTrue(first.onPictureKey!!(first.files[0], "w", "33%")) }
        app.waitUntil("the first line has its width") { "{w=33%}" in app.editorText }
        app.waitUntil("the pane shows it") {
            app.renderedItems.filterIsInstance<CompositionItem.Attachment>().firstOrNull()?.uiState?.files?.firstOrNull()?.look?.width == 0.33f
        }
        val again = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().map { it.uiState }[1]
        app.ui { assertTrue(again.onPictureKey!!(again.files[0], "crop", "10,10,50,50")) }
        app.waitUntil("the second line has its framing") { "crop=" in app.editorText }

        val lines = app.editorText.lines().filter { name in it }
        assertEquals(2, lines.size)
        assertTrue("{w=33%}" in lines[0] && "crop" !in lines[0], lines[0])
        assertTrue("crop=10,10,50,50" in lines[1] && "w=" !in lines[1], lines[1])
        assertEquals(1, storedFiles().size)
        assertTrue(second.files.isNotEmpty())
    }

    // A file deleted from one note stays while another names it; the last one gone, the next
    // launch deletes it, here and, through its list, from Drive
    @Test
    fun aFileStaysWhileANoteNamesItAndGoesAtTheLaunchAfterTheLast() = runBlocking {
        val a = openNote("A")
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        val name = embeds().single().second
        val b = openNote("B")
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        assertEquals(name, embeds().single().second)
        app.noteRepository.noteEditorSession.flush()

        app.noteRepository.deleteNote(a)
        assertEquals(emptySet(), app.noteFiles.cleanUpAtLaunch())
        app.noteRepository.emptyTrash()
        assertEquals(emptySet(), app.noteFiles.cleanUpAtLaunch())
        assertEquals(setOf(name), storedFiles().keys)

        // A third note, with no file: a database that holds no note at all judges nothing (the review)
        openNote("C")
        app.noteRepository.deleteNote(b)
        // In the Corbeille it is still named: Restaurer must find its picture
        assertEquals(emptySet(), app.noteFiles.cleanUpAtLaunch())
        app.noteRepository.emptyTrash()
        app.waitUntil("the Corbeille is empty") { app.noteRepository.getTrashFlow().first().isEmpty() }
        // A new run: what this one stored is the next launch's to judge
        val next = com.melanoxy.noteelus.data.notes.services.NoteFiles(app.fileStorageManager, app.database, null, null, session = { app.noteRepository.noteEditorSession })
        assertEquals(setOf(name), next.cleanUpAtLaunch())
        assertEquals(emptyMap(), storedFiles())
        assertEquals(setOf(name), app.fileStorageManager.goneFileNames())
        assertEquals(emptyList(), app.joinedFiles())
    }

    // A line taken out, then Annuler: its picture is still there, whenever the clean-up runs
    @Test
    fun aLineTakenOutThenAnnulerFindsItsPicture() = runBlocking {
        openNote("Texte")
        pick(fileNamed("photo.png", pixels))
        waitForEmbeds(1)
        val name = embeds().single().second
        val withTheLine = app.editorText
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId) { it.copy(text = "Texte", selection = androidx.compose.ui.text.TextRange(5)) } }
        app.waitForEditorText("Texte")
        app.noteRepository.noteEditorSession.flush()

        val next = com.melanoxy.noteelus.data.notes.services.NoteFiles(app.fileStorageManager, app.database, null, null, session = { app.noteRepository.noteEditorSession })
        assertEquals(emptySet(), next.cleanUpAtLaunch())
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
        app.waitForEditorText(withTheLine)
        assertEquals(setOf(name), storedFiles().keys)
    }
}
