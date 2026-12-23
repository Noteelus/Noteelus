package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.platform.applyExifOrientation
import com.melanoxy.noteelus.core.platform.exifOrientationSwapsDimensions
import com.melanoxy.noteelus.core.platform.readImageExifOrientation
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.math.floor
import kotlin.math.sqrt

data class DecodedRgbImage(
    val width: Int,
    val height: Int,
    val rgbBytes: ByteArray, // HWC 3 bytes/pixel (R, G, B)
)

data class Gemma4ImageInputs(
    val pixelValues: FloatArray,      // [batch * maxPatches * patchDim]
    val pixelPositionIds: LongArray,  // [batch * maxPatches * 2]
    val batchSize: Int,
    val maxPatches: Int,
    val patchDim: Int,
    val softTokensPerImage: List<Int>,
)

/**
 * Exact port of Hugging Face `Gemma4ImageProcessor` and `EmbeddingGemma2VideoProcessor`
 * (`patch_size=16`, `pooling_kernel_size=3`, aspect-ratio preserving resize divisible by 48,
 * HWC `(pH, pW, dy, dx, c)` patches, `[0, 1]` rescale, `(col, row)` position IDs with `-1` padding).
 */
object Gemma4ImagePreprocessor {

    const val PATCH_SIZE = 16
    const val POOLING_KERNEL_SIZE = 3
    const val DEFAULT_IMAGE_MAX_SOFT_TOKENS = 280
    const val DEFAULT_VIDEO_MAX_SOFT_TOKENS = 140
    const val DEFAULT_VIDEO_MAX_FRAMES = 8
    const val PATCH_DIM = PATCH_SIZE * PATCH_SIZE * 3 // 768

    fun aspectRatioPreservingSize(
        height: Int,
        width: Int,
        patchSize: Int = PATCH_SIZE,
        maxPatches: Int,
        poolingKernelSize: Int = POOLING_KERNEL_SIZE,
    ): Pair<Int, Int> {
        require(height > 0 && width > 0) { "Invalid image size: ${width}x$height" }
        val targetPx = maxPatches.toDouble() * patchSize * patchSize
        val factor = sqrt(targetPx / (height.toDouble() * width.toDouble()))
        val sideMult = poolingKernelSize * patchSize

        var targetHeight = floor((factor * height) / sideMult).toInt() * sideMult
        var targetWidth = floor((factor * width) / sideMult).toInt() * sideMult

        val maxSideLength = (maxPatches / (poolingKernelSize * poolingKernelSize)) * sideMult
        if (targetHeight == 0 && targetWidth == 0) {
            targetHeight = sideMult
            targetWidth = sideMult
        } else if (targetHeight == 0) {
            targetHeight = sideMult
            targetWidth = minOf(maxOf(1, (width / height)) * sideMult, maxSideLength)
        } else if (targetWidth == 0) {
            targetWidth = sideMult
            targetHeight = minOf(maxOf(1, (height / width)) * sideMult, maxSideLength)
        }
        return targetHeight to targetWidth
    }

    fun preprocessEncodedImage(
        encodedBytes: ByteArray,
        maxSoftTokens: Int = DEFAULT_IMAGE_MAX_SOFT_TOKENS,
    ): Gemma4ImageInputs {
        val maxPatches = maxSoftTokens * POOLING_KERNEL_SIZE * POOLING_KERNEL_SIZE
        val resized = decodeAndResizeRgb(encodedBytes, maxPatches)
        return preprocessRgbImages(listOf(resized), maxSoftTokens)
    }

    fun preprocessRgbImages(
        images: List<DecodedRgbImage>,
        maxSoftTokens: Int = DEFAULT_IMAGE_MAX_SOFT_TOKENS,
    ): Gemma4ImageInputs {
        val maxPatches = maxSoftTokens * POOLING_KERNEL_SIZE * POOLING_KERNEL_SIZE
        val batch = images.size
        val pixelValues = FloatArray(batch * maxPatches * PATCH_DIM)
        val positionIds = LongArray(batch * maxPatches * 2) { -1L }
        val softCounts = ArrayList<Int>(batch)

        for (b in images.indices) {
            val img = images[b]
            val targetSize = aspectRatioPreservingSize(img.height, img.width, PATCH_SIZE, maxPatches, POOLING_KERNEL_SIZE)
            val ready = if (img.height == targetSize.first && img.width == targetSize.second) {
                img
            } else {
                resizeRgb(img, targetSize.second, targetSize.first)
            }
            val softCount = patchifySingle(
                rgb = ready.rgbBytes,
                height = ready.height,
                width = ready.width,
                maxPatches = maxPatches,
                patchOffsetFloats = b * maxPatches * PATCH_DIM,
                posOffsetLongs = b * maxPatches * 2,
                outPatches = pixelValues,
                outPositions = positionIds,
            )
            softCounts += softCount
        }

        return Gemma4ImageInputs(
            pixelValues = pixelValues,
            pixelPositionIds = positionIds,
            batchSize = batch,
            maxPatches = maxPatches,
            patchDim = PATCH_DIM,
            softTokensPerImage = softCounts,
        )
    }

    fun sampleUniformFrames(frames: List<DecodedRgbImage>, maxFrames: Int = DEFAULT_VIDEO_MAX_FRAMES): List<DecodedRgbImage> {
        if (frames.size <= maxFrames) return frames
        if (maxFrames <= 1) return listOf(frames.first())
        val step = (frames.size - 1).toDouble() / (maxFrames - 1).toDouble()
        return List(maxFrames) { i ->
            val idx = if (i == maxFrames - 1) frames.lastIndex else floor(i * step).toInt()
            frames[idx]
        }
    }

    internal fun patchifySingle(
        rgb: ByteArray,
        height: Int,
        width: Int,
        maxPatches: Int,
        patchOffsetFloats: Int,
        posOffsetLongs: Int,
        outPatches: FloatArray,
        outPositions: LongArray,
    ): Int {
        val numPatchesH = height / PATCH_SIZE
        val numPatchesW = width / PATCH_SIZE
        val numPatches = numPatchesH * numPatchesW
        val scale = 1f / 255f

        var out = patchOffsetFloats
        for (ph in 0 until numPatchesH) {
            for (pw in 0 until numPatchesW) {
                for (dy in 0 until PATCH_SIZE) {
                    val rowOffset = ((ph * PATCH_SIZE + dy) * width + pw * PATCH_SIZE) * 3
                    for (dx in 0 until PATCH_SIZE) {
                        val src = rowOffset + dx * 3
                        outPatches[out++] = (rgb[src].toInt() and 0xFF) * scale
                        outPatches[out++] = (rgb[src + 1].toInt() and 0xFF) * scale
                        outPatches[out++] = (rgb[src + 2].toInt() and 0xFF) * scale
                    }
                }
            }
        }

        var posIdx = posOffsetLongs
        for (row in 0 until numPatchesH) {
            for (col in 0 until numPatchesW) {
                outPositions[posIdx++] = col.toLong()
                outPositions[posIdx++] = row.toLong()
            }
        }

        return numPatches / (POOLING_KERNEL_SIZE * POOLING_KERNEL_SIZE)
    }

    fun decodeAndResizeRgb(encodedBytes: ByteArray, maxPatches: Int): DecodedRgbImage {
        return Image.makeFromEncoded(encodedBytes).use { src ->
            val exif = readImageExifOrientation(encodedBytes)
            val uprightW = if (exifOrientationSwapsDimensions(exif)) src.height else src.width
            val uprightH = if (exifOrientationSwapsDimensions(exif)) src.width else src.height
            val (targetH, targetW) = aspectRatioPreservingSize(uprightH, uprightW, PATCH_SIZE, maxPatches, POOLING_KERNEL_SIZE)
            Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
                Paint().apply { isAntiAlias = true }.use { paint ->
                    val canvas = surface.canvas
                    canvas.save()
                    canvas.translate(targetW / 2f, targetH / 2f)
                    canvas.scale(targetW.toFloat() / uprightW.toFloat(), targetH.toFloat() / uprightH.toFloat())
                    applyExifOrientation(canvas, exif)
                    canvas.drawImageRect(
                        src,
                        Rect.makeWH(src.width.toFloat(), src.height.toFloat()),
                        Rect.makeXYWH(-src.width / 2f, -src.height / 2f, src.width.toFloat(), src.height.toFloat()),
                        SamplingMode.MITCHELL,
                        paint,
                        true,
                    )
                    canvas.restore()
                }
                readSurfaceRgb(surface, targetW, targetH)
            }
        }
    }

    private fun resizeRgb(srcRgb: DecodedRgbImage, targetW: Int, targetH: Int): DecodedRgbImage {
        val rgba = ByteArray(srcRgb.width * srcRgb.height * 4)
        var s = 0
        var d = 0
        while (s < srcRgb.rgbBytes.size) {
            rgba[d++] = srcRgb.rgbBytes[s++]
            rgba[d++] = srcRgb.rgbBytes[s++]
            rgba[d++] = srcRgb.rgbBytes[s++]
            rgba[d++] = 0xFF.toByte()
        }
        val srcInfo = ImageInfo(srcRgb.width, srcRgb.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        return Bitmap().use { srcBmp ->
            srcBmp.allocPixels(srcInfo)
            srcBmp.installPixels(srcInfo, rgba, srcRgb.width * 4)
            Image.makeFromBitmap(srcBmp).use { srcImg ->
                Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
                    Paint().apply { isAntiAlias = true }.use { paint ->
                        surface.canvas.drawImageRect(
                            srcImg,
                            Rect.makeWH(srcRgb.width.toFloat(), srcRgb.height.toFloat()),
                            Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                            SamplingMode.MITCHELL,
                            paint,
                            true,
                        )
                    }
                    readSurfaceRgb(surface, targetW, targetH)
                }
            }
        }
    }

    private fun readSurfaceRgb(surface: Surface, width: Int, height: Int): DecodedRgbImage {
        val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val rgba = Bitmap().use { bmp ->
            bmp.allocPixels(info)
            check(surface.readPixels(bmp, 0, 0)) { "Failed to read Skia raster pixels" }
            bmp.readPixels(info, width * 4, 0, 0)
                ?: error("Failed to extract RGBA pixel buffer")
        }
        val rgb = ByteArray(width * height * 3)
        var src = 0
        var dst = 0
        while (src + 3 < rgba.size && dst + 2 < rgb.size) {
            rgb[dst++] = rgba[src]
            rgb[dst++] = rgba[src + 1]
            rgb[dst++] = rgba[src + 2]
            src += 4
        }
        return DecodedRgbImage(width = width, height = height, rgbBytes = rgb)
    }
}
