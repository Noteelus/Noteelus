package com.melanoxy.noteelus.data.capture

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object ScreenshotAnnotationRenderer {

    fun renderToPng(basePngBytes: ByteArray, annotations: List<ScreenshotAnnotation>): ByteArray {
        if (annotations.isEmpty()) return basePngBytes
        val baseImage = Image.makeFromEncoded(basePngBytes)
        val w = baseImage.width.coerceAtLeast(1)
        val h = baseImage.height.coerceAtLeast(1)
        val surface = Surface.makeRasterN32Premul(w, h)
        val canvas = surface.canvas
        canvas.drawImage(baseImage, 0f, 0f)

        val baseBitmap = Bitmap.makeFromImage(baseImage)
        val minDim = min(w, h).toFloat()

        for (ann in annotations) {
            when (ann) {
                is ScreenshotAnnotation.Blur -> drawPixelatedBlur(canvas, baseBitmap, w, h, ann)
                is ScreenshotAnnotation.Highlight -> drawHighlight(canvas, w, h, ann)
                is ScreenshotAnnotation.Rectangle -> drawRectangle(canvas, w, h, minDim, ann)
                is ScreenshotAnnotation.Arrow -> drawArrow(canvas, w, h, minDim, ann)
                is ScreenshotAnnotation.TextLabel -> drawTextLabel(canvas, w, h, minDim, ann)
            }
        }

        val resultImage = surface.makeImageSnapshot()
        return resultImage.encodeToData(EncodedImageFormat.PNG)?.bytes ?: basePngBytes
    }

    private fun drawPixelatedBlur(
        canvas: Canvas,
        bitmap: Bitmap,
        w: Int,
        h: Int,
        ann: ScreenshotAnnotation.Blur,
    ) {
        val x0 = (min(ann.left, ann.right) * w).roundToInt().coerceIn(0, w - 1)
        val y0 = (min(ann.top, ann.bottom) * h).roundToInt().coerceIn(0, h - 1)
        val x1 = (max(ann.left, ann.right) * w).roundToInt().coerceIn(x0 + 1, w)
        val y1 = (max(ann.top, ann.bottom) * h).roundToInt().coerceIn(y0 + 1, h)
        val block = max(8, (min(w, h) * ann.strokeRatio).roundToInt())
        val paint = Paint().apply { mode = PaintMode.FILL }
        var py = y0
        while (py < y1) {
            val bh = min(block, y1 - py)
            var px = x0
            while (px < x1) {
                val bw = min(block, x1 - px)
                val sampleX = (px + bw / 2).coerceIn(0, w - 1)
                val sampleY = (py + bh / 2).coerceIn(0, h - 1)
                paint.color = bitmap.getColor(sampleX, sampleY)
                canvas.drawRect(Rect.makeXYWH(px.toFloat(), py.toFloat(), bw.toFloat(), bh.toFloat()), paint)
                px += block
            }
            py += block
        }
    }

    private fun drawHighlight(canvas: Canvas, w: Int, h: Int, ann: ScreenshotAnnotation.Highlight) {
        val r = normalizedRect(ann.left, ann.top, ann.right, ann.bottom, w, h)
        val rgb = ann.colorArgb and 0x00FFFFFF
        val paint = Paint().apply {
            mode = PaintMode.FILL
            color = (0x66 shl 24) or rgb
        }
        canvas.drawRRect(RRect.makeXYWH(r.left, r.top, r.width, r.height, 6f), paint)
    }

    private fun drawRectangle(canvas: Canvas, w: Int, h: Int, minDim: Float, ann: ScreenshotAnnotation.Rectangle) {
        val r = normalizedRect(ann.left, ann.top, ann.right, ann.bottom, w, h)
        val paint = Paint().apply {
            mode = PaintMode.STROKE
            color = ann.colorArgb
            strokeWidth = (minDim * ann.strokeRatio).coerceIn(2f, 24f)
            strokeJoin = PaintStrokeJoin.ROUND
            isAntiAlias = true
        }
        canvas.drawRRect(RRect.makeXYWH(r.left, r.top, r.width, r.height, 8f), paint)
    }

    private fun drawArrow(canvas: Canvas, w: Int, h: Int, minDim: Float, ann: ScreenshotAnnotation.Arrow) {
        val sx = ann.startX * w
        val sy = ann.startY * h
        val ex = ann.endX * w
        val ey = ann.endY * h
        val stroke = (minDim * ann.strokeRatio).coerceIn(2.5f, 26f)
        val linePaint = Paint().apply {
            mode = PaintMode.STROKE
            color = ann.colorArgb
            strokeWidth = stroke
            strokeCap = PaintStrokeCap.ROUND
            isAntiAlias = true
        }
        canvas.drawLine(sx, sy, ex, ey, linePaint)

        val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
        val headLen = max(14f, stroke * 3.5f)
        val spread = Math.toRadians(28.0)
        val p1x = (ex - headLen * cos(angle - spread)).toFloat()
        val p1y = (ey - headLen * sin(angle - spread)).toFloat()
        val p2x = (ex - headLen * cos(angle + spread)).toFloat()
        val p2y = (ey - headLen * sin(angle + spread)).toFloat()
        canvas.drawLine(ex, ey, p1x, p1y, linePaint)
        canvas.drawLine(ex, ey, p2x, p2y, linePaint)
    }

    private fun drawTextLabel(canvas: Canvas, w: Int, h: Int, minDim: Float, ann: ScreenshotAnnotation.TextLabel) {
        if (ann.text.isBlank()) return
        val fontSize = (minDim * ann.strokeRatio).coerceIn(14f, 64f)
        val font = Font(null, fontSize)
        val bounds = font.measureText(ann.text)
        val x = (ann.x * w).coerceIn(8f, (w - bounds.width - 16f).coerceAtLeast(8f))
        val y = (ann.y * h).coerceIn(fontSize + 8f, (h - 8f).coerceAtLeast(fontSize + 8f))
        val bgPaint = Paint().apply {
            mode = PaintMode.FILL
            color = Color.makeARGB(210, 20, 22, 26)
            isAntiAlias = true
        }
        val padX = fontSize * 0.4f
        val padY = fontSize * 0.25f
        canvas.drawRRect(
            RRect.makeXYWH(x - padX, y - fontSize - padY * 0.5f, bounds.width + padX * 2, fontSize + padY * 2, 6f),
            bgPaint,
        )
        val textPaint = Paint().apply {
            mode = PaintMode.FILL
            color = ann.colorArgb
            isAntiAlias = true
        }
        canvas.drawString(ann.text, x, y, font, textPaint)
    }

    private fun normalizedRect(l: Float, t: Float, r: Float, b: Float, w: Int, h: Int): Rect {
        val x0 = min(l, r) * w
        val y0 = min(t, b) * h
        val x1 = max(l, r) * w
        val y1 = max(t, b) * h
        return Rect.makeLTRB(x0, y0, max(x0 + 2f, x1), max(y0 + 2f, y1))
    }
}
