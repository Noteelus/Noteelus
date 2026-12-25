package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCopyRichToClipboard(plain: String, html: String): Unit = js(
    """(function() {
        try {
            if (navigator.clipboard && navigator.clipboard.write && typeof ClipboardItem !== 'undefined') {
                var item = new ClipboardItem({
                    'text/html': new Blob([html], { type: 'text/html' }),
                    'text/plain': new Blob([plain], { type: 'text/plain' })
                });
                navigator.clipboard.write([item]).catch(function() {
                    if (navigator.clipboard.writeText) navigator.clipboard.writeText(plain).catch(function(){});
                });
                return;
            }
            if (navigator.clipboard && navigator.clipboard.writeText) {
                navigator.clipboard.writeText(plain).catch(function(){});
            }
        } catch (e) {
            try {
                if (navigator.clipboard && navigator.clipboard.writeText) navigator.clipboard.writeText(plain).catch(function(){});
            } catch (_) {}
        }
    })()"""
)

actual fun richClipEntryOf(plain: String, html: String): ClipEntry? = null

actual fun plainTextOfClipEntry(entry: ClipEntry?): String? = null

actual fun htmlOfClipEntry(entry: ClipEntry?): String? = null

actual fun readNativeClipboardHtml(): String? = null

actual fun writeNativeRichClipboard(plain: String, html: String): Boolean {
    jsCopyRichToClipboard(plain, html)
    return true
}

@OptIn(ExperimentalComposeUiApi::class)
actual fun wrapPlatformClipboard(
    delegate: Clipboard,
    onSetClipEntry: suspend (ClipEntry?) -> Boolean,
    onGetClipEntry: suspend (ClipEntry?) -> Boolean,
): Clipboard = object : Clipboard {
    override val nativeClipboard: NativeClipboard
        get() = delegate.nativeClipboard

    override suspend fun getClipEntry(): ClipEntry? = delegate.getClipEntry()

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        if (!onSetClipEntry(clipEntry)) {
            delegate.setClipEntry(clipEntry)
        }
    }
}
