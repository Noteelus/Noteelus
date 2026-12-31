package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import kotlin.math.roundToInt

private const val MAX_IOS_COMIC_DIM = 4_096
private val IOS_COMIC_SAMPLING = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

actual fun decodeComicImageBitmap(bytes: ByteArray, maxWidthPx: Int): ComicPageImage? {
    if (bytes.isEmpty()) return null
    return runCatching {
        val src = Image.makeFromEncoded(bytes)
        try {
            val sw = src.width
            val sh = src.height
            if (sw <= 0 || sh <= 0) return null
            val limitW = if (maxWidthPx > 0) minOf(maxWidthPx, MAX_IOS_COMIC_DIM) else MAX_IOS_COMIC_DIM
            val scaleW = if (sw > limitW) limitW.toFloat() / sw else 1f
            val scaleH = if (sh > MAX_IOS_COMIC_DIM) MAX_IOS_COMIC_DIM.toFloat() / sh else 1f
            val scale = minOf(scaleW, scaleH)
            if (scale >= 0.99f) {
                return@runCatching ComicPageImage(src.toComposeImageBitmap(), sw, sh)
            }
            val tw = (sw * scale).roundToInt().coerceAtLeast(1)
            val th = (sh * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap()
            bmp.allocPixels(ImageInfo(tw, th, ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB))
            val canvas = Canvas(bmp)
            val paint = Paint().apply { isAntiAlias = true }
            try {
                canvas.drawImageRect(
                    src,
                    Rect.makeWH(sw.toFloat(), sh.toFloat()),
                    Rect.makeWH(tw.toFloat(), th.toFloat()),
                    IOS_COMIC_SAMPLING,
                    paint,
                    true,
                )
            } finally {
                paint.close()
                canvas.close()
            }
            bmp.setImmutable()
            ComicPageImage(bmp.asComposeImageBitmap(), tw, th)
        } finally {
            src.close()
        }
    }.getOrNull()
}

actual fun encodeComicBitmapToJpeg(
    bitmap: ImageBitmap,
    normalizedCrop: ComposeRect?,
    quality: Int,
): ByteArray? = runCatching {
    val skiaBmp = bitmap.asSkiaBitmap()
    val sw = skiaBmp.width
    val sh = skiaBmp.height
    if (sw <= 0 || sh <= 0) return@runCatching null
    val crop = normalizedCrop ?: ComposeRect(0f, 0f, 1f, 1f)
    val left = (crop.left.coerceIn(0f, 1f) * sw).roundToInt().coerceIn(0, sw - 1)
    val top = (crop.top.coerceIn(0f, 1f) * sh).roundToInt().coerceIn(0, sh - 1)
    val right = (crop.right.coerceIn(0f, 1f) * sw).roundToInt().coerceIn(left + 1, sw)
    val bottom = (crop.bottom.coerceIn(0f, 1f) * sh).roundToInt().coerceIn(top + 1, sh)
    val cw = right - left
    val ch = bottom - top
    val srcImg = Image.makeFromBitmap(skiaBmp)
    try {
        val outImg = if (left == 0 && top == 0 && cw == sw && ch == sh) {
            srcImg
        } else {
            val outBmp = Bitmap()
            outBmp.allocPixels(ImageInfo(cw, ch, ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB))
            val canvas = Canvas(outBmp)
            val paint = Paint().apply { isAntiAlias = true }
            try {
                canvas.drawImageRect(
                    srcImg,
                    Rect.makeXYWH(left.toFloat(), top.toFloat(), cw.toFloat(), ch.toFloat()),
                    Rect.makeWH(cw.toFloat(), ch.toFloat()),
                    IOS_COMIC_SAMPLING,
                    paint,
                    true,
                )
            } finally {
                paint.close()
                canvas.close()
            }
            outBmp.setImmutable()
            Image.makeFromBitmap(outBmp)
        }
        try {
            outImg.encodeToData(EncodedImageFormat.JPEG, quality.coerceIn(40, 100))?.bytes
        } finally {
            if (outImg !== srcImg) outImg.close()
        }
    } finally {
        srcImg.close()
    }
}.getOrNull()

actual fun downscaleComicJpeg(
    bytes: ByteArray,
    maxWidthPx: Int,
    quality: Int,
): ByteArray? {
    if (bytes.isEmpty() || maxWidthPx <= 0) return null
    return runCatching {
        val src = Image.makeFromEncoded(bytes)
        try {
            val sw = src.width
            val sh = src.height
            if (sw <= 0 || sh <= 0 || sw <= maxWidthPx) return@runCatching null
            val scale = maxWidthPx.toFloat() / sw
            val tw = maxWidthPx.coerceAtLeast(1)
            val th = (sh * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap()
            try {
                bmp.allocPixels(ImageInfo(tw, th, ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB))
                val canvas = Canvas(bmp)
                val paint = Paint().apply { isAntiAlias = true }
                try {
                    canvas.drawImageRect(
                        src,
                        Rect.makeWH(sw.toFloat(), sh.toFloat()),
                        Rect.makeWH(tw.toFloat(), th.toFloat()),
                        IOS_COMIC_SAMPLING,
                        paint,
                        true,
                    )
                } finally {
                    paint.close()
                    canvas.close()
                }
                bmp.setImmutable()
                val outImg = Image.makeFromBitmap(bmp)
                try {
                    val data = outImg.encodeToData(EncodedImageFormat.JPEG, quality.coerceIn(40, 100))
                    try {
                        data?.bytes
                    } finally {
                        data?.close()
                    }
                } finally {
                    outImg.close()
                }
            } finally {
                bmp.close()
            }
        } finally {
            src.close()
        }
    }.getOrNull()
}

actual fun blurComicImageBitmap(
    bitmap: ImageBitmap,
    radiusPx: Float,
    targetAspect: Float,
    maxDimPx: Int,
    targetDisplayWidthPx: Float,
): ImageBitmap? {
    if (!radiusPx.isFinite() || radiusPx <= 0f || maxDimPx <= 0) return null
    return runCatching {
        val skiaBmp = bitmap.asSkiaBitmap()
        val sw = skiaBmp.width
        val sh = skiaBmp.height
        if (sw <= 0 || sh <= 0) return@runCatching null

        val srcAspect = sw.toFloat() / sh.toFloat()
        val cropX: Float
        val cropY: Float
        val cropW: Float
        val cropH: Float
        if (targetAspect.isFinite() && targetAspect > 0f) {
            if (srcAspect > targetAspect) {
                cropH = sh.toFloat()
                cropW = (sh * targetAspect).coerceAtMost(sw.toFloat())
                cropX = (sw - cropW) * 0.5f
                cropY = 0f
            } else if (srcAspect < targetAspect) {
                cropW = sw.toFloat()
                cropH = (sw / targetAspect).coerceAtMost(sh.toFloat())
                cropX = 0f
                cropY = (sh - cropH) * 0.5f
            } else {
                cropX = 0f
                cropY = 0f
                cropW = sw.toFloat()
                cropH = sh.toFloat()
            }
        } else {
            cropX = 0f
            cropY = 0f
            cropW = sw.toFloat()
            cropH = sh.toFloat()
        }
        if (cropW <= 0f || cropH <= 0f) return@runCatching null

        val cappedMaxDim = maxDimPx.coerceAtLeast(16)
        val longestCrop = maxOf(cropW, cropH)
        val cropScale = if (longestCrop > cappedMaxDim) cappedMaxDim / longestCrop else 1f
        val tw = (cropW * cropScale).roundToInt().coerceAtLeast(1)
        val th = (cropH * cropScale).roundToInt().coerceAtLeast(1)
        val downscaleRatio = if (targetDisplayWidthPx.isFinite() && targetDisplayWidthPx > 0f) {
            tw.toFloat() / targetDisplayWidthPx
        } else {
            tw.toFloat() / cropW
        }
        val scaledSigma = (0.57735f * radiusPx + 0.5f) * downscaleRatio

        val srcImg = Image.makeFromBitmap(skiaBmp)
        try {
            val croppedBmp = Bitmap()
            try {
                croppedBmp.allocPixels(ImageInfo(tw, th, ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB))
                val cropCanvas = Canvas(croppedBmp)
                val cropPaint = Paint().apply { isAntiAlias = true }
                try {
                    cropCanvas.drawImageRect(
                        srcImg,
                        Rect.makeXYWH(cropX, cropY, cropW, cropH),
                        Rect.makeWH(tw.toFloat(), th.toFloat()),
                        IOS_COMIC_SAMPLING,
                        cropPaint,
                        true,
                    )
                } finally {
                    cropPaint.close()
                    cropCanvas.close()
                }
                croppedBmp.setImmutable()

                val croppedImg = Image.makeFromBitmap(croppedBmp)
                try {
                    val outBmp = Bitmap()
                    var outTransferred = false
                    try {
                        outBmp.allocPixels(ImageInfo(tw, th, ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB))
                        val blurCanvas = Canvas(outBmp)
                        val blurFilter = ImageFilter.makeBlur(scaledSigma, scaledSigma, FilterTileMode.CLAMP)
                        val blurPaint = Paint().apply {
                            isAntiAlias = true
                            imageFilter = blurFilter
                        }
                        try {
                            blurCanvas.drawImageRect(
                                croppedImg,
                                Rect.makeWH(tw.toFloat(), th.toFloat()),
                                Rect.makeWH(tw.toFloat(), th.toFloat()),
                                IOS_COMIC_SAMPLING,
                                blurPaint,
                                true,
                            )
                        } finally {
                            blurPaint.close()
                            blurFilter.close()
                            blurCanvas.close()
                        }
                        outBmp.setImmutable()
                        val result = outBmp.asComposeImageBitmap()
                        outTransferred = true
                        result
                    } finally {
                        if (!outTransferred) outBmp.close()
                    }
                } finally {
                    croppedImg.close()
                }
            } finally {
                croppedBmp.close()
            }
        } finally {
            srcImg.close()
        }
    }.getOrNull()
}
