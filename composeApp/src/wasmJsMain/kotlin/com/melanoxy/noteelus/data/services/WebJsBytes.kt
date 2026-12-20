package com.melanoxy.noteelus.data.services

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsAllocUint8Array(size: Int): JsAny = js("new Uint8Array(size)")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsSetUint8Byte(arr: JsAny, index: Int, value: Int): Unit = js("{ arr[index] = value & 0xff; }")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsGetUint8Byte(arr: JsAny, index: Int): Int = js("arr[index] | 0")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsUint8ArrayLength(arr: JsAny): Int = js("arr.length | 0")

@OptIn(ExperimentalWasmJsInterop::class)
internal fun ByteArray.toJsUint8Array(): JsAny {
    val arr = jsAllocUint8Array(size)
    for (i in indices) {
        jsSetUint8Byte(arr, i, this[i].toInt() and 0xFF)
    }
    return arr
}

@OptIn(ExperimentalWasmJsInterop::class)
internal fun JsAny.toKotlinByteArray(): ByteArray {
    val len = jsUint8ArrayLength(this)
    return ByteArray(len) { i -> jsGetUint8Byte(this, i).toByte() }
}

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsCreateBlobUrl(bytes: JsAny, mimeType: String): String = js(
    "URL.createObjectURL(new Blob([bytes], { type: mimeType || 'application/octet-stream' }))"
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsRevokeBlobUrl(url: String): Unit = js(
    "(function() { try { if (url) URL.revokeObjectURL(url); } catch (e) {} })()"
)
