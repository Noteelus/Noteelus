package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.awt.image.BufferedImage
import java.awt.image.IndexColorModel
import java.io.File
import java.nio.file.Files
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The computer's gif player on the files that go wrong: no gif at all, one frame, a file cut short,
// frames that say they last nothing, thousands of frames, 20 MB. Whatever the file, opening throws
// nothing, at most two frames are held beside the bitmap they are decoded in, and none once closed.
// The frames' clock here is the machine's
class GifPlayerTest {

    private val folder = Files.createTempDirectory("gif-player").toFile()

    // « decoded 0 », « shown 0 » with the time of each, in nanoseconds
    private val events = CopyOnWriteArrayList<Pair<String, Long>>()
    private var mostHeld = 0
    private var onDecoded: ((Int) -> Unit)? = null

    @BeforeTest
    fun listen() {
        assertEquals(0, noteeGifFramesHeld.get(), "frames held before the test")
        noteeGifProbe = object : NoteeGifProbe {
            override fun decoded(path: String, frame: Int) {
                mostHeld = maxOf(mostHeld, noteeGifFramesHeld.get())
                events += "decoded $frame" to System.nanoTime()
                onDecoded?.invoke(frame)
            }
            override fun shown(path: String, frame: Int) {
                mostHeld = maxOf(mostHeld, noteeGifFramesHeld.get())
                events += "shown $frame" to System.nanoTime()
            }
        }
    }

    @AfterTest
    fun close() {
        noteeGifProbe = null
        folder.deleteRecursively()
        assertEquals(0, noteeGifFramesHeld.get(), "frames held after the test")
    }

    private fun shown() = events.filter { it.first.startsWith("shown") }.map { it.first.substringAfter(' ').toInt() }

    private fun noise(width: Int, height: Int, seed: Long): BufferedImage {
        val random = Random(seed)
        val levels = ByteArray(256) { it.toByte() }
        val image = BufferedImage(width, height, BufferedImage.TYPE_BYTE_INDEXED, IndexColorModel(8, 256, levels, levels.reversedArray(), levels))
        val pixels = ByteArray(width * height).also(random::nextBytes)
        image.raster.setDataElements(0, 0, width, height, pixels)
        return image
    }

    private fun plain(width: Int, height: Int, colour: Int) = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().apply { color = java.awt.Color(colour); fillRect(0, 0, width, height); dispose() }
    }

    // Plays the gif on the machine's clock, a frame every 4 ms, until the block is done
    private suspend fun playing(player: NoteeGifPlayer, block: suspend (Job) -> Unit) {
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(Dispatchers.Default)
        val ticks = scope.launch { while (isActive) { clock.sendFrame(System.nanoTime()); delay(4) } }
        val play = scope.launch(clock) { player.play() }
        try {
            block(play)
        } finally {
            play.cancelAndJoin()
            ticks.cancelAndJoin()
        }
    }

    private suspend fun waitFor(what: String, millis: Long = 10_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + millis
        while (!condition()) {
            assertTrue(System.currentTimeMillis() < end, "never: $what, events ${events.map { it.first }.takeLast(12)}")
            delay(5)
        }
    }

    // ---- FILES THAT ARE NO GIF TO PLAY ----

    @Test
    fun aFileThatIsNoGifOpensNothingAndThrowsNothing() {
        val missing = File(folder, "absent.gif")
        val empty = File(folder, "vide.gif").apply { writeBytes(ByteArray(0)) }
        val random = File(folder, "bruit.gif").apply { writeBytes(ByteArray(40_000).also(Random(1)::nextBytes)) }
        // A gif's first bytes, then anything
        val header = File(folder, "entete.gif").apply { writeBytes("GIF89a".toByteArray() + ByteArray(5_000).also(Random(2)::nextBytes)) }
        val png = File(folder, "image.gif").apply { ImageIO.write(plain(40, 30, 0x336699), "png", this) }
        val directory = File(folder, "dossier.gif").apply { mkdirs() }
        listOf(missing, empty, random, header, png, directory).forEach { file ->
            assertNull(openNoteeGif(file.path, 300, null), "${file.name} opened")
        }
    }

    @Test
    fun aGifOfOneFrameIsAPicture() {
        val file = File(folder, "une.gif")
        writeTestGif(file, listOf(plain(40, 30, 0x336699)), listOf(100))
        assertNull(openNoteeGif(file.path, 300, null))
    }

    // Skia says how many frames it found before the cut; the last may be there in part only
    @Test
    fun aGifCutShortPlaysTheFramesBeforeTheCutInALoop() = runBlocking {
        val whole = File(folder, "entier.gif")
        writeTestGif(whole, (0 until 6).map { noise(120, 90, it.toLong()) }, List(6) { 20 })
        val bytes = whole.readBytes()
        // In the middle of the fourth frame
        val cut = File(folder, "coupe.gif").apply { writeBytes(bytes.copyOf(bytes.size * 7 / 12)) }
        val player = assertNotNull(openNoteeGif(cut.path, 300, null), "a gif cut short plays what it has")
        try {
            playing(player) { waitFor("it loops") { shown().count { it == 0 } >= 3 } }
        } finally {
            player.close()
        }
        val frames = shown()
        val last = frames.max()
        assertTrue(last in 1..3, "the frames shown: $frames")
        // Every frame before the cut, in order, again and again
        assertEquals(frames.indices.map { it % (last + 1) }, frames)
        assertTrue(mostHeld <= 2, "frames held at once: $mostHeld")
    }

    // Cut inside its first frame, there is nothing to play
    @Test
    fun aGifCutInItsFirstFrameIsAPicture() {
        val whole = File(folder, "entier.gif")
        writeTestGif(whole, (0 until 3).map { noise(120, 90, it.toLong()) }, List(3) { 20 })
        val cut = File(folder, "coupe.gif").apply { writeBytes(whole.readBytes().copyOf(2_000)) }
        assertNull(openNoteeGif(cut.path, 300, null))
    }

    // More than 4 million pixels: each frame kept would take 16 MB and more. It is a picture
    @Test
    fun aGifOfMoreThanFourMillionPixelsIsAPicture() {
        val large = File(folder, "grand.gif")
        writeTestGif(large, listOf(0xD03030, 0x30A050).map { plain(2_100, 2_000, it) }, listOf(100, 100))
        assertNull(openNoteeGif(large.path, 300, null))
        // Just under it, it plays
        val under = File(folder, "sous.gif")
        writeTestGif(under, listOf(0xD03030, 0x30A050).map { plain(2_000, 2_000, it) }, listOf(100, 100))
        assertNotNull(openNoteeGif(under.path, 300, null)).close()
    }

    // A gif is known by the end of its name, whatever its case, as a phone's camera roll writes it
    @Test
    fun aGifIsKnownByItsNameWhateverItsCase() {
        assertTrue(isNoteeGifName("/notes/chat.gif"))
        assertTrue(isNoteeGifName("/notes/CHAT.GIF"))
        assertTrue(isNoteeGifName("/notes/Chat.Gif"))
        assertTrue(!isNoteeGifName("/notes/chat.gif.png"))
        assertTrue(!isNoteeGifName("/notes/gif"))
    }

    // ---- FRAMES THAT HOLD ONLY WHAT CHANGED ----

    // The demo's tram: each frame after the first is a box of what changed, the rest see-through,
    // drawn on the frame before. What the player draws at each frame is what Skia decodes of that
    // frame from scratch, twice round the loop
    @Test
    fun framesThatHoldOnlyWhatChangedAreDrawnOnTheFramesBefore() = runBlocking {
        val file = File(folder, "tram.gif")
        file.writeBytes(Res.readBytes("files/demo/tram.gif"))
        val expected = Data.makeFromBytes(file.readBytes()).use { data ->
            Codec.makeFromData(data).use { codec ->
                assertEquals(26, codec.frameCount)
                assertTrue(codec.framesInfo.drop(1).all { it.requiredFrame >= 0 }, "the tram's frames are whole ones")
                (0 until codec.frameCount).map { index ->
                    Bitmap().use { bitmap ->
                        bitmap.allocPixels(ImageInfo.makeN32Premul(codec.width, codec.height))
                        codec.readPixels(bitmap, index)
                        bitmap.readPixels()!!.contentHashCode()
                    }
                }
            }
        }
        assertTrue(expected.toSet().size >= 24, "the reference frames are all alike")
        val player = assertNotNull(openNoteeGif(file.path, 320, null))
        val drawn = mutableListOf<Int>()
        try {
            playing(player) {
                var seen = 0
                waitFor("two loops", 20_000) {
                    val count = shown().size
                    if (count > seen) {
                        // Between two frames: the tram's last frame rests 1.4 s, the others 70 ms
                        seen = count
                        drawn += drawnBy(player, 320, 200)
                    }
                    count >= 30
                }
            }
        } finally {
            player.close()
        }
        // A frame may have gone by between two looks: every picture drawn is one of the file's,
        // and most of them were seen
        assertTrue(drawn.all { it in expected }, "a frame drawn is none of the file's")
        assertTrue(drawn.toSet().size >= 12, "frames seen: ${drawn.toSet().size}")
    }

    private fun drawnBy(player: NoteeGifPlayer, width: Int, height: Int): Int {
        val image = ImageBitmap(width, height)
        val size = Size(width.toFloat(), height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) { with(player) { drawFrame(size) } }
        return image.asSkiaBitmap().readPixels()!!.contentHashCode()
    }

    // A file whose frames are all there by their headers, the first one holding no picture: it is
    // found to be no gif to play when it is opened, not at its first frame on the screen
    @Test
    fun aGifWhoseFirstFrameDoesNotDecodeIsAPicture() {
        val whole = File(folder, "entier.gif")
        writeTestGif(whole, (0 until 3).map { noise(120, 90, it.toLong()) }, List(3) { 20 })
        val bytes = whole.readBytes()
        // The first frame's header: its graphic control (21 F9 04, 4 bytes, 00), its place (2C and
        // 9 bytes), then the size of its codes and its blocks of data, each after its length
        val control = (0 until bytes.size - 2).first { bytes[it] == 0x21.toByte() && bytes[it + 1] == 0xF9.toByte() && bytes[it + 2] == 0x04.toByte() }
        var place = control + 8
        // The loop count may come between them: an extension, 21 and its kind, then its blocks
        while (bytes[place] == 0x21.toByte()) {
            place += 2
            while (bytes[place].toInt() != 0) place += (bytes[place].toInt() and 0xFF) + 1
            place++
        }
        assertEquals(0x2C.toByte(), bytes[place])
        assertEquals(0, bytes[place + 9].toInt() and 0x80, "a colour table of its own")
        val data = place + 11
        var end = data
        while (bytes[end].toInt() != 0) end += (bytes[end].toInt() and 0xFF) + 1
        // In their place, a block that says « start » then « end »: not one pixel
        val empty = byteArrayOf(0x03, 0x00, 0x03, 0x02)
        val broken = File(folder, "vide-en-tete.gif").apply { writeBytes(bytes.copyOfRange(0, data) + empty + bytes.copyOfRange(end, bytes.size)) }
        assertNull(openNoteeGif(broken.path, 300, null), "a gif whose first frame holds nothing opened")
    }

    // ---- TIMES ----

    // Browsers play a frame of 0 or 10 ms for 100 ms: a gif that says nothing must not spin
    @Test
    fun framesSaidToLastNothingLastATenthOfASecond() = runBlocking {
        val file = File(folder, "zero.gif")
        writeTestGif(file, listOf(0xD03030, 0x30A050, 0x3060D0, 0x808080).map { plain(40, 30, it) }, listOf(0, 0, 10, 0))
        val player = assertNotNull(openNoteeGif(file.path, 300, null))
        try {
            playing(player) { waitFor("six frames") { shown().size >= 6 } }
        } finally {
            player.close()
        }
        val times = events.filter { it.first.startsWith("shown") }.map { it.second }
        val gaps = times.zipWithNext { a, b -> (b - a) / 1_000_000 }
        // Frames keep their rhythm: one shown late is followed sooner, so the whole is what counts
        assertTrue(gaps.all { it >= 70 } && (times[5] - times[0]) / 1_000_000 >= 496, "the frames' gaps in ms: $gaps")
        assertEquals(listOf(0, 1, 2, 3, 0, 1), shown().take(6))
    }

    // A frame that says 20 ms lasts 20 ms, not 100
    @Test
    fun aFrameLastsWhatItsFileSays() = runBlocking {
        val file = File(folder, "vite.gif")
        writeTestGif(file, listOf(0xD03030, 0x30A050, 0x3060D0).map { plain(40, 30, it) }, listOf(20, 20, 20))
        val player = assertNotNull(openNoteeGif(file.path, 300, null))
        val start = System.nanoTime()
        try {
            playing(player) { waitFor("thirty frames") { shown().size >= 31 } }
        } finally {
            player.close()
        }
        val took = (events.filter { it.first.startsWith("shown") }[30].second - start) / 1_000_000
        assertTrue(took >= 30 * 20 - 4, "thirty frames of 20 ms took $took ms")
        // Well under what frames of 100 ms would take, even on a busy machine
        assertTrue(took < 30 * 100 - 500, "thirty frames of 20 ms took $took ms")
    }

    // ---- MANY FRAMES, AND A PAUSE WHILE ONE DECODES ----

    @Test
    fun aGifOfThousandsOfFramesHoldsTwoOfThemAtMost() = runBlocking {
        val file = File(folder, "long.gif")
        val colours = listOf(0xD03030, 0x30A050, 0x3060D0, 0x808080, 0xE0C040)
        val pictures = colours.map { plain(24, 18, it) }
        writeTestGif(file, List(3_000) { pictures[it % pictures.size] }, List(3_000) { 20 })
        val opened = System.nanoTime()
        val player = assertNotNull(openNoteeGif(file.path, 300, null))
        val openMillis = (System.nanoTime() - opened) / 1_000_000
        try {
            playing(player) { waitFor("forty frames") { shown().size >= 40 } }
        } finally {
            player.close()
        }
        assertEquals((0 until 40).toList(), shown().take(40))
        assertTrue(mostHeld <= 2, "frames held at once: $mostHeld")
        assertTrue(openMillis < 2_000, "3000 frames opened in $openMillis ms")
    }

    // The pause comes while a frame decodes: the frame is kept for the next play, or freed by close
    @Test
    fun aPauseWhileAFrameDecodesLosesNoFrame() = runBlocking {
        val file = File(folder, "anim.gif")
        writeColourGif(file)
        val player = assertNotNull(openNoteeGif(file.path, 300, null))
        val decoding = CountDownLatch(1)
        val goOn = CountDownLatch(1)
        onDecoded = { frame ->
            if (frame == 1) {
                decoding.countDown()
                goOn.await(10, TimeUnit.SECONDS)
            }
        }
        try {
            playing(player) { play ->
                assertTrue(decoding.await(10, TimeUnit.SECONDS), "the second frame never decoded")
                // Cancelled while the decoding thread still holds the frame
                val cancel = launch(Dispatchers.Default) { play.cancelAndJoin() }
                delay(50)
                goOn.countDown()
                withTimeout(10_000) { cancel.join() }
            }
            onDecoded = null
            // The frame shown and the one decoded ahead
            assertEquals(2, noteeGifFramesHeld.get(), "the frame decoded during the pause")
            val before = events.count { it.first == "decoded 1" }
            playing(player) { waitFor("the second frame shows") { 1 in shown() } }
            assertEquals(before, events.count { it.first == "decoded 1" }, "the frame kept was decoded again")
        } finally {
            player.close()
        }
        assertEquals(0, noteeGifFramesHeld.get(), "frames held once closed")
        // Closed twice, it is closed
        player.close()
        assertEquals(0, noteeGifFramesHeld.get())
    }

    // ---- 20 MB ----

    private fun writeNoiseGif(file: File, width: Int, height: Int) =
        writeTestGif(file, (0 until 40).map { noise(width, height, it.toLong()) }, List(40) { 40 })

    // Forty frames of noise, which a gif cannot pack: about 20 MB. Opened and played, its memory
    // and its times are written to build/gif-measures.txt
    @Test
    fun aGifOfTwentyMegabytesOpensInAMomentAndHoldsItsFileAndThreeFrames() = runBlocking {
        val file = File(folder, "lourd.gif")
        val width = 800
        val height = 600
        writeNoiseGif(file, width, height)
        val megabytes = file.length() / 1_000_000.0
        assertTrue(megabytes > 18, "the file is $megabytes MB")

        fun heap(): Long {
            repeat(3) { System.gc(); Thread.sleep(40) }
            return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        }
        fun resident(): Long = runCatching {
            ProcessBuilder("ps", "-o", "rss=", "-p", ProcessHandle.current().pid().toString()).start().inputStream.bufferedReader().readText().trim().toLong() * 1024
        }.getOrDefault(-1)

        val heapBefore = heap()
        val residentBefore = resident()
        val start = System.nanoTime()
        val player = assertNotNull(openNoteeGif(file.path, 600, null))
        val openMillis = (System.nanoTime() - start) / 1_000_000
        var firstFrameMillis = -1L
        try {
            playing(player) {
                waitFor("the first frame shows") { 0 in shown() }
                firstFrameMillis = (events.first { it.first == "shown 0" }.second - start) / 1_000_000
                waitFor("it loops", 30_000) { shown().count { it == 0 } >= 2 }
            }
            val heapOpen = heap()
            val residentOpen = resident()
            val decodes = events.filter { it.first.startsWith("decoded") }.map { it.second }
            val shows = events.filter { it.first.startsWith("shown") }.map { it.second }
            val gaps = shows.zipWithNext { a, b -> (b - a) / 1_000_000.0 }.drop(1)
            val frames = "%.1f MB".format(3 * width * height * 4 / 1_000_000.0)
            val lines = listOf(
                "a gif of %.1f MB, 40 frames of %d x %d at 40 ms".format(megabytes, width, height),
                "opened, its first frame decoded: $openMillis ms",
                "first frame on the screen: $firstFrameMillis ms after the open began",
                "frames shown every %.0f ms (median), %.0f ms at most; decoded ${decodes.size}, shown ${shows.size}".format(gaps.sorted()[gaps.size / 2], gaps.max()),
                "frames held at once, beside the bitmap they are decoded in: $mostHeld (three bitmaps: $frames)",
                "Java heap while it plays: %+.1f MB".format((heapOpen - heapBefore) / 1_000_000.0),
                "resident memory while it plays: %+.1f MB (its file, held by Skia, and the three bitmaps)".format((residentOpen - residentBefore) / 1_000_000.0),
            )
            File("build/gif-measures.txt").writeText(lines.joinToString("\n") + "\n")
            println(lines.joinToString("\n"))
            assertTrue(openMillis < 3_000, "20 MB opened in $openMillis ms")
            assertTrue(mostHeld <= 2, "frames held at once: $mostHeld")
            // The file's bytes do not stay in the Java heap
            assertTrue(heapOpen - heapBefore < 10_000_000, "the heap grew by ${(heapOpen - heapBefore) / 1_000_000} MB")
        } finally {
            player.close()
        }
        assertEquals((0 until 40).toList(), shown().take(40))
    }
}
