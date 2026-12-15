package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_caption_title
import noteelus.composeapp.generated.resources.composition_menu_delete
import noteelus.composeapp.generated.resources.composition_menu_edit_caption
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_insert
import noteelus.composeapp.generated.resources.composition_menu_move_down
import noteelus.composeapp.generated.resources.composition_menu_download
import noteelus.composeapp.generated.resources.composition_move_block
import noteelus.composeapp.generated.resources.composition_menu_reset
import noteelus.composeapp.generated.resources.composition_menu_rotate
import noteelus.composeapp.generated.resources.composition_picture_large
import noteelus.composeapp.generated.resources.composition_picture_medium
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_take_out
import noteelus.composeapp.generated.resources.composition_picture_add_beside
import noteelus.composeapp.generated.resources.composition_picture_resize
import noteelus.composeapp.generated.resources.composition_picture_small
import noteelus.composeapp.generated.resources.composition_table_align_center
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.snackbar_media_export_saved
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Collections
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The controls of a picture in the rendered pane (docs/design/pane-pictures.md, 6g-2): the pill of
// the three sizes, the grip, the « ··· » and its menu, each written into the note in one step of
// Annuler. Real pictures on the disk, decoded by Coil, in the whole pane
class PictureControlsTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-controls").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        listOf("q.png", "r.png").forEach { name ->
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            graphics.color = java.awt.Color(200, 40, 40)
            graphics.fillRect(0, 0, 400, 200)
            graphics.dispose()
            val file = File(folder, name)
            ImageIO.write(image, "png", file)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
    }

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene(height = 720) {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
        folder.deleteRecursively()
    }

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the picture is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    // The pointer comes over the picture there, and the fades get to their end
    private suspend fun hover(at: Offset) {
        scene.hoverAt(at.x, at.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the controls show") { scene.boundsOf(described(OPTIONS)) != null }
    }

    private suspend fun look(note: String) {
        app.waitForEditorText(note)
        // The pane has read it again, so that the next control writes into what it shows
        app.settle()
    }

    private fun clickText(value: String) {
        scene.renderFrame()
        scene.clickOn(text(value))
        scene.renderFrame()
    }

    // Inside the picture at the top of the pane, whether across it, at half its width or centred
    private val middle = Offset(300f, 120f)

    private suspend fun openMenu() {
        hover(middle)
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the picture's menu is open") { scene.boundsOf(text(ROTATE)) != null }
    }

    // ---- THE BLOCK'S HANDLE ----

    // Beside a tall picture the six dots stand at its top, where they stand beside a paragraph's
    // first line, though the pill of sizes under it holds a line of text
    @Test
    fun theHandleOfATallPictureStandsAtItsTopAsBesideAParagraph() = runBlocking {
        val note = "Avant\n\n![a](q.png)"
        openNote(note)
        app.settle()
        scene.renderFrame()
        val avant = scene.texts.first { it.first == "Avant" }.second
        scene.hoverAt(300f, avant.center.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        val paragraphHandle = scene.allBoundsOf(described(HANDLE)).single()
        hover(Offset(300f, avant.bottom + 150f))
        scene.clockMillis += 1_000
        scene.renderFrame()
        val pictureHandle = scene.allBoundsOf(described(HANDLE)).maxBy { it.top }
        // The « ··· » sits a medium padding inside the picture's top right corner
        val pictureTop = assertNotNull(scene.boundsOf(described(OPTIONS))).top - 8f
        assertEquals(paragraphHandle.top - avant.top, pictureHandle.top - pictureTop, 2f, "as far below the block's top as beside a paragraph")
    }

    // ---- AT REST ----

    @Test
    fun nothingShowsAtRestAndAllShowsUnderThePointer() = runBlocking {
        openNote("![a](q.png)")
        app.settle()
        scene.clockMillis += 1_000
        scene.renderFrame()
        assertNull(scene.boundsOf(described(OPTIONS)))
        assertNull(scene.boundsOf(described(RESIZE)))
        assertNull(scene.boundsOf(text(MEDIUM)))
        hover(middle)
        assertNotNull(scene.boundsOf(described(RESIZE)))
        assertNotNull(scene.boundsOf(text(MEDIUM)))
        // The pointer leaves: the controls fade, then are gone
        scene.hoverAt(400f, 590f)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        // The clock moves with each frame: a fade only ends when time passes, however loaded the machine is
        app.waitUntil("the controls are gone") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(OPTIONS)) == null }
        assertNull(scene.boundsOf(text(MEDIUM)))
    }

    // ---- THE PILL ----

    // A small picture keeps its pill under it (never beside), aligned under its grip (or centred
    // when narrower than the pill); the gap under the picture row still opens a line
    @Test
    fun thePillOfASmallPictureIsUnderItAndTheGapBesideItIsFree() = runBlocking {
        val note = "Avant\n\n![a](q.png){w=33%}\n\nAprès"
        openNote(note)
        app.waitUntil("the pane shows « Après »") { scene.renderFrame(); scene.texts.any { it.first == "Après" } }
        app.settle()
        val avant = scene.texts.first { it.first == "Avant" }.second
        val apres = scene.texts.first { it.first == "Après" }.second
        hover(Offset(avant.left + 30f, (avant.bottom + apres.top) / 2))
        val picture = checkNotNull(scene.boundsOf(described(OPTIONS))).let { options ->
            androidx.compose.ui.geometry.Rect(avant.left, avant.bottom, options.right, apres.top)
        }
        val pill = checkNotNull(scene.boundsOf(text(SMALL)))
        val large = checkNotNull(scene.boundsOf(text(LARGE)))
        val grip = checkNotNull(scene.boundsOf(described(RESIZE)))
        assertTrue(pill.top >= grip.bottom, "the pill $pill sits under the grip $grip, never beside")
        assertTrue(large.right <= picture.right + 16f, "the pill $pill/$large stays under the picture $picture")
        // A click in the gap under the block beside the pill still opens a line there
        scene.clickAt(large.right + 24f, apres.top - 3f)
        app.waitUntil("a line opened under the picture, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "" }
        scene.typeText("Milieu")
        app.waitForEditorText("Avant\n\n![a](q.png){w=33%}\n\nMilieu\n\nAprès")
    }

    @Test
    fun eachSizeOfThePillIsWrittenInOneStep() = runBlocking {
        openNote("![a](q.png)")
        hover(middle)
        clickText(MEDIUM)
        look("![a](q.png){w=66%}")
        hover(Offset(100f, 60f))
        clickText(SMALL)
        look("![a](q.png){w=33%}")
        hover(Offset(60f, 80f))
        clickText(LARGE)
        look("![a](q.png)")
        undo("![a](q.png){w=33%}")
        undo("![a](q.png){w=66%}")
        undo("![a](q.png)")
    }

    // Hovering and clicking a pill laid out under a small picture keeps working over the next block
    @Test
    fun hoveringAndClickingAPillUnderASmallPictureWorksOverTheNextBlock() = runBlocking {
        openNote("![a](q.png){w=33%}\n\nAprès")
        hover(Offset(100f, 60f))
        val pill = checkNotNull(scene.boundsOf(text(LARGE)))
        val apres = scene.texts.first { it.first == "Après" }.second
        assertTrue(pill.bottom > apres.top - 16f, "the pill sits under the picture, towards the next block (${pill.top} vs ${apres.top})")
        scene.hoverAt(pill.center.x, pill.center.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        assertNotNull(scene.boundsOf(described(OPTIONS)), "the controls stay shown when moving to the pill below")
        clickText(LARGE)
        look("![a](q.png)\n\nAprès")
    }

    // The pointer goes from a small picture down to its pill, which lies under it over the next block:
    // the controls stay all the way, in the gap too, and a click on « Moyen » sizes the picture and
    // does not fall through to the block under
    @Test
    fun thePointerGoingFromASmallPictureToItsPillKeepsTheControlsAndTheClickSizesWithoutReachingTheBlockUnder() = runBlocking {
        openNote("![a](q.png){w=33%}\n\nAprès")
        val start = Offset(100f, 60f)
        hover(start)
        val pill = checkNotNull(scene.boundsOf(text(MEDIUM)))
        val apres = scene.texts.first { it.first == "Après" }.second
        assertTrue(pill.bottom > apres.top, "the pill lies over the block under: $pill, « Après » at $apres")
        val end = pill.center
        val steps = 16
        for (step in 1..steps) {
            val at = start + (end - start) * (step.toFloat() / steps)
            scene.hoverAt(at.x, at.y)
            scene.clockMillis += 100
            scene.renderFrame()
            assertNotNull(scene.boundsOf(described(OPTIONS)), "the controls went at $at, on the way to the pill at $pill")
            assertNotNull(scene.boundsOf(text(MEDIUM)), "the pill went at $at")
        }
        clickText(MEDIUM)
        look("![a](q.png){w=66%}\n\nAprès")
        assertTrue(scene.focusedFieldText != "Après", "the click fell through to the block under: the focus shows '${scene.focusedFieldText}'")
    }

    // Grand takes only w out: the other keys stay as typed
    @Test
    fun grandTakesOnlyTheWidthOut() = runBlocking {
        openNote("![a](q.png){rot=90 w=40% align=center}")
        app.settle()
        val file = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState.files.single()
        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState.onPictureKey!!(file, "w", null) }
        look("![a](q.png){rot=90 align=center}")
        undo("![a](q.png){rot=90 w=40% align=center}")
    }

    // The segment raised is the one that matches the picture's w; a size set by hand raises none
    @Test
    fun theSegmentOfThePicturesSizeIsRaised() = runBlocking {
        openNote("![a](q.png){w=66%}")
        hover(middle)
        assertEquals(listOf(MEDIUM), raisedSegments())
        val file = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState.files.single()
        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState.onPictureKey!!(file, "w", "50%") }
        look("![a](q.png){w=50%}")
        hover(Offset(100f, 60f))
        assertEquals(emptyList(), raisedSegments())
        clickText(LARGE)
        look("![a](q.png)")
        hover(middle)
        assertEquals(listOf(LARGE), raisedSegments())
    }

    // The words of the segments drawn raised
    private fun raisedSegments(): List<String> {
        scene.renderFrame()
        return listOf(SMALL, MEDIUM, LARGE).filter { words ->
            scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Selected) == true &&
                    (text(words)(node) || node.children.any(text(words)))
            } != null
        }
    }

    // ---- THE GRIP ----

    // A centred picture grows on both sides: its corner follows the pointer, so a drag counts twice
    @Test
    fun theGripOfACentredPictureCountsTwice() = runBlocking {
        openNote("![a](q.png){w=50% align=center}")
        hover(Offset(400f, 100f))
        val grip = checkNotNull(scene.boundsOf(described(RESIZE)))
        // A tenth of the pane to the left: the picture loses a fifth of it
        scene.drag(grip.center, Offset(grip.center.x - 76f, grip.center.y), steps = 20)
        app.waitUntil("a width is written") { Regex("""w=(\d+)%""").find(app.editorText)?.groupValues?.get(1) != "50" }
        val percent = Regex("""w=(\d+)%""").find(app.editorText)!!.groupValues[1].toInt()
        assertTrue(percent in 27..33, "about 30 % of the pane, it is $percent%")
        undo("![a](q.png){w=50% align=center}")
    }

    @Test
    fun theGripSizesThePictureAndWritesOnlyOnRelease() = runBlocking {
        openNote("![a](q.png)")
        hover(middle)
        val grip = checkNotNull(scene.boundsOf(described(RESIZE)))
        val texts = Collections.synchronizedList(mutableListOf<String>())
        val watch = CoroutineScope(Dispatchers.Default).launch {
            session.editorStateFlow.collect { texts += it.textFieldValue.text }
        }
        // From the corner of a picture across the pane, past its left padding, half way back
        scene.drag(grip.center, Offset((grip.center.x + 16f) / 2, grip.center.y), steps = 20)
        app.waitUntil("a width is written") { Regex("""!\[a]\(q\.png\)\{w=\d+%}""").matches(app.editorText) }
        watch.cancel()
        val percent = Regex("""w=(\d+)%""").find(app.editorText)!!.groupValues[1].toInt()
        assertTrue(percent in 40..60, "about half the pane, it is $percent%")
        assertEquals(listOf("![a](q.png)", app.editorText), texts.distinct(), "nothing written while the grip is held")
        undo("![a](q.png)")
    }

    // ---- THE MENU ----

    @Test
    fun alignerPivoterAndReinitialiserAreEachOneStep() = runBlocking {
        openNote("![a](q.png){w=50%}")
        openMenu()
        clickText(ALIGN)
        app.waitUntil("the sides show") { scene.boundsOf(text(CENTRE)) != null }
        clickText(CENTRE)
        look("![a](q.png){w=50% align=center}")

        openMenu()
        clickText(ROTATE)
        look("![a](q.png){w=50% align=center rot=90}")

        openMenu()
        clickText(RESET)
        look("![a](q.png)")

        undo("![a](q.png){w=50% align=center rot=90}")
        undo("![a](q.png){w=50% align=center}")
        undo("![a](q.png){w=50%}")
    }

    // After the third quarter turn, the fourth takes rot out
    @Test
    fun theFourthQuarterTurnTakesTheKeyOut() = runBlocking {
        openNote("![a](q.png){rot=270}")
        openMenu()
        clickText(ROTATE)
        look("![a](q.png)")
        undo("![a](q.png){rot=270}")
    }

    @Test
    fun aRightClickOnThePictureOpensTheSameMenu() = runBlocking {
        openNote("![a](q.png)")
        app.settle()
        scene.rightClickAt(middle.x, middle.y)
        scene.renderFrame()
        app.waitUntil("the picture's menu is open") { scene.boundsOf(text(ROTATE)) != null }
        // The block's own entries end it, as before
        assertNotNull(scene.boundsOf(text(MOVE_DOWN)))
        assertNotNull(scene.boundsOf(text(EDIT_CAPTION)))
        clickText(ROTATE)
        look("![a](q.png){rot=90}")
        undo("![a](q.png)")
    }

    @Test
    fun alignerSitsBelowInsererAndAboveEditInEditor() = runBlocking {
        openNote("![a](q.png)")
        openMenu()
        val insertBounds = assertNotNull(scene.boundsOf(text(INSERT)))
        val alignBounds = assertNotNull(scene.boundsOf(text(ALIGN)))
        val editInEditorBounds = assertNotNull(scene.boundsOf(text(EDIT_IN_EDITOR)))
        assertTrue(alignBounds.top > insertBounds.bottom, "Align should appear below Insert")
        assertTrue(alignBounds.bottom < editInEditorBounds.top, "Align should appear above Edit in editor")
    }

    // Supprimer takes the picture's line out, and Modifier la légende opens the app's dialog
    @Test
    fun supprimerAndTheCaptionAreInThePicturesMenu() = runBlocking {
        openNote("Avant\n\n![a](q.png){w=50%}\n\nAprès")
        openMenu()
        clickText(EDIT_CAPTION)
        app.waitUntil("the caption's dialog opens") {
            app.noteeManager.dialogs.lastOrNull()?.dialogTitleResourceId == Res.string.composition_attachment_caption_title
        }
        openMenu()
        clickText(DELETE)
        look("Avant\n\nAprès")
        undo("Avant\n\n![a](q.png){w=50%}\n\nAprès")
    }

    @Test
    fun pictureMenuSavesACopyViaFileSaver() = runBlocking {
        openNote("![Vacances: été](q.png){w=50%}")
        openMenu()
        clickText(DOWNLOAD)
        app.waitUntil("picture copy saved") { app.fileSaver.files.size == 1 }
        val saved = app.fileSaver.files.single()
        assertEquals("Vacances_ été", saved.baseName)
        assertEquals("png", saved.extension)
        assertTrue(saved.bytes.contentEquals(app.fileStorageManager.files.getValue("${folder.path}/q.png")))
        val expectedSnack = getString(Res.string.snackbar_media_export_saved)
        app.waitUntil("saved snackbar shown") {
            app.noteeManager.snackbars.any { it.toTextString() == expectedSnack }
        }
    }

    // In a gallery, Supprimer is that of the picture under the pointer
    @Test
    fun inAGallerySupprimerIsThePointedPictures() = runBlocking {
        openNote("![a](q.png)\n![b](r.png)")
        hover(Offset(600f, 150f))
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(DELETE)) != null }
        clickText(DELETE)
        look("![a](q.png)")
        undo("![a](q.png)\n![b](r.png)")
    }

    // The first picture deleted leaves the gallery's size to the next one
    @Test
    fun inAGallerySupprimerOfTheFirstLeavesItsSizeToTheNext() = runBlocking {
        val note = "![a](q.png){w=80%}\n![b](r.png)"
        openNote(note)
        hover(Offset(150f, 120f))
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(DELETE)) != null }
        clickText(DELETE)
        look("![b](r.png){w=80%}")
        undo(note)
    }

    // « Sortir de la galerie »: the picture goes alone under the gallery
    @Test
    fun sortirDeLaGalerieTakesThePointedPictureOut() = runBlocking {
        val note = "![a](q.png)\n![b](r.png)"
        openNote(note)
        hover(Offset(600f, 150f))
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(TAKE_OUT)) != null }
        clickText(TAKE_OUT)
        look("![a](q.png)\n\n![b](r.png)")
        undo(note)
    }

    // A picture alone has no gallery to leave, but pictures can be added beside it
    @Test
    fun aPictureAloneOffersToAddPicturesBesideButNotToLeave() = runBlocking {
        openNote("![a](q.png)")
        openMenu()
        assertNotNull(scene.boundsOf(text(ADD_BESIDE)))
        assertNull(scene.boundsOf(text(TAKE_OUT)))
    }

    // « Ajouter une image à côté »: the files chosen in the file dialog go beside the picture, in
    // one step of Annuler; a file that is no picture goes on at the cursor, as from the toolbar
    @Test
    fun ajouterUneImageACotePutsTheChosenPicturesBesideIt() = runBlocking {
        val note = "Avant\n\n![a](q.png)\n![b](r.png)\n\nAprès"
        openNote(note)
        val gallery = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState
        val write = assertNotNull(gallery.onAddBeside).invoke(gallery.files[0])
        app.ui { app.editorViewModel.joinFilesBeside(write) }
        val picked = File(folder, "Plage.png").also { File(folder, "q.png").copyTo(it) }
        app.ui { app.joinFiles(picked) }
        app.waitUntil("the picture is written beside a") { Regex("""!\[a]\(q\.png\) !\[Plage]\([^)]+\.png\)\n!\[b]""").containsMatchIn(app.editorText) }
        assertTrue(app.editorText.startsWith("Avant\n\n![a](q.png) ![Plage]("))
        assertTrue(app.editorText.endsWith(")\n![b](r.png)\n\nAprès"))
        undo(note)
    }

    // ---- A REAL SEQUENCE ----

    @Test
    fun moyenThenTheGripThenPivoterUndoneThreeTimes() = runBlocking {
        openNote("Avant\n\n![a](q.png)\n\nAprès")
        hover(Offset(400f, 200f))
        clickText(MEDIUM)
        look("Avant\n\n![a](q.png){w=66%}\n\nAprès")

        hover(Offset(150f, 150f))
        val grip = checkNotNull(scene.boundsOf(described(RESIZE)))
        scene.drag(grip.center, Offset(grip.center.x - 120f, grip.center.y), steps = 20)
        app.waitUntil("the drag is written") { Regex("""\{w=\d+%}""").find(app.editorText)?.value != "{w=66%}" && "w=" in app.editorText }
        val afterDrag = app.editorText
        app.settle()

        hover(Offset(100f, 120f))
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(ROTATE)) != null }
        clickText(ROTATE)
        look(afterDrag.replace("%}", "% rot=90}"))

        undo(afterDrag)
        undo("Avant\n\n![a](q.png){w=66%}\n\nAprès")
        undo("Avant\n\n![a](q.png)\n\nAprès")
    }

    // ---- A GALLERY ----

    // Size goes on the first picture, a turn on the one under the pointer
    @Test
    fun inAGalleryTheSizeIsTheFirstPicturesAndTheTurnThePointedOnes() = runBlocking {
        openNote("![a](q.png)\n![b](r.png)")
        // Two pictures side by side across the pane
        hover(Offset(600f, 150f))
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(ROTATE)) != null }
        clickText(ROTATE)
        look("![a](q.png)\n![b](r.png){rot=90}")
        hover(Offset(200f, 150f))
        clickText(MEDIUM)
        look("![a](q.png){w=66%}\n![b](r.png){rot=90}")
        undo("![a](q.png)\n![b](r.png){rot=90}")
        undo("![a](q.png)\n![b](r.png)")
    }

    // Aligner from the second picture's menu is the gallery's: written on its first picture
    @Test
    fun inAGalleryAlignerIsWrittenOnTheFirstPicture() = runBlocking {
        openNote("![a](q.png)\n![b](r.png)")
        hover(Offset(600f, 150f))
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(ALIGN)) != null }
        clickText(ALIGN)
        app.waitUntil("the sides show") { scene.boundsOf(text(CENTRE)) != null }
        clickText(CENTRE)
        look("![a](q.png){align=center}\n![b](r.png)")
        undo("![a](q.png)\n![b](r.png)")
    }

    // ---- A VIDEO ----

    @Test
    fun aVideoHasThePillTheGripAndAlignerButNoTurn() = runBlocking {
        app.fileStorageManager.files["${folder.path}/v.mp4"] = byteArrayOf(1)
        openNote("![v](v.mp4)")
        hover(middle)
        assertNotNull(scene.boundsOf(described(RESIZE)))
        clickText(MEDIUM)
        look("![v](v.mp4){w=66%}")
        hover(middle)
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(ALIGN)) != null }
        assertNull(scene.boundsOf(text(ROTATE)))
        clickText(ALIGN)
        app.waitUntil("the sides show") { scene.boundsOf(text(CENTRE)) != null }
        clickText(CENTRE)
        look("![v](v.mp4){w=66% align=center}")
        undo("![v](v.mp4){w=66%}")
        undo("![v](v.mp4)")
    }

    private fun portraitPoster(width: Int, height: Int): BufferedImage =
        BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply {
                color = java.awt.Color(40, 120, 200)
                fillRect(0, 0, width, height)
                dispose()
            }
        }

    private fun pillBoundsIn(scene: TestScene): Rect {
        val small = assertNotNull(scene.boundsOf(text(SMALL)), "small pill option")
        val medium = assertNotNull(scene.boundsOf(text(MEDIUM)), "medium pill option")
        val large = assertNotNull(scene.boundsOf(text(LARGE)), "large pill option")
        return Rect(
            minOf(small.left, medium.left, large.left),
            minOf(small.top, medium.top, large.top),
            maxOf(small.right, medium.right, large.right),
            maxOf(small.bottom, medium.bottom, large.bottom),
        )
    }

    private suspend fun hoverVideoIn(scene: TestScene, at: Offset) {
        scene.hoverAt(at.x, at.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the video controls show") { scene.boundsOf(described(OPTIONS)) != null }
    }

    // A tall video at the very top of a desktop pane: the header bar sits above the LazyColumn,
    // so the pill must stay inside the LazyColumn's viewport instead of climbing behind the header
    @Test
    fun aTallVideoAtTheTopKeepsItsPillInsideThePaneViewport() = runBlocking {
        app.fileStorageManager.files["${folder.path}/tall.mp4"] = byteArrayOf(1)
        app.videoPlayer.posterImage = portraitPoster(400, 720).toComposeImageBitmap()
        openNote("![tall](tall.mp4)")
        var blocks: PaneBlocks? = null
        val window = object : WindowInfo {
            override val isWindowFocused get() = true
            override val containerSize get() = IntSize(520, 480)
        }
        TestScene(520, 480) {
            CompositionLocalProvider(
                LocalUriHandler provides platformUriHandler,
                LocalWindowInfo provides window,
                LocalPaneBlocksTaker provides { blocks = it },
            ) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }.use { smallScene ->
            app.settle()
            smallScene.renderFrame()
            val listBounds = assertNotNull(blocks?.listWindowBounds, "pane list bounds")
            hoverVideoIn(smallScene, Offset(260f, listBounds.top + 80f))
            val pill = pillBoundsIn(smallScene)
            assertTrue(
                pill.top >= listBounds.top - 1f && pill.bottom <= listBounds.bottom + 1f,
                "pill $pill clipped outside pane list bounds $listBounds",
            )
            assertTrue(
                pill.left >= listBounds.left - 1f && pill.right <= listBounds.right + 1f,
                "pill $pill clipped horizontally outside $listBounds",
            )
            smallScene.clickOn(text(MEDIUM))
            smallScene.renderFrame()
            look("![tall](tall.mp4){w=66%}")
        }
    }

    // A 16:9 video in a narrow/short pane where neither inside nor under fits: the pill must stay
    // inside the LazyColumn's viewport below the desktop header bar
    @Test
    fun aLandscapeVideoInAShortNarrowPaneKeepsItsPillInsideThePaneViewport() = runBlocking {
        app.fileStorageManager.files["${folder.path}/wide.mp4"] = byteArrayOf(1)
        app.videoPlayer.posterImage = portraitPoster(640, 360).toComposeImageBitmap()
        openNote("![wide](wide.mp4)\n\nAprès")
        var blocks: PaneBlocks? = null
        val window = object : WindowInfo {
            override val isWindowFocused get() = true
            override val containerSize get() = IntSize(420, 420)
        }
        TestScene(420, 420) {
            CompositionLocalProvider(
                LocalUriHandler provides platformUriHandler,
                LocalWindowInfo provides window,
                LocalPaneBlocksTaker provides { blocks = it },
            ) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }.use { smallScene ->
            app.settle()
            smallScene.renderFrame()
            val listBounds = assertNotNull(blocks?.listWindowBounds, "pane list bounds")
            hoverVideoIn(smallScene, Offset(210f, listBounds.top + 80f))
            val pill = pillBoundsIn(smallScene)
            assertTrue(
                pill.top >= listBounds.top - 1f && pill.bottom <= listBounds.bottom + 1f,
                "pill $pill clipped outside pane list bounds $listBounds",
            )
        }
    }

    // Scrolling while a video's pill is already shown keeps the pill inside the LazyColumn viewport
    @Test
    fun scrollingWhileAVideoPillShowsKeepsThePillInTheViewport() = runBlocking {
        app.fileStorageManager.files["${folder.path}/tall-scroll.mp4"] = byteArrayOf(1)
        app.videoPlayer.posterImage = portraitPoster(400, 720).toComposeImageBitmap()
        openNote("![tall](tall-scroll.mp4)\n\nLigne 1\n\nLigne 2\n\nLigne 3\n\nLigne 4")
        var blocks: PaneBlocks? = null
        val window = object : WindowInfo {
            override val isWindowFocused get() = true
            override val containerSize get() = IntSize(600, 560)
        }
        TestScene(600, 560) {
            CompositionLocalProvider(
                LocalUriHandler provides platformUriHandler,
                LocalWindowInfo provides window,
                LocalPaneBlocksTaker provides { blocks = it },
            ) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }.use { scrollScene ->
            app.settle()
            scrollScene.renderFrame()
            val listBounds = assertNotNull(blocks?.listWindowBounds, "pane list bounds")
            hoverVideoIn(scrollScene, Offset(300f, listBounds.top + 120f))
            scrollScene.scrollBy({ SemanticsActions.ScrollBy in it.config }, 180f)
            scrollScene.clockMillis += 200
            scrollScene.renderFrame()
            if (scrollScene.boundsOf(text(MEDIUM)) != null) {
                val pillAfterScroll = pillBoundsIn(scrollScene)
                assertTrue(
                    pillAfterScroll.top >= listBounds.top - 1f && pillAfterScroll.bottom <= listBounds.bottom + 1f,
                    "pill $pillAfterScroll scrolled outside pane list bounds $listBounds",
                )
            }
        }
    }

    // ---- A FINGER ----

    // A tap shows the controls; a finger that moves on the picture scrolls and shows nothing
    @Test
    fun aTapOfAFingerShowsTheControlsAndAMoveDoesNot() = runBlocking {
        openNote("![a](q.png)")
        app.settle()
        scene.touch(listOf(middle, middle - Offset(0f, 60f)))
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.settle()
        assertNull(scene.boundsOf(described(OPTIONS)))
        scene.touch(listOf(middle, middle))
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the controls show") { scene.boundsOf(described(OPTIONS)) != null }
        assertNotNull(scene.boundsOf(text(MEDIUM)))
        assertEquals("![a](q.png)", app.editorText)
    }

    // ---- IN AN EXPORT ----

    @Test
    fun anExportDrawsNoControls() = runBlocking {
        openNote("![a](q.png)")
        app.settle()
        val attachment = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single()
        TestScene {
            NoteeTheme {
                CompositionLocalProvider(
                    LocalPictureLoads provides MutableStateFlow(0),
                    LocalPaneMenuScope provides PaneMenuScope(ItemMenuState(), 0),
                ) {
                    NoteeAttachment(uiState = attachment.uiState, itemKey = attachment.key)
                }
            }
        }.use { export ->
            export.hoverAt(400f, 100f)
            export.renderFrame()
            export.clockMillis += 1_000
            export.renderFrame()
            assertNull(export.boundsOf(described(OPTIONS)))
            assertNull(export.boundsOf(text(MEDIUM)))
        }
    }

    // The words of the resources, in the language the tests run in
    private val HANDLE = words(Res.string.composition_move_block)
    private val OPTIONS = words(Res.string.composition_picture_options)
    private val TAKE_OUT = words(Res.string.composition_picture_take_out)
    private val ADD_BESIDE = words(Res.string.composition_picture_add_beside)
    private val RESIZE = words(Res.string.composition_picture_resize)
    private val SMALL = words(Res.string.composition_picture_small)
    private val MEDIUM = words(Res.string.composition_picture_medium)
    private val LARGE = words(Res.string.composition_picture_large)
    private val ALIGN = words(Res.string.composition_table_column_align)
    private val CENTRE = words(Res.string.composition_table_align_center)
    private val ROTATE = words(Res.string.composition_menu_rotate)
    private val RESET = words(Res.string.composition_menu_reset)
    private val MOVE_DOWN = words(Res.string.composition_menu_move_down)
    private val INSERT = words(Res.string.composition_menu_insert)
    private val EDIT_IN_EDITOR = words(Res.string.composition_menu_edit_in_editor)
    private val EDIT_CAPTION = words(Res.string.composition_menu_edit_caption)
    private val DOWNLOAD = words(Res.string.composition_menu_download)
    private val DELETE = words(Res.string.composition_menu_delete)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
