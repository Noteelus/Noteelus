package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import coil3.request.ImageRequest
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

// Skia draws a layer on the CPU here as on the Mac, so that its pixels read as they are
internal actual fun ImageBitmap.readArgb(into: IntArray, offset: Int) {
    readPixels(into, bufferOffset = offset)
}

private fun bgraBytesOf(pixels: IntArray): ByteArray {
    // Each ARGB Int as the bytes B, G, R, A that Skia reads
    val bytes = ByteArray(pixels.size * 4)
    for (index in pixels.indices) {
        val pixel = pixels[index]
        bytes[4 * index] = pixel.toByte()
        bytes[4 * index + 1] = (pixel shr 8).toByte()
        bytes[4 * index + 2] = (pixel shr 16).toByte()
        bytes[4 * index + 3] = -1
    }
    return bytes
}

// Written by Skia, as on the Mac
internal actual fun jpegOf(pixels: IntArray, width: Int, height: Int, quality: Int): ByteArray {
    val bytes = bgraBytesOf(pixels)
    val image = Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), bytes, width * 4)
    try {
        return checkNotNull(image.encodeToData(EncodedImageFormat.JPEG, quality)) { "Skia wrote no JPEG" }.bytes
    } finally {
        image.close()
    }
}

internal actual fun imageBitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    return Bitmap().apply {
        allocPixels(info)
        installPixels(info, bgraBytesOf(pixels), width * 4)
    }.asComposeImageBitmap()
}

// The Skia of iOS writes no PDF and this week no iPhone runs the app: its PDF is of pictures
internal actual val DRAWS_PDF = false

internal actual fun ContentDrawScope.recordedForPdf(): Any? = null

internal actual suspend fun drawnPdfOf(content: GraphicsLayer, recorded: Any?, raster: NoteRaster, spec: PdfPageSpec): ByteArray? = null

internal actual fun ImageRequest.Builder.drawableInPdf(): ImageRequest.Builder = this
