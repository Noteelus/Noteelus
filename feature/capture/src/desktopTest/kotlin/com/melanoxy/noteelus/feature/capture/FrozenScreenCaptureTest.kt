package com.melanoxy.noteelus.feature.capture

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.feature.capture.data.ActiveBrowserTab
import com.melanoxy.noteelus.feature.capture.data.BgraFrame
import com.melanoxy.noteelus.feature.capture.data.CaptureWindowInfo
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.FrontmostAppInfo
import com.melanoxy.noteelus.feature.capture.data.SelectorScreenEntry
import com.melanoxy.noteelus.feature.capture.data.TrayAnchorRect
import com.melanoxy.noteelus.feature.capture.data.TrayEventAction
import com.melanoxy.noteelus.feature.capture.data.bgraFrameToFrozenSnapshot
import com.melanoxy.noteelus.feature.capture.data.captureFrozenScreens
import com.melanoxy.noteelus.feature.capture.data.computeFrozenBackdropSourceRect
import com.melanoxy.noteelus.feature.capture.data.computeFrozenCropPixelRect
import com.melanoxy.noteelus.feature.capture.data.cropFrozenSnapshotToPng
import com.melanoxy.noteelus.feature.capture.data.findFrozenSnapshotForSelection
import com.melanoxy.noteelus.feature.capture.data.shouldFreezeScreenFor
import com.melanoxy.noteelus.feature.capture.ui.CaptureOverlayPurpose
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectorCanvas
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Rectangle
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class FakeFreezeCapturePlatform(
    private val frameProvider: (Rectangle) -> BgraFrame?,
) : DesktopCapturePlatform {
    val capturedRects = mutableListOf<Rectangle>()

    override val isSupported: Boolean = true
    override fun createTray(
        normalIconPath: String,
        recordingIconPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ): Boolean = false
    override fun setTrayRecording(recording: Boolean) = Unit
    override fun getTrayAnchorRect(): TrayAnchorRect? = null
    override fun destroyTray() = Unit
    override fun getClipboardSequenceNumber(): Long = 0L
    override fun isClipboardConcealed(): Boolean = false
    override fun getFrontmostAppInfo(): FrontmostAppInfo? = null
    override fun listWindows(): List<CaptureWindowInfo> = emptyList()
    override fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String) =
        Result.failure<Unit>(UnsupportedOperationException("live capture should not be called"))
    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = null
    override fun captureRectBestBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? {
        val rect = Rectangle(x.toInt(), y.toInt(), w.toInt(), h.toInt())
        capturedRects += rect
        return frameProvider(rect)
    }
    override fun ocrPng(pngPath: String) = Result.success("")
    override fun startVideoRecording(
        outputMp4Path: String,
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Long,
        fps: Int,
        captureMic: Boolean,
        captureSystemAudio: Boolean,
    ) = Result.failure<Long>(UnsupportedOperationException())
    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit
    override fun stopVideoRecording(handle: Long) = Result.failure<Unit>(UnsupportedOperationException())
    override fun getActiveBrowserTab(): ActiveBrowserTab? = null
    override fun captureWebclipSnapshot(
        url: String,
        viewportW: Int,
        viewportH: Int,
        scrollY: Int,
        cropL: Double,
        cropT: Double,
        cropW: Double,
        cropH: Double,
        outPngPath: String,
    ) = Result.failure<String?>(UnsupportedOperationException())
}

private fun makeTestBgraFrame(
    width: Int,
    height: Int,
    pixelAt: (x: Int, y: Int) -> Int, // ARGB 0xAARRGGBB
): BgraFrame {
    val bgra = ByteArray(width * height * 4)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val argb = pixelAt(x, y)
            val o = (y * width + x) * 4
            bgra[o] = (argb and 0xFF).toByte()
            bgra[o + 1] = ((argb ushr 8) and 0xFF).toByte()
            bgra[o + 2] = ((argb ushr 16) and 0xFF).toByte()
            bgra[o + 3] = ((argb ushr 24) and 0xFF).toByte()
        }
    }
    return BgraFrame(width, height, bgra)
}

class FrozenScreenCaptureTest {

    @Test
    fun freezePolicyCoversStaticPurposesAndRespectsMacPermission() {
        assertTrue(shouldFreezeScreenFor(CaptureOverlayPurpose.SCREENSHOT, isMacOs = true, hasScreenPermission = true))
        assertTrue(shouldFreezeScreenFor(CaptureOverlayPurpose.OCR, isMacOs = true, hasScreenPermission = true))
        assertTrue(shouldFreezeScreenFor(CaptureOverlayPurpose.WEBCLIP_EASEL, isMacOs = true, hasScreenPermission = true))

        // Do not freeze blank desktop over macOS permission prompt
        assertFalse(shouldFreezeScreenFor(CaptureOverlayPurpose.SCREENSHOT, isMacOs = true, hasScreenPermission = false))
        assertTrue(shouldFreezeScreenFor(CaptureOverlayPurpose.SCREENSHOT, isMacOs = false, hasScreenPermission = false))

        // Live motion modes must stay live
        assertFalse(shouldFreezeScreenFor(CaptureOverlayPurpose.VIDEO, isMacOs = true, hasScreenPermission = true))
        assertFalse(shouldFreezeScreenFor(CaptureOverlayPurpose.SCROLL_MANUAL, isMacOs = true, hasScreenPermission = true))
    }

    @Test
    fun capturePrioritizesActivePointerDisplayFirstAcrossMonitors() {
        val left = Rectangle(-1920, 0, 1920, 1080)
        val primary = Rectangle(0, 0, 1512, 982)
        val right = Rectangle(1512, 0, 2560, 1440)
        val screens = listOf(left, primary, right)

        val platform = FakeFreezeCapturePlatform { rect ->
            makeTestBgraFrame(width = 16, height = 12) { _, _ -> 0xFF203040.toInt() }
        }

        val captured = captureFrozenScreens(platform, screens, activeScreenIndex = 2)
        assertEquals(3, captured.size)
        // Pointer screen (index 2 = right) must be captured FIRST so its hover state freezes immediately
        assertEquals(listOf(right, left, primary), platform.capturedRects)
        assertEquals(left, captured[0]?.bounds)
        assertEquals(primary, captured[1]?.bounds)
        assertEquals(right, captured[2]?.bounds)
    }

    @Test
    fun retinaCropPreservesExactHoverTooltipPixelsAndChannelOrder() {
        // Logical 100x80 screen captured at 2x Retina (200x160 physical pixels).
        // Simulate a hover tooltip occupying logical rect (25, 20, 30x20) -> physical (50..110, 40..80)
        // painted pure red (0xFFFF0000), background pure blue (0xFF0000FF), and a green accent bar (0xFF00FF00).
        val bounds = Rectangle(0, 0, 100, 80)
        val frame = makeTestBgraFrame(width = 200, height = 160) { px, py ->
            when {
                px in 50 until 110 && py in 40 until 50 -> 0xFF00FF00.toInt() // green tooltip header
                px in 50 until 110 && py in 50 until 80 -> 0xFFFF0000.toInt() // red tooltip body
                else -> 0xFF0000FF.toInt() // blue background
            }
        }
        val snapshot = assertNotNull(bgraFrameToFrozenSnapshot(bounds, frame))
        assertEquals(200, snapshot.pixelWidth)
        assertEquals(160, snapshot.pixelHeight)

        // Select logical region (20, 15, 40x30) -> physical (40, 30, 80x60)
        val selection = RegionSelectionResult(
            x = 20.0,
            y = 15.0,
            width = 40.0,
            height = 30.0,
            windowId = 0L,
            displayBounds = bounds,
        )
        val pngBytes = assertNotNull(cropFrozenSnapshotToPng(snapshot, selection))
        val decoded = SkiaImage.makeFromEncoded(pngBytes)
        assertEquals(80, decoded.width)
        assertEquals(60, decoded.height)

        val pixels = decoded.toComposeImageBitmap().toPixelMap()
        // Corner (2, 2) in crop corresponds to physical (42, 32) -> blue background
        assertColorClose(Color(0f, 0f, 1f, 1f), pixels[2, 2])
        // (15, 14) in crop corresponds to physical (55, 44) -> green tooltip header (verifies no R/B swap!)
        assertColorClose(Color(0f, 1f, 0f, 1f), pixels[15, 14])
        // (15, 30) in crop corresponds to physical (55, 60) -> red tooltip body (verifies R/B channels exact!)
        assertColorClose(Color(1f, 0f, 0f, 1f), pixels[15, 30])

        // Re-cropping the same frozen snapshot (e.g., fullscreen) remains valid after closing transient SkiaImage
        val fullPng = assertNotNull(
            cropFrozenSnapshotToPng(
                snapshot,
                RegionSelectionResult(0.0, 0.0, 100.0, 80.0, displayBounds = bounds),
            )
        )
        val fullDecoded = SkiaImage.makeFromEncoded(fullPng)
        assertEquals(200, fullDecoded.width)
        assertEquals(160, fullDecoded.height)
    }

    @Test
    fun cropAndBackdropMappingHandleNegativeCoordinatesAndMenuBarOffset() {
        // Negative-origin 1.5x HiDPI monitor (-1920, -1080, 1920x1080) -> 2880x1620 pixels
        val negBounds = Rectangle(-1920, -1080, 1920, 1080)
        val crop = computeFrozenCropPixelRect(
            bounds = negBounds,
            imageWidthPx = 2880,
            imageHeightPx = 1620,
            selX = -1820.0,
            selY = -980.0,
            selW = 200.0,
            selH = 100.0,
        )
        assertContentEquals(intArrayOf(150, 150, 300, 150), crop)

        // Overlay temporarily constrained below a 37pt menu bar on a 2x Retina display (1512x982 -> 3024x1964)
        val primaryBounds = Rectangle(0, 0, 1512, 982)
        val (srcOffset, srcSize) = computeFrozenBackdropSourceRect(
            screenBounds = primaryBounds,
            imageWidthPx = 3024,
            imageHeightPx = 1964,
            windowOriginX = 0.0,
            windowOriginY = 37.0,
            windowLogicalWidth = 1512.0,
            windowLogicalHeight = 945.0,
        )
        assertEquals(IntOffset(0, 74), srcOffset)
        assertEquals(IntSize(3024, 1890), srcSize)

        // Exact full-screen match once elevated to NSScreenSaverWindowLevel
        val (fullOffset, fullSize) = computeFrozenBackdropSourceRect(
            screenBounds = primaryBounds,
            imageWidthPx = 3024,
            imageHeightPx = 1964,
            windowOriginX = 0.0,
            windowOriginY = 0.0,
            windowLogicalWidth = 1512.0,
            windowLogicalHeight = 982.0,
        )
        assertEquals(IntOffset.Zero, fullOffset)
        assertEquals(IntSize(3024, 1964), fullSize)
    }

    @Test
    fun findFrozenSnapshotMatchesByDisplayBoundsOrCenterFallback() {
        val leftBounds = Rectangle(-1920, 0, 1920, 1080)
        val rightBounds = Rectangle(0, 0, 1512, 982)
        val leftSnap = assertNotNull(bgraFrameToFrozenSnapshot(leftBounds, makeTestBgraFrame(8, 8) { _, _ -> 0xFF112233.toInt() }))
        val rightSnap = assertNotNull(bgraFrameToFrozenSnapshot(rightBounds, makeTestBgraFrame(8, 8) { _, _ -> 0xFF445566.toInt() }))
        val entries = listOf(
            SelectorScreenEntry(leftBounds, leftSnap),
            SelectorScreenEntry(rightBounds, rightSnap),
        )

        val exact = findFrozenSnapshotForSelection(
            entries,
            RegionSelectionResult(-1500.0, 100.0, 200.0, 150.0, displayBounds = leftBounds),
        )
        assertSame(leftSnap, exact)

        // Even with mismatched displayBounds metadata, center-point lookup picks the right monitor
        val byCenter = findFrozenSnapshotForSelection(
            entries,
            RegionSelectionResult(300.0, 200.0, 100.0, 100.0, displayBounds = Rectangle(9999, 9999, 100, 100)),
        )
        assertSame(rightSnap, byCenter)

        assertNull(findFrozenSnapshotForSelection(emptyList(), RegionSelectionResult(0.0, 0.0, 100.0, 100.0)))
    }

    @Test
    fun selectorCanvasShowsUndimmedFrozenTooltipInsideSelectionAndDimsOutside() {
        val bounds = Rectangle(0, 0, 200, 120)
        // Bright yellow frozen screen (1, 1, 0) so dimming vs un-dimmed cutout is unmistakable
        val frame = makeTestBgraFrame(width = 200, height = 120) { _, _ -> 0xFFFFFF00.toInt() }
        val snapshot = assertNotNull(bgraFrameToFrozenSnapshot(bounds, frame))

        val scene = ImageComposeScene(width = 200, height = 120) {
            RegionSelectorCanvas(
                frozenSnapshot = snapshot,
                screenBounds = bounds,
                windowOriginX = 0.0,
                windowOriginY = 0.0,
                density = 1f,
                activeRectPx = Rect(50f, 30f, 150f, 90f),
                modifier = Modifier.fillMaxSize(),
            )
        }
        try {
            val pixels = scene.render().toComposeImageBitmap().toPixelMap()
            // Inside the selection hole: full brightness yellow (frozen hover stays bright & clear)
            assertColorClose(Color(1f, 1f, 0f, 1f), pixels[100, 60])
            // Outside the selection hole: yellow dimmed by 36% black -> ~0.64 yellow
            val outside = pixels[10, 10]
            assertTrue(outside.red in 0.55f..0.72f, "expected dimmed red ~0.64, got ${outside.red}")
            assertTrue(outside.green in 0.55f..0.72f, "expected dimmed green ~0.64, got ${outside.green}")
            assertTrue(outside.blue < 0.05f, "expected blue ~0, got ${outside.blue}")
            assertTrue(outside.alpha > 0.99f, "expected opaque frozen backdrop, got ${outside.alpha}")
        } finally {
            scene.close()
        }
    }

    private fun assertColorClose(expected: Color, actual: Color, tolerance: Float = 0.03f) {
        assertTrue(
            abs(expected.red - actual.red) <= tolerance &&
                abs(expected.green - actual.green) <= tolerance &&
                abs(expected.blue - actual.blue) <= tolerance &&
                abs(expected.alpha - actual.alpha) <= tolerance,
            "Expected color $expected within $tolerance, got $actual",
        )
    }
}
