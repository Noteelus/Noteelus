package com.melanoxy.noteelus.ui.components.fileKit.core

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPickFiles(
    accept: String,
    multiple: Boolean,
    onDone: (Int) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var input = document.createElement('input');
            input.type = 'file';
            if (accept && accept.length > 0) input.accept = accept;
            if (multiple) input.multiple = true;
            input.style.display = 'none';
            document.body.appendChild(input);
            var finished = false;
            function finish(files) {
                if (finished) return;
                finished = true;
                try { input.remove(); } catch (e) {}
                if (!files || files.length === 0) {
                    window.__noteelusPickedFiles = [];
                    onDone(0);
                    return;
                }
                var arr = Array.from(files);
                Promise.all(arr.map(function(f) {
                    return f.arrayBuffer().then(function(buf) {
                        return { name: f.name || 'file', bytes: new Uint8Array(buf) };
                    });
                })).then(function(loaded) {
                    window.__noteelusPickedFiles = loaded;
                    onDone(loaded.length);
                }).catch(function() {
                    window.__noteelusPickedFiles = [];
                    onDone(0);
                });
            }
            input.addEventListener('change', function() { finish(input.files); });
            input.addEventListener('cancel', function() { finish(null); });
            window.addEventListener('focus', function onFocus() {
                window.removeEventListener('focus', onFocus);
                setTimeout(function() {
                    if (!finished && (!input.files || input.files.length === 0)) {
                        finish(null);
                    }
                }, 400);
            });
            input.click();
        } catch (e) {
            window.__noteelusPickedFiles = [];
            onDone(0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPickedFileName(index: Int): String = js("(window.__noteelusPickedFiles && window.__noteelusPickedFiles[index] && window.__noteelusPickedFiles[index].name) || 'file'")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPickedFileLength(index: Int): Int = js("(window.__noteelusPickedFiles && window.__noteelusPickedFiles[index] && window.__noteelusPickedFiles[index].bytes.length) || 0")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsPickedFileByte(index: Int, offset: Int): Int = js("(window.__noteelusPickedFiles[index].bytes[offset]) | 0")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsClearPickedFiles(): Unit = js("{ window.__noteelusPickedFiles = null; }")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCreateUint8Array(size: Int): JsAny = js("new Uint8Array(size)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSetUint8(arr: JsAny, index: Int, value: Int): Unit = js("{ arr[index] = value & 0xff; }")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsTriggerDownload(bytes: JsAny, fileName: String): Unit = js(
    """
    (function() {
        try {
            var blob = new Blob([bytes], { type: 'application/octet-stream' });
            var url = URL.createObjectURL(blob);
            var a = document.createElement('a');
            a.href = url;
            a.download = fileName;
            a.style.display = 'none';
            document.body.appendChild(a);
            a.click();
            setTimeout(function() {
                try { a.remove(); } catch (e) {}
                try { URL.revokeObjectURL(url); } catch (e) {}
            }, 2000);
        } catch (e) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun triggerBrowserDownload(fileName: String, bytes: ByteArray) {
    val arr = jsCreateUint8Array(bytes.size)
    for (i in bytes.indices) {
        jsSetUint8(arr, i, bytes[i].toInt() and 0xFF)
    }
    jsTriggerDownload(arr, fileName)
}

actual object FileKit {
    actual suspend fun <Out> pickFile(
        type: PickerType,
        mode: PickerMode<Out>,
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): Out? {
        val accept = when (type) {
            PickerType.Image, PickerType.ImageWithMetadata -> "image/*"
            PickerType.Video -> "video/*"
            PickerType.ImageAndVideo -> "image/*,video/*"
            is PickerType.File -> type.extensions
                ?.filter { it.isNotBlank() }
                ?.joinToString(",") { ext -> if (ext.startsWith(".")) ext else ".$ext" }
                .orEmpty()
        }
        val multiple = mode is PickerMode.Multiple
        val count = suspendCancellableCoroutine { cont ->
            jsPickFiles(accept, multiple) { loadedCount ->
                if (cont.isActive) cont.resume(loadedCount)
            }
        }
        val files = try {
            List(count) { idx ->
                val name = jsPickedFileName(idx)
                val len = jsPickedFileLength(idx)
                val bytes = ByteArray(len) { offset -> jsPickedFileByte(idx, offset).toByte() }
                PlatformFile(name = name, bytes = bytes)
            }
        } finally {
            jsClearPickedFiles()
        }
        return mode.parseResult(files)
    }

    actual suspend fun pickDirectory(
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformDirectory? = null

    actual fun isDirectoryPickerSupported(): Boolean = false

    actual suspend fun saveFile(
        bytes: ByteArray?,
        baseName: String,
        extension: String,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformFile? {
        val data = bytes ?: return null
        val cleanExt = extension.trimStart('.')
        val fileName = if (cleanExt.isEmpty() || baseName.endsWith(".$cleanExt", ignoreCase = true)) {
            baseName
        } else {
            "$baseName.$cleanExt"
        }
        triggerBrowserDownload(fileName, data)
        return PlatformFile(name = fileName, bytes = data)
    }

    actual suspend fun isSaveFileWithoutBytesSupported(): Boolean = false
}
