package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteePictureCrop
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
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
            val chargement = File("src/commonMain/composeResources/files/demo/chargement.mp4")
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

            val portrait = File("src/desktopTest/resources/videos/portrait.mp4")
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
}
