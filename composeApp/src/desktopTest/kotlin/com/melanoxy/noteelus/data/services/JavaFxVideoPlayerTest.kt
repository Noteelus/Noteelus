package com.melanoxy.noteelus.data.services

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.platform.JavaFxVideoPlayer
import com.melanoxy.noteelus.core.platform.OPEN_RETRY_MILLIS
import com.melanoxy.noteelus.core.platform.OPEN_TRIES
import com.melanoxy.noteelus.core.platform.heldVideoCount
import com.melanoxy.noteelus.core.platform.letGoOfVideos
import com.melanoxy.noteelus.core.platform.mp4QuarterTurnOf
import com.melanoxy.noteelus.core.platform.openedInTries
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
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
import kotlin.test.assertTrue

// JavaFX Media plays an H.264 and AAC video inside the pane with the system's decoders: a second
// of plain blue, 64 by 36, the one the self-test opens. Its pictures are drawn by the pane, so they
// scroll and are clipped with it. webm, mkv and avi open in the system's player (4.14)
class JavaFxVideoPlayerTest {

    private val folder = Files.createTempDirectory("videos").toFile()
    private val video = File(folder, "v.mp4").apply {
        writeBytes(checkNotNull(JavaFxVideoPlayerTest::class.java.getResourceAsStream("/selftest/video.mp4")).readBytes())
    }
    private val player = JavaFxVideoPlayer()

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    @Test
    fun onlyWhatJavaFxDecodesPlaysInTheApp() {
        listOf("a.mp4", "a.MOV", "a.m4v").forEach { assertTrue(player.playsItself(it), it) }
        listOf("a.webm", "a.mkv", "a.AVI", "mp4").forEach { assertFalse(player.playsItself(it), it) }
    }

    @Test
    fun theFirstPictureTheSizeAndTheLengthAreRead() = runBlocking {
        val poster = assertNotNull(player.posterOf(video.path, 640))
        assertEquals(64 to 36, poster.width to poster.height)
        assertTrue(poster.durationMillis in 900..1_100, "${poster.durationMillis} ms")
        val picture = assertNotNull(poster.picture).toPixelMap()
        assertEquals(64 to 36, picture.width to picture.height, "never wider than the video")
        assertTrue(isBlue(picture[32, 18].toArgb()), "the first picture is blue: ${Integer.toHexString(picture[32, 18].toArgb())} ${Integer.toHexString(picture[2, 2].toArgb())}")
    }

    // A phone films upright by recording its pictures lying down and a quarter turn to apply,
    // which JavaFX ignores: colour bars, black on their left and white on their right, turned
    // clockwise stand black at the top and white at the bottom
    @Test
    fun aPortraitVideoOfAPhoneStandsUp() = runBlocking {
        val portrait = copied("portrait.mp4")
        assertEquals(90, mp4QuarterTurnOf(portrait))
        assertEquals(0, mp4QuarterTurnOf(video))
        val poster = assertNotNull(player.posterOf(portrait.path, 640))
        assertEquals(36 to 64, poster.width to poster.height)
        val picture = assertNotNull(poster.picture).toPixelMap()
        assertEquals(36 to 64, picture.width to picture.height)
        assertTrue(picture[18, 2].toArgb().let { (it and 0xFF) < 60 && (it shr 16 and 0xFF) < 60 }, "black at the top")
        assertTrue(picture[18, 62].toArgb().let { (it and 0xFF) > 190 && (it shr 16 and 0xFF) > 190 }, "white at the bottom")
    }

    // A track of sound asks for no turn, even when it comes before the pictures' track
    @Test
    fun theTurnIsTheOneOfThePicturesTrack() {
        fun box(type: String, body: ByteArray): ByteArray =
            java.nio.ByteBuffer.allocate(8 + body.size).putInt(8 + body.size).put(type.toByteArray()).put(body).array()
        fun tkhd(a: Int, b: Int, width: Int): ByteArray = java.nio.ByteBuffer.allocate(4 + 20 + 16 + 36 + 8).apply {
            position(4 + 20 + 16)
            putInt(a).putInt(b)
            position(4 + 20 + 16 + 36)
            putInt(width).putInt(width)
        }.array()
        val sound = box("trak", box("tkhd", tkhd(0x10000, 0, 0)))
        val pictures = box("trak", box("tkhd", tkhd(0, 0x10000, 1280 shl 16)))
        val file = File(folder, "sound-first.mp4").apply { writeBytes(box("ftyp", "isom".toByteArray()) + box("moov", sound + pictures)) }
        assertEquals(90, mp4QuarterTurnOf(file))
    }

    // A file of sound only has no first picture, and says so at once: it never waits for one
    @Test
    fun anMp4OfSoundOnlyHasNoFirstPicture() = runBlocking {
        val started = System.nanoTime()
        assertEquals(null, player.posterOf(copied("sound-only.mp4").path, 640))
        assertTrue(System.nanoTime() - started < 5_000_000_000L, "at once")
    }

    // On Windows the system's decoder now and then refuses a file it reads a moment later: the
    // opening is tried three times, 150 ms apart, before the video is said unreadable
    @Test
    fun anOpeningRefusedIsTriedAgainAfterAShortWait() = runBlocking {
        class Refused : Exception("ERROR_MEDIA_INVALID")
        assertEquals(3 to 150L, OPEN_TRIES to OPEN_RETRY_MILLIS)

        val tries = mutableListOf<Long>()
        val opened = openedInTries(isRefusal = { it is Refused }) {
            tries += System.nanoTime()
            if (tries.size < 3) throw Refused()
            "opened"
        }
        assertEquals("opened", opened)
        assertEquals(3, tries.size, "the third try opens it")
        tries.zipWithNext().forEach { (one, next) -> assertTrue(next - one >= 140_000_000L, "a wait of 150 ms between two tries, here ${(next - one) / 1_000_000} ms") }

        // Refused three times, it cannot be read: the last refusal is what is said, and no fourth try
        var count = 0
        val failure = runCatching { openedInTries(isRefusal = { it is Refused }) { count++; throw Refused() } }.exceptionOrNull()
        assertTrue(failure is Refused, "$failure")
        assertEquals(3, count)

        // What is no refusal of the player, as an opening that timed out, is not tried again
        count = 0
        assertTrue(runCatching { openedInTries(isRefusal = { it is Refused }) { count++; error("The video did not open") } }.isFailure)
        assertEquals(1, count)

        // A file that opens at once is opened once
        count = 0
        openedInTries(isRefusal = { it is Refused }) { count++ }
        assertEquals(1, count)
    }

    // The real player, refused by JavaFX (here a file that is not there: the Mac's decoder refuses
    // nothing it can open): three tries, then the player's own refusal is said, and nothing is held
    @Test
    fun aVideoThePlayerRefusesIsTriedThreeTimesAndHeldByNoPlayer() = runBlocking {
        val before = heldVideoCount
        val missing = File(folder, "missing.mp4")
        val started = System.nanoTime()
        val failure = runCatching { player.load(missing.path) }.exceptionOrNull()
        assertTrue(failure is javafx.scene.media.MediaException, "the player's own refusal is what is said: $failure")
        assertTrue(System.nanoTime() - started >= 280_000_000L, "two waits of 150 ms, for three tries")
        assertEquals(before, heldVideoCount, "no player of a refused try is left with the file")
    }

    // A player lets its file go, and that is waited for, before the file is deleted: Windows
    // deletes no file a player holds
    @Test
    fun aPlayerHasLetItsFileGoBeforeItIsDeleted() = runBlocking {
        val before = heldVideoCount
        val first = player.load(video.path)
        val other = File(folder, "other.mp4").apply { writeBytes(video.readBytes()) }
        val second = player.load(other.path)
        assertEquals(before + 2, heldVideoCount)

        // Only the players of the file named
        letGoOfVideos(video.path)
        assertEquals(before + 1, heldVideoCount, "the first video's player is disposed of, the other's is not")
        first.play()
        assertFalse(first.isPlaying && first.positionMillis > 0, "a video let go plays no more")
        assertTrue(video.delete())

        // A folder path releases every player held inside that folder
        val nested = File(folder, "open/container").apply { mkdirs() }
        val nestedVideo = File(nested, "clip.mp4").apply { writeBytes(other.readBytes()) }
        player.load(nestedVideo.path)
        assertEquals(before + 2, heldVideoCount)
        letGoOfVideos(nested.parentFile.path)
        assertEquals(before + 1, heldVideoCount, "the folder path disposed of the nested player")
        assertTrue(nestedVideo.delete())

        // release() alone does not wait; whoever deletes next does
        second.release()
        letGoOfVideos()
        assertEquals(before, heldVideoCount, "every player is disposed of")

        // The first picture's player is let go before the picture is handed back
        assertNotNull(player.posterOf(other.path, 64))
        assertEquals(before, heldVideoCount, "the poster's player holds nothing once the poster is given")
        assertTrue(other.delete())
    }

    private fun copied(name: String) = File(folder, name).apply {
        writeBytes(checkNotNull(JavaFxVideoPlayerTest::class.java.getResourceAsStream("/videos/$name")).readBytes())
    }

    // Playing in a pane scrolled by 100 pixels under a band 50 high: the picture moves with the
    // pane, and nothing of it shows over the band
    @Test
    fun aVideoPlaysInsideThePaneScrollsAndIsClippedWithIt() = runBlocking {
        val playing = player.load(video.path)
        try {
            TestScene {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    Box(Modifier.offset(y = 50.dp).fillMaxSize().clipToBounds()) {
                        Column(Modifier.offset(y = (-100).dp).fillMaxWidth()) {
                            Spacer(Modifier.height(130.dp))
                            playing.Picture(Modifier.size(320.dp, 180.dp))
                        }
                    }
                }
            }.use { scene ->
                playing.play()
                var frame = ImageIO.read(ByteArrayInputStream(scene.png()))
                withTimeoutOrNull(10_000) {
                    while (!isBlue(frame.getRGB(160, 150))) {
                        delay(50)
                        frame = ImageIO.read(ByteArrayInputStream(scene.png()))
                    }
                }
                assertTrue(playing.isPlaying)
                // 130 down the pane, 100 scrolled away, 50 under the band: from 80 to 260
                assertTrue(isBlue(frame.getRGB(160, 150)), "the video plays in the pane")
                assertTrue(isBlue(frame.getRGB(10, 82)) && isBlue(frame.getRGB(310, 255)), "at its place")
                assertFalse(isBlue(frame.getRGB(160, 76)) || isBlue(frame.getRGB(160, 264)), "and only there")
                withTimeoutOrNull(3_000) { while (playing.positionMillis == 0L) delay(20) }
                assertTrue(playing.positionMillis > 0, "it moves on")
                playing.pause()
                assertFalse(playing.isPlaying)
            }
        } finally {
            playing.release()
        }
    }

    @Test
    fun seekVolumeAndMuteWorkOnRealJavaFxVideo() = runBlocking {
        val playing = player.load(video.path)
        try {
            assertEquals(64 to 36, playing.width to playing.height)
            playing.setVolume(0.4f)
            playing.setMuted(true)
            playing.seekTo(500L)
            assertEquals(500L, playing.positionMillis)
            playing.play()
            withTimeoutOrNull(3_000) { while (!playing.isPlaying) delay(20) }
            assertTrue(playing.isPlaying)
            playing.setMuted(false)
            playing.pause()
            assertFalse(playing.isPlaying)
        } finally {
            playing.release()
        }
    }

    @Test
    fun portraitVideoRenderedInWideBoxPreservesItsRatioWithoutDeforming() = runBlocking {
        val portrait = copied("portrait.mp4")
        val playing = player.load(portrait.path)
        try {
            assertEquals(36 to 64, playing.width to playing.height)
            TestScene(400, 220) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    playing.Picture(Modifier.size(320.dp, 180.dp))
                }
            }.use { scene ->
                playing.play()
                var frame = ImageIO.read(ByteArrayInputStream(scene.png()))
                withTimeoutOrNull(10_000) {
                    while (!isDark(frame.getRGB(160, 10))) {
                        delay(50)
                        frame = ImageIO.read(ByteArrayInputStream(scene.png()))
                    }
                }
                // Portrait 36x64 fitted into 320x180 has width = 180 * 36 / 64 = ~101 px, centered at x=160 -> [109..211]
                // Left/right margins inside the 320px box must remain white (no stretching)
                assertTrue(isDark(frame.getRGB(160, 10)), "top center is black bar of portrait video")
                assertTrue(isWhite(frame.getRGB(20, 90)), "left of fitted portrait video stays white, not stretched")
                assertTrue(isWhite(frame.getRGB(300, 90)), "right of fitted portrait video stays white, not stretched")
            }
        } finally {
            playing.release()
        }
    }

    @Test
    fun posterOfStreamAndLoadStreamReadFromRandomAccessSourceAndCloseItOnRelease() = runBlocking {
        val bytes = video.readBytes()
        var posterClosed = false
        val posterSource = object : com.melanoxy.noteelus.core.crypto.RandomAccessByteSource {
            override val size: Long = bytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= size) return -1
                val n = minOf(length.toLong(), size - position).toInt()
                bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + n)
                return n
            }
            override fun close() { posterClosed = true }
        }
        val poster = assertNotNull(player.posterOfStream("v.mp4", posterSource, 640))
        assertEquals(64 to 36, poster.width to poster.height)
        assertTrue(isBlue(assertNotNull(poster.picture).toPixelMap()[32, 18].toArgb()))
        withTimeoutOrNull(3_000) { while (!posterClosed) delay(20) }
        assertTrue(posterClosed, "posterOfStream must close its RandomAccessByteSource")

        var playClosed = false
        val playSource = object : com.melanoxy.noteelus.core.crypto.RandomAccessByteSource {
            override val size: Long = bytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= size) return -1
                val n = minOf(length.toLong(), size - position).toInt()
                bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + n)
                return n
            }
            override fun close() { playClosed = true }
        }
        val streamVideo = player.loadStream("v.mp4", playSource, sourcePath = video.path)
        assertEquals(64 to 36, streamVideo.width to streamVideo.height)
        assertFalse(playClosed, "source remains open while video is loaded")
        streamVideo.release()
        withTimeoutOrNull(3_000) { while (!playClosed) delay(20) }
        assertTrue(playClosed, "release() must close the stream source asynchronously")
    }

    private fun isDark(argb: Int) = (argb shr 16 and 0xFF) < 60 && (argb shr 8 and 0xFF) < 60 && (argb and 0xFF) < 60
    private fun isWhite(argb: Int) = (argb shr 16 and 0xFF) > 220 && (argb shr 8 and 0xFF) > 220 && (argb and 0xFF) > 220

    private fun isBlue(argb: Int): Boolean {
        val red = argb shr 16 and 0xFF
        val green = argb shr 8 and 0xFF
        val blue = argb and 0xFF
        // The video is 0x3366CC, give or take what its compression changed
        return abs(red - 0x33) < 40 && abs(green - 0x66) < 40 && abs(blue - 0xCC) < 40
    }
}
