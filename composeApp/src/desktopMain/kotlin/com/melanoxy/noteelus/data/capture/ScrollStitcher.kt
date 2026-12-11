package com.melanoxy.noteelus.data.capture

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.math.abs

class ScrollFrame(
    val width: Int,
    val height: Int,
    /** BGRA 32-bit pixels packed as `width * height` ints or BGRA byte array converted to ARGB ints. */
    val pixels: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "Frame dimensions must be positive" }
        require(pixels.size >= width * height) { "Pixel buffer too small" }
    }

    companion object {
        fun fromBgraBytes(width: Int, height: Int, bgra: ByteArray): ScrollFrame {
            val count = width * height
            val ints = IntArray(count)
            for (i in 0 until count) {
                val o = i * 4
                val b = bgra[o].toInt() and 0xFF
                val g = bgra[o + 1].toInt() and 0xFF
                val r = bgra[o + 2].toInt() and 0xFF
                val a = bgra[o + 3].toInt() and 0xFF
                ints[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            return ScrollFrame(width, height, ints)
        }
    }
}

sealed interface StitchStepResult {
    data class Initialized(val totalHeight: Int) : StitchStepResult
    data class Appended(val dy: Int, val totalHeight: Int) : StitchStepResult
    data class Unchanged(val totalHeight: Int) : StitchStepResult
    data class NoMatch(val totalHeight: Int) : StitchStepResult
    data class LimitReached(val totalHeight: Int) : StitchStepResult
}

class ScrollStitcher(
    private val maxTotalHeight: Int = 25_000,
) {
    private var frameWidth: Int = 0
    private var frameHeight: Int = 0
    private var firstFrame: ScrollFrame? = null
    private var prevFrame: ScrollFrame? = null
    private var latestFrame: ScrollFrame? = null

    private var stickyTop: Int = 0
    private var stickyBottom: Int = 0
    private var stickyDetected: Boolean = false

    // Dynamic body rows stored sequentially (each row is IntArray of length frameWidth)
    private val bodyRows = ArrayList<IntArray>()

    val width: Int get() = frameWidth
    val currentTotalHeight: Int
        get() = if (firstFrame == null) 0 else stickyTop + bodyRows.size + stickyBottom

    fun addFrame(frame: ScrollFrame): StitchStepResult {
        if (firstFrame == null) {
            frameWidth = frame.width
            frameHeight = frame.height
            firstFrame = frame
            prevFrame = frame
            latestFrame = frame
            for (y in 0 until frame.height) {
                bodyRows += rowCopy(frame, y)
            }
            return StitchStepResult.Initialized(currentTotalHeight)
        }

        if (frame.width != frameWidth || frame.height != frameHeight) {
            return StitchStepResult.NoMatch(currentTotalHeight)
        }
        val prev = prevFrame ?: return StitchStepResult.NoMatch(currentTotalHeight)

        if (framesEqual(prev, frame)) {
            return StitchStepResult.Unchanged(currentTotalHeight)
        }

        // On first actual change, detect sticky header/footer bands (capped to 25% each)
        if (!stickyDetected) {
            val maxMargin = (frameHeight / 4).coerceAtLeast(0)
            var top = 0
            while (top < maxMargin && rowsClose(prev, top, frame, top)) {
                top++
            }
            var bottom = 0
            while (bottom < maxMargin &&
                (frameHeight - 1 - bottom) > top + 32 &&
                rowsClose(prev, frameHeight - 1 - bottom, frame, frameHeight - 1 - bottom)
            ) {
                bottom++
            }
            if (top >= 4) stickyTop = top
            if (bottom >= 4) stickyBottom = bottom
            if (stickyTop > 0 || stickyBottom > 0) {
                // Trim initial stickyTop / stickyBottom from bodyRows since they are composited once at top/bottom
                val initialBody = ArrayList<IntArray>((frameHeight - stickyTop - stickyBottom).coerceAtLeast(0))
                for (y in stickyTop until (frameHeight - stickyBottom)) {
                    initialBody += rowCopy(firstFrame!!, y)
                }
                bodyRows.clear()
                bodyRows.addAll(initialBody)
            }
            stickyDetected = true
        }

        val dynStart = stickyTop
        val dynEnd = frameHeight - stickyBottom
        val dynHeight = dynEnd - dynStart
        if (dynHeight < 24) {
            return StitchStepResult.NoMatch(currentTotalHeight)
        }

        val dy = findScrollOffset(prev, frame, dynStart, dynEnd)
        if (dy == 0) {
            return StitchStepResult.Unchanged(currentTotalHeight)
        }
        if (dy < 0) {
            return StitchStepResult.NoMatch(currentTotalHeight)
        }

        val currentHeight = currentTotalHeight
        if (currentHeight >= maxTotalHeight) {
            return StitchStepResult.LimitReached(currentHeight)
        }

        val allowedAppend = (maxTotalHeight - currentHeight).coerceAtMost(dy)
        val appendStartY = dynEnd - dy
        for (i in 0 until allowedAppend) {
            val srcY = appendStartY + i
            if (srcY in dynStart until dynEnd) {
                bodyRows += rowCopy(frame, srcY)
            }
        }
        prevFrame = frame
        latestFrame = frame
        return StitchStepResult.Appended(allowedAppend, currentTotalHeight)
    }

    fun buildCombinedPixels(): IntArray? {
        val first = firstFrame ?: return null
        val last = latestFrame ?: first
        val totalH = currentTotalHeight
        if (totalH <= 0 || frameWidth <= 0) return null
        val out = IntArray(frameWidth * totalH)
        var dstRow = 0
        for (y in 0 until stickyTop) {
            System.arraycopy(first.pixels, y * frameWidth, out, dstRow * frameWidth, frameWidth)
            dstRow++
        }
        for (row in bodyRows) {
            System.arraycopy(row, 0, out, dstRow * frameWidth, frameWidth)
            dstRow++
        }
        val footerStart = frameHeight - stickyBottom
        for (y in footerStart until frameHeight) {
            System.arraycopy(last.pixels, y * frameWidth, out, dstRow * frameWidth, frameWidth)
            dstRow++
        }
        return out
    }

    fun renderPngBytes(): ByteArray? {
        val pixels = buildCombinedPixels() ?: return null
        val totalH = currentTotalHeight
        val bgra = ByteArray(frameWidth * totalH * 4)
        for (i in pixels.indices) {
            val p = pixels[i]
            val o = i * 4
            bgra[o] = (p and 0xFF).toByte()
            bgra[o + 1] = ((p ushr 8) and 0xFF).toByte()
            bgra[o + 2] = ((p ushr 16) and 0xFF).toByte()
            bgra[o + 3] = ((p ushr 24) and 0xFF).toByte()
        }
        val bitmap = Bitmap()
        val info = ImageInfo(frameWidth, totalH, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        bitmap.allocPixels(info)
        bitmap.installPixels(info, bgra, frameWidth * 4)
        val image = Image.makeFromBitmap(bitmap)
        return image.encodeToData(EncodedImageFormat.PNG)?.bytes
    }

    private fun findScrollOffset(
        prev: ScrollFrame,
        curr: ScrollFrame,
        dynStart: Int,
        dynEnd: Int,
    ): Int {
        val dynHeight = dynEnd - dynStart
        // Match a strip near the top of curr's dynamic zone against rows in prev's dynamic zone shifted down by dy
        val templateHeight = minOf(36, dynHeight / 3).coerceAtLeast(8)
        val maxDy = dynHeight - templateHeight - 2
        if (maxDy < 2) return -1

        // Check if dy == 0 first (unchanged dynamic area even if cursor blinked)
        if (bandMad(prev, dynStart + dynHeight / 4, curr, dynStart + dynHeight / 4, minOf(48, dynHeight / 2)) <= 3.5) {
            return 0
        }

        // Template is at the top of curr's dynamic zone [dynStart .. dynStart + templateHeight)
        val currTemplateY = dynStart + 2
        var bestDy = -1
        var bestMad = Double.MAX_VALUE

        for (dy in 2..maxDy) {
            val prevY = currTemplateY + dy
            if (prevY + templateHeight > dynEnd) break
            val mad = bandMad(prev, prevY, curr, currTemplateY, templateHeight)
            if (mad < bestMad) {
                bestMad = mad
                bestDy = dy
                if (mad < 1.5) break
            }
        }
        if (bestDy <= 0 || bestMad > 16.0) return -1

        // Verify with a second strip lower down in the overlap region when enough overlap remains
        val overlapH = dynHeight - bestDy
        if (overlapH >= templateHeight * 2 + 8) {
            val checkOffset = overlapH / 2
            val verifyMad = bandMad(
                prev, dynStart + bestDy + checkOffset,
                curr, dynStart + checkOffset,
                minOf(24, overlapH - checkOffset),
            )
            if (verifyMad > 20.0) return -1
        }
        return bestDy
    }

    private fun bandMad(
        a: ScrollFrame,
        aStartY: Int,
        b: ScrollFrame,
        bStartY: Int,
        rows: Int,
    ): Double {
        if (rows <= 0) return Double.MAX_VALUE
        val stepX = (frameWidth / 32).coerceAtLeast(1)
        val stepY = (rows / 16).coerceAtLeast(1)
        var totalDiff = 0L
        var samples = 0
        var r = 0
        while (r < rows) {
            val rowA = (aStartY + r) * frameWidth
            val rowB = (bStartY + r) * frameWidth
            var x = 0
            while (x < frameWidth) {
                val pa = a.pixels[rowA + x]
                val pb = b.pixels[rowB + x]
                totalDiff += abs(((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF))
                totalDiff += abs(((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF))
                totalDiff += abs((pa and 0xFF) - (pb and 0xFF))
                samples += 3
                x += stepX
            }
            r += stepY
        }
        return if (samples == 0) Double.MAX_VALUE else totalDiff.toDouble() / samples
    }

    private fun framesEqual(a: ScrollFrame, b: ScrollFrame): Boolean {
        val step = (frameWidth * frameHeight / 1024).coerceAtLeast(1)
        var i = 0
        while (i < frameWidth * frameHeight) {
            if (a.pixels[i] != b.pixels[i]) return false
            i += step
        }
        return true
    }

    private fun rowsClose(a: ScrollFrame, ay: Int, b: ScrollFrame, by: Int): Boolean {
        val stepX = (frameWidth / 40).coerceAtLeast(1)
        var diff = 0L
        var count = 0
        var x = 0
        val offA = ay * frameWidth
        val offB = by * frameWidth
        while (x < frameWidth) {
            val pa = a.pixels[offA + x]
            val pb = b.pixels[offB + x]
            diff += abs(((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF))
            diff += abs(((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF))
            diff += abs((pa and 0xFF) - (pb and 0xFF))
            count += 3
            x += stepX
        }
        return count > 0 && (diff.toDouble() / count) <= 2.5
    }

    private fun rowCopy(frame: ScrollFrame, y: Int): IntArray {
        val row = IntArray(frameWidth)
        System.arraycopy(frame.pixels, y * frameWidth, row, 0, frameWidth)
        return row
    }
}
