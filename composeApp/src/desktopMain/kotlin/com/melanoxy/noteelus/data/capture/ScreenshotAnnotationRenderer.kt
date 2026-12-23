package com.melanoxy.noteelus.data.capture

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Typeface
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object ScreenshotAnnotationRenderer {

    private const val MAX_OUTPUT_DIM = 16_000

    fun renderToPng(basePngBytes: ByteArray, annotations: List<ScreenshotAnnotation>): ByteArray {
        if (annotations.isEmpty()) return basePngBytes
        return Image.makeFromEncoded(basePngBytes).use { baseImage ->
            renderToPngWithBase(baseImage, basePngBytes, annotations)
        }
    }

    private fun renderToPngWithBase(
        baseImage: Image,
        basePngBytes: ByteArray,
        annotations: List<ScreenshotAnnotation>,
    ): ByteArray {
        val w = baseImage.width.coerceAtLeast(1)
        val h = baseImage.height.coerceAtLeast(1)

        // Compute union bounding box of the base image [0..w, 0..h], all ImageOverlays, and any out-of-bounds StepBadges
        // (allows side-by-side, stacked, or overlapping montages without clipping).
        val minDim = min(w, h).toFloat()
        var minX = 0
        var minY = 0
        var maxX = w
        var maxY = h
        for (ann in annotations) {
            when (ann) {
                is ScreenshotAnnotation.ImageOverlay -> {
                    val l = floor(min(ann.left, ann.right) * w).toInt()
                    val t = floor(min(ann.top, ann.bottom) * h).toInt()
                    val r = ceil(max(ann.left, ann.right) * w).toInt()
                    val b = ceil(max(ann.top, ann.bottom) * h).toInt()
                    if (l < minX) minX = l
                    if (t < minY) minY = t
                    if (r > maxX) maxX = r
                    if (b > maxY) maxY = b
                }
                is ScreenshotAnnotation.StepBadge -> {
                    val half = ceil(stepBadgeSizePx(minDim, ann.strokeRatio) * 0.55f).toInt()
                    val cx = (ann.x * w).roundToInt()
                    val cy = (ann.y * h).roundToInt()
                    if (cx - half < minX) minX = cx - half
                    if (cy - half < minY) minY = cy - half
                    if (cx + half > maxX) maxX = cx + half
                    if (cy + half > maxY) maxY = cy + half
                }
                else -> Unit
            }
        }
        val outW = (maxX - minX).coerceIn(1, MAX_OUTPUT_DIM)
        val outH = (maxY - minY).coerceIn(1, MAX_OUTPUT_DIM)
        val offsetX = (-minX).toFloat()
        val offsetY = (-minY).toFloat()

        val surface = Surface.makeRasterN32Premul(outW, outH)
        return surface.use { s ->
            val canvas = s.canvas
            canvas.drawImage(baseImage, offsetX, offsetY)

            // Match live editor z-order: ImageOverlays first, then vector annotations, then StepBadges on top.
            val overlays = annotations.filterIsInstance<ScreenshotAnnotation.ImageOverlay>()
            val vectors = annotations.filter {
                it !is ScreenshotAnnotation.ImageOverlay && it !is ScreenshotAnnotation.StepBadge
            }
            val badges = annotations.filterIsInstance<ScreenshotAnnotation.StepBadge>()

            for (ann in overlays) {
                drawImageOverlay(canvas, w, h, offsetX, offsetY, ann)
            }
            for (ann in vectors) {
                when (ann) {
                    is ScreenshotAnnotation.Blur -> {
                        s.makeImageSnapshot().use { snapshot ->
                            Bitmap.makeFromImage(snapshot).use { bmp ->
                                drawPixelatedBlur(canvas, bmp, w, h, outW, outH, offsetX, offsetY, ann)
                            }
                        }
                    }
                    is ScreenshotAnnotation.Highlight -> drawHighlight(canvas, w, h, offsetX, offsetY, ann)
                    is ScreenshotAnnotation.Rectangle -> drawRectangle(canvas, w, h, minDim, offsetX, offsetY, ann)
                    is ScreenshotAnnotation.Freehand -> drawFreehand(canvas, w, h, minDim, offsetX, offsetY, ann)
                    is ScreenshotAnnotation.Arrow -> drawArrow(canvas, w, h, minDim, offsetX, offsetY, ann)
                    is ScreenshotAnnotation.TextLabel -> drawTextLabel(canvas, w, h, outW, outH, minDim, offsetX, offsetY, ann)
                    is ScreenshotAnnotation.ImageOverlay,
                    is ScreenshotAnnotation.StepBadge -> Unit
                }
            }
            for (ann in badges) {
                drawStepBadge(canvas, w, h, minDim, offsetX, offsetY, ann)
            }

            s.makeImageSnapshot().use { resultImage ->
                resultImage.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: basePngBytes
            }
        }
    }

    private fun drawImageOverlay(
        canvas: Canvas,
        w: Int,
        h: Int,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.ImageOverlay,
    ) {
        val img = runCatching { Image.makeFromEncoded(ann.pngBytes) }.getOrNull() ?: return
        img.use { decoded ->
            val dst = normalizedRect(ann.left, ann.top, ann.right, ann.bottom, w, h, offsetX, offsetY)
            val src = Rect.makeWH(decoded.width.toFloat(), decoded.height.toFloat())
            val radius = min(8f, min(dst.width, dst.height) * 0.08f)
            val rrect = RRect.makeLTRB(dst.left, dst.top, dst.right, dst.bottom, radius)

            canvas.save()
            canvas.clipRRect(rrect, antiAlias = true)
            canvas.drawImageRect(decoded, src, dst, SamplingMode.MITCHELL, null, strict = true)
            canvas.restore()

            Paint().apply {
                mode = PaintMode.STROKE
                color = Color.makeARGB(90, 255, 255, 255)
                strokeWidth = 1.5f
                isAntiAlias = true
            }.use { borderPaint ->
                canvas.drawRRect(rrect, borderPaint)
            }
        }
    }

    private fun drawPixelatedBlur(
        canvas: Canvas,
        bitmap: Bitmap,
        w: Int,
        h: Int,
        outW: Int,
        outH: Int,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.Blur,
    ) {
        val x0 = (min(ann.left, ann.right) * w + offsetX).roundToInt().coerceIn(0, outW - 1)
        val y0 = (min(ann.top, ann.bottom) * h + offsetY).roundToInt().coerceIn(0, outH - 1)
        val x1 = (max(ann.left, ann.right) * w + offsetX).roundToInt().coerceIn(x0 + 1, outW)
        val y1 = (max(ann.top, ann.bottom) * h + offsetY).roundToInt().coerceIn(y0 + 1, outH)
        val block = max(8, (min(w, h) * ann.strokeRatio).roundToInt())
        Paint().apply { mode = PaintMode.FILL }.use { paint ->
            var py = y0
            while (py < y1) {
                val bh = min(block, y1 - py)
                var px = x0
                while (px < x1) {
                    val bw = min(block, x1 - px)
                    val sampleX = (px + bw / 2).coerceIn(0, outW - 1)
                    val sampleY = (py + bh / 2).coerceIn(0, outH - 1)
                    paint.color = bitmap.getColor(sampleX, sampleY)
                    canvas.drawRect(Rect.makeXYWH(px.toFloat(), py.toFloat(), bw.toFloat(), bh.toFloat()), paint)
                    px += block
                }
                py += block
            }
        }
    }

    private fun drawHighlight(
        canvas: Canvas,
        w: Int,
        h: Int,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.Highlight,
    ) {
        val r = normalizedRect(ann.left, ann.top, ann.right, ann.bottom, w, h, offsetX, offsetY)
        val rgb = ann.colorArgb and 0x00FFFFFF
        Paint().apply {
            mode = PaintMode.FILL
            color = (0x66 shl 24) or rgb
        }.use { paint ->
            canvas.drawRRect(RRect.makeXYWH(r.left, r.top, r.width, r.height, 6f), paint)
        }
    }

    private fun drawRectangle(
        canvas: Canvas,
        w: Int,
        h: Int,
        minDim: Float,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.Rectangle,
    ) {
        val r = normalizedRect(ann.left, ann.top, ann.right, ann.bottom, w, h, offsetX, offsetY)
        Paint().apply {
            mode = PaintMode.STROKE
            color = ann.colorArgb
            strokeWidth = (minDim * ann.strokeRatio).coerceIn(1.5f, 32f)
            strokeJoin = PaintStrokeJoin.ROUND
            isAntiAlias = true
        }.use { paint ->
            canvas.drawRRect(RRect.makeXYWH(r.left, r.top, r.width, r.height, 8f), paint)
        }
    }

    private fun drawFreehand(
        canvas: Canvas,
        w: Int,
        h: Int,
        minDim: Float,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.Freehand,
    ) {
        val pts = ann.points
        if (pts.isEmpty()) return
        val stroke = (minDim * ann.strokeRatio).coerceIn(2f, 34f)
        if (pts.size == 1) {
            Paint().apply {
                mode = PaintMode.FILL
                color = ann.colorArgb
                isAntiAlias = true
            }.use { dotPaint ->
                canvas.drawCircle(pts[0].x * w + offsetX, pts[0].y * h + offsetY, stroke * 0.5f, dotPaint)
            }
            return
        }
        PathBuilder().use { builder ->
            val x0 = pts[0].x * w + offsetX
            val y0 = pts[0].y * h + offsetY
            builder.moveTo(x0, y0)
            if (pts.size == 2) {
                builder.lineTo(pts[1].x * w + offsetX, pts[1].y * h + offsetY)
            } else {
                for (i in 1 until pts.lastIndex) {
                    val cx = pts[i].x * w + offsetX
                    val cy = pts[i].y * h + offsetY
                    val nx = pts[i + 1].x * w + offsetX
                    val ny = pts[i + 1].y * h + offsetY
                    builder.quadTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
                }
                val last = pts.last()
                builder.lineTo(last.x * w + offsetX, last.y * h + offsetY)
            }
            builder.detach().use { path ->
                Paint().apply {
                    mode = PaintMode.STROKE
                    color = ann.colorArgb
                    strokeWidth = stroke
                    strokeCap = PaintStrokeCap.ROUND
                    strokeJoin = PaintStrokeJoin.ROUND
                    isAntiAlias = true
                }.use { linePaint ->
                    canvas.drawPath(path, linePaint)
                }
            }
        }
    }

    private fun drawArrow(
        canvas: Canvas,
        w: Int,
        h: Int,
        minDim: Float,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.Arrow,
    ) {
        val sx = ann.startX * w + offsetX
        val sy = ann.startY * h + offsetY
        val ex = ann.endX * w + offsetX
        val ey = ann.endY * h + offsetY
        val stroke = (minDim * ann.strokeRatio).coerceIn(2f, 34f)
        Paint().apply {
            mode = PaintMode.STROKE
            color = ann.colorArgb
            strokeWidth = stroke
            strokeCap = PaintStrokeCap.ROUND
            strokeJoin = PaintStrokeJoin.ROUND
            isAntiAlias = true
        }.use { linePaint ->
            val angle: Double
            if (ann.controlX != null && ann.controlY != null) {
                val cx = ann.controlX * w + offsetX
                val cy = ann.controlY * h + offsetY
                PathBuilder().use { builder ->
                    builder.moveTo(sx, sy)
                    builder.quadTo(cx, cy, ex, ey)
                    builder.detach().use { path ->
                        canvas.drawPath(path, linePaint)
                    }
                }
                val tx = ex - cx
                val ty = ey - cy
                angle = if (tx * tx + ty * ty < 1e-4f) {
                    atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                } else {
                    atan2(ty.toDouble(), tx.toDouble())
                }
            } else {
                canvas.drawLine(sx, sy, ex, ey, linePaint)
                angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            }

            val headLen = max(14f, stroke * 3.5f)
            val spread = Math.toRadians(28.0)
            val p1x = (ex - headLen * cos(angle - spread)).toFloat()
            val p1y = (ey - headLen * sin(angle - spread)).toFloat()
            val p2x = (ex - headLen * cos(angle + spread)).toFloat()
            val p2y = (ey - headLen * sin(angle + spread)).toFloat()
            PathBuilder().use { builder ->
                builder.moveTo(p1x, p1y)
                builder.lineTo(ex, ey)
                builder.lineTo(p2x, p2y)
                builder.detach().use { headPath ->
                    canvas.drawPath(headPath, linePaint)
                }
            }
        }
    }

    private fun drawTextLabel(
        canvas: Canvas,
        w: Int,
        h: Int,
        outW: Int,
        outH: Int,
        minDim: Float,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.TextLabel,
    ) {
        if (ann.text.isBlank()) return
        val fontSize = (minDim * ann.strokeRatio).coerceIn(14f, 64f)
        Font(null, fontSize).use { font ->
            val bounds = font.measureText(ann.text)
            val x = (ann.x * w + offsetX).coerceIn(8f, (outW - bounds.width - 16f).coerceAtLeast(8f))
            val y = (ann.y * h + offsetY).coerceIn(fontSize + 8f, (outH - 8f).coerceAtLeast(fontSize + 8f))
            val padX = fontSize * 0.4f
            val padY = fontSize * 0.25f
            Paint().apply {
                mode = PaintMode.FILL
                color = Color.makeARGB(210, 20, 22, 26)
                isAntiAlias = true
            }.use { bgPaint ->
                canvas.drawRRect(
                    RRect.makeXYWH(x - padX, y - fontSize - padY * 0.5f, bounds.width + padX * 2, fontSize + padY * 2, 6f),
                    bgPaint,
                )
            }
            Paint().apply {
                mode = PaintMode.FILL
                color = ann.colorArgb
                isAntiAlias = true
            }.use { textPaint ->
                canvas.drawString(ann.text, x, y, font, textPaint)
            }
        }
    }

    internal fun stepBadgeSizePx(minDim: Float, strokeRatio: Float): Float =
        (minDim * strokeRatio).coerceIn(24f, 88f)

    internal fun contrastingTextColorArgb(bgArgb: Int): Int {
        val r = (bgArgb ushr 16) and 0xFF
        val g = (bgArgb ushr 8) and 0xFF
        val b = bgArgb and 0xFF
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b)
        return if (luminance > 175.0) 0xFF1A1D21.toInt() else 0xFFFFFFFF.toInt()
    }

    private val boldBadgeTypeface: Typeface? by lazy {
        val candidates = listOf("Helvetica Neue", "SF Pro Display", "Arial", "Segoe UI", "DejaVu Sans", "Liberation Sans")
        candidates.firstNotNullOfOrNull { family ->
            runCatching { FontMgr.default.matchFamilyStyle(family, FontStyle.BOLD) }.getOrNull()
        }
    }

    private fun drawStepBadge(
        canvas: Canvas,
        w: Int,
        h: Int,
        minDim: Float,
        offsetX: Float,
        offsetY: Float,
        ann: ScreenshotAnnotation.StepBadge,
    ) {
        val label = ann.number.toString()
        val boxH = stepBadgeSizePx(minDim, ann.strokeRatio)
        val fontSize = boxH * (if (label.length >= 2) 0.52f else 0.58f)
        Font(boldBadgeTypeface, fontSize).use { font ->
            val textBounds = font.measureText(label)
            val textW = if (textBounds.width > 0.5f) textBounds.width else font.measureTextWidth(label)
            val boxW = max(boxH, textW + boxH * 0.45f)
            val cx = ann.x * w + offsetX
            val cy = ann.y * h + offsetY
            val left = cx - boxW * 0.5f
            val top = cy - boxH * 0.5f
            val cornerRadius = boxH * 0.28f

            // Subtle drop shadow for depth over any screenshot background
            Paint().apply {
                mode = PaintMode.FILL
                color = Color.makeARGB(64, 0, 0, 0)
                isAntiAlias = true
            }.use { shadowPaint ->
                canvas.drawRRect(RRect.makeXYWH(left, top + boxH * 0.06f, boxW, boxH, cornerRadius), shadowPaint)
            }

            // Rounded square fill
            Paint().apply {
                mode = PaintMode.FILL
                color = ann.colorArgb
                isAntiAlias = true
            }.use { fillPaint ->
                canvas.drawRRect(RRect.makeXYWH(left, top, boxW, boxH, cornerRadius), fillPaint)
            }

            // Crisp subtle highlight border
            Paint().apply {
                mode = PaintMode.STROKE
                color = Color.makeARGB(70, 255, 255, 255)
                strokeWidth = max(1f, boxH * 0.035f)
                isAntiAlias = true
            }.use { borderPaint ->
                canvas.drawRRect(RRect.makeXYWH(left, top, boxW, boxH, cornerRadius), borderPaint)
            }

            // Centered bold numeral
            Paint().apply {
                mode = PaintMode.FILL
                color = contrastingTextColorArgb(ann.colorArgb)
                isAntiAlias = true
            }.use { textPaint ->
                TextLine.make(label, font).use { line ->
                    val tx = cx - line.width * 0.5f
                    val capH = if (textBounds.height > 0.5f) textBounds.height else fontSize * 0.72f
                    val ty = cy + capH * 0.5f
                    canvas.drawTextLine(line, tx, ty, textPaint)
                }
            }
        }
    }

    private fun normalizedRect(
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        w: Int,
        h: Int,
        offsetX: Float,
        offsetY: Float,
    ): Rect {
        val x0 = min(l, r) * w + offsetX
        val y0 = min(t, b) * h + offsetY
        val x1 = max(l, r) * w + offsetX
        val y1 = max(t, b) * h + offsetY
        return Rect.makeLTRB(x0, y0, max(x0 + 2f, x1), max(y0 + 2f, y1))
    }
}
