package com.melanoxy.noteelus.core.platform

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.AndroidClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

actual fun richClipEntryOf(plain: String, html: String): ClipEntry? =
    ClipEntry(ClipData.newHtmlText("", plain, html))

actual fun plainTextOfClipEntry(entry: ClipEntry?): String? =
    entry?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

actual fun htmlOfClipEntry(entry: ClipEntry?): String? =
    entry?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.htmlText

// Android reads HTML strictly on explicit Paste via ClipEntry / AndroidSystemClipboard.html()
// to avoid triggering Android 12+ paste notification toasts passively.
actual fun readNativeClipboardHtml(): String? = null

actual fun writeNativeRichClipboard(plain: String, html: String): Boolean = false

@OptIn(ExperimentalComposeUiApi::class)
actual fun wrapPlatformClipboard(
    delegate: Clipboard,
    onSetClipEntry: suspend (ClipEntry?) -> Boolean,
    onGetClipEntry: suspend (ClipEntry?) -> Boolean,
): Clipboard {
    val androidDelegate = delegate as? AndroidClipboard ?: return delegate
    return object : AndroidClipboard {
        override val clipboardManager: ClipboardManager
            get() = androidDelegate.clipboardManager

        override suspend fun getClipEntry(): ClipEntry? {
            val entry = androidDelegate.getClipEntry()
            if (onGetClipEntry(entry)) return null
            return entry
        }

        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            if (!onSetClipEntry(clipEntry)) {
                androidDelegate.setClipEntry(clipEntry)
            }
        }
    }
}
