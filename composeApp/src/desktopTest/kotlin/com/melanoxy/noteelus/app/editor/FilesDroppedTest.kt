package com.melanoxy.noteelus.app.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.feature.editor.EditorEvent
import com.melanoxy.noteelus.feature.editor.FileDropPlace
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeGalleryPlace
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.isAnEmptyLine
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteePaneFocus
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.feature.editor.items.EditorDropLine
import com.melanoxy.noteelus.feature.editor.items.editorDropLineAt
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.format.PENDING_IMPORT_PREFIX
import com.melanoxy.noteelus.core.notee.format.StoredAttachment
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.hasPendingImports
import com.melanoxy.noteelus.core.notee.format.insertAttachmentsAsBlock
import com.melanoxy.noteelus.core.notee.format.removePendingImportDests
import com.melanoxy.noteelus.core.notee.format.stripPendingImportEmbeds
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicInteger
import com.melanoxy.noteelus.core.filekit.drop.ClipboardPaste
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.snackbar_drop_failed
import com.melanoxy.noteelus.core.resources.toolbar_join_file
import com.melanoxy.noteelus.core.resources.toolbar_undo
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Files dragged from the Finder onto the editor or the pane, pasted, or picked with the paperclip.
// A test cannot drag from the Finder: it calls the drop as a real one does, with its list of files
class FilesDroppedTest {

    private val app = EditorTestApp()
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

    private suspend fun openNote(content: String): Long {
        val (_, notes) = app.folder("Projets", "Note" to content)
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.waitForEditorText(content)
        return notes.single().id
    }

    // The name each file was stored under, by the name it had
    private suspend fun storedNames(): Map<String, String> =
        app.joinedFiles().associate { it.fileName to it.filePath.substringAfterLast('/') }

    private suspend fun stored(name: String): String = storedNames().getValue(name)

    private fun drop(vararg dropped: File, at: Int) = app.ui {
        val open = app.noteRepository.noteEditorSession.editorStateFlow.value
        app.editorViewModel.dropFiles(dropped.map { PlatformFile(it) }, FileDropPlace(open.bufferId, open.textFieldValue.text, at))
    }

    private fun undo() = app.ui {
        app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_undo }.action!!()
    }

    private val dropFailed = listOf<NativeText>(NativeText.ResourceText(Res.string.snackbar_drop_failed))

    @Test
    fun aFileDroppedOnALineOfTheEditorIsABlockThereAndUndoTakesItBack() = runBlocking {
        openNote("Un\nDeux")
        drop(fileNamed("photo.png", "pixels"), at = 3)

        app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
        val name = stored("photo.png")
        app.waitForEditorText("Un\n\n![photo]($name)\n\nDeux")
        assertEquals("pixels", app.fileStorageManager.files.values.single().decodeToString())

        undo()
        app.waitForEditorText("Un\nDeux")
        // The copy stays among the attachments: the note's history may bring its line back
        assertEquals(1, app.joinedFiles().size)
        assertEquals(1, app.fileStorageManager.files.size)
    }

    @Test
    fun filesDroppedTogetherLandInTheirOrderPicturesAsOneGalleryAsOneUndoStep() = runBlocking {
        openNote("Texte")
        drop(
            fileNamed("a.png"), fileNamed("b.JPG"), fileNamed("son.mp3"), fileNamed("film.mp4"), fileNamed("devis.pdf"),
            at = 5,
        )

        app.waitUntil("the five files are stored") { app.joinedFiles().size == 5 }
        val n = storedNames()
        app.waitForEditorText(
            "Texte\n\n![a](${n["a.png"]}) ![b](${n["b.JPG"]})\n![son](${n["son.mp3"]})\n![film](${n["film.mp4"]})\n![devis](${n["devis.pdf"]})"
        )
        // A gallery of two, a sound, a video and a file chip: each its own kind in the pane
        app.waitUntil("the pane shows them") { app.renderedItems.size == 5 }

        undo()
        app.waitForEditorText("Texte")
    }

    @Test
    fun threeFilesDroppedBetweenTwoBlocksOfThePaneLandThere() = runBlocking {
        openNote("# Titre\n\nTexte")
        app.waitUntil("the pane shows two blocks") { app.renderedItems.size == 2 }
        val (title, text) = app.renderedItems.map { it.key }
        app.ui {
            app.editorViewModel.dropFiles(
                listOf(fileNamed("a.png"), fileNamed("b.png"), fileNamed("c.txt")).map { PlatformFile(it) },
                app.compositionViewModel.fileDropPlace(beforeKey = text),
            )
        }

        app.waitUntil("the files are stored") { app.joinedFiles().size == 3 }
        val n = storedNames()
        app.waitForEditorText("# Titre\n\n![a](${n["a.png"]}) ![b](${n["b.png"]})\n![c](${n["c.txt"]})\n\nTexte")
        undo()
        app.waitForEditorText("# Titre\n\nTexte")

        // Above the first block, and under the last one
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("d.png"))), app.compositionViewModel.fileDropPlace(beforeKey = title)) }
        app.waitUntil("d is stored") { app.joinedFiles().size == 4 }
        app.waitForEditorText("![d](${stored("d.png")})\n\n# Titre\n\nTexte")
        app.waitUntil("the pane is built again") { app.renderedItems.size == 3 }
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("e.png"))), app.compositionViewModel.fileDropPlace(beforeKey = null)) }
        app.waitUntil("e is stored") { app.joinedFiles().size == 5 }
        app.waitForEditorText("![d](${stored("d.png")})\n\n# Titre\n\nTexte\n\n![e](${stored("e.png")})")
    }

    // ---- WITH THE EMPTY LINES OF THE NOTE (4.2) ----

    // Between two paragraphs with three empty lines: the files land above the lower one, as a block
    // moved there does, with one empty line under them, and the empty lines stay where they were
    @Test
    fun filesDroppedAboveAParagraphLandUnderTheEmptyLinesOverIt() = runBlocking {
        val note = "Un\n\n\n\nDeux"
        openNote(note)
        app.waitUntil("the pane shows two paragraphs and two empty lines") { app.renderedItems.count { it.isAnEmptyLine } == 2 }
        val deux = app.renderedItems.filterNot { it.isAnEmptyLine }.last().key
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("a.png"))), app.compositionViewModel.fileDropPlace(beforeKey = deux)) }
        app.waitUntil("a is stored") { app.joinedFiles().size == 1 }
        app.waitForEditorText("Un\n\n\n\n![a](${stored("a.png")})\n\nDeux")
        undo()
        app.waitForEditorText(note)
    }

    // Under the last block: right under it, the empty lines that end the note left after them, where
    // they still push nothing
    @Test
    fun filesDroppedUnderTheLastBlockLandRightUnderIt() = runBlocking {
        val note = "Un\n\n\n"
        openNote(note)
        app.waitUntil("the pane shows the paragraph") { app.renderedItems.isNotEmpty() }
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("a.png"))), app.compositionViewModel.fileDropPlace(beforeKey = null)) }
        app.waitUntil("a is stored") { app.joinedFiles().size == 1 }
        app.waitForEditorText("Un\n\n![a](${stored("a.png")})\n\n\n")
    }

    // ---- ON A PICTURE OR A GALLERY ----

    // Pictures the note shows, among the app's attachments
    private fun present(vararg names: String) = names.forEach { app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/$it"] = byteArrayOf(1) }

    private suspend fun picturesShown(): NoteeGalleryPlace {
        app.waitUntil("the pane shows the pictures") { app.renderedItems.any { it is CompositionItem.Attachment } }
        return app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState.gallery!!
    }

    // Dropped on a picture: the pictures join it at their rank, the other files go under its block,
    // all in one step that Annuler takes back
    @Test
    fun filesDroppedOnAPictureJoinItAndTheOthersGoUnderItInOneStep() = runBlocking {
        val note = "Avant\n\n![a](a.png){w=50%}\n\nAprès"
        present("a.png")
        openNote(note)
        val pictures = picturesShown()
        app.ui {
            app.editorViewModel.dropFiles(
                listOf(fileNamed("n.png"), fileNamed("devis.pdf"), fileNamed("m.jpg")).map { PlatformFile(it) },
                app.compositionViewModel.fileDropPlaceOn(pictures, at = 0),
            )
        }
        app.waitUntil("the three are stored") { app.joinedFiles().size == 3 }
        val n = storedNames()
        app.waitForEditorText("Avant\n\n![n](${n["n.png"]}){w=50%} ![m](${n["m.jpg"]}) ![a](a.png)\n\n![devis](${n["devis.pdf"]})\n\nAprès")
        undo()
        app.waitForEditorText(note)
    }

    // Files that are no picture, dropped on a gallery, all go under it
    @Test
    fun filesThatAreNoPictureDroppedOnAGalleryGoUnderIt() = runBlocking {
        val note = "![a](a.png) ![b](b.png)\n\nAprès"
        present("a.png", "b.png")
        openNote(note)
        val pictures = picturesShown()
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("devis.pdf"))), app.compositionViewModel.fileDropPlaceOn(pictures, at = 1)) }
        app.waitUntil("it is stored") { app.joinedFiles().size == 1 }
        app.waitForEditorText("![a](a.png) ![b](b.png)\n\n![devis](${stored("devis.pdf")})\n\nAprès")
    }

    // The gallery went while the files were read: they go at the cursor, as when the note moved on
    @Test
    fun filesDroppedOnAGalleryThatWentGoAtTheCursor() = runBlocking {
        present("a.png")
        openNote("![a](a.png)\n\nTexte")
        val pictures = picturesShown()
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId) { TextFieldValue("Texte", TextRange(5)) } }
        app.waitForEditorText("Texte")
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("n.png"))), app.compositionViewModel.fileDropPlaceOn(pictures, at = 1)) }
        app.waitUntil("it is stored") { app.joinedFiles().size == 1 }
        app.waitForEditorText("Texte\n![n](${stored("n.png")})")
    }

    @Test
    fun nothingDroppedOnAPictureReachesTheNoteWhileTheAppIsLocked() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val note = "![a](a.png)\n\nTexte"
        present("a.png")
        openNote(note)
        val pictures = picturesShown()
        assertTrue(lock.setPassword("bon", lockNow = true))
        app.ui { app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("n.png"))), app.compositionViewModel.fileDropPlaceOn(pictures, at = 1)) }
        delay(1_000)
        assertEquals(note, app.editorText)
        assertEquals(emptyList(), app.joinedFiles())
    }

    // « Ajouter une image à côté », then the lock before the file dialog answers: nothing is written
    @Test
    fun picturesPickedBesideAPictureWhileTheAppIsLockedAreNotWritten() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val note = "![a](a.png)\n\nTexte"
        present("a.png")
        openNote(note)
        app.waitUntil("the pane shows the picture") { app.renderedItems.any { it is CompositionItem.Attachment } }
        val picture = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState
        val write = picture.onAddBeside!!.invoke(picture.files[0])
        assertTrue(lock.setPassword("bon", lockNow = false))
        app.ui { app.editorViewModel.joinFilesBeside(write) }
        lock.lock()
        app.ui { app.editorViewModel.editorUiState.onSelectedNewFilesToJoin(listOf(PlatformFile(fileNamed("n.png")))) }
        delay(1_000)
        assertEquals(note, app.editorText)
    }

    @Test
    fun aFolderOrAFileThatCannotBeReadAddsNothingAndSaysSo() = runBlocking {
        openNote("Texte")
        val folder = createTempDirectory(files.toPath()).toFile()
        drop(fileNamed("a.png"), folder, at = 5)
        app.waitUntil("the message shows") { app.noteeManager.snackbars == dropFailed }

        val gone = fileNamed("gone.png").apply { delete() }
        drop(gone, fileNamed("b.png"), at = 5)
        app.waitUntil("the message shows again") { app.noteeManager.snackbars.size == 2 }
        app.settle()
        assertEquals("Texte", app.editorText)
        assertEquals(emptyList(), app.joinedFiles())
        assertTrue(app.fileStorageManager.files.isEmpty())
    }

    @Test
    fun withNoNoteOpenTheDropIsRefused() = runBlocking {
        assertEquals(null, app.openNoteId)
        app.ui {
            assertFalse(app.editorViewModel.acceptsFiles())
            app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("a.png"))), null)
            app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", byteArrayOf(1)))
        }
        app.settle()
        assertEquals("", app.editorText)
        assertEquals(emptyList(), app.joinedFiles())
    }

    @Test
    fun nothingDroppedOrPastedReachesANoteWhileTheAppIsLocked() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        openNote("Courses")
        assertTrue(lock.setPassword("bon", lockNow = true))
        app.ui {
            assertFalse(app.editorViewModel.acceptsFiles())
            app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("a.png"))), null)
            app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", byteArrayOf(1)))
            app.editorViewModel.paste(ClipboardPaste.Files(listOf(PlatformFile(fileNamed("b.pdf")))))
        }
        delay(1_000)
        assertEquals("Courses", app.editorText)
        assertEquals(emptyList(), app.joinedFiles())
        assertTrue(app.fileStorageManager.files.isEmpty())
    }

    @Test
    fun aPicturePastedIsAPngNamedByItsDateAtTheCaret() = runBlocking {
        openNote("Avant Après")
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId) { it.copy(selection = TextRange(5)) } }
        val png = byteArrayOf(-119, 80, 78, 71)
        app.ui { app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", png)) }

        app.waitUntil("the picture is stored") { app.joinedFiles().size == 1 }
        val joined = app.joinedFiles().single()
        assertEquals("png", joined.fileExtension)
        val name = stored("2026-11-12 14.03.05.png")
        assertTrue(name.endsWith(".png"))
        app.waitForEditorText("Avant\n![2026-11-12 14.03.05]($name)\n Après")
        assertTrue(png.contentEquals(app.fileStorageManager.files.values.single()))

        undo()
        app.waitForEditorText("Avant Après")
    }

    // On the empty line right above a paragraph the picture is a block of its own, the gap of a
    // dropped file under it: it does not join the paragraph
    @Test
    fun aPicturePastedOnTheEmptyLineAboveAParagraphKeepsAGapUnderIt() = runBlocking {
        openNote("Avant\n\n\nAprès")
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId) { it.copy(selection = TextRange(7)) } }
        app.ui { app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", byteArrayOf(1))) }
        app.waitUntil("the picture is stored") { app.joinedFiles().size == 1 }
        val name = stored("2026-11-12 14.03.05.png")
        app.waitForEditorText("Avant\n\n![2026-11-12 14.03.05]($name)\n\nAprès")
    }

    @Test
    fun filesCopiedInTheFinderAndPastedGoInAsDropped() = runBlocking {
        openNote("Texte")
        app.ui { app.editorViewModel.paste(ClipboardPaste.Files(listOf(PlatformFile(fileNamed("a.png")), PlatformFile(fileNamed("b.pdf"))))) }
        app.waitUntil("both are stored") { app.joinedFiles().size == 2 }
        val n = storedNames()
        // At the caret, at the start of the note opened
        app.waitForEditorText("![a](${n["a.png"]})\n![b](${n["b.pdf"]})\nTexte")
    }

    @Test
    fun thePaperclipOpensThePickerAndNoLongerSaysComingSoon() = runBlocking {
        openNote("Texte")
        val event = async { withTimeout(3_000) { app.editorViewModel.editorUiState.editorEventSharedFlow.first() } }
        app.settle()
        app.ui {
            app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_join_file }.action!!()
        }
        assertEquals(EditorEvent.OpenPickerFiles, event.await())
        assertEquals(emptyList(), app.noteeManager.snackbars)
        assertEquals(emptyList(), app.noteeManager.dialogs, "the paperclip asks no legend")

        // What the picker gives back is written as Média writes it, any file as an attached file
        app.joinFiles(fileNamed("devis.pdf"))
        app.waitUntil("the file is stored") { app.joinedFiles().size == 1 }
        app.waitForEditorText("![devis](${stored("devis.pdf")})\nTexte")
    }

    @Test
    fun attachmentsAsABlockKeepABlankLineOnEachSide() {
        val a = listOf(StoredAttachment("x.png", "a.png"))
        fun at(text: String, offset: Int) = TextAndSelection(text, TextRange(0)).insertAttachmentsAsBlock(a, offset).text
        assertEquals("![a](x.png)", at("", 0))
        assertEquals("![a](x.png)\n\nUn", at("Un", 0))
        assertEquals("Un\n\n![a](x.png)", at("Un", 2))
        assertEquals("Un\n\n![a](x.png)\n\nDeux", at("Un\nDeux", 3))
        assertEquals("Un\n\n![a](x.png)\n\nDeux", at("Un\n\nDeux", 3))
        assertEquals("Un\n\n![a](x.png)\n\nDeux", at("Un\n\nDeux", 4))
        // Inside a line: under that line
        assertEquals("Un\n\n![a](x.png)\n\nDeux", at("Un\nDeux", 1))
        assertEquals("Un\r\n\r\n![a](x.png)\r\n\r\nDeux", at("Un\r\nDeux", 4))
    }

    @Test
    fun theLockThatComesWhileTheFilesAreReadKeepsThemOut() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        openNote("Courses")
        assertTrue(lock.setPassword("bon", lockNow = false))
        val open = app.noteRepository.noteEditorSession.editorStateFlow.value
        app.ui {
            assertTrue(app.editorViewModel.acceptsFiles())
            app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("a.png"))), FileDropPlace(open.bufferId, "Courses", 7))
            lock.lock()
        }
        delay(1_000)
        assertEquals("Courses", app.editorText)
        assertEquals(emptyList(), app.joinedFiles())
    }

    @Test
    fun aNoteOfANewerNoteeTakesNoFiles() = runBlocking {
        val text = "::notee{v=2}\nTexte"
        openNote(text)
        app.ui {
            assertFalse(app.editorViewModel.acceptsFiles())
            app.editorViewModel.dropFiles(listOf(PlatformFile(fileNamed("a.png"))), null)
            app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", byteArrayOf(1)))
        }
        app.settle()
        assertEquals(text, app.editorText)
        assertEquals(emptyList(), app.joinedFiles())
    }

    @Test
    fun aPictureGoesAfterThePanesBlockThatHasTheFocus() = runBlocking {
        openNote("Texte")
        val session = app.noteRepository.noteEditorSession
        val written = mutableListOf<String>()
        session.paneFocus = object : NoteePaneFocus {
            override val bufferId = session.editorStateFlow.value.bufferId
            override fun format(function: (TextAndSelection) -> TextAndSelection) = error("no format")
            override fun insertAfter(function: (TextAndSelection) -> TextAndSelection) {
                written += function(TextAndSelection("", TextRange(0))).text
            }
        }
        app.ui { app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", byteArrayOf(1))) }
        app.waitUntil("the picture is written in the pane") { written.isNotEmpty() }
        assertEquals(listOf("![2026-11-12 14.03.05](${stored("2026-11-12 14.03.05.png")})"), written)
        assertEquals("Texte", app.editorText)
        session.paneFocus = null
    }

    @Test
    fun theEditorsDropLineIsBetweenWholeLinesNearestThePointer() {
        val text = "Un\nune ligne longue que l'editeur coupe en plusieurs morceaux\nDeux"
        val layout = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
            .measure(text, TextStyle(fontSize = 10.sp), constraints = Constraints(maxWidth = 80))
        assertTrue(layout.lineCount > 4, "the long line wraps")
        fun top(line: Int) = layout.getLineTop(line)
        fun bottom(line: Int) = layout.getLineBottom(line)
        val last = layout.lineCount - 1
        // Upper half of the first line: above it; lower half: under it
        assertEquals(EditorDropLine(0, top(0)), editorDropLineAt(layout, text, top(0) + 1))
        assertEquals(EditorDropLine(3, bottom(0)), editorDropLineAt(layout, text, bottom(0) - 1))
        // Over a wrapped line: above or under the whole of it, never inside it
        val long = text.indexOf('\n', 3)
        assertEquals(EditorDropLine(3, top(1)), editorDropLineAt(layout, text, top(1) + 1))
        assertEquals(EditorDropLine(long + 1, bottom(last - 1)), editorDropLineAt(layout, text, bottom(last - 1) - 1))
        // Under the end of the text, as under a short note: at its end
        assertEquals(EditorDropLine(text.length, bottom(last)), editorDropLineAt(layout, text, bottom(last) + 500))
        assertEquals(EditorDropLine(0, 0f), editorDropLineAt(layout, "", 40f))
    }

    @Test
    fun droppingMultipleFilesInsertsTempPlaceholdersImmediatelyAndNeverPersistsThem() = runBlocking {
        val noteId = openNote("Avant\nAprès")
        val firstWriteStarted = CompletableDeferred<Unit>()
        val releaseFirstWrite = CompletableDeferred<Unit>()
        val releaseSecondWrite = CompletableDeferred<Unit>()
        val writeIndex = AtomicInteger(0)
        app.fileStorageManager.beforeWrite = {
            when (writeIndex.incrementAndGet()) {
                1 -> {
                    firstWriteStarted.complete(Unit)
                    releaseFirstWrite.await()
                }
                2 -> releaseSecondWrite.await()
            }
        }

        drop(fileNamed("photo.png", "pixels"), fileNamed("devis.pdf", "pdf"), at = 5)
        // Synchronously after dropFiles returns on the UI thread, temp placeholders are already present
        val immediate = app.editorText
        assertTrue(hasPendingImports(immediate), "temp placeholders should appear immediately: $immediate")
        assertTrue("![photo]($PENDING_IMPORT_PREFIX" in immediate)
        assertTrue("![devis]($PENDING_IMPORT_PREFIX" in immediate)

        // Editor folds pending destinations cleanly to (importing…)
        val folds = noteeFoldsOf(immediate, { null }, NoteeFoldWords("image", "video", "sound", "file", "importing…"))
        assertEquals(listOf("(importing…)", "(importing…)"), folds.map { it.shown })

        // Pane renders Importing cards while writes are still blocked
        app.waitUntil("pane shows importing cards") {
            app.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                .count { it.uiState.kind == NoteeAttachmentKind.Importing } == 2
        }

        // Flushing to DB while pending never persists ~pending-import- tokens
        firstWriteStarted.await()
        app.noteRepository.noteEditorSession.flush()
        assertFalse(hasPendingImports(app.databaseText(noteId).orEmpty()), "DB must never hold pending tokens")
        assertEquals("Avant\nAprès", app.databaseText(noteId))

        // First file completes while second is still importing
        releaseFirstWrite.complete(Unit)
        app.waitUntil("first file is stored") { app.joinedFiles().size == 1 }
        val storedPhoto = stored("photo.png")
        app.waitUntil("first placeholder swapped while second stays pending") {
            "![photo]($storedPhoto)" in app.editorText &&
                app.editorText.count { it == '~' } == 1
        }
        assertFalse(hasPendingImports(app.databaseText(noteId).orEmpty()))

        // Second file completes
        releaseSecondWrite.complete(Unit)
        app.waitUntil("both files are stored") { app.joinedFiles().size == 2 }
        val storedDevis = stored("devis.pdf")
        app.waitForEditorText("Avant\n\n![photo]($storedPhoto)\n![devis]($storedDevis)\n\nAprès")

        app.noteRepository.noteEditorSession.flush()
        assertEquals("Avant\n\n![photo]($storedPhoto)\n![devis]($storedDevis)\n\nAprès", app.databaseText(noteId))

        // Single undo reverts the whole drop cleanly
        undo()
        app.waitForEditorText("Avant\nAprès")
    }

    @Test
    fun concurrentTypingDuringDropPreservesTypedTextWhenTokensSwap() = runBlocking {
        val noteId = openNote("Debut\nFin")
        val firstStarted = CompletableDeferred<Unit>()
        val releaseWrites = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            firstStarted.complete(Unit)
            releaseWrites.await()
        }

        drop(fileNamed("a.png", "a"), fileNamed("b.pdf", "b"), at = 5)
        firstStarted.await()

        // User types above and below while files are still importing
        app.ui {
            app.noteRepository.noteEditorSession.edit(app.bufferId) { current ->
                val updated = "Plus " + current.text + "\nSuite"
                TextFieldValue(updated, TextRange(updated.length))
            }
        }
        app.noteRepository.noteEditorSession.flush()
        assertEquals("Plus Debut\n\nFin\nSuite", app.databaseText(noteId))

        releaseWrites.complete(Unit)
        app.waitUntil("both files stored") { app.joinedFiles().size == 2 }
        val n = storedNames()
        app.waitForEditorText("Plus Debut\n\n![a](${n["a.png"]})\n![b](${n["b.pdf"]})\n\nFin\nSuite")
    }

    @Test
    fun unreadableDropLockMidImportAndNoteSwitchMidImportRollBackCleanly() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val (folder, notes) = app.folder("Folder", "One" to "Premier", "Two" to "Deuxieme")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("Premier")

        // 1. Folder drop rolls back placeholder immediately
        val dir = createTempDirectory(files.toPath()).toFile()
        drop(fileNamed("ok.png", "ok"), dir, at = 7)
        app.waitUntil("drop failed snackbar shown") { app.noteeManager.snackbars == dropFailed }
        app.waitForEditorText("Premier")
        assertFalse(hasPendingImports(app.editorText))
        assertEquals("Premier", app.databaseText(notes[0].id))

        // 2. Lock mid-import rolls back remaining placeholder
        assertTrue(lock.setPassword("bon", lockNow = false))
        val writeStarted = CompletableDeferred<Unit>()
        val releaseWrite = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            writeStarted.complete(Unit)
            releaseWrite.await()
        }
        drop(fileNamed("secret.png", "data"), at = 7)
        assertTrue(hasPendingImports(app.editorText))
        writeStarted.await()
        lock.lock()
        releaseWrite.complete(Unit)
        app.waitUntil("placeholder removed after lock") { !hasPendingImports(app.editorText) }
        assertEquals("Premier", app.editorText)
        assertEquals("Premier", app.databaseText(notes[0].id))

        // 3. Note switch mid-import keeps both notes clean
        assertEquals(com.melanoxy.noteelus.data.notes.lock.PasswordCheck.Right, lock.unlock("bon"))
        val switchWriteStarted = CompletableDeferred<Unit>()
        val switchRelease = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            switchWriteStarted.complete(Unit)
            switchRelease.await()
        }
        drop(fileNamed("later.png", "later"), at = 7)
        assertTrue(hasPendingImports(app.editorText))
        switchWriteStarted.await()
        app.ui { app.clickNote(folder, notes[1]) }
        app.waitForEditorText("Deuxieme")
        switchRelease.complete(Unit)
        app.settle()
        assertEquals("Premier", app.databaseText(notes[0].id))
        assertEquals("Deuxieme", app.databaseText(notes[1].id))
        assertEquals("Deuxieme", app.editorText)
    }

    @Test
    fun pendingImportStripAndPartialRemovalPreserveFormattingAndGalleryAttributes() {
        val singleBlock = "Un\n\n![photo](${PENDING_IMPORT_PREFIX}1.png)\n\nDeux"
        assertEquals("Un\n\nDeux", stripPendingImportEmbeds(singleBlock))

        val atStart = "![photo](${PENDING_IMPORT_PREFIX}1.png)\n\nUn"
        assertEquals("Un", stripPendingImportEmbeds(atStart))

        val atEnd = "Un\n\n![photo](${PENDING_IMPORT_PREFIX}1.png)"
        assertEquals("Un", stripPendingImportEmbeds(atEnd))

        val multiFilePartial = "Un\n\n![a](uuid-a.png)\n![b](${PENDING_IMPORT_PREFIX}2.pdf)\n\nDeux"
        assertEquals("Un\n\n![a](uuid-a.png)\n\nDeux", removePendingImportDests(multiFilePartial, setOf("${PENDING_IMPORT_PREFIX}2.pdf")))

        val galleryWithAttrs = "Avant\n\n![n](${PENDING_IMPORT_PREFIX}1.png){w=50%} ![m](${PENDING_IMPORT_PREFIX}2.jpg) ![a](a.png)\n\nAprès"
        assertEquals("Avant\n\n![a](a.png){w=50%}\n\nAprès", stripPendingImportEmbeds(galleryWithAttrs))
    }

    private fun importingAttachments(): List<CompositionItem.Attachment> =
        app.renderedItems.filterIsInstance<CompositionItem.Attachment>()
            .filter { it.uiState.kind == NoteeAttachmentKind.Importing }

    @Test
    fun cancellingSingleDropMidWriteAbortsWriteRestoresTextAndShowsNoError() = runBlocking {
        val noteId = openNote("Avant\nAprès")
        val writeStarted = CompletableDeferred<Unit>()
        val writeCancelled = CompletableDeferred<Unit>()
        val releaseWrite = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            writeStarted.complete(Unit)
            try {
                releaseWrite.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                writeCancelled.complete(Unit)
                throw e
            }
        }

        drop(fileNamed("big.mkv", "video"), at = 5)
        app.waitUntil("importing card shown") { importingAttachments().size == 1 }
        writeStarted.await()

        val card = importingAttachments().single()
        val file = card.uiState.files.single()
        app.ui { card.uiState.onCancelImport!!.invoke(file) }

        // Placeholder vanishes immediately and the blocked write is cancelled
        assertFalse(hasPendingImports(app.editorText))
        assertEquals("Avant\nAprès", app.editorText)
        withTimeout(5_000) { writeCancelled.await() }

        app.settle()
        assertTrue(app.joinedFiles().isEmpty(), "cancelled file must not be stored")
        assertTrue(app.noteeManager.snackbars.isEmpty(), "cancel must not show an error snackbar: ${app.noteeManager.snackbars}")
        assertEquals("Avant\nAprès", app.databaseText(noteId))
        app.noteRepository.noteEditorSession.flush()
        assertEquals("Avant\nAprès", app.databaseText(noteId))
    }

    @Test
    fun cancellingActiveFileInMultiDropLetsNextFileComplete() = runBlocking {
        val noteId = openNote("Avant\nAprès")
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        val neverFinishFirst = CompletableDeferred<Unit>()
        val writeIndex = AtomicInteger(0)
        app.fileStorageManager.beforeWrite = {
            if (writeIndex.incrementAndGet() == 1) {
                firstStarted.complete(Unit)
                try {
                    neverFinishFirst.await()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    firstCancelled.complete(Unit)
                    throw e
                }
            }
        }

        drop(fileNamed("first.mkv", "one"), fileNamed("second.pdf", "two"), at = 5)
        app.waitUntil("both importing cards shown") { importingAttachments().size == 2 }
        firstStarted.await()

        val firstCard = importingAttachments().first { it.uiState.files.single().alt == "first" }
        val firstFile = firstCard.uiState.files.single()
        app.ui { firstCard.uiState.onCancelImport!!.invoke(firstFile) }

        withTimeout(5_000) { firstCancelled.await() }
        app.waitUntil("second file stored") { app.joinedFiles().size == 1 }
        val storedSecond = stored("second.pdf")
        app.waitForEditorText("Avant\n\n![second]($storedSecond)\n\nAprès")
        assertTrue(app.noteeManager.snackbars.isEmpty(), "cancel must not show an error snackbar: ${app.noteeManager.snackbars}")
        app.noteRepository.noteEditorSession.flush()
        assertEquals("Avant\n\n![second]($storedSecond)\n\nAprès", app.databaseText(noteId))
    }

    @Test
    fun cancellingQueuedFileInMultiDropSkipsItAndFirstCompletes() = runBlocking {
        val noteId = openNote("Avant\nAprès")
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val writeCount = AtomicInteger(0)
        app.fileStorageManager.beforeWrite = {
            if (writeCount.incrementAndGet() == 1) {
                firstStarted.complete(Unit)
                releaseFirst.await()
            }
        }

        drop(fileNamed("first.png", "one"), fileNamed("second.mkv", "two"), at = 5)
        app.waitUntil("both importing cards shown") { importingAttachments().size == 2 }
        firstStarted.await()

        val secondCard = importingAttachments().first { it.uiState.files.single().alt == "second" }
        val secondFile = secondCard.uiState.files.single()
        app.ui { secondCard.uiState.onCancelImport!!.invoke(secondFile) }

        assertTrue(secondFile.name !in app.editorText, "queued placeholder removed immediately")
        releaseFirst.complete(Unit)
        app.waitUntil("first file stored") { app.joinedFiles().size == 1 }
        val storedFirst = stored("first.png")
        app.waitForEditorText("Avant\n\n![first]($storedFirst)\n\nAprès")
        assertEquals(1, writeCount.get(), "cancelled queued file must never start writing")
        assertTrue(app.noteeManager.snackbars.isEmpty(), "cancel must not show an error snackbar: ${app.noteeManager.snackbars}")
        app.noteRepository.noteEditorSession.flush()
        assertEquals("Avant\n\n![first]($storedFirst)\n\nAprès", app.databaseText(noteId))
    }

    @Test
    fun cancellingAllFilesInMultiDropOneByOneRestoresOriginalTextAndUndo() = runBlocking {
        val noteId = openNote("Avant\nAprès")
        val firstStarted = CompletableDeferred<Unit>()
        val neverFinish = CompletableDeferred<Unit>()
        app.fileStorageManager.beforeWrite = {
            firstStarted.complete(Unit)
            neverFinish.await()
        }

        drop(fileNamed("one.mkv", "one"), fileNamed("two.mkv", "two"), at = 5)
        app.waitUntil("both importing cards shown") { importingAttachments().size == 2 }
        firstStarted.await()

        // Cancel queued #2 first, then active #1
        val secondCard = importingAttachments().first { it.uiState.files.single().alt == "two" }
        app.ui { secondCard.uiState.onCancelImport!!.invoke(secondCard.uiState.files.single()) }
        assertTrue(hasPendingImports(app.editorText))

        // Mid-batch autosave must still persist original text without pending tokens
        app.noteRepository.noteEditorSession.flush()
        assertEquals("Avant\nAprès", app.databaseText(noteId))

        app.waitUntil("one importing card remains") { importingAttachments().size == 1 }
        val firstCard = importingAttachments().single()
        app.ui { firstCard.uiState.onCancelImport!!.invoke(firstCard.uiState.files.single()) }

        assertEquals("Avant\nAprès", app.editorText)
        assertEquals(
            emptyList<TextFieldValue>(),
            app.noteRepository.noteEditorSession.editorStateFlow.value.undoHistory.undoSteps,
        )
        app.settle()
        assertTrue(app.joinedFiles().isEmpty())
        assertTrue(app.noteeManager.snackbars.isEmpty())
        assertEquals("Avant\nAprès", app.databaseText(noteId))
    }
}
