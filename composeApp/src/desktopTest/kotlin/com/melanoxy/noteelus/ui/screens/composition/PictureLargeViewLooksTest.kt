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
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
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

// The look of the large view (docs/design/pictures-large.md, « The look of 15 November »): what
// it adds to what PictureLargeViewTest holds. Its controls go when the pointer rests and come back
// as it moves; the picture and its line are in the middle of the window, with equal sides; on a
// phone the counter is under the legend; a picture alone has no arrow and no counter; a tiny
// picture is not blown up
class PictureLargeViewLooksTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-large-looks").toFile()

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

    private fun scene(width: Int = 800, isTouch: Boolean = false): TestScene = TestScene(width = width) {
        CompositionLocalProvider(LocalUriHandler provides handler) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch) }
        }
    }.also { scene = it }

    @AfterTest
    fun close() {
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

    @Test
    fun theControlsGoWhenThePointerRestsAndComeBackAsItMovesOrAKeyGoes() = runBlocking {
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
        val screen = scene()
        openNote("![un](q.png)\n\n![deux](r.png)")
        screen.openLarge()
        val picture = assertNotNull(screen.boxOf(0xC82828), "the red picture shows")
        assertEquals(picture.left, 800f - picture.right, 1.5f, "as far from the left edge as from the right one")
        // One line under it: the legend, then the counter, the two in the middle
        val legend = assertNotNull(screen.boundsOf(text("un")))
        val counter = assertNotNull(screen.boundsOf(text("1 / 2")))
        assertTrue(counter.left > legend.right && abs(counter.center.y - legend.center.y) < 3f, "the counter $counter is at the end of the legend's line $legend")
        assertEquals(400f, (legend.left + counter.right) / 2, 1.5f, "the line is under the picture's middle")
        assertTrue(legend.top >= picture.bottom && legend.bottom <= 600f, "the legend $legend is under the picture $picture, whole")
        // The picture and its line as one, as far from the top as from the bottom
        assertEquals(picture.top, 600f - maxOf(legend.bottom, counter.bottom), 3f, "the picture and its line are in the middle of the window")
        screen.pressKey(Key.Escape)
        app.waitUntil("Esc closes it") { !screen.isLarge() }
    }

    // A phone's width: the counter has a line of its own under the legend, both in the middle, so
    // that it stays where it is from a short legend to a long one
    @Test
    fun onAPhoneTheCounterIsUnderTheLegendInTheMiddleWhateverTheLegendsLength() = runBlocking {
        val long = "deux, une légende bien plus longue que la première, qui prend deux lignes sur un téléphone"
        val screen = scene(width = 400, isTouch = true)
        openNote("![un](q.png)\n\n![$long](r.png)")
        screen.touch(listOf(Offset(100f, 80f), Offset(100f, 80f)), isLongPress = true)
        app.waitUntil("a finger's long press opens it") { screen.isLarge() }
        repeat(8) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(40) }
        val picture = assertNotNull(screen.boxOf(0xC82828), "the red picture shows")
        assertEquals(picture.left, 400f - picture.right, 1.5f, "as far from the left edge as from the right one")
        assertTrue(picture.left >= 11f, "the picture $picture does not touch the screen's edges")
        val legend = assertNotNull(screen.boundsOf(text("un")))
        val counter = assertNotNull(screen.boundsOf(text("1 / 2")))
        assertTrue(counter.top >= legend.bottom, "the counter $counter is under the legend $legend")
        assertEquals(200f, legend.center.x, 1.5f, "the legend is in the middle")
        assertEquals(200f, counter.center.x, 1.5f, "the counter is in the middle")
        screen.pressKey(Key.DirectionRight)
        app.waitUntil("the next one shows") { screen.renderFrame(); screen.boundsOf(text("2 / 2")) != null }
        repeat(4) { screen.clockMillis += 100; screen.renderFrame(); Thread.sleep(40) }
        val longLegend = assertNotNull(screen.boundsOf(text(long)))
        val next = assertNotNull(screen.boundsOf(text("2 / 2")))
        assertTrue(longLegend.height > legend.height * 1.5f, "the long legend $longLegend takes more than a line, whole")
        assertTrue(longLegend.left >= 11f && longLegend.right <= 389f, "the long legend $longLegend is inside the screen")
        assertTrue(next.top >= longLegend.bottom && next.bottom <= 600f, "the counter $next is under the long legend $longLegend")
        assertEquals(counter.center.x, next.center.x, 1.5f, "the counter stays in the middle")
        screen.back()
        app.waitUntil("Back closes it") { !screen.isLarge() }
    }

    @Test
    fun aTinyPictureIsNotBlownUpAndAPictureAloneHasNoArrowAndNoCounter() = runBlocking {
        val screen = scene()
        openNote("![seul](t.png)")
        screen.openLarge()
        // 40 pixels by 20: 1.5 dp to a pixel at the most
        val picture = assertNotNull(screen.boxOf(0x28AA3C), "the green picture shows")
        assertEquals(40f * 1.5f, picture.width, 2f, "a pixel of a tiny picture is 1.5 dp wide at the most")
        assertEquals(20f * 1.5f, picture.height, 2f)
        assertEquals(400f, picture.center.x, 1.5f)
        assertEquals(400f, assertNotNull(screen.boundsOf(text("seul")), "its legend shows").center.x, 1.5f, "its legend alone is under its middle")
        assertNull(screen.boundsOf(described(PREVIOUS)), "no arrow")
        assertNull(screen.boundsOf(described(NEXT)), "no arrow")
        assertNull(screen.boundsOf(text("1 / 1")), "no counter")
        assertNotNull(screen.boundsOf(described(CLOSE)))
        screen.pressKey(Key.Escape)
        app.waitUntil("Esc closes it") { !screen.isLarge() }
    }

    private val LARGE = words(Res.string.composition_large_view)
    private val CLOSE = words(Res.string.composition_large_close)
    private val NEXT = words(Res.string.composition_large_next)
    private val PREVIOUS = words(Res.string.composition_large_previous)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
