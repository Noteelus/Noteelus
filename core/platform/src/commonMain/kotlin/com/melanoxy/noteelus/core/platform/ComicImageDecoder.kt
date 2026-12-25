package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Decodes raw encoded comic page bytes (JPEG, PNG, WebP, GIF, BMP, AVIF where supported) into a
 * Compose [ComicPageImage], optionally downscaling so the longest horizontal width does not exceed
 * [maxWidthPx] (0 = full original resolution, capped at a safe texture limit).
 */
expect fun decodeComicImageBitmap(bytes: ByteArray, maxWidthPx: Int = 0): ComicPageImage?

/**
 * Crops (optional [normalizedCrop] in `0..1` coordinates) and encodes a Compose [ImageBitmap] as
 * JPEG bytes — used for comic cover posters, panel-to-note capture, and saving individual pages.
 */
expect fun encodeComicBitmapToJpeg(
    bitmap: ImageBitmap,
    normalizedCrop: Rect? = null,
    quality: Int = 88,
): ByteArray?
