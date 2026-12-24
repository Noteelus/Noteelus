package com.melanoxy.noteelus.feature.capture.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.feature.capture.ui.CaptureOverlayPurpose
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import org.jetbrains.skia.Bitmap as SkiaBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.Surface
import java.awt.Rectangle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-resolution frozen capture of a single display taken right before the region
 * selector overlay opens, preserving transient UI such as hover tooltips and popovers.
 */
class FrozenScreenSnapshot(
    val bounds: Rectangle,
    internal val bitmap: SkiaBitmap,
    val imageBitmap: ImageBitmap,
) {
    val pixelWidth: Int get() = bitmap.width
    val pixelHeight: Int get() = bitmap.height
}

data class SelectorScreenEntry(
    val bounds: Rectangle,
    val frozen: FrozenScreenSnapshot? = null,
)

internal fun shouldFreezeScreenFor(
    purpose: CaptureOverlayPurpose,
    isMacOs: Boolean,
    hasScreenPermission: Boolean,
): Boolean {
    val staticPurpose = purpose == CaptureOverlayPurpose.SCREENSHOT ||
        purpose == CaptureOverlayPurpose.OCR ||
        purpose == CaptureOverlayPurpose.WEBCLIP_EASEL
    if (!staticPurpose) return false
    return !isMacOs || hasScreenPermission
}

internal fun bgraFrameToFrozenSnapshot(
    bounds: Rectangle,
    frame: BgraFrame,
): FrozenScreenSnapshot? {
    val w = frame.width
    val h = frame.height
    if (w <= 0 || h <= 0) return null
    val expectedBytes = w.toLong() * h.toLong() * 4L
    if (frame.bgra.size.toLong() < expectedBytes) return null
    val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    val bitmap = SkiaBitmap()
    if (!bitmap.allocPixels(info)) return null
    if (!bitmap.installPixels(info, frame.bgra, w * 4)) return null
    bitmap.setImmutable()
    return FrozenScreenSnapshot(
        bounds = Rectangle(bounds),
        bitmap = bitmap,
        imageBitmap = bitmap.asComposeImageBitmap(),
    )
}

/**
 * Captures every display in full resolution, prioritizing the display currently under
 * the pointer first so active hover states are frozen with minimum latency.
 */
internal fun captureFrozenScreens(
    platform: DesktopCapturePlatform,
    screens: List<Rectangle>,
    activeScreenIndex: Int,
): Map<Int, FrozenScreenSnapshot> {
    if (screens.isEmpty()) return emptyMap()
    val captureOrder = buildList(screens.size) {
        if (activeScreenIndex in screens.indices) add(activeScreenIndex)
        for (idx in screens.indices) {
            if (idx != activeScreenIndex) add(idx)
        }
    }
    val result = LinkedHashMap<Int, FrozenScreenSnapshot>(screens.size)
    for (idx in captureOrder) {
        val bounds = screens[idx]
        if (bounds.width <= 0 || bounds.height <= 0) continue
        val frame = runCatching {
            platform.captureRectBestBgra(
                bounds.x.toDouble(),
                bounds.y.toDouble(),
                bounds.width.toDouble(),
                bounds.height.toDouble(),
            )
        }.getOrNull() ?: continue
        bgraFrameToFrozenSnapshot(bounds, frame)?.let { snap ->
            result[idx] = snap
        }
    }
    return result
}

internal fun findFrozenSnapshotForSelection(
    screens: List<SelectorScreenEntry>,
    selection: RegionSelectionResult,
): FrozenScreenSnapshot? {
    screens.firstOrNull { it.frozen != null && it.bounds == selection.displayBounds }?.frozen?.let {
        return it
    }
    val cx = selection.x + selection.width * 0.5
    val cy = selection.y + selection.height * 0.5
    screens.firstOrNull { entry ->
        val b = entry.bounds
        entry.frozen != null &&
            cx >= b.x && cx <= b.x + b.width &&
            cy >= b.y && cy <= b.y + b.height
    }?.frozen?.let { return it }

    var bestSnap: FrozenScreenSnapshot? = null
    var bestArea = 0.0
    val selRight = selection.x + selection.width
    val selBottom = selection.y + selection.height
    for (entry in screens) {
        val snap = entry.frozen ?: continue
        val b = entry.bounds
        val ix = min(selRight, (b.x + b.width).toDouble()) - max(selection.x, b.x.toDouble())
        val iy = min(selBottom, (b.y + b.height).toDouble()) - max(selection.y, b.y.toDouble())
        if (ix > 0.0 && iy > 0.0) {
            val area = ix * iy
            if (area > bestArea) {
                bestArea = area
                bestSnap = snap
            }
        }
    }
    return bestSnap
}

internal fun computeFrozenCropPixelRect(
    bounds: Rectangle,
    imageWidthPx: Int,
    imageHeightPx: Int,
    selX: Double,
    selY: Double,
    selW: Double,
    selH: Double,
): IntArray {
    if (imageWidthPx <= 0 || imageHeightPx <= 0) return intArrayOf(0, 0, 0, 0)
    val bw = bounds.width.coerceAtLeast(1).toDouble()
    val bh = bounds.height.coerceAtLeast(1).toDouble()
    val scaleX = imageWidthPx.toDouble() / bw
    val scaleY = imageHeightPx.toDouble() / bh
    val left = ((selX - bounds.x) * scaleX).roundToInt().coerceIn(0, imageWidthPx - 1)
    val top = ((selY - bounds.y) * scaleY).roundToInt().coerceIn(0, imageHeightPx - 1)
    val right = ((selX + selW - bounds.x) * scaleX).roundToInt().coerceIn(left + 1, imageWidthPx)
    val bottom = ((selY + selH - bounds.y) * scaleY).roundToInt().coerceIn(top + 1, imageHeightPx)
    return intArrayOf(left, top, right - left, bottom - top)
}

internal fun computeFrozenBackdropSourceRect(
    screenBounds: Rectangle,
    imageWidthPx: Int,
    imageHeightPx: Int,
    windowOriginX: Double,
    windowOriginY: Double,
    windowLogicalWidth: Double,
    windowLogicalHeight: Double,
): Pair<IntOffset, IntSize> {
    if (imageWidthPx <= 0 || imageHeightPx <= 0) {
        return IntOffset.Zero to IntSize(1, 1)
    }
    val rect = computeFrozenCropPixelRect(
        bounds = screenBounds,
        imageWidthPx = imageWidthPx,
        imageHeightPx = imageHeightPx,
        selX = windowOriginX,
        selY = windowOriginY,
        selW = windowLogicalWidth.coerceAtLeast(1.0),
        selH = windowLogicalHeight.coerceAtLeast(1.0),
    )
    return IntOffset(rect[0], rect[1]) to IntSize(rect[2].coerceAtLeast(1), rect[3].coerceAtLeast(1))
}

internal fun cropFrozenSnapshotToPng(
    snapshot: FrozenScreenSnapshot,
    selection: RegionSelectionResult,
): ByteArray? = runCatching {
    val crop = computeFrozenCropPixelRect(
        bounds = snapshot.bounds,
        imageWidthPx = snapshot.pixelWidth,
        imageHeightPx = snapshot.pixelHeight,
        selX = selection.x,
        selY = selection.y,
        selW = selection.width,
        selH = selection.height,
    )
    val px = crop[0]
    val py = crop[1]
    val pw = crop[2]
    val ph = crop[3]
    if (pw <= 0 || ph <= 0) return@runCatching null

    SkiaImage.makeFromBitmap(snapshot.bitmap).use { srcImage ->
        Surface.makeRasterN32Premul(pw, ph).use { surface ->
            surface.canvas.drawImageRect(
                image = srcImage,
                src = SkiaRect.makeXYWH(px.toFloat(), py.toFloat(), pw.toFloat(), ph.toFloat()),
                dst = SkiaRect.makeXYWH(0f, 0f, pw.toFloat(), ph.toFloat()),
            )
            surface.makeImageSnapshot().use { croppedImage ->
                croppedImage.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes }
            }
        }
    }
}.getOrNull()
