package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.TouchHandleReach
import com.melanoxy.noteelus.ui.components.utils.gestureClearMargins
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_crop_apply
import noteelus.composeapp.generated.resources.composition_crop_frame
import noteelus.composeapp.generated.resources.composition_frame_tile
import noteelus.composeapp.generated.resources.composition_menu_crop
import noteelus.composeapp.generated.resources.composition_move_block
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_small
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The crop mode and the framing on a phone (the Pixel pass, finding 1): the picture stands in from
// the sides of the screen, so that no handle is under Android's Back gesture, and Back is Annuler,
// never a way out of the app
class PictureCropTouchTest {

    private val app = EditorTestApp()
    private val folder = Files.createTempDirectory("picture-crop-touch").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        listOf("q.png", "r.png").forEach { name ->
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            graphics.color = java.awt.Color(40, 120, 200)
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

    // A Back that nothing on the screen took, as the system would get it: it leaves the app
    private val backsLeftToTheSystem = AtomicInteger()

    // A phone's width, its pane a touch screen's
    private val scene = TestScene(width = 400) {
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = { backsLeftToTheSystem.incrementAndGet() })
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler, LocalPaneIsTouch provides true) {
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
        repeat(4) { app.settle(); scene.renderFrame(); Thread.sleep(100) }
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    // Rogner from the « ··· » the tap of a finger on the picture shows, and the whole picture's box
    private suspend fun openCrop(): Rect {
        scene.touch(listOf(Offset(200f, 100f), Offset(200f, 100f)))
        app.waitUntil("the picture's « ··· » shows") { scene.renderFrame(); scene.boundsOf(described(OPTIONS)) != null }
        scene.clockMillis += 1_000
        scene.renderFrame()
        scene.clickOn(described(OPTIONS))
        app.waitUntil("the picture's menu is open") { scene.renderFrame(); scene.boundsOf(text(CROP)) != null }
        scene.clickOn(text(CROP))
        app.waitUntil("the crop mode shows") { scene.renderFrame(); scene.boundsOf(described(FRAME)) != null }
        repeat(3) { scene.clockMillis += 1_000; app.settle(); scene.renderFrame() }
        return checkNotNull(scene.boundsOf(described(FRAME)))
    }

    // Without gesture zones, as on the desktop scene, the picture still stands a finger's reach in
    // from each side of the screen, where the pane's own margin is narrower
    @Test
    fun theCropModeLeavesAFingersReachAtEachSide() = runBlocking {
        openNote("![a](q.png)")
        val box = openCrop()
        val reach = TouchHandleReach.value
        assertTrue(box.left >= reach - 0.5f, "the left handles are a finger's reach in, the picture is at $box")
        assertTrue(box.right <= 400f - reach + 0.5f, "the right handles are a finger's reach in, the picture is at $box")
    }

    // A tap selects the block and shows its handle; in crop mode the handle gives way to the crop's
    // corner handles, and comes back when the mode closes
    // The picture's « ··· » is a target of 44 dp on a phone, drawn as small as before
    @Test
    fun thePicturesButtonIsA44DpTarget() = runBlocking {
        openNote("![a](q.png)")
        scene.touch(listOf(Offset(200f, 100f), Offset(200f, 100f)))
        app.waitUntil("the picture's « ··· » shows") { scene.renderFrame(); scene.boundsOf(described(OPTIONS)) != null }
        scene.clockMillis += 1_000
        scene.renderFrame()
        val button = checkNotNull(scene.boundsOf(described(OPTIONS)))
        assertTrue(button.width >= 43.5f && button.height >= 43.5f, "the button is a 44 dp target: $button")
    }

    @Test
    fun theBlocksHandleGivesWayToTheCropMode() = runBlocking {
        openNote("![a](q.png)")
        val grips = { scene.allBoundsOf(described(MOVE)).size }
        scene.touch(listOf(Offset(200f, 100f), Offset(200f, 100f)))
        repeat(3) { scene.clockMillis += 1_000; app.settle(); scene.renderFrame() }
        assertTrue(grips() > 0, "a tap selects the block and shows its handle")
        openCrop()
        assertEquals(0, grips(), "no handle of the block in crop mode")
        scene.back()
        app.waitUntil("the mode closes") { scene.renderFrame(); scene.boundsOf(described(FRAME)) == null }
        repeat(3) { scene.clockMillis += 1_000; app.settle(); scene.renderFrame() }
        assertTrue(grips() > 0, "the handle shows again once the mode is closed")
    }

    @Test
    fun backClosesTheCropModeAndStaysInTheApp() = runBlocking {
        openNote("![a](q.png)")
        val box = openCrop()
        // A corner dragged, then Back: nothing is written, the mode closes, the app stays
        scene.touch(listOf(Offset(box.right, box.bottom), Offset(box.center.x, box.center.y)))
        scene.renderFrame()
        scene.back()
        app.waitUntil("the mode closes") { scene.renderFrame(); scene.boundsOf(described(FRAME)) == null && scene.boundsOf(text(APPLY)) == null }
        app.settle()
        assertEquals("![a](q.png)", app.editorText)
        assertEquals(0, backsLeftToTheSystem.get(), "Back never left the app")
        // Closed, Back goes to the system again
        scene.back()
        assertEquals(1, backsLeftToTheSystem.get())
    }

    @Test
    fun backClosesTheFramingOfATileAndStaysInTheApp() = runBlocking {
        openNote("![a](q.png) ![b](r.png)")
        val tile = Offset(100f, 80f)
        scene.touch(listOf(tile, tile))
        scene.touch(listOf(tile, tile))
        app.waitUntil("the framing shows") { scene.renderFrame(); scene.boundsOf(described(FRAMED)) != null }
        scene.renderFrame()
        scene.back()
        app.waitUntil("the framing closes") { scene.renderFrame(); scene.boundsOf(described(FRAMED)) == null }
        assertEquals("![a](q.png) ![b](r.png)", app.editorText)
        assertEquals(0, backsLeftToTheSystem.get(), "Back never left the app")
    }

    // On a phone the size pill lies inside the tile its grip is in when that is large enough for it, else
    // under the mosaic: it never covers the picture beside. It takes the touches on what it shows and no
    // more, so that a double tap on the picture just above it frames the tile
    @Test
    fun aDoubleTapJustAboveThePillFramesTheTile() = runBlocking {
        // Three, one large on top: the tile of the grip is too small for the pill, which goes under them
        openNote("![a](q.png) ![b](r.png) ![c](q.png)")
        scene.touch(listOf(Offset(60f, 60f), Offset(60f, 60f)))
        app.waitUntil("the pill shows") { scene.renderFrame(); scene.boundsOf(text(SMALL)) != null }
        repeat(3) { scene.clockMillis += 1_000; app.settle(); scene.renderFrame() }
        val small = checkNotNull(scene.boundsOf(text(SMALL)))
        // The pill's first row of pixels is the picture's last one above: 30 pixels over the word is
        // the tile, 14 above the card's top edge
        val above = Offset(small.center.x, small.top - 30f)
        val frame = ImageIO.read(ByteArrayInputStream(scene.pngAtTheClock()))
        fun isNear(rgb: Int, r: Int, g: Int, b: Int) = abs((rgb shr 16 and 0xFF) - r) + abs((rgb shr 8 and 0xFF) - g) + abs((rgb and 0xFF) - b) < 24
        assertTrue(isNear(frame.getRGB(above.x.toInt(), above.y.toInt()), 40, 120, 200) || isNear(frame.getRGB(above.x.toInt(), above.y.toInt()), 200, 40, 40), "a picture is over the pill, at $above")
        scene.touch(listOf(above, above))
        scene.touch(listOf(above, above))
        app.waitUntil("a double tap just above the pill frames the tile") { scene.renderFrame(); scene.boundsOf(described(FRAMED)) != null }
    }

    // A gesture zone of 30 pixels at each side, a reach of 24: what lies 16 pixels from the left
    // edge comes 38 in, what lies 80 from the right edge needs nothing
    @Test
    fun theMarginsClearTheGestureZonesWithTheReachToSpare() {
        assertEquals(38f to 0f, gestureClearMargins(left = 16f, right = 320f, windowWidth = 400f, gestureLeft = 30f, gestureRight = 30f, reach = 24f))
        assertEquals(0f to 0f, gestureClearMargins(left = 16f, right = 384f, windowWidth = 400f, gestureLeft = 0f, gestureRight = 0f, reach = 8f))
    }

    private val MOVE = words(Res.string.composition_move_block)
    private val OPTIONS = words(Res.string.composition_picture_options)
    private val CROP = words(Res.string.composition_menu_crop)
    private val FRAME = words(Res.string.composition_crop_frame)
    private val FRAMED = words(Res.string.composition_frame_tile)
    private val APPLY = words(Res.string.composition_crop_apply)
    private val SMALL = words(Res.string.composition_picture_small)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
