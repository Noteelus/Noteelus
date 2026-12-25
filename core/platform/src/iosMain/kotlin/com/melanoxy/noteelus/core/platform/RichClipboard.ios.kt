package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes
import platform.UIKit.UIPasteboard
import platform.posix.memcpy

@OptIn(ExperimentalComposeUiApi::class)
actual fun richClipEntryOf(plain: String, html: String): ClipEntry? =
    ClipEntry.withPlainText(plain)

@OptIn(ExperimentalComposeUiApi::class)
actual fun plainTextOfClipEntry(entry: ClipEntry?): String? =
    entry?.getPlainText()

actual fun htmlOfClipEntry(entry: ClipEntry?): String? = null

@OptIn(ExperimentalForeignApi::class)
actual fun readNativeClipboardHtml(): String? {
    val pb = UIPasteboard.generalPasteboard
    val data = pb.dataForPasteboardType("public.html")
    if (data != null && data.length > 0uL) {
        val bytes = ByteArray(data.length.toInt())
        memcpy(bytes.refTo(0), data.bytes, data.length)
        return bytes.decodeToString()
    }
    return pb.valueForPasteboardType("public.html") as? String
}

@OptIn(ExperimentalForeignApi::class)
actual fun writeNativeRichClipboard(plain: String, html: String): Boolean {
    val htmlBytes = html.encodeToByteArray()
    val htmlData = if (htmlBytes.isEmpty()) {
        NSData()
    } else {
        htmlBytes.usePinned { NSData.dataWithBytes(it.addressOf(0), htmlBytes.size.toULong()) }
    }
    UIPasteboard.generalPasteboard.setItems(
        listOf(
            mapOf<Any?, Any?>(
                "public.html" to htmlData,
                "public.utf8-plain-text" to plain,
            )
        )
    )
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
