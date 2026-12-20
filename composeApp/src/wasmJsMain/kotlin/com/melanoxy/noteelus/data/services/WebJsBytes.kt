package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

private const val SMALL_COPY_THRESHOLD = 4096
// Multiple of 3 bytes so each chunk encodes to Base64 without internal padding
private const val B64_CHUNK_BYTES = 786_432 // 768 KiB

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsAllocUint8Array(size: Int): JsAny = js("new Uint8Array(size)")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsSetUint8Byte(arr: JsAny, index: Int, value: Int): Unit = js("{ arr[index] = value & 0xff; }")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsGetUint8Byte(arr: JsAny, index: Int): Int = js("arr[index] | 0")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsUint8ArrayLength(arr: JsAny): Int = js("arr.length | 0")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsDecodeBase64ChunkInto(dst: JsAny, offset: Int, b64: String): Unit = js(
    """
    (function() {
        if (typeof Uint8Array.fromBase64 === 'function') {
            var decoded = Uint8Array.fromBase64(b64);
            dst.set(decoded, offset);
            return;
        }
        var bin = atob(b64);
        var len = bin.length;
        for (var i = 0; i < len; i++) {
            dst[offset + i] = bin.charCodeAt(i);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsEncodeBase64ChunkFrom(src: JsAny, start: Int, end: Int): String = js(
    """
    (function() {
        var slice = src.subarray(start, end);
        if (typeof slice.toBase64 === 'function') {
            return slice.toBase64();
        }
        var parts = [];
        var step = 32768;
        for (var i = 0; i < slice.length; i += step) {
            var sub = slice.subarray(i, Math.min(slice.length, i + step));
            parts.push(String.fromCharCode.apply(null, sub));
        }
        return btoa(parts.join(''));
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsNewBlobParts(): JsAny = js("[]")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsPushBase64BlobPart(parts: JsAny, b64: String): Unit = js(
    """
    (function() {
        if (typeof Uint8Array.fromBase64 === 'function') {
            parts.push(Uint8Array.fromBase64(b64));
            return;
        }
        var bin = atob(b64);
        var len = bin.length;
        var chunk = new Uint8Array(len);
        for (var i = 0; i < len; i++) {
            chunk[i] = bin.charCodeAt(i);
        }
        parts.push(chunk);
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsCreateBlobUrlFromParts(parts: JsAny, mimeType: String): String = js(
    "URL.createObjectURL(new Blob(parts, { type: mimeType || 'application/octet-stream' }))"
)

@OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)
internal fun ByteArray.toJsUint8Array(): JsAny {
    val arr = jsAllocUint8Array(size)
    if (size <= SMALL_COPY_THRESHOLD) {
        for (i in indices) {
            jsSetUint8Byte(arr, i, this[i].toInt() and 0xFF)
        }
        return arr
    }
    var offset = 0
    while (offset < size) {
        val end = minOf(size, offset + B64_CHUNK_BYTES)
        val b64 = Base64.encode(this, offset, end)
        jsDecodeBase64ChunkInto(arr, offset, b64)
        offset = end
    }
    return arr
}

/**
 * Builds a browser `blob:` URL from a Kotlin [ByteArray] chunk by chunk so large media files
 * never require a huge contiguous JS Uint8Array allocation alongside the Wasm heap.
 */
@OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)
internal fun ByteArray.toBlobUrlChunked(mimeType: String): String {
    val parts = jsNewBlobParts()
    var offset = 0
    while (offset < size) {
        val end = minOf(size, offset + B64_CHUNK_BYTES)
        val b64 = Base64.encode(this, offset, end)
        jsPushBase64BlobPart(parts, b64)
        offset = end
    }
    return jsCreateBlobUrlFromParts(parts, mimeType)
}

@OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)
internal fun JsAny.toKotlinByteArray(): ByteArray {
    val len = jsUint8ArrayLength(this)
    if (len <= SMALL_COPY_THRESHOLD) {
        return ByteArray(len) { i -> jsGetUint8Byte(this, i).toByte() }
    }
    val out = ByteArray(len)
    var offset = 0
    while (offset < len) {
        val end = minOf(len, offset + B64_CHUNK_BYTES)
        val b64 = jsEncodeBase64ChunkFrom(this, offset, end)
        val chunk = Base64.decode(b64)
        chunk.copyInto(out, offset)
        offset = end
    }
    return out
}

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsCreateBlobUrl(bytes: JsAny, mimeType: String): String = js(
    "URL.createObjectURL(new Blob([bytes], { type: mimeType || 'application/octet-stream' }))"
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsRevokeBlobUrl(url: String): Unit = js(
    "(function() { try { if (url) URL.revokeObjectURL(url); } catch (e) {} })()"
)

internal fun rgbaBytesToImageBitmap(rgba: ByteArray, width: Int, height: Int): ImageBitmap? {
    if (width <= 0 || height <= 0 || rgba.size < width * height * 4) return null
    return runCatching {
        val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        Bitmap().apply {
            allocPixels(info)
            installPixels(info, rgba, width * 4)
        }.asComposeImageBitmap()
    }.getOrNull()
}
