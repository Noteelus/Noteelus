package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_crop_frame
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_menu_crop
import noteelus.composeapp.generated.resources.composition_picture_medium
import noteelus.composeapp.generated.resources.composition_picture_options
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
import kotlin.test.assertNull

// A picture moved by itself in the rendered pane (docs/design/pane-pictures.md, 6g-4): dragged up or
// down it lands between two blocks in one step of Annuler; sideways in a gallery it changes the
// order of its pictures. Esc, a drop outside or a drop where it was writes nothing
class PictureMoveTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-move").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        listOf("q.png", "r.png", "s.png").forEach { name ->
            val image = BufferedImage(400, 100, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            graphics.color = java.awt.Color(40, 120, 200)
            graphics.fillRect(0, 0, 400, 100)
            graphics.dispose()
            val file = File(folder, name)
            ImageIO.write(image, "png", file)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
    }

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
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
        app.settle()
        scene.renderFrame()
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    private suspend fun look(note: String) {
        app.waitForEditorText(note)
        app.settle()
        scene.renderFrame()
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun boundsOfText(value: String): Rect = scene.texts.first { it.first == value }.second

    // Every text the note takes while a gesture goes on
    private fun watchTexts(): Pair<MutableList<String>, () -> Unit> {
        val texts = Collections.synchronizedList(mutableListOf<String>())
        val watch = CoroutineScope(Dispatchers.Default).launch { session.editorStateFlow.collect { texts += it.textFieldValue.text } }
        return texts to { watch.cancel() }
    }

    private val note = "Avant\n\n![a](q.png)\n\nMilieu\n\nAprès"

    // The middle of the picture, between Avant and Milieu
    private fun picture(): Offset = Offset(300f, (boundsOfText("Avant").bottom + boundsOfText("Milieu").top) / 2)

    // ---- UP AND DOWN ----

    @Test
    fun aPictureDraggedDownLandsBetweenTheNextBlocksInOneStep() = runBlocking {
        openNote(note)
        val (texts, stop) = watchTexts()
        val from = picture()
        // Past the slop, then between Milieu and Après
        scene.drag(listOf(from, from + Offset(0f, 30f), Offset(from.x, boundsOfText("Après").top - 6f)), steps = 15)
        look("Avant\n\nMilieu\n\n![a](q.png)\n\nAprès")
        stop()
        assertEquals(listOf(note, app.editorText), texts.distinct(), "one write, on the drop")
        undo(note)
    }

    @Test
    fun aPictureDraggedUpLandsAboveTheFirstBlock() = runBlocking {
        openNote(note)
        val from = picture()
        scene.drag(listOf(from, from - Offset(0f, 30f), Offset(from.x, boundsOfText("Avant").top - 2f)), steps = 15)
        look("![a](q.png)\n\nAvant\n\nMilieu\n\nAprès")
        undo(note)
    }

    @Test
    fun aDragThatEndsWhereItBeganWritesNothing() = runBlocking {
        openNote(note)
        val from = picture()
        scene.drag(listOf(from, from + Offset(0f, 90f), from), steps = 15)
        app.settle()
        assertEquals(note, app.editorText)
    }

    @Test
    fun escCancelsTheMove() = runBlocking {
        openNote(note)
        val from = picture()
        val to = Offset(from.x, boundsOfText("Après").top - 6f)
        scene.press(from)
        scene.moveHeld(from, to, steps = 15)
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.Escape)
        scene.moveHeld(to, to + Offset(0f, 2f), steps = 2)
        scene.release(to)
        app.settle()
        assertEquals(note, app.editorText)
    }

    @Test
    fun aDropOutsideThePaneMovesNothing() = runBlocking {
        openNote(note)
        val from = picture()
        scene.drag(listOf(from, from + Offset(0f, 30f), Offset(from.x, 700f)), steps = 15)
        app.settle()
        assertEquals(note, app.editorText)
    }

    // ---- A FINGER ----

    // A finger that moves at once scrolls; one that stays down first moves the picture
    @Test
    fun aFingerMovesThePictureAfterALongPressOnly() = runBlocking {
        openNote(note)
        val from = picture()
        val to = Offset(from.x, boundsOfText("Après").top - 6f)
        scene.touch(listOf(from, to))
        app.settle()
        assertEquals(note, app.editorText, "a plain touch moves nothing")
        scene.touch(listOf(from, from + Offset(0f, 30f), Offset(from.x, boundsOfText("Après").top - 6f)), isLongPress = true)
        look("Avant\n\nMilieu\n\n![a](q.png)\n\nAprès")
        undo(note)
    }

    // A finger long press that does not move opens the picture's submenu (not the large view),
    // while a finger double-tap opens the large view with no menu
    @Test
    fun aStillLongPressOfAFingerOpensThePictureMenuAndDoubleTapOpensLarge() = runBlocking {
        openNote(note)
        val at = picture()
        scene.touch(listOf(at, at), isLongPress = true)
        app.waitUntil("the picture menu opens on finger long press") { scene.renderFrame(); scene.boundsOf(text(CROP)) != null }
        assertNull(scene.boundsOf(described(LARGE)), "finger long press opens submenu, not large view")
        scene.back()
        app.waitUntil("the picture menu closes") { scene.renderFrame(); scene.popupCount == 0 }

        scene.touch(listOf(at, at))
        scene.touch(listOf(at, at))
        app.waitUntil("the large view opens on double tap") { scene.renderFrame(); scene.boundsOf(described(LARGE)) != null }
        assertNull(scene.boundsOf(text(CROP)), "no picture menu on a double tap")
        assertEquals(1, scene.popupCount, "only the large view popup, no menu open after a double tap")
        scene.back()
        app.waitUntil("the large view closes") { scene.renderFrame(); scene.boundsOf(described(LARGE)) == null }
        assertEquals(0, scene.popupCount, "no menu open after closing the large view")
        assertEquals(note, app.editorText)
    }

    // ---- A GALLERY ----

    // Sideways, then onto the third picture: the first goes last, its line's text with it
    @Test
    fun aGalleryIsReorderedBySidewaysDrag() = runBlocking {
        val gallery = "![a](q.png)\n![b](r.png){rot=180}\n![c](s.png)"
        openNote(gallery)
        // Three wide pictures: the first large on top, the two others side by side under it
        val first = Offset(400f, 250f)
        val third = Offset(600f, 540f)
        val (texts, stop) = watchTexts()
        scene.drag(listOf(first, first + Offset(40f, 0f), third), steps = 15)
        look("![b](r.png){rot=180}\n![c](s.png)\n![a](q.png)")
        stop()
        assertEquals(listOf(gallery, app.editorText), texts.distinct(), "one write")
        undo(gallery)
    }

    // The gallery's size and side are on its first picture: they stay there
    @Test
    fun aGallerysSizeStaysOnItsFirstPicture() = runBlocking {
        val gallery = "![a](q.png){w=80% crop=0,0,50,100}\n![b](r.png)"
        openNote(gallery)
        // Two pictures side by side, the mosaic 80 % of the pane wide
        val left = Offset(166f, 130f)
        val right = Offset(476f, 130f)
        scene.drag(listOf(left, left + Offset(40f, 0f), right), steps = 15)
        look("![b](r.png){w=80%}\n![a](q.png){crop=0,0,50,100}")
        undo(gallery)
    }

    @Test
    fun aSidewaysDropOnItsOwnPictureWritesNothing() = runBlocking {
        val gallery = "![a](q.png)\n![b](r.png)\n![c](s.png)"
        openNote(gallery)
        val first = Offset(200f, 270f)
        scene.drag(listOf(first, first + Offset(60f, 0f), first + Offset(20f, 20f)), steps = 15)
        app.settle()
        assertEquals(gallery, app.editorText)
    }

    // ---- A MOSAIC ----

    // Four wide pictures, two by two: each tile 382 by 191, 4 pixels apart, from 56 down
    private val topLeft = Offset(207f, 151f)
    private val bottomRight = Offset(591f, 346f)

    // Down and across: the first takes the last place, the others slide to make room
    @Test
    fun aPictureOfAMosaicIsDraggedToAnotherPlaceInBothDirections() = runBlocking {
        val gallery = "![a](q.png)\n![b](r.png)\n![c](s.png)\n![d](q.png){crop=0,0,50,100}"
        openNote(gallery)
        val (texts, stop) = watchTexts()
        scene.drag(listOf(topLeft, topLeft + Offset(0f, 30f), bottomRight), steps = 15)
        look("![b](r.png)\n![c](s.png)\n![d](q.png){crop=0,0,50,100}\n![a](q.png)")
        stop()
        assertEquals(listOf(gallery, app.editorText), texts.distinct(), "one write, on the drop")
        undo(gallery)
    }

    // Past the mosaic's bottom edge the picture goes alone under the gallery, its size left to it
    @Test
    fun aPictureDraggedUnderTheMosaicGoesAloneUnderIt() = runBlocking {
        val note = "Avant\n\n![a](q.png){w=90%}\n![b](r.png)\n\nAprès"
        openNote(note)
        val from = Offset(150f, boundsOfText("Avant").bottom + 60f)
        scene.drag(listOf(from, from + Offset(0f, 30f), Offset(from.x, boundsOfText("Après").bottom + 20f)), steps = 15)
        look("Avant\n\n![b](r.png){w=90%}\n\n![a](q.png)\n\nAprès")
        undo(note)
    }

    @Test
    fun aPictureDraggedAboveTheMosaicGoesAloneAboveIt() = runBlocking {
        val note = "Avant\n\n![a](q.png)\n![b](r.png)\n\nAprès"
        openNote(note)
        val from = Offset(600f, boundsOfText("Avant").bottom + 60f)
        scene.drag(listOf(from, from - Offset(0f, 30f), Offset(from.x, boundsOfText("Avant").top - 4f)), steps = 15)
        look("Avant\n\n![b](r.png)\n\n![a](q.png)\n\nAprès")
        undo(note)
    }

    // A picture alone dropped on the right half of a mosaic's last picture joins it after it, its
    // own size left behind
    @Test
    fun aPictureAloneDroppedOnAMosaicJoinsIt() = runBlocking {
        val note = "![x](s.png){w=30%}\n\n![a](q.png)\n![b](r.png)"
        openNote(note)
        // x is 230 by 57 at the top; the mosaic under it, two tiles 382 by 191
        val from = Offset(130f, 85f)
        val (texts, stop) = watchTexts()
        scene.drag(listOf(from, from + Offset(0f, 30f), Offset(700f, 216f)), steps = 15)
        look("![a](q.png)\n![b](r.png) ![x](s.png)")
        stop()
        assertEquals(listOf(note, app.editorText), texts.distinct(), "one write, on the drop")
        undo(note)
    }

    // ---- A REAL SEQUENCE ----

    @Test
    fun aCropThenASizeThenAMoveUndoneThreeTimes() = runBlocking {
        openNote(note)
        // Rogner, then the frame a tenth narrower by the keys, and Valider
        scene.hoverAt(picture().x, picture().y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the controls show") { scene.boundsOf(described(OPTIONS)) != null }
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the menu is open") { scene.boundsOf(text(CROP)) != null }
        scene.clickOn(text(CROP))
        app.waitUntil("the crop mode shows") { scene.renderFrame(); scene.boundsOf(described(FRAME)) != null }
        app.settle()
        repeat(10) { scene.pressKey(Key.DirectionLeft, withShift = true) }
        scene.pressKey(Key.Enter)
        val cropped = "Avant\n\n![a](q.png){crop=0,0,90,100}\n\nMilieu\n\nAprès"
        look(cropped)

        scene.hoverAt(picture().x - 150f, picture().y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the sizes show") { scene.boundsOf(text(MEDIUM)) != null }
        scene.clickOn(text(MEDIUM))
        val sized = "Avant\n\n![a](q.png){crop=0,0,90,100 w=66%}\n\nMilieu\n\nAprès"
        look(sized)

        val from = Offset(150f, picture().y)
        scene.drag(listOf(from, from + Offset(0f, 30f), Offset(from.x, boundsOfText("Après").top - 6f)), steps = 15)
        look("Avant\n\nMilieu\n\n![a](q.png){crop=0,0,90,100 w=66%}\n\nAprès")

        undo(sized)
        undo(cropped)
        undo(note)
    }

    private val OPTIONS = words(Res.string.composition_picture_options)
    private val CROP = words(Res.string.composition_menu_crop)
    private val FRAME = words(Res.string.composition_crop_frame)
    private val LARGE = words(Res.string.composition_large_view)
    private val MEDIUM = words(Res.string.composition_picture_medium)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
