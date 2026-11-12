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
import noteelus.composeapp.generated.resources.composition_crop_apply
import noteelus.composeapp.generated.resources.composition_crop_cancel
import noteelus.composeapp.generated.resources.composition_crop_frame
import noteelus.composeapp.generated.resources.composition_crop_reset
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The crop mode of a picture in the rendered pane (docs/design/pane-pictures.md, 6g-3): Rogner in
// its menu, a frame dragged by its handles or whole, or moved and sized by the keys; Valider writes
// crop in one step of Annuler, Annuler and Esc write nothing, Réinitialiser takes only crop out
class PictureCropTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-crop").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        listOf("q.png", "r.png", "t.png").forEach { name ->
            // t.png is a portrait photo, taller than the pane is wide
            val image = if (name == "t.png") BufferedImage(200, 400, BufferedImage.TYPE_INT_RGB) else BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            graphics.color = java.awt.Color(40, 120, 200)
            graphics.fillRect(0, 0, 400, 200)
            graphics.color = java.awt.Color(240, 200, 40)
            graphics.fillRect(200, 0, 200, 100)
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
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    private suspend fun look(note: String) {
        app.waitForEditorText(note)
        app.settle()
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun clickText(value: String) {
        scene.renderFrame()
        scene.clickOn(text(value))
        scene.renderFrame()
    }

    private suspend fun hover(at: Offset) {
        scene.hoverAt(at.x, at.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the controls show") { scene.boundsOf(described(OPTIONS)) != null }
    }

    // Rogner from the « ··· » of the picture at, and the box of the whole picture once the mode shows
    private suspend fun openCrop(at: Offset = Offset(300f, 120f)): Rect {
        hover(at)
        scene.clickOn(described(OPTIONS))
        scene.renderFrame()
        app.waitUntil("the picture's menu is open") { scene.boundsOf(text(CROP)) != null }
        clickText(CROP)
        app.waitUntil("the crop mode shows") { scene.renderFrame(); scene.boundsOf(described(FRAME)) != null && scene.boundsOf(text(APPLY)) != null }
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.settle()
        scene.renderFrame()
        return checkNotNull(scene.boundsOf(described(FRAME)))
    }

    private fun at(box: Rect, x: Float, y: Float) = Offset(box.left + box.width * x, box.top + box.height * y)


    // ---- THE HANDLES AND THE FRAME ----

    @Test
    fun aCornerDraggedThenValiderWritesTheCropInOneStep() = runBlocking {
        openNote("![a](q.png)")
        val box = openCrop()
        // The whole picture shows, wider than high as its file
        assertTrue(box.width > box.height * 1.8f, "the whole picture, it is $box")
        val texts = Collections.synchronizedList(mutableListOf<String>())
        val watch = CoroutineScope(Dispatchers.Default).launch { session.editorStateFlow.collect { texts += it.textFieldValue.text } }
        // The bottom right corner to the middle of the picture
        scene.drag(at(box, 1f, 1f), at(box, 0.5f, 0.5f), steps = 20)
        scene.renderFrame()
        assertEquals("![a](q.png)", app.editorText, "nothing is written before Valider")
        clickText(APPLY)
        app.waitUntil("the crop is written") { "crop=" in app.editorText }
        watch.cancel()
        assertEquals("![a](q.png){crop=0,0,50,50}", app.editorText)
        assertEquals(listOf("![a](q.png)", app.editorText), texts.distinct(), "one write")
        // The mode is closed, the picture cropped
        app.waitUntil("the mode closes") { scene.renderFrame(); scene.boundsOf(described(FRAME)) == null }
        undo("![a](q.png)")
    }

    // The frame moves whole, never out of the picture; a side's handle moves only its edge
    @Test
    fun theFrameMovesWholeAndStaysInThePicture() = runBlocking {
        openNote("![a](q.png){crop=10,10,50,50}")
        val box = openCrop(Offset(150f, 80f))
        // The mode opens on the whole picture with the frame where the crop is: the middle of the
        // frame, dragged far to the right and down
        scene.drag(at(box, 0.35f, 0.35f), at(box, 1.5f, 1.5f), steps = 20)
        // Then the left side's handle, from where the frame is, half way to the picture's left edge
        scene.drag(at(box, 0.5f, 0.75f), at(box, 0.25f, 0.75f), steps = 20)
        clickText(APPLY)
        app.waitUntil("the crop is written") { "crop=10," !in app.editorText }
        // Its right edge stays against the picture's
        assertEquals("![a](q.png){crop=25,50,75,50}", app.editorText)
        undo("![a](q.png){crop=10,10,50,50}")
    }

    // A handle stops at the minimum, however far it is dragged
    @Test
    fun aHandleNeverMakesTheFrameSmallerThanItsMinimum() = runBlocking {
        openNote("![a](q.png)")
        val box = openCrop()
        scene.drag(at(box, 1f, 1f), at(box, -0.5f, -0.5f), steps = 20)
        clickText(APPLY)
        app.waitUntil("the crop is written") { "crop=" in app.editorText }
        // A tenth of each side: the picture is more than 320 points high
        assertEquals("![a](q.png){crop=0,0,10,10}", app.editorText)
    }

    // ---- ANNULER, ESC, RÉINITIALISER ----

    @Test
    fun annulerAndEscWriteNothing() = runBlocking {
        openNote("![a](q.png){w=50%}")
        var box = openCrop(Offset(150f, 80f))
        scene.drag(at(box, 1f, 1f), at(box, 0.5f, 0.5f), steps = 20)
        clickText(CANCEL)
        app.waitUntil("the mode closes") { scene.renderFrame(); scene.boundsOf(described(FRAME)) == null }
        app.settle()
        assertEquals("![a](q.png){w=50%}", app.editorText)

        box = openCrop(Offset(150f, 80f))
        scene.drag(at(box, 1f, 1f), at(box, 0.5f, 0.5f), steps = 20)
        scene.pressKey(Key.Escape)
        app.waitUntil("Esc closes the mode") { scene.renderFrame(); scene.boundsOf(described(FRAME)) == null }
        app.settle()
        assertEquals("![a](q.png){w=50%}", app.editorText)
    }

    // Réinitialiser takes crop out and keeps the other keys as typed
    @Test
    fun reinitialiserTakesOnlyTheCropOut() = runBlocking {
        openNote("![a](q.png){w=50% crop=10,10,50,50 rot=180}")
        openCrop(Offset(150f, 80f))
        clickText(RESET)
        look("![a](q.png){w=50% rot=180}")
        undo("![a](q.png){w=50% crop=10,10,50,50 rot=180}")
    }

    // A crop opened and validated as it is writes nothing
    @Test
    fun validerOnTheSameFrameWritesNothing() = runBlocking {
        openNote("![a](q.png){crop=10,10,50,50}")
        openCrop(Offset(150f, 80f))
        scene.pressKey(Key.Enter)
        app.waitUntil("Enter closes the mode") { scene.renderFrame(); scene.boundsOf(described(FRAME)) == null }
        app.settle()
        assertEquals("![a](q.png){crop=10,10,50,50}", app.editorText)
    }

    // ---- THE KEYS ----

    // Arrows move the frame by one percent, Shift and arrows size it, Enter is Valider
    @Test
    fun arrowsMoveTheFrameAndShiftArrowsSizeIt() = runBlocking {
        openNote("![a](q.png){crop=10,10,50,50}")
        openCrop(Offset(150f, 80f))
        scene.pressKey(Key.DirectionRight)
        scene.pressKey(Key.DirectionRight)
        scene.pressKey(Key.DirectionUp)
        scene.pressKey(Key.DirectionDown, withShift = true)
        scene.pressKey(Key.DirectionLeft, withShift = true)
        scene.pressKey(Key.DirectionLeft, withShift = true)
        scene.pressKey(Key.Enter)
        look("![a](q.png){crop=12,9,48,51}")
        undo("![a](q.png){crop=10,10,50,50}")
    }

    // Shift and arrows size the frame down to the handles' minimum: on a small picture 32 points,
    // more than a tenth of it, so that the keys never make a frame the handles could not
    @Test
    fun shiftArrowsStopAtTheHandlesMinimum() = runBlocking {
        val note = "Avant\n\n![a](q.png){w=25%}"
        openNote(note)
        app.settle()
        scene.renderFrame()
        val above = scene.texts.first { it.first == "Avant" }.second
        val point = Offset(above.left + 40f, above.bottom + 40f)
        val box = openCrop(point)
        assertTrue(box.width * 0.1f < 32f && box.height * 0.1f < 32f, "a picture small enough, it is $box")
        repeat(100) { scene.pressKey(Key.DirectionLeft, withShift = true) }
        repeat(100) { scene.pressKey(Key.DirectionUp, withShift = true) }
        scene.pressKey(Key.Enter)
        app.waitUntil("the crop is written") { "crop=" in app.editorText }
        val byKeys = app.editorText
        val (width, height) = checkNotNull(Regex("crop=0,0,(\\d+),(\\d+)").find(byKeys)) { byKeys }.destructured
        assertTrue(width.toInt() / 100f * box.width >= 31f, "the frame is ${width.toInt() / 100f * box.width} points wide: $byKeys")
        assertTrue(height.toInt() / 100f * box.height >= 31f, "the frame is ${height.toInt() / 100f * box.height} points high: $byKeys")
        undo(note)

        // The corner's handle dragged far past the other corner stops at the same frame
        val again = openCrop(point)
        scene.drag(at(again, 1f, 1f), at(again, -0.5f, -0.5f), steps = 20)
        clickText(APPLY)
        app.waitUntil("the crop is written") { "crop=" in app.editorText }
        assertEquals(byKeys, app.editorText)
    }

    // ---- A GALLERY ----

    // In a gallery, the picture under the pointer is cropped, alone while its mode shows
    @Test
    fun inAGalleryThePointedPictureIsCropped() = runBlocking {
        openNote("![a](q.png)\n![b](r.png)")
        // Two pictures side by side: the second is on the right
        val box = openCrop(Offset(600f, 150f))
        assertTrue(box.width > box.height * 1.8f, "the whole of one picture, it is $box")
        scene.drag(at(box, 0f, 0f), at(box, 0.5f, 0f), steps = 20)
        clickText(APPLY)
        app.waitUntil("the crop is written") { "crop=" in app.editorText }
        assertEquals("![a](q.png)\n![b](r.png){crop=50,0,50,100}", app.editorText)
        undo("![a](q.png)\n![b](r.png)")
    }

    // ---- A TALL OR TURNED PICTURE ----

    // A portrait photo at the pane's width would be twice as high as the pane: it shows whole, its
    // bar under it, and the frame still maps to the picture
    @Test
    fun aTallPictureShowsWholeWithItsBarInThePane() = runBlocking {
        openNote("Avant\n\n![a](t.png)\n\nAprès")
        val box = openCrop(Offset(400f, 200f))
        val apply = checkNotNull(scene.boundsOf(text(APPLY)))
        assertTrue(box.top >= 0f && box.bottom <= 600f && box.height > box.width * 1.8f, "the whole picture in the pane, it is $box")
        assertTrue(apply.height > 0f && apply.top >= box.bottom && apply.bottom <= 600f, "Valider in the pane, it is at $apply")
        scene.drag(at(box, 1f, 1f), at(box, 0.5f, 0.25f), steps = 20)
        clickText(APPLY)
        look("Avant\n\n![a](t.png){crop=0,0,50,25}\n\nAprès")
    }

    // A picture low in the pane is scrolled up until its bar shows
    @Test
    fun aPictureLowInThePaneIsBroughtIntoViewWithItsBar() = runBlocking {
        val lines = (1..8).joinToString("\n\n") { "Ligne $it" }
        openNote("$lines\n\n![a](q.png)\n\nAprès")
        app.waitUntil("the last line shows above the picture") { scene.renderFrame(); scene.texts.any { it.first == "Ligne 8" } }
        val below = scene.texts.first { it.first == "Ligne 8" }.second.bottom
        openCrop(Offset(300f, below + 40f))
        // The scroll that brings the picture in starts once its size is read, which a loaded
        // machine may give after the clock's first jump: the clock goes on until it has run
        app.waitUntil("the picture and Valider in the pane", timeoutMillis = 10_000) {
            scene.clockMillis += 100
            scene.renderFrame()
            val box = scene.boundsOf(described(FRAME))
            val apply = scene.boundsOf(text(APPLY))
            box != null && apply != null && box.top >= 0f && apply.height > 0f && apply.top >= box.bottom && apply.bottom <= 600f
        }
    }

    // The frame is drawn on the picture as it is turned, since rot applies before crop
    @Test
    fun aTurnedPictureIsCroppedAsItShows() = runBlocking {
        openNote("![a](q.png){rot=90}")
        val box = openCrop(Offset(300f, 120f))
        assertTrue(box.height > box.width * 1.8f, "the picture turned, it is $box")
        scene.drag(at(box, 1f, 1f), at(box, 0.5f, 0.25f), steps = 20)
        clickText(APPLY)
        look("![a](q.png){rot=90 crop=0,0,50,25}")
    }

    // ---- A REAL SEQUENCE ----

    @Test
    fun aCropThenASizeUndoneTwice() = runBlocking {
        openNote("Avant\n\n![a](q.png)\n\nAprès")
        val box = openCrop(Offset(400f, 200f))
        scene.drag(at(box, 1f, 1f), at(box, 0.6f, 0.5f), steps = 20)
        clickText(APPLY)
        val cropped = "Avant\n\n![a](q.png){crop=0,0,60,50}\n\nAprès"
        look(cropped)
        app.settle()
        hover(Offset(200f, 150f))
        clickText(MEDIUM)
        look(cropped.replace("}", " w=66%}"))
        undo(cropped)
        undo("Avant\n\n![a](q.png)\n\nAprès")
    }

    private val OPTIONS = words(Res.string.composition_picture_options)
    private val CROP = words(Res.string.composition_menu_crop)
    private val FRAME = words(Res.string.composition_crop_frame)
    private val APPLY = words(Res.string.composition_crop_apply)
    private val CANCEL = words(Res.string.composition_crop_cancel)
    private val RESET = words(Res.string.composition_crop_reset)
    private val MEDIUM = words(Res.string.composition_picture_medium)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
