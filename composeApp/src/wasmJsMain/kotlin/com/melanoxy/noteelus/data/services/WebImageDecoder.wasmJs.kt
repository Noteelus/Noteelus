package com.melanoxy.noteelus.data.services

import coil3.ComponentRegistry
import coil3.EventListener
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.Dimension
import coil3.size.isOriginal
import coil3.size.pxOrElse
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.coroutines.resume
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.math.roundToInt

private const val MAX_WEB_DECODED_SIDE = 4_096
private val WEB_DOWNSCALE_SAMPLING = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsLogImageError(data: String, message: String): Unit = js(
    "(function() { try { console.warn('[Noteelus Image]', data, message); } catch (_) {} })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsLogMediaDiagnostic(message: String): Unit = js(
    "(function() { try { console.error('[Noteelus Media]', message); } catch (_) {} })()"
)

// Browser-native fallback for formats Skia Wasm doesn't bundle codecs for (e.g. AVIF / HEIC on Safari / SVG).
// Uses a standard main-thread HTMLImageElement + <canvas> (no OffscreenCanvas, no WebWorker, no
// createImageBitmap resize options) so it works uniformly across Chrome, Safari, Firefox, and Edge.
@OptIn(ExperimentalWasmJsInterop::class)
private fun jsDecodeImageViaBrowserCanvas(
    bytes: JsAny,
    maxWidth: Int,
    maxHeight: Int,
    scaleFill: Boolean,
    onDone: (rgba: JsAny?, width: Int, height: Int, srcWidth: Int, srcHeight: Int) -> Unit,
): Unit = js(
    """
    (function() {
        var url = null;
        try {
            var blob = new Blob([bytes]);
            url = URL.createObjectURL(blob);
            var img = new Image();
            img.decoding = 'async';
            img.onload = function() {
                try {
                    var sw = img.naturalWidth || img.width || 0;
                    var sh = img.naturalHeight || img.height || 0;
                    if (sw <= 0 || sh <= 0) {
                        URL.revokeObjectURL(url);
                        onDone(null, 0, 0, 0, 0);
                        return;
                    }
                    var mw = (maxWidth > 0) ? Math.min(maxWidth, 4096) : 4096;
                    var mh = (maxHeight > 0) ? Math.min(maxHeight, 4096) : 4096;
                    var wMul = mw / sw;
                    var hMul = mh / sh;
                    var mul;
                    if (maxWidth > 0 && maxHeight > 0) {
                        mul = scaleFill ? Math.max(wMul, hMul) : Math.min(wMul, hMul);
                    } else if (maxWidth > 0) {
                        mul = wMul;
                    } else if (maxHeight > 0) {
                        mul = hMul;
                    } else {
                        mul = Math.min(wMul, hMul);
                    }
                    if (!isFinite(mul) || mul <= 0) mul = 1;
                    if (mul > 1) mul = 1;
                    var dw = Math.max(1, Math.min(4096, Math.round(sw * mul)));
                    var dh = Math.max(1, Math.min(4096, Math.round(sh * mul)));
                    var canvas = document.createElement('canvas');
                    canvas.width = dw;
                    canvas.height = dh;
                    var ctx = canvas.getContext('2d', { willReadFrequently: true });
                    if (!ctx) {
                        URL.revokeObjectURL(url);
                        onDone(null, 0, 0, sw, sh);
                        return;
                    }
                    ctx.imageSmoothingEnabled = true;
                    ctx.imageSmoothingQuality = 'high';
                    ctx.drawImage(img, 0, 0, dw, dh);
                    var rgba = new Uint8Array(ctx.getImageData(0, 0, dw, dh).data.buffer);
                    URL.revokeObjectURL(url);
                    onDone(rgba, dw, dh, sw, sh);
                } catch (_) {
                    try { if (url) URL.revokeObjectURL(url); } catch (__) {}
                    onDone(null, 0, 0, 0, 0);
                }
            };
            img.onerror = function() {
                try { if (url) URL.revokeObjectURL(url); } catch (_) {}
                onDone(null, 0, 0, 0, 0);
            };
            img.src = url;
        } catch (_) {
            try { if (url) URL.revokeObjectURL(url); } catch (__) {}
            onDone(null, 0, 0, 0, 0);
        }
    })()
    """
)

private fun targetDimensions(srcWidth: Int, srcHeight: Int, options: Options): Pair<Int, Int> {
    if (options.size.isOriginal) {
        val capMul = minOf(1.0, MAX_WEB_DECODED_SIDE.toDouble() / maxOf(srcWidth, srcHeight).toDouble())
        return (srcWidth * capMul).roundToInt().coerceAtLeast(1) to
            (srcHeight * capMul).roundToInt().coerceAtLeast(1)
    }
    val dstW = options.size.width.pxOrElse { Int.MAX_VALUE }
    val dstH = options.size.height.pxOrElse { Int.MAX_VALUE }
    val rawMul = DecodeUtils.computeSizeMultiplier(
        srcWidth = srcWidth,
        srcHeight = srcHeight,
        dstWidth = dstW,
        dstHeight = dstH,
        scale = options.scale,
    )
    val capMul = MAX_WEB_DECODED_SIDE.toDouble() / maxOf(srcWidth, srcHeight).toDouble()
    val mul = minOf(1.0, minOf(rawMul, capMul)).coerceAtLeast(1e-6)
    val w = (srcWidth * mul).roundToInt().coerceIn(1, MAX_WEB_DECODED_SIDE)
    val h = (srcHeight * mul).roundToInt().coerceIn(1, MAX_WEB_DECODED_SIDE)
    return w to h
}

/**
 * Direct Skia + HTML `<canvas>` fallback decoder for Coil 3 on WasmJS.
 * Bypasses Coil 3.6.3's experimental `Blob` WebWorker + `OffscreenCanvas` + `createImageBitmap({ resizeWidth })`
 * decoder which fails on Safari/Firefox and certain image encodings, leaving tiles stuck on placeholders.
 */
private class WebDirectImageDecoder(
    private val result: SourceFetchResult,
    private val options: Options,
) : Decoder {

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun decode(): DecodeResult {
        val bytes = result.source.source().use { it.readByteArray() }
        if (bytes.isEmpty()) throw IllegalStateException("Empty image bytes")

        val skiaImage = runCatching { Image.makeFromEncoded(bytes) }.getOrNull()
        if (skiaImage != null) {
            try {
                val srcW = skiaImage.width
                val srcH = skiaImage.height
                if (srcW <= 0 || srcH <= 0) throw IllegalStateException("Invalid Skia image dimensions ${srcW}x${srcH}")
                val (dstW, dstH) = targetDimensions(srcW, srcH, options)
                val bitmap = Bitmap()
                bitmap.allocPixels(ImageInfo.makeN32Premul(dstW, dstH))
                val canvas = Canvas(bitmap)
                val paint = Paint().apply { isAntiAlias = true }
                try {
                    val sampling = if (dstW < srcW || dstH < srcH) WEB_DOWNSCALE_SAMPLING else SamplingMode.LINEAR
                    canvas.drawImageRect(
                        image = skiaImage,
                        src = Rect.makeWH(srcW.toFloat(), srcH.toFloat()),
                        dst = Rect.makeWH(dstW.toFloat(), dstH.toFloat()),
                        samplingMode = sampling,
                        paint = paint,
                        strict = true,
                    )
                } finally {
                    paint.close()
                    canvas.close()
                }
                bitmap.setImmutable()
                return DecodeResult(
                    image = bitmap.asImage(shareable = true),
                    isSampled = dstW < srcW || dstH < srcH,
                )
            } finally {
                skiaImage.close()
            }
        }

        // Fallback to native browser <img> + <canvas> (handles AVIF, HEIC on Safari, SVG, etc.)
        val reqW = (options.size.width as? Dimension.Pixels)?.px ?: 0
        val reqH = (options.size.height as? Dimension.Pixels)?.px ?: 0
        val scaleFill = options.scale == coil3.size.Scale.FILL
        val decoded = suspendCancellableCoroutine<BrowserDecodedRgba?> { cont ->
            jsDecodeImageViaBrowserCanvas(
                bytes = bytes.toJsUint8Array(),
                maxWidth = reqW,
                maxHeight = reqH,
                scaleFill = scaleFill,
            ) { rgbaJs, w, h, sw, sh ->
                if (!cont.isActive) return@jsDecodeImageViaBrowserCanvas
                if (rgbaJs == null || w <= 0 || h <= 0) {
                    cont.resume(null)
                } else {
                    cont.resume(BrowserDecodedRgba(rgbaJs.toKotlinByteArray(), w, h, sw, sh))
                }
            }
        } ?: throw IllegalStateException("Unable to decode image (${bytes.size} bytes)")

        val bitmap = Bitmap()
        val info = ImageInfo(
            width = decoded.width,
            height = decoded.height,
            colorType = ColorType.RGBA_8888,
            alphaType = ColorAlphaType.UNPREMUL,
            colorSpace = ColorSpace.sRGB,
        )
        bitmap.allocPixels(info)
        if (!bitmap.installPixels(info, decoded.rgba, decoded.width * 4)) {
            bitmap.close()
            throw IllegalStateException("Failed to install decoded RGBA pixels (${decoded.width}x${decoded.height})")
        }
        bitmap.setImmutable()
        return DecodeResult(
            image = bitmap.asImage(shareable = true),
            isSampled = decoded.width < decoded.srcWidth || decoded.height < decoded.srcHeight,
        )
    }

    private class BrowserDecodedRgba(
        val rgba: ByteArray,
        val width: Int,
        val height: Int,
        val srcWidth: Int,
        val srcHeight: Int,
    )

    object Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder = WebDirectImageDecoder(result, options)
    }
}

internal actual fun ComponentRegistry.Builder.addWebImageDecoder() {
    add(WebDirectImageDecoder.Factory)
}

internal actual fun ImageLoader.Builder.configureWebImageLoader() {
    fileSystem(platformFileSystem)
    eventListener(object : EventListener() {
        override fun onError(request: ImageRequest, result: ErrorResult) {
            val dataDesc = request.data.toString().substringAfterLast('/')
            val msg = result.throwable.message ?: result.throwable::class.simpleName ?: "error"
            jsLogImageError(dataDesc, msg)
        }
    })
}

internal actual fun platformLogMediaDiagnostic(message: String) {
    jsLogMediaDiagnostic(message)
}
