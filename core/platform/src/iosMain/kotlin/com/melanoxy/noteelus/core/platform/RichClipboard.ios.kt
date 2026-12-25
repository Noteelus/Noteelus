package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes
import platform.UIKit.UIPasteboard

@OptIn(ExperimentalComposeUiApi::class)
actual fun richClipEntryOf(plain: String, html: String): ClipEntry? =
    ClipEntry.withPlainText(plain)

@OptIn(ExperimentalComposeUiApi::class)
actual fun plainTextOfClipEntry(entry: ClipEntry?): String? =
    entry?.getPlainText()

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
