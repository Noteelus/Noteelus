package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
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
import noteelus.composeapp.generated.resources.composition_frame_tile
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_menu_frame
import noteelus.composeapp.generated.resources.composition_picture_add_beside
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_take_out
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

// A picture framed in its tile of a mosaic (« Cadrer », docs/design/pane-pictures.md): the tile
// keeps its shape, the picture is zoomed and moved inside it, Valider writes its crop in one step
// of Annuler, Annuler nothing
class PictureFrameTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-frame").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        // Wide pictures, 2:1, the proportions of their tiles side by side
        listOf("q.png", "r.png", "s.png").forEach { name ->
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            graphics.color = java.awt.Color(40, 160, 90)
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

    private var doubleTapTimeoutMillis: Long = 0L

    private val scene = TestScene {
        doubleTapTimeoutMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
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
        app.waitUntil("the pictures are read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        // Decoded, so that the framing knows their proportions
        repeat(4) { app.settle(); scene.renderFrame(); Thread.sleep(100) }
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

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private val slider: (SemanticsNode) -> Boolean = { node -> node.config.getOrNull(SemanticsActions.SetProgress) != null }

    private fun watchTexts(): Pair<MutableList<String>, () -> Unit> {
        val texts = Collections.synchronizedList(mutableListOf<String>())
        val watch = CoroutineScope(Dispatchers.Default).launch { session.editorStateFlow.collect { texts += it.textFieldValue.text } }
        return texts to { watch.cancel() }
    }

    // Two pictures side by side across the pane: each 382 by 191, from 56 down
    private val second = Offset(593f, 151f)

    private suspend fun frameByDoubleClick(at: Offset) {
        scene.doubleClickAt(at.x, at.y)
        app.waitUntil("the framing shows") { scene.renderFrame(); scene.boundsOf(described(FRAMED)) != null }
    }

    // ---- THE GESTURES ----

    // A double click frames the picture; the slider zooms it twice from the middle; Valider writes
    // the middle half of it as its crop, in one step of Annuler
    @Test
    fun aDoubleClickFramesThePictureAndValiderWritesItsCrop() = runBlocking {
        val note = "![a](q.png)\n![b](r.png)"
        openNote(note)
        frameByDoubleClick(second)
        val (texts, stop) = watchTexts()
        scene.setProgress(slider, 2f)
        scene.renderFrame()
        assertEquals(note, app.editorText, "nothing is written while it is framed")
        scene.clickOn(text(APPLY))
        look("![a](q.png)\n![b](r.png){crop=25,25,50,50}")
        stop()
        assertEquals(listOf(note, app.editorText), texts.distinct(), "one write")
        assertNull(scene.boundsOf(described(FRAMED)), "the framing is over")
        undo(note)
    }

    // The wheel zooms in around the pointer and a drag moves the picture; Annuler writes nothing
    @Test
    fun theWheelAndADragMoveThePictureAndAnnulerWritesNothing() = runBlocking {
        val note = "![a](q.png)\n![b](r.png)"
        openNote(note)
        frameByDoubleClick(second)
        repeat(4) { scene.wheelAt(second.x, second.y, deltaY = -2f) }
        scene.drag(second, second + Offset(60f, 20f), steps = 10)
        scene.renderFrame()
        assertEquals(note, app.editorText)
        scene.clickOn(text(CANCEL))
        app.settle()
        scene.renderFrame()
        assertNull(scene.boundsOf(described(FRAMED)))
        assertEquals(note, app.editorText)
    }

    // A drag to the left after a zoom shows the right part of the picture; Enter is Valider
    @Test
    fun aZoomThenADragThenEnterWritesThePartThatShows() = runBlocking {
        val note = "![a](q.png)\n![b](r.png)"
        openNote(note)
        frameByDoubleClick(second)
        scene.setProgress(slider, 2f)
        scene.renderFrame()
        // Far to the left: the part goes against the picture's right edge
        scene.drag(second, second - Offset(300f, 0f), steps = 10)
        scene.renderFrame()
        scene.pressKey(Key.Enter)
        look("![a](q.png)\n![b](r.png){crop=50,25,50,50}")
        undo(note)
    }

    // Valider with nothing moved writes nothing, and Esc leaves
    @Test
    fun validerWithNothingMovedWritesNothing() = runBlocking {
        val note = "![a](q.png)\n![b](r.png){crop=10,10,50,50}"
        openNote(note)
        frameByDoubleClick(second)
        scene.clickOn(text(APPLY))
        app.settle()
        assertEquals(note, app.editorText)
        frameByDoubleClick(second)
        scene.pressKey(Key.Escape)
        app.settle()
        scene.renderFrame()
        assertNull(scene.boundsOf(described(FRAMED)))
        assertEquals(note, app.editorText)
    }

    // Zoomed back out to what the tile shows without a crop, Valider takes the key out rather than
    // writing a crop of the whole picture
    @Test
    fun aFramingZoomedBackToTheWholeTileTakesTheCropOut() = runBlocking {
        val note = "![a](q.png)\n![b](r.png){crop=25,25,50,50}"
        openNote(note)
        frameByDoubleClick(second)
        scene.setProgress(slider, 1f)
        scene.renderFrame()
        scene.clickOn(text(APPLY))
        look("![a](q.png)\n![b](r.png)")
        undo(note)
    }

    // « Cadrer » in a picture's menu opens the same framing
    @Test
    fun cadrerInTheMenuFramesThePicture() = runBlocking {
        openNote("![a](q.png)\n![b](r.png)")
        scene.hoverAt(second.x, second.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the controls show") { scene.boundsOf(described(OPTIONS)) != null }
        scene.clickOn(described(OPTIONS))
        app.waitUntil("the menu is open") { scene.renderFrame(); scene.boundsOf(text(FRAME)) != null }
        scene.clickOn(text(FRAME))
        app.waitUntil("the framing shows") { scene.renderFrame(); scene.boundsOf(described(FRAMED)) != null }
        assertNotNull(scene.boundsOf(text(APPLY)))
        Unit
    }

    // ---- A REAL SEQUENCE ----

    // Two pictures added beside the first, the last dragged to the first place, one framed, one
    // taken out of the gallery; then Annuler four times brings each note back in turn
    @Test
    fun addTwoBesideReorderFrameTakeOutThenUndoFourTimes() = runBlocking {
        val note = "Avant\n\n![a](q.png)\n\nAprès"
        openNote(note)
        // Ajouter une image à côté, as its menu does once the file dialog gave two pictures
        val alone = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState
        val write = assertNotNull(alone.onAddBeside).invoke(alone.files[0])
        assertTrue(write(listOf("![b](r.png)", "![c](s.png)")))
        val added = "Avant\n\n![a](q.png) ![b](r.png) ![c](s.png)\n\nAprès"
        look(added)
        repeat(4) { app.settle(); scene.renderFrame(); Thread.sleep(100) }

        // Three wide pictures: a large on top, b and c side by side under it
        val avant = scene.texts.first { it.first == "Avant" }.second
        val top = avant.bottom + 8f
        val first = Offset(400f, top + 150f)
        val third = Offset(593f, top + 384f + 4f + 90f)
        scene.drag(listOf(third, third - Offset(0f, 30f), first), steps = 15)
        val reordered = "Avant\n\n![c](s.png) ![a](q.png) ![b](r.png)\n\nAprès"
        look(reordered)

        // b, now third, framed at twice its size
        frameByDoubleClick(third)
        scene.setProgress(slider, 2f)
        scene.renderFrame()
        // The bar is under the mosaic, below the scene: Enter is Valider
        scene.pressKey(Key.Enter)
        val framed = "Avant\n\n![c](s.png) ![a](q.png) ![b](r.png){crop=25,25,50,50}\n\nAprès"
        look(framed)

        // a taken out of the gallery, by its menu
        scene.hoverAt(593f - 384f, third.y)
        scene.renderFrame()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the controls show") { scene.boundsOf(described(OPTIONS)) != null }
        scene.clickOn(described(OPTIONS))
        app.waitUntil("the menu is open") { scene.renderFrame(); scene.boundsOf(text(TAKE_OUT)) != null }
        scene.clickOn(text(TAKE_OUT))
        look("Avant\n\n![c](s.png) ![b](r.png){crop=25,25,50,50}\n\n![a](q.png)\n\nAprès")

        undo(framed)
        undo(reordered)
        undo(added)
        undo(note)
    }

    // A mouse double click at a user's speed (150 ms) frames at once, never opens the large view,
    // the wheel zooms, a drag moves the picture in its tile and Valider writes its crop. At 450 ms
    // between two clicks it frames too if doubleTapTimeoutMillis allows it, and at least never opens large
    @Test
    fun aMouseDoubleClickAtUsersSpeedAnd450MsIfInWindowFramesWithWheelAndDrag() = runBlocking {
        val note = "![a](q.png)\n![b](r.png)"
        openNote(note)
        scene.clickAt(second.x, second.y)
        Thread.sleep(150)
        scene.clickAt(second.x, second.y)
        app.waitUntil("the framing shows at user's speed") { scene.renderFrame(); scene.boundsOf(described(FRAMED)) != null }
        Thread.sleep(700)
        scene.renderFrame()
        assertNull(scene.boundsOf(described(LARGE)), "the large view never opens on framing")
        repeat(4) { scene.wheelAt(second.x, second.y, deltaY = -2f) }
        scene.drag(second, second + Offset(60f, 20f), steps = 10)
        scene.renderFrame()
        scene.clickOn(text(APPLY))
        app.waitUntil("Valider writes the crop and ends framing") {
            scene.renderFrame()
            app.editorText != note && scene.boundsOf(described(FRAMED)) == null
        }
        undo(note)

        // 450 ms between two clicks: test framing if window allows it, else assert first click never opened large
        scene.clickAt(second.x, second.y)
        Thread.sleep(450)
        scene.renderFrame()
        assertNull(scene.boundsOf(described(LARGE)), "after 450 ms a single click has not opened the large view (doubleTapTimeoutMillis=$doubleTapTimeoutMillis)")
        scene.clickAt(second.x, second.y)
        Thread.sleep(700)
        scene.renderFrame()
        assertNull(scene.boundsOf(described(LARGE)), "after 450 ms two clicks still open no large view")
        if (450L < doubleTapTimeoutMillis) {
            assertNotNull(scene.boundsOf(described(FRAMED)), "within $doubleTapTimeoutMillis ms, 450 ms frames")
        }
    }

    // On touch, a finger's double tap on a mosaic tile opens the large view, while framing is
    // entered from the long-press context menu (« Cadrer ») and drags/applies cleanly
    @Test
    fun aFingerDoubleTapOpensLargeAndLongPressMenuFramesAndDrags() = runBlocking {
        val touchScene = TestScene {
            CompositionLocalProvider(LocalUriHandler provides platformUriHandler, LocalPaneIsTouch provides true) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = true)
                }
            }
        }
        try {
            val note = "![a](q.png)\n![b](r.png)"
            openNote(note)
            repeat(4) { app.settle(); touchScene.renderFrame(); Thread.sleep(100) }
            // Finger double-tap opens the large view (not framing)
            touchScene.touch(listOf(second, second))
            Thread.sleep(80)
            touchScene.touch(listOf(second, second))
            app.waitUntil("a finger's double tap opens the large view") { touchScene.renderFrame(); touchScene.boundsOf(described(LARGE)) != null }
            assertNull(touchScene.boundsOf(described(FRAMED)), "double tap on touch opens large, not framing")
            touchScene.back()
            app.waitUntil("large view closes") { touchScene.renderFrame(); touchScene.boundsOf(described(LARGE)) == null }
            Thread.sleep(400)
            // Finger long-press opens the tile's context menu -> « Cadrer » frames and drags
            touchScene.touch(listOf(second, second), isLongPress = true)
            app.waitUntil("long press opens submenu with Cadrer") { touchScene.renderFrame(); touchScene.boundsOf(text(FRAME)) != null }
            touchScene.clickOn(text(FRAME))
            app.waitUntil("Cadrer frames the tile") {
                touchScene.clockMillis += 100
                touchScene.renderFrame()
                touchScene.boundsOf(described(FRAMED)) != null && touchScene.popupCount == 0
            }
            assertNull(touchScene.boundsOf(described(LARGE)), "no large view when framing via submenu")
            touchScene.setProgress(slider, 2f)
            touchScene.renderFrame()
            touchScene.touch(listOf(second, second - Offset(300f, 0f)))
            touchScene.renderFrame()
            touchScene.clickOn(text(APPLY))
            look("![a](q.png)\n![b](r.png){crop=50,25,50,50}")
            undo(note)
        } finally {
            touchScene.close()
        }
    }

    private val APPLY = words(Res.string.composition_crop_apply)
    private val CANCEL = words(Res.string.composition_crop_cancel)
    private val FRAMED = words(Res.string.composition_frame_tile)
    private val LARGE = words(Res.string.composition_large_view)
    private val FRAME = words(Res.string.composition_menu_frame)
    private val OPTIONS = words(Res.string.composition_picture_options)
    private val TAKE_OUT = words(Res.string.composition_picture_take_out)
    @Suppress("unused")
    private val ADD_BESIDE = words(Res.string.composition_picture_add_beside)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
