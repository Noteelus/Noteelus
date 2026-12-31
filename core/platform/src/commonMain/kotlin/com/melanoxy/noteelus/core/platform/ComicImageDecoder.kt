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

/**
 * Downscales encoded image [bytes] to at most [maxWidthPx] width and re-encodes as JPEG at
 * [quality] when the source width exceeds [maxWidthPx]. Returns `null` when the source width is
 * already `<= maxWidthPx` (or invalid), allowing callers to keep the original bytes untouched.
 */
expect fun downscaleComicJpeg(
    bytes: ByteArray,
    maxWidthPx: Int = 220,
    quality: Int = 72,
): ByteArray?

/**
 * Produces an offscreen center-cropped (when [targetAspect] > 0f), downscaled, and Gaussian-blurred
 * [ImageBitmap] matching Compose's `Modifier.blur(radius)` (`sigma = 0.57735f * radiusPx + 0.5f`,
 * `FilterTileMode.CLAMP`), or `null` on platforms where UI falls back to `Modifier.blur`.
 *
 * When [targetDisplayWidthPx] > 0f, blur sigma is scaled by `outWidth / targetDisplayWidthPx` so a
 * small cover stretched across a wide container blurs with the exact same screen-space fraction as
 * `Modifier.blur(radius)` on the full-size container.
 */
expect fun blurComicImageBitmap(
    bitmap: ImageBitmap,
    radiusPx: Float,
    targetAspect: Float = 0f,
    maxDimPx: Int = 180,
    targetDisplayWidthPx: Float = 0f,
): ImageBitmap?
