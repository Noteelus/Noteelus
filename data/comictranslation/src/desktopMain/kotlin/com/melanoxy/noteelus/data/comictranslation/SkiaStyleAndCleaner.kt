package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OnnxTensor
import com.melanoxy.noteelus.data.localai.InpaintBrushStroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val LAMA_SIZE = 512
private const val FLAT_BUBBLE_VARIANCE_THRESHOLD = 18.0f

data class PixelCrop(
    val width: Int,
    val height: Int,
    val rgba: ByteArray, // RGBA_8888, length = width * height * 4
)

fun cropImageRgba(image: Image, rect: NormRect): PixelCrop {
    val sx = (rect.left * image.width).toInt().coerceIn(0, (image.width - 1).coerceAtLeast(0))
    val sy = (rect.top * image.height).toInt().coerceIn(0, (image.height - 1).coerceAtLeast(0))
    val sw = ((rect.right * image.width).toInt() - sx).coerceAtLeast(1).coerceAtMost(image.width - sx)
    val sh = ((rect.bottom * image.height).toInt() - sy).coerceAtLeast(1).coerceAtMost(image.height - sy)
    val info = ImageInfo(sw, sh, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
    val bmp = Bitmap()
    bmp.allocPixels(info)
    try {
        Canvas(bmp).drawImageRect(
            image = image,
            src = Rect.makeXYWH(sx.toFloat(), sy.toFloat(), sw.toFloat(), sh.toFloat()),
            dst = Rect.makeWH(sw.toFloat(), sh.toFloat()),
            samplingMode = SamplingMode.LINEAR,
            paint = null,
            strict = true,
        )
        val bytes = bmp.readPixels(info, sw * 4, 0, 0) ?: ByteArray(sw * sh * 4)
        return PixelCrop(sw, sh, bytes)
    } finally {
        bmp.close()
    }
}

private fun luminance(r: Int, g: Int, b: Int): Float = 0.299f * r + 0.587f * g + 0.114f * b

private fun argb(a: Int, r: Int, g: Int, b: Int): Long =
    ((a.coerceIn(0, 255).toLong() shl 24) or
        (r.coerceIn(0, 255).toLong() shl 16) or
        (g.coerceIn(0, 255).toLong() shl 8) or
        b.coerceIn(0, 255).toLong())

private fun colorDist(r1: Int, g1: Int, b1: Int, r2: Int, g2: Int, b2: Int): Float {
    val dr = (r1 - r2).toFloat()
    val dg = (g1 - g2).toFloat()
    val db = (b1 - b2).toFloat()
    return sqrt(dr * dr + dg * dg + db * db)
}

private fun saturation(r: Int, g: Int, b: Int): Float {
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    return if (mx == 0) 0f else (mx - mn).toFloat() / mx.toFloat()
}

/**
 * Heuristic detector for large drawn SFX (onomatopoeia) or illustrated display title logos outside
 * speech bubbles: high chromatic saturation, very large logo footprint, or heavily textured art
 * background behind oversized lettering.
 */
fun isLikelyDrawnSfx(crop: PixelCrop, box: NormRect): Boolean {
    // Giant display logos / mastheads (e.g. "EMPOWERED" cover title) must stay untouched.
    if ((box.width > 0.48f && box.height > 0.12f) || box.area > 0.08f) return true
    val w = crop.width
    val h = crop.height
    if (w < 8 || h < 8) return false
    var highSat = 0
    var total = 0
    var lumSum = 0.0
    var lumSq = 0.0
    val step = max(1, min(w, h) / 48)
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val i = (y * w + x) * 4
            val r = crop.rgba[i].toInt() and 0xFF
            val g = crop.rgba[i + 1].toInt() and 0xFF
            val b = crop.rgba[i + 2].toInt() and 0xFF
            val l = luminance(r, g, b)
            lumSum += l
            lumSq += l * l
            if (saturation(r, g, b) > 0.42f && l in 25f..235f) highSat++
            total++
            x += step
        }
        y += step
    }
    if (total == 0) return false
    val mean = lumSum / total
    val std = sqrt((lumSq / total - mean * mean).coerceAtLeast(0.0)).toFloat()
    val satRatio = highSat.toFloat() / total
    val oversized = box.height > 0.085f || (box.width > 0.22f && box.height > 0.055f)
    return (satRatio > 0.24f && box.height > 0.04f) || (oversized && std > 46f)
}

/**
 * Strict heuristic detector for rectangular narration cartouches (caption boxes) vs oval speech
 * bubbles. Prevents white oval speech bubbles on a white page from being misclassified as square
 * caption boxes: requires EITHER a non-white tinted/dark solid fill OR a drawn straight dark
 * rectangular border along all 4 sides.
 */
fun isLikelyCaptionBox(crop: PixelCrop, box: NormRect): Boolean {
    val w = crop.width
    val h = crop.height
    if (w < 20 || h < 14) return false
    val aspect = box.width / box.height.coerceAtLeast(0.001f)
    if (aspect < 0.85f) return false

    // 1. Check whether the 4 corners share a tinted/colored/dark solid background (not plain white).
    val corners = listOf(2 to 2, w - 3 to 2, 2 to h - 3, w - 3 to h - 3)
    var lumSum = 0f
    var satSum = 0f
    val lumVals = FloatArray(4)
    for (idx in corners.indices) {
        val (cx, cy) = corners[idx]
        val i = (cy.coerceIn(0, h - 1) * w + cx.coerceIn(0, w - 1)) * 4
        val r = crop.rgba[i].toInt() and 0xFF
        val g = crop.rgba[i + 1].toInt() and 0xFF
        val b = crop.rgba[i + 2].toInt() and 0xFF
        lumVals[idx] = luminance(r, g, b)
        lumSum += lumVals[idx]
        satSum += saturation(r, g, b)
    }
    val cornerMean = lumSum / 4f
    val cornerSpread = lumVals.max() - lumVals.min()
    val cornerSatMean = satSum / 4f
    val isTintedFill = cornerSpread < 20f && (cornerMean < 225f || cornerSatMean > 0.08f)
    if (isTintedFill) {
        var borderMatch = 0
        var borderTotal = 0
        val step = max(2, w / 24)
        var x = 2
        while (x < w - 2) {
            for (yy in listOf(2, h - 3)) {
                val i = (yy.coerceIn(0, h - 1) * w + x) * 4
                val l = luminance(crop.rgba[i].toInt() and 0xFF, crop.rgba[i + 1].toInt() and 0xFF, crop.rgba[i + 2].toInt() and 0xFF)
                if (abs(l - cornerMean) < 26f) borderMatch++
                borderTotal++
            }
            x += step
        }
        if (borderTotal > 0 && borderMatch.toFloat() / borderTotal > 0.80f) return true
    }

    // 2. Otherwise require a real straight dark rectangular frame along all 4 outer bands.
    val band = max(2, min(w, h) / 28)
    fun hasDarkEdgeHorizontal(yStart: Int, yEnd: Int): Boolean {
        val sx0 = (w * 0.10f).toInt()
        val sx1 = (w * 0.90f).toInt()
        var hit = 0
        var total = 0
        val step = max(1, (sx1 - sx0) / 28)
        var x = sx0
        while (x < sx1) {
            var dark = false
            for (y in yStart.coerceIn(0, h - 1)..yEnd.coerceIn(0, h - 1)) {
                val i = (y * w + x) * 4
                val l = luminance(crop.rgba[i].toInt() and 0xFF, crop.rgba[i + 1].toInt() and 0xFF, crop.rgba[i + 2].toInt() and 0xFF)
                if (l < 90f) { dark = true; break }
            }
            if (dark) hit++
            total++
            x += step
        }
        return total > 0 && hit.toFloat() / total >= 0.78f
    }
    fun hasDarkEdgeVertical(xStart: Int, xEnd: Int): Boolean {
        val sy0 = (h * 0.10f).toInt()
        val sy1 = (h * 0.90f).toInt()
        var hit = 0
        var total = 0
        val step = max(1, (sy1 - sy0) / 24)
        var y = sy0
        while (y < sy1) {
            var dark = false
            for (x in xStart.coerceIn(0, w - 1)..xEnd.coerceIn(0, w - 1)) {
                val i = (y * w + x) * 4
                val l = luminance(crop.rgba[i].toInt() and 0xFF, crop.rgba[i + 1].toInt() and 0xFF, crop.rgba[i + 2].toInt() and 0xFF)
                if (l < 90f) { dark = true; break }
            }
            if (dark) hit++
            total++
            y += step
        }
        return total > 0 && hit.toFloat() / total >= 0.78f
    }
    return hasDarkEdgeHorizontal(0, band) &&
        hasDarkEdgeHorizontal(h - 1 - band, h - 1) &&
        hasDarkEdgeVertical(0, band) &&
        hasDarkEdgeVertical(w - 1 - band, w - 1)
}

/**
 * Pure Skia/Kotlin style extractor: measures background color/variance, ink color, stroke outline,
 * bold weight proxy, and simplified bubble interior polygon directly on original pixels before
 * cleaning.
 */
fun extractRegionStyle(crop: PixelCrop, sourceText: String): RegionStyle {
    val w = crop.width
    val h = crop.height
    if (w < 4 || h < 4) return RegionStyle()

    // 1. Sample interior border ring for median background color & luminance std-dev.
    val bgR = ArrayList<Int>()
    val bgG = ArrayList<Int>()
    val bgB = ArrayList<Int>()
    val bgL = ArrayList<Float>()
    val marginX = max(1, (w * 0.08f).toInt())
    val marginY = max(1, (h * 0.08f).toInt())
    val stepX = max(1, w / 28)
    val stepY = max(1, h / 28)
    for (y in marginY until h - marginY step stepY) {
        for (x in listOf(marginX, w - 1 - marginX)) {
            val i = (y * w + x.coerceIn(0, w - 1)) * 4
            val r = crop.rgba[i].toInt() and 0xFF
            val g = crop.rgba[i + 1].toInt() and 0xFF
            val b = crop.rgba[i + 2].toInt() and 0xFF
            bgR += r; bgG += g; bgB += b; bgL += luminance(r, g, b)
        }
    }
    for (x in marginX until w - marginX step stepX) {
        for (y in listOf(marginY, h - 1 - marginY)) {
            val i = (y.coerceIn(0, h - 1) * w + x) * 4
            val r = crop.rgba[i].toInt() and 0xFF
            val g = crop.rgba[i + 1].toInt() and 0xFF
            val b = crop.rgba[i + 2].toInt() and 0xFF
            bgR += r; bgG += g; bgB += b; bgL += luminance(r, g, b)
        }
    }

    val medR = medianInt(bgR, 255)
    val medG = medianInt(bgG, 255)
    val medB = medianInt(bgB, 255)
    val bgMeanL = if (bgL.isEmpty()) 255f else bgL.average().toFloat()
    // Robust MAD-based spread (1.4826 * median(|l - medL|)) so a few dark bubble-outline pixels
    // in the rectangular corners do not inflate variance on flat white/tinted speech bubbles.
    val bgVariance = if (bgL.isEmpty()) {
        0f
    } else {
        val sortedL = bgL.sorted()
        val medL = sortedL[sortedL.size / 2]
        val deviations = sortedL.map { abs(it - medL) }.sorted()
        deviations[deviations.size / 2] * 1.4826f
    }

    // 2. Sample foreground ink pixels inside central 70% box that strongly contrast with bg.
    val fgR = ArrayList<Int>()
    val fgG = ArrayList<Int>()
    val fgB = ArrayList<Int>()
    var inkCount = 0
    var sampledInterior = 0
    val x0 = (w * 0.15f).toInt()
    val x1 = (w * 0.85f).toInt()
    val y0 = (h * 0.15f).toInt()
    val y1 = (h * 0.85f).toInt()
    for (y in y0 until y1 step max(1, h / 40)) {
        for (x in x0 until x1 step max(1, w / 40)) {
            val i = (y * w + x) * 4
            val r = crop.rgba[i].toInt() and 0xFF
            val g = crop.rgba[i + 1].toInt() and 0xFF
            val b = crop.rgba[i + 2].toInt() and 0xFF
            sampledInterior++
            val dist = colorDist(r, g, b, medR, medG, medB)
            if (dist > 68f) {
                inkCount++
                fgR += r; fgG += g; fgB += b
            }
        }
    }

    val inkRatio = if (sampledInterior == 0) 0f else inkCount.toFloat() / sampledInterior
    val fgMedR = medianInt(fgR, if (bgMeanL > 128f) 18 else 245)
    val fgMedG = medianInt(fgG, if (bgMeanL > 128f) 18 else 245)
    val fgMedB = medianInt(fgB, if (bgMeanL > 128f) 18 else 245)

    // 3. Detect halo/stroke when background is high variance or light text sits on dark art.
    val bgIsDark = bgMeanL < 120f
    val fgIsBright = luminance(fgMedR, fgMedG, fgMedB) > 190f
    val hasStroke = (bgVariance > FLAT_BUBBLE_VARIANCE_THRESHOLD * 1.4f) || (bgIsDark && fgIsBright)
    val strokeArgb = if (luminance(fgMedR, fgMedG, fgMedB) > 140f) 0xFF111111L else 0xFFFFFFFFL

    val letters = sourceText.filter { it.isLetter() }
    val isAllCaps = letters.length >= 2 && letters.count { it.isUpperCase() }.toFloat() / letters.length >= 0.80f
    val isBold = inkRatio > 0.24f || sourceText.contains('!')

    return RegionStyle(
        fgArgb = argb(255, fgMedR, fgMedG, fgMedB),
        bgArgb = argb(255, medR, medG, medB),
        bgVariance = bgVariance,
        hasStroke = hasStroke,
        strokeArgb = strokeArgb,
        strokeWidthNorm = if (hasStroke) 0.06f else 0f,
        isBold = isBold,
        isItalic = false,
        isAllCaps = isAllCaps,
        rotationDeg = 0f,
        alignment = TextAlignMode.CENTER,
    )
}

/**
 * Pure Kotlin pixel-exact interior bubble cleaner (<5 ms).
 * Flood-fills the exterior background starting from all 4 outer edges of the padded bubble crop:
 * everything unreachable behind the dark hand-drawn bubble outline is cleanly erased with the
 * bubble's median background color, while 100% of the outline and surrounding art stays transparent!
 * Falls back to a safe dilated ink mask clipped strictly inside the radial interior contour when a
 * bubble is open or joined to another bubble.
 */
fun buildBubbleInteriorCleanPatch(
    pageImage: Image,
    bubbleBox: NormRect,
    textBox: NormRect,
    style: RegionStyle,
): Pair<NormRect, ByteArray>? {
    val union = NormRect(
        left = min(bubbleBox.left, textBox.left),
        top = min(bubbleBox.top, textBox.top),
        right = max(bubbleBox.right, textBox.right),
        bottom = max(bubbleBox.bottom, textBox.bottom),
    )
    val padX = (union.width * 0.06f).coerceAtLeast(0.008f)
    val padY = (union.height * 0.06f).coerceAtLeast(0.008f)
    val patchRect = union.expandedBy(padX, padY)
    val crop = cropImageRgba(pageImage, patchRect)
    return buildBubbleInteriorCleanPatchFromCrop(crop, patchRect, textBox, style)?.let { patchRect to it }
}

fun computeBubbleInteriorMask(
    crop: PixelCrop,
    patchRect: NormRect,
    textBox: NormRect,
    style: RegionStyle,
): BooleanArray {
    val w = crop.width
    val h = crop.height
    val br = ((style.bgArgb ushr 16) and 0xFFL).toInt()
    val bg = ((style.bgArgb ushr 8) and 0xFFL).toInt()
    val bb = (style.bgArgb and 0xFFL).toInt()
    val n = w * h

    // 1. Mark dark outline/ink barrier pixels (`isBarrier[i]`).
    val isBarrier = BooleanArray(n)
    for (i in 0 until n) {
        val o = i * 4
        val r = crop.rgba[o].toInt() and 0xFF
        val g = crop.rgba[o + 1].toInt() and 0xFF
        val b = crop.rgba[o + 2].toInt() and 0xFF
        if (colorDist(r, g, b, br, bg, bb) > 62f) {
            isBarrier[i] = true
        }
    }

    // 2. Exterior BFS from all 4 outer edges across non-barrier background pixels.
    val outside = BooleanArray(n)
    val queue = IntArray(n)
    var head = 0
    var tail = 0
    fun enqueue(idx: Int) {
        if (!outside[idx] && !isBarrier[idx]) {
            outside[idx] = true
            queue[tail++] = idx
        }
    }
    for (x in 0 until w) {
        enqueue(x)
        enqueue((h - 1) * w + x)
    }
    for (y in 0 until h) {
        enqueue(y * w)
        enqueue(y * w + (w - 1))
    }
    while (head < tail) {
        val cur = queue[head++]
        val cx = cur % w
        val cy = cur / w
        if (cx > 0) enqueue(cur - 1)
        if (cx + 1 < w) enqueue(cur + 1)
        if (cy > 0) enqueue(cur - w)
        if (cy + 1 < h) enqueue(cur + w)
    }

    // 3. Erode inward slightly from the exterior/barrier boundary so drawn outlines stay crisp.
    val margin = max(2, min(w, h) / 48)
    val interior = BooleanArray(n)
    for (y in 0 until h) {
        val y0 = max(0, y - margin)
        val y1 = min(h - 1, y + margin)
        for (x in 0 until w) {
            val idx = y * w + x
            if (outside[idx]) continue
            var nearOutside = false
            val x0 = max(0, x - margin)
            val x1 = min(w - 1, x + margin)
            loop@ for (ny in y0..y1) {
                val row = ny * w
                for (nx in x0..x1) {
                    if (outside[row + nx]) {
                        nearOutside = true
                        break@loop
                    }
                }
            }
            if (!nearOutside) interior[idx] = true
        }
    }

    // 4. Verify BFS produced a closed bubble interior covering the textBox without leaking full crop.
    val tx0 = (((textBox.left - patchRect.left) / patchRect.width.coerceAtLeast(1e-4f)) * w).toInt().coerceIn(0, w - 1)
    val tx1 = (((textBox.right - patchRect.left) / patchRect.width.coerceAtLeast(1e-4f)) * w).toInt().coerceIn(tx0 + 1, w)
    val ty0 = (((textBox.top - patchRect.top) / patchRect.height.coerceAtLeast(1e-4f)) * h).toInt().coerceIn(0, h - 1)
    val ty1 = (((textBox.bottom - patchRect.top) / patchRect.height.coerceAtLeast(1e-4f)) * h).toInt().coerceIn(ty0 + 1, h)
    var textPixels = 0
    var textCovered = 0
    for (y in ty0 until ty1) {
        val row = y * w
        for (x in tx0 until tx1) {
            textPixels++
            if (interior[row + x]) textCovered++
        }
    }
    var totalInterior = 0
    for (v in interior) if (v) totalInterior++
    val coverage = if (textPixels == 0) 0f else textCovered.toFloat() / textPixels
    val totalRatio = totalInterior.toFloat() / n

    return if (coverage >= 0.65f && totalRatio <= 0.92f) {
        interior
    } else {
        // Fallback for open/merged bubbles: erase dilated ink strictly inside textBox shrunk away from walls.
        val shrinkX = max(2, (tx1 - tx0) / 30)
        val shrinkY = max(2, (ty1 - ty0) / 30)
        val sx0 = (tx0 + shrinkX).coerceIn(0, w - 1)
        val sx1 = (tx1 - shrinkX).coerceIn(sx0 + 1, w)
        val sy0 = (ty0 + shrinkY).coerceIn(0, h - 1)
        val sy1 = (ty1 - shrinkY).coerceIn(sy0 + 1, h)
        val dilR = max(4, min(w, h) / 24)
        val fb = BooleanArray(n)
        for (y in sy0 until sy1) {
            for (x in sx0 until sx1) {
                val o = (y * w + x) * 4
                val d = colorDist(
                    crop.rgba[o].toInt() and 0xFF,
                    crop.rgba[o + 1].toInt() and 0xFF,
                    crop.rgba[o + 2].toInt() and 0xFF,
                    br, bg, bb,
                )
                if (d > 52f) {
                    val yMin = max(sy0, y - dilR)
                    val yMax = min(sy1 - 1, y + dilR)
                    val xMin = max(sx0, x - dilR)
                    val xMax = min(sx1 - 1, x + dilR)
                    for (dy in yMin..yMax) {
                        val row = dy * w
                        for (dx in xMin..xMax) {
                            if (hypot((dx - x).toDouble(), (dy - y).toDouble()) <= dilR + 0.35) {
                                fb[row + dx] = true
                            }
                        }
                    }
                }
            }
        }
        // Fill small interior gaps inside the safe text area so multi-line English never peeks through.
        for (y in sy0 until sy1) {
            val row = y * w
            for (x in sx0 until sx1) {
                val i = row + x
                if (fb[i]) continue
                val leftHit = (x > sx0 && fb[i - 1])
                val rightHit = (x + 1 < sx1 && fb[i + 1])
                if (leftHit && rightHit) fb[i] = true
            }
        }
        fb
    }
}

/**
 * Returns a pure-white padded image containing ONLY pixels strictly inside the speech bubble
 * outline (removing all curved borders and tails) so OCR engines like Apple Vision read stylized
 * hand-lettered comic dialogue accurately without misinterpreting border strokes as glyphs.
 */
fun extractBubbleInteriorOnlyImage(
    pageImage: Image,
    bubbleBox: NormRect,
    textBox: NormRect,
    style: RegionStyle,
): Image? {
    val union = NormRect(
        left = min(bubbleBox.left, textBox.left),
        top = min(bubbleBox.top, textBox.top),
        right = max(bubbleBox.right, textBox.right),
        bottom = max(bubbleBox.bottom, textBox.bottom),
    )
    val padX = (union.width * 0.06f).coerceAtLeast(0.008f)
    val padY = (union.height * 0.06f).coerceAtLeast(0.008f)
    val patchRect = union.expandedBy(padX, padY)
    val crop = cropImageRgba(pageImage, patchRect)
    val w = crop.width
    val h = crop.height
    if (w < 8 || h < 8) return null

    val rawMask = computeBubbleInteriorMask(crop, patchRect, textBox, style)
    val outRgba = ByteArray(w * h * 4)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val idx = y * w + x
            val o = idx * 4
            if (rawMask[idx]) {
                outRgba[o] = crop.rgba[o]
                outRgba[o + 1] = crop.rgba[o + 1]
                outRgba[o + 2] = crop.rgba[o + 2]
                outRgba[o + 3] = 255.toByte()
            } else {
                outRgba[o] = 255.toByte()
                outRgba[o + 1] = 255.toByte()
                outRgba[o + 2] = 255.toByte()
                outRgba[o + 3] = 255.toByte()
            }
        }
    }
    val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
    val bmp = Bitmap()
    bmp.allocPixels(info)
    return try {
        bmp.installPixels(info, outRgba, w * 4)
        Image.makeFromBitmap(bmp)
    } finally {
        bmp.close()
    }
}

fun buildBubbleInteriorCleanPatchFromCrop(
    crop: PixelCrop,
    patchRect: NormRect,
    textBox: NormRect,
    style: RegionStyle,
): ByteArray? {
    val w = crop.width
    val h = crop.height
    if (w < 8 || h < 8) return null

    val br = ((style.bgArgb ushr 16) and 0xFFL).toInt()
    val bg = ((style.bgArgb ushr 8) and 0xFFL).toInt()
    val bb = (style.bgArgb and 0xFFL).toInt()
    val n = w * h
    val mask = computeBubbleInteriorMask(crop, patchRect, textBox, style)

    // 5. Render transparent RGBA patch with 1px feathered edge along mask boundary.
    val outRgba = ByteArray(n * 4)
    val rb = br.toByte()
    val gb = bg.toByte()
    val bbByte = bb.toByte()
    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            val idx = row + x
            if (!mask[idx]) continue
            var neighbors = 0
            if (x > 0 && mask[idx - 1]) neighbors++
            if (x + 1 < w && mask[idx + 1]) neighbors++
            if (y > 0 && mask[idx - w]) neighbors++
            if (y + 1 < h && mask[idx + w]) neighbors++
            val alpha = when {
                neighbors == 4 -> 255
                neighbors >= 2 -> 215
                else -> 120
            }
            val o = idx * 4
            outRgba[o] = rb
            outRgba[o + 1] = gb
            outRgba[o + 2] = bbByte
            outRgba[o + 3] = alpha.toByte()
        }
    }
    return encodeRgbaPng(w, h, outRgba)
}

/**
 * Estimates a clean 12-vertex interior polygon inside [box] by marching outward from the center
 * along radial rays until leaving the uniform bubble background color.
 */
fun estimateBubblePolygon(
    crop: PixelCrop,
    box: NormRect,
    bgArgb: Long,
    kind: RegionKind,
): List<NormPoint> {
    if (kind == RegionKind.CAPTION_BOX || kind == RegionKind.FLOATING_TEXT || kind == RegionKind.SFX_DRAWN) {
        return box.toPolygon()
    }
    val w = crop.width
    val h = crop.height
    if (w < 12 || h < 12) return box.toPolygon()
    val br = ((bgArgb ushr 16) and 0xFFL).toInt()
    val bg = ((bgArgb ushr 8) and 0xFFL).toInt()
    val bb = (bgArgb and 0xFFL).toInt()

    val cx = w * 0.5f
    val cy = h * 0.5f
    val vertices = 12
    val pts = ArrayList<NormPoint>(vertices)
    for (k in 0 until vertices) {
        val angle = (2.0 * Math.PI * k) / vertices
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        var bestR = 0.36f // conservative minimum ellipse radius
        val maxR = 0.50f
        var steps = 20
        for (s in 1..steps) {
            val t = s.toFloat() / steps
            val rx = cx + dx * (w * maxR * t)
            val ry = cy + dy * (h * maxR * t)
            val px = rx.toInt().coerceIn(0, w - 1)
            val py = ry.toInt().coerceIn(0, h - 1)
            val idx = (py * w + px) * 4
            val dist = colorDist(
                crop.rgba[idx].toInt() and 0xFF,
                crop.rgba[idx + 1].toInt() and 0xFF,
                crop.rgba[idx + 2].toInt() and 0xFF,
                br, bg, bb,
            )
            if (dist < 42f) {
                bestR = max(bestR, maxR * t)
            } else if (t > 0.35f) {
                break
            }
        }
        // Erode slightly (92%) so lettering never touches the bubble border.
        val eroded = bestR * 0.92f
        val nx = (box.centerX + dx * box.width * eroded).coerceIn(box.left, box.right)
        val ny = (box.centerY + dy * box.height * eroded).coerceIn(box.top, box.bottom)
        pts += NormPoint(nx, ny)
    }
    return pts
}

/**
 * Builds a dilated binary text mask (`0f` keep, `1f` erase) for LaMa inpainting inside [crop].
 */
fun buildDilatedTextMask(crop: PixelCrop, bgArgb: Long, dilationRadius: Int = 4): FloatArray {
    val w = crop.width
    val h = crop.height
    val br = ((bgArgb ushr 16) and 0xFFL).toInt()
    val bg = ((bgArgb ushr 8) and 0xFFL).toInt()
    val bb = (bgArgb and 0xFFL).toInt()
    val raw = BooleanArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val i = (y * w + x) * 4
            val dist = colorDist(
                crop.rgba[i].toInt() and 0xFF,
                crop.rgba[i + 1].toInt() and 0xFF,
                crop.rgba[i + 2].toInt() and 0xFF,
                br, bg, bb,
            )
            if (dist > 56f) raw[y * w + x] = true
        }
    }
    val out = FloatArray(w * h)
    val r = dilationRadius.coerceIn(1, 10)
    for (y in 0 until h) {
        val yMin = max(0, y - r)
        val yMax = min(h - 1, y + r)
        for (x in 0 until w) {
            if (!raw[y * w + x]) continue
            val xMin = max(0, x - r)
            val xMax = min(w - 1, x + r)
            for (dy in yMin..yMax) {
                val row = dy * w
                for (dx in xMin..xMax) {
                    if (hypot((dx - x).toDouble(), (dy - y).toDouble()) <= r + 0.35) {
                        out[row + dx] = 1f
                    }
                }
            }
        }
    }
    return out
}

class LamaInpainter(
    private val modelManager: TranslationModelManager,
    scope: CoroutineScope,
) : AutoCloseable {
    private val lamaSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.VISION_CORE, "lama_fp32.onnx") },
        scope = scope,
        preferCoreMl = false,
    )

    fun isReady(): Boolean =
        modelManager.resolveFile(ComicTranslationPackKind.VISION_CORE, "lama_fp32.onnx")?.isFile == true

    fun needsTier2Inpaint(kind: RegionKind, style: RegionStyle, forceInpaint: Boolean): Boolean {
        if (forceInpaint) return true
        if (kind == RegionKind.SFX_DRAWN) return false
        if (kind == RegionKind.FLOATING_TEXT) return true
        return style.bgVariance >= FLAT_BUBBLE_VARIANCE_THRESHOLD
    }

    /**
     * Runs LaMa 512x512 inpainting strictly on the local padded ROI around [regionBox] and
     * returns an alpha-feathered PNG patch ready to draw back over [regionBox].
     */
    suspend fun inpaintPatchPng(
        pageImage: Image,
        regionBox: NormRect,
        bgArgb: Long,
    ): Pair<NormRect, ByteArray>? = withContext(Dispatchers.Default) {
        val modelFile = modelManager.resolveFile(ComicTranslationPackKind.VISION_CORE, "lama_fp32.onnx")
            ?: return@withContext null
        if (!modelFile.isFile) return@withContext null

        val padX = (regionBox.width * 0.25f).coerceAtLeast(0.025f)
        val padY = (regionBox.height * 0.25f).coerceAtLeast(0.025f)
        val patchRect = regionBox.expandedBy(padX, padY)
        val crop = cropImageRgba(pageImage, patchRect)
        val maskFull = buildDilatedTextMask(crop, bgArgb, dilationRadius = max(3, min(crop.width, crop.height) / 36))

        // Resize crop + mask to 512x512 NCHW tensors for Carve/LaMa-ONNX.
        val plane = LAMA_SIZE * LAMA_SIZE
        val imgTensor = FloatArray(3 * plane)
        val maskTensor = FloatArray(plane)
        for (dy in 0 until LAMA_SIZE) {
            val sy = (dy * crop.height / LAMA_SIZE).coerceIn(0, crop.height - 1)
            for (dx in 0 until LAMA_SIZE) {
                val sx = (dx * crop.width / LAMA_SIZE).coerceIn(0, crop.width - 1)
                val si = (sy * crop.width + sx) * 4
                val di = dy * LAMA_SIZE + dx
                val m = if (maskFull[sy * crop.width + sx] > 0.5f) 1f else 0f
                maskTensor[di] = m
                val r = (crop.rgba[si].toInt() and 0xFF) / 255f
                val g = (crop.rgba[si + 1].toInt() and 0xFF) / 255f
                val b = (crop.rgba[si + 2].toInt() and 0xFF) / 255f
                imgTensor[di] = r
                imgTensor[plane + di] = g
                imgTensor[2 * plane + di] = b
            }
        }

        val inpainted512: FloatArray = lamaSession.withSession { env, session, runOpts ->
            val names = session.inputNames.toList()
            val imgName = names.firstOrNull { it.contains("image", true) } ?: names[0]
            val maskName = names.firstOrNull { it.contains("mask", true) } ?: names.getOrElse(1) { names[0] }
            OnnxTensor.createTensor(env, FloatBuffer.wrap(imgTensor), longArrayOf(1L, 3L, LAMA_SIZE.toLong(), LAMA_SIZE.toLong())).use { iT ->
                OnnxTensor.createTensor(env, FloatBuffer.wrap(maskTensor), longArrayOf(1L, 1L, LAMA_SIZE.toLong(), LAMA_SIZE.toLong())).use { mT ->
                    session.run(mapOf(imgName to iT, maskName to mT), runOpts).use { result ->
                        val arr = result[0].value as Array<*>
                        val chArr = arr[0] as Array<*>
                        val flat = FloatArray(3 * plane)
                        for (c in 0 until 3) {
                            val rows = chArr[c] as Array<*>
                            for (y in 0 until LAMA_SIZE) {
                                val row = rows[y] as FloatArray
                                System.arraycopy(row, 0, flat, c * plane + y * LAMA_SIZE, LAMA_SIZE)
                            }
                        }
                        flat
                    }
                }
            }
        }

        // Scale LaMa output back to original crop dimensions with soft feathered alpha.
        val scale = inferLamaOutputScale(inpainted512)
        val outRgba = ByteArray(crop.width * crop.height * 4)
        val feather = max(2, min(crop.width, crop.height) / 14).toFloat()
        for (y in 0 until crop.height) {
            val sy = (y * LAMA_SIZE / crop.height).coerceIn(0, LAMA_SIZE - 1)
            for (x in 0 until crop.width) {
                val sx = (x * LAMA_SIZE / crop.width).coerceIn(0, LAMA_SIZE - 1)
                val si = sy * LAMA_SIZE + sx
                val oi = (y * crop.width + x) * 4
                val r = (inpainted512[si] * scale).toInt().coerceIn(0, 255)
                val g = (inpainted512[plane + si] * scale).toInt().coerceIn(0, 255)
                val b = (inpainted512[2 * plane + si] * scale).toInt().coerceIn(0, 255)
                val edgeDist = min(min(x, crop.width - 1 - x), min(y, crop.height - 1 - y)).toFloat()
                val alpha = (edgeDist / feather).coerceIn(0f, 1f)
                outRgba[oi] = r.toByte()
                outRgba[oi + 1] = g.toByte()
                outRgba[oi + 2] = b.toByte()
                outRgba[oi + 3] = (alpha * 255f).toInt().coerceIn(0, 255).toByte()
            }
        }

        val pngBytes = encodeRgbaPng(crop.width, crop.height, outRgba) ?: return@withContext null
        patchRect to pngBytes
    }

    /**
     * Magic Eraser: inpaints arbitrary user-painted brush strokes on any image using LaMa
     * (`lama_fp32.onnx`). Runs LaMa on a generously padded ROI around the brushed mask and blends
     * only the brushed region back into the full-resolution image so untouched pixels stay sharp.
     */
    suspend fun inpaintImageWithStrokes(
        imageBytes: ByteArray,
        strokes: List<InpaintBrushStroke>,
    ): ByteArray = withContext(Dispatchers.Default) {
        val modelFile = modelManager.resolveFile(ComicTranslationPackKind.VISION_CORE, "lama_fp32.onnx")
            ?: throw IllegalStateException("LaMa inpainting model (Vision Core pack) is not installed.")
        if (!modelFile.isFile) {
            throw IllegalStateException("LaMa inpainting model file is missing.")
        }
        if (strokes.isEmpty() || strokes.all { it.points.isEmpty() }) return@withContext imageBytes

        // Skia's Image.makeFromEncoded already applies EXIF orientation to upright display pixels.
        val decoded = Image.makeFromEncoded(imageBytes)
        decoded.use { img ->
            val fullW = img.width
            val fullH = img.height
            if (fullW < 4 || fullH < 4) return@withContext imageBytes

            // Read full-resolution RGBA pixels.
            val fullCrop = cropImageRgba(img, NormRect(0f, 0f, 1f, 1f))
            val fullMask = rasterizeBrushMask(fullW, fullH, strokes)

            // Find tight bounding box of painted mask.
            var minX = fullW
            var minY = fullH
            var maxX = -1
            var maxY = -1
            for (y in 0 until fullH) {
                val row = y * fullW
                for (x in 0 until fullW) {
                    if (fullMask[row + x]) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < minX || maxY < minY) return@withContext imageBytes

            // Pad ROI generously so LaMa has ample surrounding texture context.
            val maskW = maxX - minX + 1
            val maskH = maxY - minY + 1
            val padX = max(64, (maskW * 0.65f).toInt())
            val padY = max(64, (maskH * 0.65f).toInt())
            val roiX0 = (minX - padX).coerceIn(0, fullW - 1)
            val roiY0 = (minY - padY).coerceIn(0, fullH - 1)
            val roiX1 = (maxX + padX + 1).coerceIn(roiX0 + 1, fullW)
            val roiY1 = (maxY + padY + 1).coerceIn(roiY0 + 1, fullH)
            val roiW = roiX1 - roiX0
            val roiH = roiY1 - roiY0

            val plane = LAMA_SIZE * LAMA_SIZE
            val imgTensor = FloatArray(3 * plane)
            val maskTensor = FloatArray(plane)
            for (dy in 0 until LAMA_SIZE) {
                val sy0 = roiY0 + (dy * roiH / LAMA_SIZE).coerceIn(0, roiH - 1)
                val sy1 = roiY0 + (((dy + 1) * roiH + LAMA_SIZE - 1) / LAMA_SIZE).coerceIn(1, roiH)
                val syCenter = ((sy0 + sy1 - 1) / 2).coerceIn(roiY0, roiY1 - 1)
                val centerRowOffset = syCenter * fullW
                for (dx in 0 until LAMA_SIZE) {
                    val sx0 = roiX0 + (dx * roiW / LAMA_SIZE).coerceIn(0, roiW - 1)
                    val sx1 = roiX0 + (((dx + 1) * roiW + LAMA_SIZE - 1) / LAMA_SIZE).coerceIn(1, roiW)
                    val sxCenter = ((sx0 + sx1 - 1) / 2).coerceIn(roiX0, roiX1 - 1)
                    val di = dy * LAMA_SIZE + dx
                    // Max-pool mask across the mapped ROI cell so thin strokes on large photos are never skipped.
                    var cellMasked = false
                    maskLoop@ for (my in sy0 until sy1) {
                        val mRow = my * fullW
                        for (mx in sx0 until sx1) {
                            if (fullMask[mRow + mx]) {
                                cellMasked = true
                                break@maskLoop
                            }
                        }
                    }
                    maskTensor[di] = if (cellMasked) 1f else 0f
                    val si = (centerRowOffset + sxCenter) * 4
                    imgTensor[di] = (fullCrop.rgba[si].toInt() and 0xFF) / 255f
                    imgTensor[plane + di] = (fullCrop.rgba[si + 1].toInt() and 0xFF) / 255f
                    imgTensor[2 * plane + di] = (fullCrop.rgba[si + 2].toInt() and 0xFF) / 255f
                }
            }

            val inpainted512: FloatArray = lamaSession.withSession { env, session, runOpts ->
                val names = session.inputNames.toList()
                val imgName = names.firstOrNull { it.contains("image", true) } ?: names[0]
                val maskName = names.firstOrNull { it.contains("mask", true) } ?: names.getOrElse(1) { names[0] }
                OnnxTensor.createTensor(env, FloatBuffer.wrap(imgTensor), longArrayOf(1L, 3L, LAMA_SIZE.toLong(), LAMA_SIZE.toLong())).use { iT ->
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(maskTensor), longArrayOf(1L, 1L, LAMA_SIZE.toLong(), LAMA_SIZE.toLong())).use { mT ->
                        session.run(mapOf(imgName to iT, maskName to mT), runOpts).use { result ->
                            val arr = result[0].value as Array<*>
                            val chArr = arr[0] as Array<*>
                            val flat = FloatArray(3 * plane)
                            for (c in 0 until 3) {
                                val rows = chArr[c] as Array<*>
                                for (y in 0 until LAMA_SIZE) {
                                    val row = rows[y] as FloatArray
                                    System.arraycopy(row, 0, flat, c * plane + y * LAMA_SIZE, LAMA_SIZE)
                                }
                            }
                            flat
                        }
                    }
                }
            }

            val scale = inferLamaOutputScale(inpainted512)

            // Build feathered blend alpha strictly around painted pixels so outside pixels remain lossless.
            val blend = computeFeatheredMaskAlpha(fullMask, fullW, fullH, roiX0, roiY0, roiX1, roiY1, featherPx = 4)
            val outRgba = fullCrop.rgba.copyOf()
            for (y in roiY0 until roiY1) {
                val fy = ((y - roiY0).toFloat() / roiH) * (LAMA_SIZE - 1)
                val sy0 = fy.toInt().coerceIn(0, LAMA_SIZE - 1)
                val sy1 = (sy0 + 1).coerceAtMost(LAMA_SIZE - 1)
                val wy = fy - sy0
                for (x in roiX0 until roiX1) {
                    val alpha = blend[(y - roiY0) * roiW + (x - roiX0)]
                    if (alpha <= 0.001f) continue
                    val fx = ((x - roiX0).toFloat() / roiW) * (LAMA_SIZE - 1)
                    val sx0 = fx.toInt().coerceIn(0, LAMA_SIZE - 1)
                    val sx1 = (sx0 + 1).coerceAtMost(LAMA_SIZE - 1)
                    val wx = fx - sx0

                    fun sampleChannel(cOffset: Int): Float {
                        val v00 = inpainted512[cOffset + sy0 * LAMA_SIZE + sx0]
                        val v10 = inpainted512[cOffset + sy0 * LAMA_SIZE + sx1]
                        val v01 = inpainted512[cOffset + sy1 * LAMA_SIZE + sx0]
                        val v11 = inpainted512[cOffset + sy1 * LAMA_SIZE + sx1]
                        val top = v00 + (v10 - v00) * wx
                        val bot = v01 + (v11 - v01) * wx
                        return (top + (bot - top) * wy) * scale
                    }

                    val oi = (y * fullW + x) * 4
                    val origR = outRgba[oi].toInt() and 0xFF
                    val origG = outRgba[oi + 1].toInt() and 0xFF
                    val origB = outRgba[oi + 2].toInt() and 0xFF
                    val inv = 1f - alpha
                    outRgba[oi] = (origR * inv + sampleChannel(0) * alpha).toInt().coerceIn(0, 255).toByte()
                    outRgba[oi + 1] = (origG * inv + sampleChannel(plane) * alpha).toInt().coerceIn(0, 255).toByte()
                    outRgba[oi + 2] = (origB * inv + sampleChannel(2 * plane) * alpha).toInt().coerceIn(0, 255).toByte()
                }
            }
            encodeRgbaPng(fullW, fullH, outRgba) ?: imageBytes
        }
    }

    override fun close() {
        lamaSession.close()
    }
}

internal fun rasterizeBrushMask(
    width: Int,
    height: Int,
    strokes: List<InpaintBrushStroke>,
): BooleanArray {
    val mask = BooleanArray(width * height)
    val baseDim = max(width, height).toFloat()
    for (stroke in strokes) {
        if (stroke.points.isEmpty()) continue
        val radius = (stroke.radiusNorm * baseDim).coerceAtLeast(3f)
        val rSq = radius * radius
        fun stampDisk(cx: Float, cy: Float) {
            val x0 = (cx - radius).toInt().coerceIn(0, width - 1)
            val x1 = (cx + radius).toInt().coerceIn(0, width - 1)
            val y0 = (cy - radius).toInt().coerceIn(0, height - 1)
            val y1 = (cy + radius).toInt().coerceIn(0, height - 1)
            for (y in y0..y1) {
                val dy = y - cy
                val row = y * width
                for (x in x0..x1) {
                    val dx = x - cx
                    if (dx * dx + dy * dy <= rSq) {
                        mask[row + x] = true
                    }
                }
            }
        }
        val pts = stroke.points
        if (pts.size == 1) {
            stampDisk(pts[0].xNorm.coerceIn(0f, 1f) * width, pts[0].yNorm.coerceIn(0f, 1f) * height)
        } else {
            for (i in 0 until pts.size - 1) {
                val xA = pts[i].xNorm.coerceIn(0f, 1f) * width
                val yA = pts[i].yNorm.coerceIn(0f, 1f) * height
                val xB = pts[i + 1].xNorm.coerceIn(0f, 1f) * width
                val yB = pts[i + 1].yNorm.coerceIn(0f, 1f) * height
                val dist = hypot((xB - xA).toDouble(), (yB - yA).toDouble()).toFloat()
                val steps = max(1, (dist / (radius * 0.35f).coerceAtLeast(1f)).toInt())
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    stampDisk(xA + (xB - xA) * t, yA + (yB - yA) * t)
                }
            }
        }
    }
    return mask
}

private fun computeFeatheredMaskAlpha(
    fullMask: BooleanArray,
    fullW: Int,
    fullH: Int,
    roiX0: Int,
    roiY0: Int,
    roiX1: Int,
    roiY1: Int,
    featherPx: Int,
): FloatArray {
    val roiW = roiX1 - roiX0
    val roiH = roiY1 - roiY0
    val alpha = FloatArray(roiW * roiH)
    for (y in roiY0 until roiY1) {
        val ry = y - roiY0
        for (x in roiX0 until roiX1) {
            val rx = x - roiX0
            if (fullMask[y * fullW + x]) {
                alpha[ry * roiW + rx] = 1f
            } else {
                var minDistSq = Float.MAX_VALUE
                val yMin = max(0, y - featherPx)
                val yMax = min(fullH - 1, y + featherPx)
                val xMin = max(0, x - featherPx)
                val xMax = min(fullW - 1, x + featherPx)
                for (ny in yMin..yMax) {
                    val dy = (ny - y).toFloat()
                    val row = ny * fullW
                    for (nx in xMin..xMax) {
                        if (fullMask[row + nx]) {
                            val dx = (nx - x).toFloat()
                            val dSq = dx * dx + dy * dy
                            if (dSq < minDistSq) minDistSq = dSq
                        }
                    }
                }
                if (minDistSq < Float.MAX_VALUE) {
                    val d = sqrt(minDistSq)
                    if (d <= featherPx) {
                        alpha[ry * roiW + rx] = (1f - d / (featherPx + 1f)).coerceIn(0f, 1f)
                    }
                }
            }
        }
    }
    return alpha
}

private fun encodeRgbaPng(width: Int, height: Int, rgba: ByteArray): ByteArray? {
    val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
    val bmp = Bitmap()
    bmp.allocPixels(info)
    return try {
        bmp.installPixels(info, rgba, width * 4)
        Image.makeFromBitmap(bmp).use { img ->
            img.encodeToData(EncodedImageFormat.PNG, 90)?.bytes
        }
    } finally {
        bmp.close()
    }
}

private fun inferLamaOutputScale(inpainted512: FloatArray): Float {
    var maxVal = 0f
    var i = 0
    while (i < inpainted512.size) {
        val v = inpainted512[i]
        if (v > maxVal) maxVal = v
        i += 32
    }
    return if (maxVal <= 1.5f) 255f else 1f
}

private fun medianInt(values: List<Int>, fallback: Int): Int {
    if (values.isEmpty()) return fallback
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
}
