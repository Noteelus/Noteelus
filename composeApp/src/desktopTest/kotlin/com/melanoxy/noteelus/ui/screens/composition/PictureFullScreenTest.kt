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
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.MediaFullScreenOrientation
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeEntry
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeViewer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeFullScreenOrientationProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.preferredFullScreenOrientationFor
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_large_close
import noteelus.composeapp.generated.resources.composition_large_exit_fullscreen
import noteelus.composeapp.generated.resources.composition_large_fullscreen
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_picture_open_large
import noteelus.composeapp.generated.resources.composition_picture_options
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PictureFullScreenTest {

    private val app = EditorTestApp()
    private val folder = Files.createTempDirectory("picture-fullscreen").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        listOf(
            Triple("land.png", 400 to 200, java.awt.Color(200, 40, 40)),
            Triple("port.png", 200 to 400, java.awt.Color(40, 170, 60)),
            Triple("sq.png", 200 to 200, java.awt.Color(40, 120, 200)),
        ).forEach { (name, size, colour) ->
            val image = BufferedImage(size.first, size.second, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply { color = colour; fillRect(0, 0, size.first, size.second); dispose() }
            val file = File(folder, name)
            ImageIO.write(image, "png", file)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
        app.fileStorageManager.files["${folder.path}/v.mp4"] = byteArrayOf(1)
    }

    private val handler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private var scene: TestScene? = null

    private fun scene(width: Int = 800, isTouch: Boolean = false): TestScene = TestScene(width = width) {
        CompositionLocalProvider(LocalUriHandler provides handler) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch) }
        }
    }.also { scene = it }

    @AfterTest
    fun close() {
        noteeFullScreenOrientationProbe = null
        scene?.close()
        app.close()
        folder.deleteRecursively()
    }

    @Test
    fun preferredOrientationDetectsLandscapePortraitAndSquare() {
        assertEquals(MediaFullScreenOrientation.Landscape, preferredFullScreenOrientationFor(16f / 9f))
        assertEquals(MediaFullScreenOrientation.Landscape, preferredFullScreenOrientationFor(4f / 3f))
        assertEquals(MediaFullScreenOrientation.Landscape, preferredFullScreenOrientationFor(1.06f))
        assertEquals(MediaFullScreenOrientation.Portrait, preferredFullScreenOrientationFor(9f / 16f))
        assertEquals(MediaFullScreenOrientation.Portrait, preferredFullScreenOrientationFor(3f / 4f))
        assertEquals(MediaFullScreenOrientation.Portrait, preferredFullScreenOrientationFor(0.94f))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(1f))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(0.95f))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(1.05f))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(null))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(0f))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(-1f))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(Float.NaN))
        assertEquals(MediaFullScreenOrientation.Unspecified, preferredFullScreenOrientationFor(Float.POSITIVE_INFINITY))
    }

    @Test
    fun viewerStateTracksFullScreenTransitionsAndDirectOpen() {
        val viewer = NoteeLargeViewer()
        val uiState = NoteeAttachmentUiState(kind = NoteeAttachmentKind.Gallery, files = emptyList())
        val entries = listOf(
            NoteeLargeEntry("b1", 0, NoteeAttachedFile("", "land.png", "${folder.path}/land.png", false), NoteeLargeKind.Picture, uiState),
            NoteeLargeEntry("b1", 1, NoteeAttachedFile("", "port.png", "${folder.path}/port.png", false), NoteeLargeKind.Picture, uiState),
        )
        viewer.update(entries)

        viewer.open("b1", 0, fullScreen = false)
        assertTrue(viewer.isOpen)
        assertFalse(viewer.isFullScreen)
        assertFalse(viewer.openedDirectlyInFullScreen)

        viewer.enterFullScreen()
        assertTrue(viewer.isFullScreen)
        assertFalse(viewer.openedDirectlyInFullScreen)

        viewer.exitFullScreen()
        assertTrue(viewer.isOpen)
        assertFalse(viewer.isFullScreen)

        viewer.toggleFullScreen()
        assertTrue(viewer.isFullScreen)
        viewer.toggleFullScreen()
        assertFalse(viewer.isFullScreen)
        viewer.close()

        viewer.open("b1", 1, fullScreen = true)
        assertTrue(viewer.isOpen)
        assertTrue(viewer.isFullScreen)
        assertTrue(viewer.openedDirectlyInFullScreen)

        viewer.close()
        assertFalse(viewer.isOpen)
        assertFalse(viewer.isFullScreen)
        assertFalse(viewer.openedDirectlyInFullScreen)
    }

    @Test
    fun desktopHoverShowsFullScreenIconAndOpensDirectlyWithIdealOrientation() = runBlocking {
        val recorded = mutableListOf<Pair<Boolean, MediaFullScreenOrientation>>()
        noteeFullScreenOrientationProbe = { fs, orient -> recorded += fs to orient }

        val screen = scene()
        openNote("![paysage](land.png)\n\n![portrait](port.png)")
        screen.hoverAt(200f, 120f)
        screen.waitShown("note fullscreen button", OPTIONS, FULLSCREEN)
        assertNull(screen.boundsOf(described(OPEN)), "desktop hover never shows Agrandir")

        screen.clickOn(described(FULLSCREEN))
        screen.waitLarge("note fullscreen icon opens viewer")
        repeat(6) { screen.clockMillis += 100; screen.renderFrame() }

        assertNotNull(screen.boundsOf(described(EXIT_FULLSCREEN)), "fullscreen exit control is visible")
        assertTrue(recorded.any { it.first && it.second == MediaFullScreenOrientation.Landscape }, "landscape orientation requested: $recorded")
        // Pure black cinema backdrop above/below the edge-to-edge fitted 2:1 image (800x400 centered in 800x600)
        val frame = ImageIO.read(ByteArrayInputStream(screen.pngAtTheClock()))
        val edgeImageRgb = frame.getRGB(4, 300) and 0xFFFFFF
        val letterboxRgb = frame.getRGB(4, 4) and 0xFFFFFF
        assertEquals(0xC82828, edgeImageRgb, "fullscreen fills width edge-to-edge")
        assertEquals(0x000000, letterboxRgb, "fullscreen uses black backdrop")

        // Next photo (portrait) updates orientation request dynamically
        screen.clickOn(described(NEXT))
        app.waitUntil("portrait orientation requested") {
            screen.renderFrame()
            recorded.lastOrNull()?.let { it.first && it.second == MediaFullScreenOrientation.Portrait } == true
        }

        // Esc closes straight back to note when opened directly in full screen
        screen.pressKey(Key.Escape)
        screen.waitClosed()
        app.waitUntil("fullscreen exits probe") {
            recorded.lastOrNull()?.first == false
        }
    }

    @Test
    fun touchShowsDedicatedFullScreenButtonBesideAgrandirWithoutOverlap() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("![paysage](land.png)")
        screen.tapOn(Offset(200f, 120f))
        screen.waitShown("touch controls", OPTIONS, OPEN, FULLSCREEN)
        repeat(4) { screen.clockMillis += 100; screen.renderFrame() }

        val options = assertNotNull(screen.boundsOf(described(OPTIONS)))
        val open = assertNotNull(screen.boundsOf(described(OPEN)))
        val fs = assertNotNull(screen.boundsOf(described(FULLSCREEN)))
        assertFalse(fs.overlaps(open), "fullscreen $fs must not overlap Agrandir $open")
        assertFalse(fs.overlaps(options), "fullscreen $fs must not overlap options $options")
        assertTrue(fs.right <= open.left + 1f && abs(fs.center.y - open.center.y) < 2f, "fullscreen $fs sits left of Agrandir $open")

        screen.tapOn(fs)
        screen.waitLarge("tapping fullscreen button opens directly in full screen")
        assertNotNull(screen.boundsOf(described(EXIT_FULLSCREEN)))

        screen.back()
        screen.waitClosed("Back closes straight back to note when opened directly in full screen")
    }

    @Test
    fun readOnlyNoteShowsFullScreenIconOnDesktopAndTouch() = runBlocking {
        val note = "::notee{v=2}\n\n![paysage](land.png)"
        val desktop = scene()
        openNote(note)
        desktop.hoverAt(200f, 120f)
        desktop.waitShown("read-only desktop fullscreen", FULLSCREEN)
        assertNull(desktop.boundsOf(described(OPTIONS)))
        desktop.clickOn(described(FULLSCREEN))
        desktop.waitLarge()
        assertNotNull(desktop.boundsOf(described(EXIT_FULLSCREEN)))
        desktop.pressKey(Key.Escape)
        desktop.waitClosed()
        desktop.close()
        scene = null

        val touch = scene(width = 400, isTouch = true)
        openNote(note)
        touch.tapOn(Offset(200f, 120f))
        touch.waitShown("read-only touch fullscreen", OPEN, FULLSCREEN)
        val open = assertNotNull(touch.boundsOf(described(OPEN)))
        val fs = assertNotNull(touch.boundsOf(described(FULLSCREEN)))
        assertFalse(fs.overlaps(open))
        touch.tapOn(fs)
        touch.waitLarge()
        assertNotNull(touch.boundsOf(described(EXIT_FULLSCREEN)))
        touch.back()
        touch.waitClosed()
    }

    @Test
    fun stageViewCanToggleFullScreenByButtonAndKeyFAndEscReturnsToStage() = runBlocking {
        val screen = scene()
        openNote("![un](land.png)\n\n![deux](port.png)")
        screen.longPressAt(200f, 120f)
        screen.waitLarge()
        assertNotNull(screen.boundsOf(described(FULLSCREEN)), "Stage shows Enter full screen")
        assertNull(screen.boundsOf(described(EXIT_FULLSCREEN)))

        screen.clickOn(described(FULLSCREEN))
        app.waitUntil("enters fullscreen from Stage") {
            screen.renderFrame()
            screen.boundsOf(described(EXIT_FULLSCREEN)) != null
        }

        // Esc from Stage->FullScreen returns to Stage first
        screen.pressKey(Key.Escape)
        app.waitUntil("Esc returns from FullScreen to Stage") {
            screen.renderFrame()
            screen.boundsOf(described(FULLSCREEN)) != null && screen.boundsOf(described(EXIT_FULLSCREEN)) == null
        }
        assertTrue(screen.isLarge(), "still in Stage view after exiting full screen")

        // Key F toggles into full screen and back
        screen.pressKey(Key.F)
        app.waitUntil("Key F enters fullscreen") {
            screen.renderFrame()
            screen.boundsOf(described(EXIT_FULLSCREEN)) != null
        }
        screen.pressKey(Key.F)
        app.waitUntil("Key F exits fullscreen") {
            screen.renderFrame()
            screen.boundsOf(described(FULLSCREEN)) != null
        }

        screen.pressKey(Key.Escape)
        screen.waitClosed("second Esc closes Stage")
    }

    @Test
    fun videoNoteCardShowsDedicatedFullScreenButtonAndOpensDirectlyInFullScreen() = runBlocking {
        val screen = scene()
        openNote("![film](v.mp4)")
        screen.waitShown("video card fullscreen button", FULLSCREEN)
        screen.clickOn(described(FULLSCREEN))
        screen.waitLarge("video fullscreen opens viewer")
        repeat(6) { screen.clockMillis += 100; screen.renderFrame() }
        assertNotNull(screen.boundsOf(described(EXIT_FULLSCREEN)), "video fullscreen shows Exit full screen")
        screen.clickOn(described(CLOSE))
        screen.waitClosed()
    }

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the attachments are read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        repeat(3) { app.settle(); scene?.renderFrame(); Thread.sleep(80) }
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun TestScene.isLarge(): Boolean {
        renderFrame()
        return boundsOf(described(LARGE)) != null
    }

    private suspend fun TestScene.waitLarge(what: String = "the large view opens") = app.waitUntil(what) { isLarge() }
    private suspend fun TestScene.waitClosed(what: String = "the large view closes") = app.waitUntil(what) { !isLarge() }

    private fun TestScene.tapOn(point: Offset) = touch(listOf(point, point))
    private fun TestScene.tapOn(bounds: Rect) = touch(listOf(bounds.center, bounds.center))

    private suspend fun TestScene.waitShown(what: String, vararg values: String) {
        try {
            app.waitUntil("$what shows") { clockMillis += 100; renderFrame(); values.all { boundsOf(described(it)) != null } }
        } catch (e: AssertionError) {
            throw AssertionError("$what: missing ${values.filter { boundsOf(described(it)) == null }}", e)
        }
    }

    private val LARGE = words(Res.string.composition_large_view)
    private val CLOSE = words(Res.string.composition_large_close)
    private val NEXT = words(Res.string.composition_large_next)
    private val FULLSCREEN = words(Res.string.composition_large_fullscreen)
    private val EXIT_FULLSCREEN = words(Res.string.composition_large_exit_fullscreen)
    private val OPEN = words(Res.string.composition_picture_open_large)
    private val OPTIONS = words(Res.string.composition_picture_options)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
