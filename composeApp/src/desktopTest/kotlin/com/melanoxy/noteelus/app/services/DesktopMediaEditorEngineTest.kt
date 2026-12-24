package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine
import com.melanoxy.noteelus.core.platform.ImageEditSpec
import com.melanoxy.noteelus.core.platform.MacAvVideoPlayer
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopMediaEditorEngineTest {

    private val engine = DesktopMediaEditorEngine()

    /**
     * 40x20 PNG with 4 distinct solid quadrants:
     * Top-Left = Red, Top-Right = Green, Bottom-Left = Blue, Bottom-Right = Yellow.
     */
    private fun makeFourQuadrantPng(): ByteArray {
        val surface = Surface.makeRasterN32Premul(40, 20)
        val c = surface.canvas
        c.drawRect(Rect.makeXYWH(0f, 0f, 20f, 10f), Paint().apply { color = 0xFFFF0000.toInt() })
        c.drawRect(Rect.makeXYWH(20f, 0f, 20f, 10f), Paint().apply { color = 0xFF00FF00.toInt() })
        c.drawRect(Rect.makeXYWH(0f, 10f, 20f, 10f), Paint().apply { color = 0xFF0000FF.toInt() })
        c.drawRect(Rect.makeXYWH(20f, 10f, 20f, 10f), Paint().apply { color = 0xFFFFFF00.toInt() })
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    private fun pixelColor(pngBytes: ByteArray, x: Int, y: Int): Int {
        val img = Image.makeFromEncoded(pngBytes)
        val bmp = Bitmap()
        bmp.allocPixels(ImageInfo.makeN32(img.width, img.height, ColorAlphaType.PREMUL))
        assertTrue(img.readPixels(bmp, 0, 0))
        return bmp.getColor(x, y)
    }

    @Test
    fun identityPassesOriginalBytesThroughWithoutReencoding() = runBlocking {
        val png = makeFourQuadrantPng()
        val result = engine.applyImageEdit(png, "quad.png", ImageEditSpec())
        assertContentEquals(png, result.bytes)
        assertEquals("quad.png", result.fileName)
        assertEquals(40, result.width)
        assertEquals(20, result.height)
    }

    @Test
    fun rotationFlipAndCropProduceExactPixelsAndMatchCanonicalOrder() = runBlocking {
        val png = makeFourQuadrantPng()

        // 1. Rotate 90 CW: 40x20 -> 20x40.
        //    Old Bottom-Left (Blue) moves to Top-Left; Old Top-Left (Red) moves to Top-Right.
        val rot90 = engine.applyImageEdit(png, "quad.png", ImageEditSpec().rotatedClockwise())
        assertEquals(20, rot90.width)
        assertEquals(40, rot90.height)
        assertEquals(0xFF0000FF.toInt(), pixelColor(rot90.bytes, 4, 4)) // Top-Left = Blue
        assertEquals(0xFFFF0000.toInt(), pixelColor(rot90.bytes, 15, 4)) // Top-Right = Red

        // 2. Flip horizontally then rotate 90 CW:
        //    Flip H swaps Red<->Green and Blue<->Yellow (Top-Left=Green, Bottom-Left=Yellow).
        //    Then Rotate 90 CW puts Bottom-Left (Yellow) at Top-Left!
        val flipThenRot = engine.applyImageEdit(
            png,
            "quad.png",
            ImageEditSpec().flippedHorizontally().rotatedClockwise(),
        )
        assertEquals(20, flipThenRot.width)
        assertEquals(40, flipThenRot.height)
        assertEquals(0xFFFFFF00.toInt(), pixelColor(flipThenRot.bytes, 4, 4)) // Top-Left = Yellow
        assertEquals(0xFF00FF00.toInt(), pixelColor(flipThenRot.bytes, 15, 4)) // Top-Right = Green

        // 3. Crop Top-Right quadrant (Green): left=0.5, top=0, width=0.5, height=0.5 -> 20x10 all Green
        val cropped = engine.applyImageEdit(
            png,
            "quad.png",
            ImageEditSpec(crop = NoteePictureCrop(0.5f, 0f, 0.5f, 0.5f)),
        )
        assertEquals(20, cropped.width)
        assertEquals(10, cropped.height)
        assertEquals(0xFF00FF00.toInt(), pixelColor(cropped.bytes, 10, 5))

        // 4. GIF edit converts extension to PNG
        val gifEdited = engine.applyImageEdit(png, "anim.gif", ImageEditSpec().rotatedClockwise())
        assertEquals("anim.png", gifEdited.fileName)
        assertEquals("png", gifEdited.extension)
    }

    @Test
    fun macOsExportsMultiSegmentVideoAndPreservesPortraitOrientation() = runBlocking {
        if (PlatformUtil.current != Platform.MacOS || !MacAvVideoPlayer.isAvailable) return@runBlocking
        val tempDir = createTempDirectory("media-editor-video-test").toFile()
        try {
            val chargement = RepoPaths.composeResource("files/demo/chargement.mp4")
            assertTrue(chargement.exists(), "demo/chargement.mp4 must exist")
            val outCut = File(tempDir, "cut.mp4")
            val res = engine.exportVideoSegments(
                sourcePath = chargement.absolutePath,
                keptRanges = listOf(0L..900L, 1_800L..2_800L),
                outputPath = outCut.absolutePath,
            )
            assertTrue(res.isSuccess, "Mac export failed: ${res.exceptionOrNull()}")
            assertTrue(outCut.exists() && outCut.length() > 1000L)

            val player = MacAvVideoPlayer()
            val poster = player.posterOf(outCut.absolutePath, 640, 0L)
            assertNotNull(poster)
            assertTrue(poster.durationMillis in 1600L..2200L, "Expected ~1900ms, got ${poster.durationMillis}")

            val portrait = RepoPaths.inModule("src/desktopTest/resources/videos/portrait.mp4")
            assertTrue(portrait.exists(), "portrait.mp4 must exist")
            val origPoster = player.posterOf(portrait.absolutePath, 640, 0L)
            assertNotNull(origPoster)
            assertTrue(origPoster.height > origPoster.width, "Source must be portrait")

            val outPortrait = File(tempDir, "portrait-cut.mp4")
            val halfDur = (origPoster.durationMillis / 2L).coerceAtLeast(300L)
            val portraitRes = engine.exportVideoSegments(
                sourcePath = portrait.absolutePath,
                keptRanges = listOf(0L..halfDur),
                outputPath = outPortrait.absolutePath,
            )
            assertTrue(portraitRes.isSuccess, "Portrait export failed: ${portraitRes.exceptionOrNull()}")
            val cutPortraitPoster = player.posterOf(outPortrait.absolutePath, 640, 0L)
            assertNotNull(cutPortraitPoster)
            assertTrue(
                cutPortraitPoster.height > cutPortraitPoster.width,
                "Exported video must stay portrait (${cutPortraitPoster.width}x${cutPortraitPoster.height})"
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun mkvVideoProbingThumbnailsAndMultiSegmentExportWork() = runBlocking {
        if (!engine.supportsVideoExportFor("sample.mkv")) return@runBlocking
        val ffmpegExe = sequenceOf(
            System.getenv("NOTEELUS_FFMPEG"),
            "/opt/homebrew/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/usr/bin/ffmpeg",
        ).filterNotNull().firstOrNull { File(it).canExecute() } ?: "ffmpeg"

        val tempDir = createTempDirectory("media-editor-mkv-test").toFile()
        try {
            val srtFile = File(tempDir, "subs.srt").apply {
                writeText("1\n00:00:00,200 --> 00:00:03,500\nSample subtitle\n")
            }
            val mkvFile = File(tempDir, "sample.mkv")
            val gen = ProcessBuilder(
                ffmpegExe, "-y", "-v", "error",
                "-f", "lavfi", "-i", "testsrc=duration=4.0:size=320x240:rate=24",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=4.0",
                "-f", "lavfi", "-i", "sine=frequency=880:duration=4.0",
                "-i", srtFile.absolutePath,
                "-map", "0:v", "-map", "1:a", "-map", "2:a", "-map", "3:s",
                "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-ac", "2", "-c:s", "srt",
                "-metadata:s:a:0", "language=eng", "-metadata:s:a:0", "title=Stereo AAC 2.0", "-disposition:a:0", "default",
                "-metadata:s:a:1", "language=fra", "-metadata:s:a:1", "title=Commentaire", "-disposition:a:1", "0",
                mkvFile.absolutePath,
            ).redirectErrorStream(true).start()
            val genOut = gen.inputStream.bufferedReader().readText()
            assertEquals(0, gen.waitFor(), "Failed to generate test MKV: $genOut")

            val tracks = engine.probeVideoAudioTracks(mkvFile.absolutePath)
            assertEquals(2, tracks.size, "Should detect both MKV audio tracks: $tracks")
            assertEquals("eng", tracks[0].language)
            assertEquals("Stereo AAC 2.0", tracks[0].title)
            assertEquals("aac", tracks[0].codec)
            assertEquals(2, tracks[0].channels)
            assertTrue(tracks[0].isDefault)
            assertEquals("fra", tracks[1].language)
            assertEquals("Commentaire", tracks[1].title)

            val poster = engine.probeVideoPoster(mkvFile.absolutePath, maxWidth = 320, atMillis = 0L)
            assertNotNull(poster, "MKV poster should probe via ffprobe/ffmpeg")
            assertNotNull(poster.picture, "MKV poster bitmap should decode")
            assertEquals(320, poster.width)
            assertEquals(240, poster.height)
            assertTrue(poster.durationMillis in 3700L..4300L, "Expected ~4000ms, got ${poster.durationMillis}")

            val scrubbedFrame = engine.extractVideoFrame(mkvFile.absolutePath, maxWidth = 320, atMillis = 2_000L)
            assertNotNull(scrubbedFrame, "Scrubbed MKV frame at 2000ms should decode")

            val thumbs = engine.extractVideoThumbnails(mkvFile.absolutePath, listOf(200L, 1_800L, 3_200L), maxWidth = 120)
            assertEquals(3, thumbs.size)
            assertTrue(thumbs.all { it != null }, "All 3 MKV filmstrip thumbnails should decode")

            val outMp4 = File(tempDir, "cut-from-mkv.mp4")
            val progressEvents = mutableListOf<Float>()
            val exportRes = engine.exportVideoSegments(
                sourcePath = mkvFile.absolutePath,
                keptRanges = listOf(0L..1_000L, 2_500L..3_800L),
                outputPath = outMp4.absolutePath,
                selectedAudioTrackIndex = 1,
                onProgress = { progressEvents += it },
            )
            assertTrue(exportRes.isSuccess, "MKV export failed: ${exportRes.exceptionOrNull()}")
            assertTrue(outMp4.exists() && outMp4.length() > 1000L)
            assertTrue(progressEvents.lastOrNull() == 1f, "Expected final progress 1.0f, got $progressEvents")

            val outTracks = engine.probeVideoAudioTracks(outMp4.absolutePath)
            assertEquals(1, outTracks.size, "Exported MP4 must keep only selected audio track: $outTracks")

            val outPoster = engine.probeVideoPoster(outMp4.absolutePath, maxWidth = 320, atMillis = 0L)
            assertNotNull(outPoster)
            assertTrue(outPoster.durationMillis in 2100L..2500L, "Expected ~2300ms exported, got ${outPoster.durationMillis}")

            // Repeated cut on already-exported MP4 preserves passthrough cleanly + mute (-1) strips audio
            val secondCut = File(tempDir, "cut-second-pass.mp4")
            val secondRes = engine.exportVideoSegments(
                sourcePath = outMp4.absolutePath,
                keptRanges = listOf(200L..1_500L),
                outputPath = secondCut.absolutePath,
                selectedAudioTrackIndex = -1,
            )
            assertTrue(secondRes.isSuccess, "Second-pass cut failed: ${secondRes.exceptionOrNull()}")
            assertEquals(0, engine.probeVideoAudioTracks(secondCut.absolutePath).size, "Mute export should have 0 audio tracks")
            val secondPoster = engine.probeVideoPoster(secondCut.absolutePath, maxWidth = 320, atMillis = 0L)
            assertNotNull(secondPoster)
            assertTrue(secondPoster.durationMillis in 1100L..1500L, "Expected ~1300ms on second cut, got ${secondPoster.durationMillis}")

            val previewMp4 = File(tempDir, "preview-clip.mp4")
            val previewRes = engine.exportVideoPreview(
                sourcePath = mkvFile.absolutePath,
                keptRanges = listOf(0L..1_000L, 2_500L..3_800L),
                outputPath = previewMp4.absolutePath,
                selectedAudioTrackIndex = 1,
                maxWidth = 320,
            )
            assertTrue(previewRes.isSuccess, "MKV preview clip failed: ${previewRes.exceptionOrNull()}")
            val previewPoster = engine.probeVideoPoster(previewMp4.absolutePath, maxWidth = 320, atMillis = 0L)
            assertNotNull(previewPoster)
            assertTrue(previewPoster.durationMillis in 2100L..2500L, "Expected ~2300ms preview, got ${previewPoster.durationMillis}")

            if (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) {
                val avPoster = MacAvVideoPlayer().posterOf(outMp4.absolutePath, 320, 0L)
                assertNotNull(avPoster, "Exported MP4 from MKV must play natively in MacAvVideoPlayer")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun longGopMkvCutIsFrameAccurate() = runBlocking {
        if (!engine.supportsVideoExportFor("longgop.mkv")) return@runBlocking
        val ffmpegExe = sequenceOf(
            System.getenv("NOTEELUS_FFMPEG"),
            "/opt/homebrew/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/usr/bin/ffmpeg",
        ).filterNotNull().firstOrNull { File(it).canExecute() } ?: "ffmpeg"
        val tempDir = createTempDirectory("noteelus-longgop-test").toFile()
        try {
            val mkvFile = File(tempDir, "longgop.mkv")
            val gen = ProcessBuilder(
                ffmpegExe, "-y", "-v", "error",
                "-f", "lavfi", "-i", "testsrc=duration=6.0:size=320x240:rate=24",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=6.0",
                "-c:v", "libx264", "-g", "120", "-keyint_min", "120", "-sc_threshold", "0", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-ac", "2",
                mkvFile.absolutePath,
            ).redirectErrorStream(true).start()
            val genOut = gen.inputStream.bufferedReader().readText()
            assertEquals(0, gen.waitFor(), "Failed to generate long-GOP MKV: $genOut")

            val outMp4 = File(tempDir, "accurate-cut.mp4")
            val exportRes = engine.exportVideoSegments(
                sourcePath = mkvFile.absolutePath,
                keptRanges = listOf(1_500L..3_200L, 4_100L..5_300L),
                outputPath = outMp4.absolutePath,
            )
            assertTrue(exportRes.isSuccess, "Long-GOP MKV cut failed: ${exportRes.exceptionOrNull()}")
            val outPoster = engine.probeVideoPoster(outMp4.absolutePath, maxWidth = 320, atMillis = 0L)
            assertNotNull(outPoster)
            assertTrue(
                outPoster.durationMillis in 2_750L..3_050L,
                "Expected frame-accurate ~2900ms exported, got ${outPoster.durationMillis}",
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
