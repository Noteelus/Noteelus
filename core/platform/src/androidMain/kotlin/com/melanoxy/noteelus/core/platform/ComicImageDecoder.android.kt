package com.melanoxy.noteelus.core.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

private const val MAX_ANDROID_COMIC_DIM = 4_096

actual fun decodeComicImageBitmap(bytes: ByteArray, maxWidthPx: Int): ComicPageImage? {
    if (bytes.isEmpty()) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val targetMaxW = if (maxWidthPx > 0) minOf(maxWidthPx, MAX_ANDROID_COMIC_DIM) else MAX_ANDROID_COMIC_DIM
        var inSampleSize = 1
        while ((rawW / (inSampleSize * 2)) >= targetMaxW && (rawH / (inSampleSize * 2)) >= 64) {
            inSampleSize *= 2
        }
        while ((rawW / inSampleSize) > MAX_ANDROID_COMIC_DIM || (rawH / inSampleSize) > MAX_ANDROID_COMIC_DIM) {
            inSampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val scaleW = if (decoded.width > targetMaxW) targetMaxW.toFloat() / decoded.width else 1f
        val scaleH = if (decoded.height > MAX_ANDROID_COMIC_DIM) MAX_ANDROID_COMIC_DIM.toFloat() / decoded.height else 1f
        val scale = minOf(scaleW, scaleH)
        if (scale >= 0.99f) {
            ComicPageImage(decoded.asImageBitmap(), decoded.width, decoded.height)
        } else {
            val tw = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val th = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, tw, th, true)
            if (scaled !== decoded) decoded.recycle()
            ComicPageImage(scaled.asImageBitmap(), scaled.width, scaled.height)
        }
    }.getOrNull()
}

actual fun encodeComicBitmapToJpeg(
    bitmap: ImageBitmap,
    normalizedCrop: Rect?,
    quality: Int,
): ByteArray? = runCatching {
    val src = bitmap.asAndroidBitmap()
    val sw = src.width
    val sh = src.height
    if (sw <= 0 || sh <= 0) return@runCatching null
    val crop = normalizedCrop ?: Rect(0f, 0f, 1f, 1f)
    val left = (crop.left.coerceIn(0f, 1f) * sw).roundToInt().coerceIn(0, sw - 1)
    val top = (crop.top.coerceIn(0f, 1f) * sh).roundToInt().coerceIn(0, sh - 1)
    val right = (crop.right.coerceIn(0f, 1f) * sw).roundToInt().coerceIn(left + 1, sw)
    val bottom = (crop.bottom.coerceIn(0f, 1f) * sh).roundToInt().coerceIn(top + 1, sh)
    val cw = right - left
    val ch = bottom - top
    val cropped = if (left == 0 && top == 0 && cw == sw && ch == sh) {
        src
    } else {
        Bitmap.createBitmap(src, left, top, cw, ch)
    }
    try {
        val out = ByteArrayOutputStream()
        if (!cropped.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 100), out)) return@runCatching null
        out.toByteArray()
    } finally {
        if (cropped !== src) cropped.recycle()
    }
}.getOrNull()

actual fun downscaleComicJpeg(
    bytes: ByteArray,
    maxWidthPx: Int,
    quality: Int,
): ByteArray? {
    if (bytes.isEmpty() || maxWidthPx <= 0) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0 || rawW <= maxWidthPx) return@runCatching null

        var inSampleSize = 1
        while ((rawW / (inSampleSize * 2)) >= maxWidthPx && (rawH / (inSampleSize * 2)) >= 64) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
        var scaled: Bitmap? = null
        try {
            val target = if (decoded.width > maxWidthPx) {
                val scale = maxWidthPx.toFloat() / decoded.width
                val tw = maxWidthPx.coerceAtLeast(1)
                val th = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                    if (it !== decoded) scaled = it
                }
            } else {
                decoded
            }
            val out = ByteArrayOutputStream()
            if (!target.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 100), out)) return@runCatching null
            out.toByteArray()
        } finally {
            scaled?.recycle()
            decoded.recycle()
        }
    }.getOrNull()
}

actual fun blurComicImageBitmap(
    bitmap: ImageBitmap,
    radiusPx: Float,
    targetAspect: Float,
    maxDimPx: Int,
    targetDisplayWidthPx: Float,
): ImageBitmap? = null
