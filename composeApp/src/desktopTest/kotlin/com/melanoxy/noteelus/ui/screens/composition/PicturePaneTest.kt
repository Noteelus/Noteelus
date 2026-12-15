package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.notee.NoteePictureAlign
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// How the pane draws a picture's w, align, crop and rot (4.14), from the note's line to the pixels:
// a real picture on the disk, read by the real parser and decoded by Coil. The picture is 400 by
// 200, a quarter of each colour: red at the top left, green at the top right, blue at the bottom
// left, yellow at the bottom right. The scene is 800 pixels wide at density 1
class PicturePaneTest {

    private val folder = Files.createTempDirectory("pictures").toFile()
    private val storage = InMemoryFileStorageManager().apply { this.folder = this@PicturePaneTest.folder.path }

    init {
        writeQuarters(File(folder, "q.png"))
        storage.files["${folder.path}/q.png"] = File(folder, "q.png").readBytes()
    }

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    // The items of the pane for these lines, as the rendered pane reads them
    private fun itemsOf(raw: String) = runBlocking { checkNotNull(attachmentItemsOf("p", raw, storage)) }

    // Draws the attachments of the lines on white, in a pane of that width, and gives the frame once
    // it is ready: by default, once a colour of the picture is there
    private fun drawn(
        raw: String, width: Int = 800,
        isReady: (BufferedImage) -> Boolean = { frame -> listOf(RED, GREEN, BLUE, YELLOW).any { boxOf(frame, it) != null } },
    ): BufferedImage {
        val items = itemsOf(raw).filterIsInstance<CompositionItem.Attachment>()
        return TestScene { Pane(width) { items.forEach { NoteeAttachment(uiState = it.uiState) } } }.use { scene ->
            var frame: BufferedImage? = null
            withTimeoutOrNullBlocking {
                while (true) {
                    frame = ImageIO.read(ByteArrayInputStream(scene.png()))
                    if (isReady(frame!!)) {
                        // A frame more, once the picture is laid out at its proportions
                        delay(300)
                        frame = ImageIO.read(ByteArrayInputStream(scene.png()))
                        break
                    }
                    delay(20)
                }
            }
            checkNotNull(frame)
        }
    }

    @Composable
    private fun Pane(width: Int, content: @Composable () -> Unit) {
        NoteeTheme {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                Column(Modifier.width(width.dp)) { content() }
            }
        }
    }

    private fun withTimeoutOrNullBlocking(block: suspend () -> Unit) = runBlocking { withTimeoutOrNull(10_000) { block() } }

    // ---- WHAT THE PARSER GIVES THE PANE ----

    @Test
    fun theLookOfEachPictureIsGivenWithIt() {
        val gallery = itemsOf("![a](q.png){w=50% align=right rot=180}\n![b](q.png){crop=0,0,50,50 w=10% zoom=2}").single() as CompositionItem.Attachment
        assertEquals(NoteeAttachmentKind.Gallery, gallery.uiState.kind)
        assertEquals(listOf(0.5f, 0.1f), gallery.uiState.files.map { it.look.width })
        assertEquals(NoteePictureAlign.Right, gallery.uiState.files[0].look.align)
        assertEquals(listOf(false, true), gallery.uiState.files.map { it.hasIgnoredAttributes })
    }

    // A sound and a file ignore the group, and say so; a missing picture keeps its keys silently
    @Test
    fun aSoundAFileAndAMissingPictureShowAsWithoutTheirGroup() {
        storage.files["${folder.path}/s.mp3"] = byteArrayOf(1)
        storage.files["${folder.path}/t.pdf"] = byteArrayOf(1)
        storage.files["${folder.path}/z.zip"] = byteArrayOf(1)
        val items = itemsOf("![son](s.mp3){w=50%}\n![t](t.pdf){rot=90}\n![z](z.zip){w=40%}\n![a](absent.jpg){w=50%}\n![b](absent.jpg){w=2%}")
            .map { (it as CompositionItem.Attachment).uiState }
        assertEquals(listOf(NoteeAttachmentKind.Audio, NoteeAttachmentKind.Pdf, NoteeAttachmentKind.File, NoteeAttachmentKind.Missing, NoteeAttachmentKind.Missing), items.map { it.kind })
        assertEquals(listOf(true, true, true, false, true), items.map { it.files.single().hasIgnoredAttributes })
        assertEquals(listOf(NoteePictureLook(), NoteePictureLook(), NoteePictureLook()), items.take(3).map { it.files.single().look })
    }

    // ---- WHAT THE PANE DRAWS ----

    @Test
    fun withoutAGroupThePictureFillsAFrameAcrossThePaneAsBefore() {
        val frame = drawn("![a](q.png)")
        // 16:9 across the 800 pixels, the middle of the picture filling it
        assertNear(Box(0, 0, 400, 225), boxOf(frame, RED))
        assertNear(Box(400, 225, 800, 450), boxOf(frame, YELLOW))
    }

    @Test
    fun theWidthIsAShareOfThePaneAtThePictureOwnProportions() {
        val frame = drawn("![a](q.png){w=50%}")
        assertNear(Box(0, 0, 200, 100), boxOf(frame, RED))
        assertNear(Box(200, 100, 400, 200), boxOf(frame, YELLOW))
        // The same note on a phone: half of its pane
        val phone = drawn("![a](q.png){w=50%}", width = 400)
        assertNear(Box(100, 50, 200, 100), boxOf(phone, YELLOW))
    }

    @Test
    fun theAlignmentPutsThePictureAtTheCentreOrOnTheRight() {
        assertNear(Box(200, 0, 400, 100), boxOf(drawn("![a](q.png){w=50% align=center}"), RED))
        assertNear(Box(600, 100, 800, 200), boxOf(drawn("![a](q.png){w=50% align=right}"), YELLOW))
        assertNear(Box(0, 0, 200, 100), boxOf(drawn("![a](q.png){w=50% align=left}"), RED))
    }

    @Test
    fun theCropShowsItsPartAtItsProportions() {
        // The right half, 200 by 200, at half the pane: 400 by 400
        val frame = drawn("![a](q.png){w=50% crop=50,0,50,100}")
        assertNear(Box(0, 0, 400, 200), boxOf(frame, GREEN))
        assertNear(Box(0, 200, 400, 400), boxOf(frame, YELLOW))
        assertEquals(null, boxOf(frame, RED))
    }

    @Test
    fun theRotationTurnsThePictureClockwise() {
        // A quarter turn: 200 by 400, at a quarter of the pane
        val quarter = drawn("![a](q.png){w=25% rot=90}")
        assertNear(Box(0, 0, 100, 200), boxOf(quarter, BLUE))
        assertNear(Box(100, 0, 200, 200), boxOf(quarter, RED))
        assertNear(Box(0, 200, 100, 400), boxOf(quarter, YELLOW))
        val half = drawn("![a](q.png){w=50% rot=180}")
        assertNear(Box(0, 0, 200, 100), boxOf(half, YELLOW))
        assertNear(Box(200, 100, 400, 200), boxOf(half, RED))
        val three = drawn("![a](q.png){w=25% rot=270}")
        assertNear(Box(0, 0, 100, 200), boxOf(three, GREEN))
        assertNear(Box(100, 200, 200, 400), boxOf(three, BLUE))
    }

    // The crop is of the picture once turned
    @Test
    fun allTheKeysTogether() {
        val frame = drawn("![a](q.png){w=50% align=center crop=0,0,100,50 rot=90}")
        // The top half of the turned picture, blue then red, square, in the middle of the pane
        assertNear(Box(200, 0, 400, 400), boxOf(frame, BLUE))
        assertNear(Box(400, 0, 600, 400), boxOf(frame, RED))
    }

    @Test
    fun aBadValueLeavesThePictureAsWithoutIt() {
        val frame = drawn("![a](q.png){w=500% rot=45 align=right}")
        // align reads, but at the whole width it changes nothing; at its own proportions
        assertNear(Box(0, 0, 400, 200), boxOf(frame, RED))
        assertNear(Box(400, 200, 800, 400), boxOf(frame, YELLOW))
    }

    // w and align of the first picture are the gallery's; crop and rot are each picture's
    @Test
    fun aGalleryTakesTheFirstPictureSizeAndSideAndEachPictureItsCropAndTurn() {
        // Ready once both tiles are decoded
        val frame = drawn("![a](q.png){w=50% align=right rot=180}\n![b](q.png){crop=0,0,50,50 w=10%}") {
            boxOf(it, YELLOW, Box(400, 0, 600, 100)) != null && boxOf(it, RED, Box(602, 0, 800, 100)) != null
        }
        // 400 wide on the right: a beside b, each 198 by 99, 4 pixels apart
        val left = assertNotNull(boxOf(frame, YELLOW, Box(400, 0, 600, 100)))
        assertNear(Box(400, 0, 499, 49), left, slack = 6)
        // b is all red: its top left quarter
        assertNear(Box(602, 0, 800, 99), boxOf(frame, RED, Box(602, 0, 800, 100)))
        assertEquals(null, boxOf(frame, RED, Box(0, 0, 400, 600)), "nothing on the left half")
    }

    // A mosaic narrower than a phone's limit takes a phone's layout: five pictures are one large on
    // top, then two and two, where a wide pane puts two over three
    @Test
    fun aNarrowMosaicTakesThePhoneLayout() {
        val five = List(5) { "![p$it](q.png)" }.joinToString(" ")
        val isDecoded: (BufferedImage) -> Boolean = { boxOf(it, YELLOW, Box(0, 0, 400, 205))?.let { box -> box.right > 380 } == true }
        // 400 wide: the first picture across the whole width, 2:1, its red quarter its top left
        val phone = drawn(five, width = 400, isReady = isDecoded)
        assertNear(Box(0, 0, 200, 100), boxOf(phone, RED, Box(0, 0, 400, 100)))
        // 800 wide: two side by side on the first row, each about 398 by 199
        val wide = drawn(five)
        assertNear(Box(0, 0, 199, 99), boxOf(wide, RED, Box(0, 0, 300, 99)), slack = 6)
    }

    // A large photo shown small is decoded near the size it shows at, not at the size of its file
    @Test
    fun aLargePictureIsDecodedNearTheSizeItShowsAt() {
        val big = BufferedImage(4000, 2000, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 2000) for (x in 0 until 4000) big.setRGB(x, y, if (x < 2000) RED else GREEN)
        ImageIO.write(big, "png", File(folder, "big.png"))
        storage.files["${folder.path}/big.png"] = File(folder, "big.png").readBytes()

        // 200 pixels wide, a quarter of the pane
        assertNear(Box(0, 0, 100, 100), boxOf(drawn("![a](big.png){w=25%}"), RED))

        val cache = checkNotNull(SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache)
        val widths = cache.keys.filter { "big.png" in it.key }.mapNotNull { cache[it]?.image?.width }
        assertTrue(widths.isNotEmpty() && widths.all { it < 1_000 }, "decoded $widths pixels wide")
    }

    // ---- THE PICTURE AND ITS COLOURS ----

    private data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun writeQuarters(file: File) {
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 200) for (x in 0 until 400) {
            image.setRGB(x, y, if (y < 100) (if (x < 200) RED else GREEN) else (if (x < 200) BLUE else YELLOW))
        }
        ImageIO.write(image, "png", file)
    }

    // The smallest box around the pixels of that colour, inside the area, or null when there are none
    private fun boxOf(image: BufferedImage, colour: Int, area: Box = Box(0, 0, image.width, image.height)): Box? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in area.top until minOf(area.bottom, image.height)) for (x in area.left until minOf(area.right, image.width)) {
            if (isNear(image.getRGB(x, y), colour)) {
                left = minOf(left, x); top = minOf(top, y); right = maxOf(right, x + 1); bottom = maxOf(bottom, y + 1)
            }
        }
        return if (right < 0) null else Box(left, top, right, bottom)
    }

    private fun isNear(pixel: Int, colour: Int) = (0..16 step 8).all { abs((pixel shr it and 0xFF) - (colour shr it and 0xFF)) < 40 }

    // Within a few pixels: the rounded corners and the smoothing of the edges
    private fun assertNear(expected: Box, actual: Box?, slack: Int = 4) {
        assertNotNull(actual, "nothing of that colour, $expected expected")
        val off = listOf(expected.left - actual.left, expected.top - actual.top, expected.right - actual.right, expected.bottom - actual.bottom)
        assertTrue(off.all { abs(it) <= slack }, "$actual, $expected expected")
    }

    private companion object {
        const val RED = 0xFF0000
        const val GREEN = 0x00FF00
        const val BLUE = 0x0000FF
        const val YELLOW = 0xFFFF00
    }
}
