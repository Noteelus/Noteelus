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
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import kotlin.math.roundToInt

private const val MAX_WEB_COMIC_DIM = 4_096
private val WEB_COMIC_SAMPLING = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

actual fun decodeComicImageBitmap(bytes: ByteArray, maxWidthPx: Int): ComicPageImage? {
    if (bytes.isEmpty()) return null
    return runCatching {
        val src = Image.makeFromEncoded(bytes)
        try {
            val sw = src.width
            val sh = src.height
            if (sw <= 0 || sh <= 0) return null
            val limitW = if (maxWidthPx > 0) minOf(maxWidthPx, MAX_WEB_COMIC_DIM) else MAX_WEB_COMIC_DIM
            val scaleW = if (sw > limitW) limitW.toFloat() / sw else 1f
            val scaleH = if (sh > MAX_WEB_COMIC_DIM) MAX_WEB_COMIC_DIM.toFloat() / sh else 1f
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
                    WEB_COMIC_SAMPLING,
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
                    WEB_COMIC_SAMPLING,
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
        val sw: Int
        val sh: Int
        try {
            sw = src.width
            sh = src.height
        } finally {
            src.close()
        }
        if (sw <= 0 || sh <= 0 || sw <= maxWidthPx) return@runCatching null
        val decoded = decodeComicImageBitmap(bytes, maxWidthPx = maxWidthPx) ?: return@runCatching null
        encodeComicBitmapToJpeg(decoded.picture, quality = quality)
    }.getOrNull()
}

actual fun blurComicImageBitmap(
    bitmap: ImageBitmap,
    radiusPx: Float,
    targetAspect: Float,
    maxDimPx: Int,
    targetDisplayWidthPx: Float,
): ImageBitmap? = null
