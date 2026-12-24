package com.melanoxy.noteelus.ui.screens.composition

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

// A layer comes back as a bitmap of the GPU, whose pixels the CPU cannot read: it is copied first
internal actual fun ImageBitmap.readArgb(into: IntArray, offset: Int) {
    val bitmap = asAndroidBitmap()
    val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    try {
        readable.getPixels(into, offset, width, 0, 0, width, height)
    } finally {
        if (readable !== bitmap) readable.recycle()
    }
}

internal actual fun jpegOf(pixels: IntArray, width: Int, height: Int, quality: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    try {
        val jpeg = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, jpeg)) { "Android wrote no JPEG" }
        return jpeg.toByteArray()
    } finally {
        bitmap.recycle()
    }
}

internal actual fun imageBitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
