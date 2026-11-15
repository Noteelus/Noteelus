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
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeLargeLook
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_large_close
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_previous
import noteelus.composeapp.generated.resources.composition_large_view
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The two looks of the large view (docs/design/pictures-large.md, « The two looks of 15 November »):
// what each adds to what PictureLargeViewTest holds for both. The Stage's controls go when the
// pointer rests and come back as it moves; the Strip's strip goes to the one clicked, holds the
// counter and closes nothing; a picture alone has no arrow, no counter and no strip; a tiny picture
// is not blown up; the picture and what is under it are in the middle of the window
class PictureLargeViewLooksTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-large-looks").toFile()
    private val look = noteeLargeLook

    init {
        app.fileStorageManager.folder = folder.path
        listOf(
            Triple("q.png", 400 to 200, java.awt.Color(200, 40, 40)),
            Triple("r.png", 400 to 200, java.awt.Color(40, 120, 200)),
            Triple("t.png", 40 to 20, java.awt.Color(40, 170, 60)),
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

    private fun scene(): TestScene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides handler) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = false) }
        }
    }.also { scene = it }

    @AfterTest
    fun close() {
        noteeLargeLook = look
        scene?.close()
        app.close()
        folder.deleteRecursively()
    }

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pictures are read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        repeat(3) { app.settle(); scene?.renderFrame(); Thread.sleep(80) }
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun TestScene.isLarge(): Boolean {
        renderFrame()
        return boundsOf(described(LARGE)) != null
    }

    // Opened, and past its coming: the frames' clock moves on as a window's does
    private suspend fun TestScene.openLarge() {
        longPressAt(200f, 120f)
        app.waitUntil("the large view opens") { isLarge() }
        repeat(8) { clockMillis += 100; renderFrame(); Thread.sleep(40) }
    }

    private fun TestScene.frame(): BufferedImage = ImageIO.read(java.io.ByteArrayInputStream(pngAtTheClock()))

    private fun isNear(rgb: Int, colour: Int, by: Int = 16) = (0..16 step 8).all { abs((rgb shr it and 0xFF) - (colour shr it and 0xFF)) < by }

    // A square of the strip, by its legend: the pane's own picture under the view may say the same
    private fun TestScene.thumb(legend: String): Rect? =
        allBoundsOf(described(legend)).firstOrNull { abs(it.width - 48f) < 1f && abs(it.height - 48f) < 1f && it.top > 480f }

    // The box of the pixels near that colour in the frame, above a line
    private fun TestScene.boxOf(colour: Int, above: Float = Float.MAX_VALUE): Rect? {
        val frame = frame()
        var box: Rect? = null
        for (y in 0 until minOf(frame.height, above.toInt())) for (x in 0 until frame.width) {
            if (isNear(frame.getRGB(x, y), colour)) box = box?.let { Rect(minOf(it.left, x.toFloat()), minOf(it.top, y.toFloat()), maxOf(it.right, x + 1f), maxOf(it.bottom, y + 1f)) } ?: Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f)
        }
        return box
    }

    private val noteText get() = session.editorStateFlow.value.textFieldValue.text

    // ---- THE STAGE ----

    @Test
    fun theStagesControlsGoWhenThePointerRestsAndComeBackAsItMovesOrAKeyGoes() = runBlocking {
        noteeLargeLook = NoteeLargeLook.Stage
        val screen = scene()
        openNote("![un](q.png)\n\n![deux](r.png)\n\n![trois](q.png)")
        screen.openLarge()
        screen.pressKey(Key.DirectionRight)
        repeat(4) { screen.clockMillis += 100; screen.renderFrame() }
        val close = assertNotNull(screen.boundsOf(described(CLOSE)))
        val next = assertNotNull(screen.boundsOf(described(NEXT)))
        // Off the signs drawn in their middles: the discs' own colour, the card's
        fun discs() = screen.frame().let { listOf(it.getRGB(close.center.x.toInt() + 12, close.center.y.toInt()), it.getRGB(next.center.x.toInt() - 12, next.center.y.toInt())) }
        val backdrop = screen.frame().getRGB(4, 300)
        screen.hoverAt(300f, 560f)
        screen.hoverAt(304f, 560f)
        repeat(4) { screen.clockMillis += 100; screen.renderFrame() }
        assertTrue(discs().none { isNear(it, backdrop, by = 4) }, "the controls are there while the pointer moves")
        // The pointer rests: they go
        Thread.sleep(2_900)
        repeat(8) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        assertTrue(discs().all { isNear(it, backdrop, by = 4) }, "the controls go once the pointer rests")
        assertNotNull(screen.boundsOf(text("2 / 3")), "the line under the picture stays")
        // It moves: they are back
        screen.hoverAt(320f, 560f)
        repeat(4) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        assertTrue(discs().none { isNear(it, backdrop, by = 4) }, "the controls come back as the pointer moves")
        // At rest on one of them, they stay; once it has left it and rests elsewhere, they go
        screen.hoverAt(next.center.x - 2f, next.center.y)
        screen.hoverAt(next.center.x, next.center.y)
        Thread.sleep(2_900)
        repeat(8) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        assertTrue(!isNear(discs()[0], backdrop, by = 4), "the controls stay while the pointer rests on one of them")
        screen.hoverAt(320f, 560f)
        Thread.sleep(2_900)
        repeat(8) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        assertTrue(discs().all { isNear(it, backdrop, by = 4) }, "the controls go once the pointer has left the arrow and rests")
        screen.hoverAt(324f, 560f)
        repeat(4) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        // Gone again, a key that goes to the next brings them back, and they still do what they did
        Thread.sleep(2_900)
        repeat(8) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        screen.pressKey(Key.DirectionLeft)
        repeat(4) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(20) }
        assertNotNull(screen.boundsOf(text("1 / 3")))
        screen.clickOn(described(NEXT))
        app.waitUntil("the arrow goes to the next") { screen.renderFrame(); screen.boundsOf(text("2 / 3")) != null }
        screen.clickOn(described(CLOSE))
        app.waitUntil("the close button closes it") { !screen.isLarge() }
    }

    @Test
    fun thePictureAndItsLineAreInTheMiddleOfTheWindowWithEqualSides() = runBlocking {
        for (which in NoteeLargeLook.entries) {
            noteeLargeLook = which
            val screen = scene()
            openNote("![un](q.png)\n\n![deux](r.png)")
            screen.openLarge()
            val strip = screen.thumb("deux")
            val picture = assertNotNull(screen.boxOf(0xC82828, above = strip?.top ?: 600f), "$which: the red picture shows")
            assertEquals(picture.left, 800f - picture.right, 1.5f, "$which: as far from the left edge as from the right one")
            val legend = assertNotNull(screen.boundsOf(text("un")))
            assertEquals(400f, legend.center.x, if (which == NoteeLargeLook.Stage) 40f else 1.5f, "$which: the legend under its middle")
            assertTrue(legend.top >= picture.bottom && legend.bottom <= 600f, "$which: the legend $legend is under the picture $picture, whole")
            if (which == NoteeLargeLook.Stage) {
                // The picture and its line as one, as far from the top as from the bottom
                assertEquals(picture.top, 600f - legend.bottom, 3f, "the picture and its line are in the middle of the window")
            } else {
                val square = assertNotNull(strip, "the strip shows the other picture")
                assertTrue(legend.bottom <= square.top - 8f, "the legend $legend is over the strip, whose squares are at $square")
            }
            screen.pressKey(Key.Escape)
            app.waitUntil("Esc closes it") { !screen.isLarge() }
            screen.close()
            scene = null
        }
    }

    @Test
    fun aTinyPictureIsNotBlownUpAndAPictureAloneHasNoArrowNoCounterAndNoStrip() = runBlocking {
        for (which in NoteeLargeLook.entries) {
            noteeLargeLook = which
            val screen = scene()
            openNote("![seul](t.png)")
            screen.openLarge()
            // 40 pixels by 20: two dp to a pixel at the most
            val picture = assertNotNull(screen.boxOf(0x28AA3C), "$which: the green picture shows")
            assertEquals(80f, picture.width, 2f, "$which: a pixel of a tiny picture is two dp wide at the most")
            assertEquals(40f, picture.height, 2f)
            assertEquals(400f, picture.center.x, 1.5f)
            assertNotNull(screen.boundsOf(text("seul")), "$which: its legend shows")
            assertNull(screen.boundsOf(described(PREVIOUS)), "$which: no arrow")
            assertNull(screen.boundsOf(described(NEXT)), "$which: no arrow")
            assertNull(screen.boundsOf(text("1 / 1")), "$which: no counter")
            assertNull(screen.thumb("seul"), "$which: no strip")
            assertNotNull(screen.boundsOf(described(CLOSE)))
            screen.pressKey(Key.Escape)
            app.waitUntil("Esc closes it") { !screen.isLarge() }
            screen.close()
            scene = null
        }
    }

    // ---- THE STRIP ----

    @Test
    fun theStripGoesToTheOneClickedHoldsTheCounterAndClosesNothing() = runBlocking {
        noteeLargeLook = NoteeLargeLook.Strip
        val note = "![un](q.png)\n\n![deux](r.png)\n\n![film](v.mp4)"
        val screen = scene()
        openNote(note)
        screen.openLarge()
        val counter = assertNotNull(screen.boundsOf(text("1 / 3")), "the strip holds the counter")
        val first = assertNotNull(screen.thumb("un"))
        val last = assertNotNull(screen.thumb("film"))
        assertTrue(counter.right <= first.left && abs(counter.center.y - first.center.y) < 2f, "the counter $counter is in the strip, before its first $first")
        assertEquals(first.width, first.height, 0.5f, "a square of the strip")
        // A click on the last goes to it, a video with its bar
        screen.clickAt(last.center.x, last.center.y)
        app.waitUntil("a click in the strip goes to that one") { screen.renderFrame(); screen.boundsOf(text("3 / 3")) != null }
        assertNotNull(screen.boundsOf(text("film")), "its legend shows")
        assertTrue(screen.allBoundsOf(described(PLAY)).isNotEmpty(), "a video has its bar")
        assertNull(screen.boundsOf(described(NEXT)), "no arrow after the last")
        // Between two of its squares, on its counter, and on a video's bar beside its buttons: nothing closes
        screen.clickAt((first.right + assertNotNull(screen.thumb("deux")).left) / 2, first.center.y)
        screen.clickAt(counter.center.x, counter.center.y)
        repeat(6) { screen.renderFrame(); Thread.sleep(100) }
        assertTrue(screen.isLarge(), "a click on the strip closes nothing")
        assertNotNull(screen.boundsOf(text("3 / 3")))
        // The arrows and the keys still go
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("← goes back") { screen.renderFrame(); screen.boundsOf(text("2 / 3")) != null }
        screen.clickOn(described(PREVIOUS))
        app.waitUntil("the arrow goes back") { screen.renderFrame(); screen.boundsOf(text("1 / 3")) != null }
        // Beside the picture, over the strip's row: it closes
        screen.clickAt(20f, 300f)
        app.waitUntil("a click beside the picture closes it") { !screen.isLarge() }
        app.settle()
        assertEquals(note, noteText, "the note is as it was")
    }

    private val LARGE = words(Res.string.composition_large_view)
    private val CLOSE = words(Res.string.composition_large_close)
    private val NEXT = words(Res.string.composition_large_next)
    private val PREVIOUS = words(Res.string.composition_large_previous)
    private val PLAY = words(Res.string.composition_audio_play)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
