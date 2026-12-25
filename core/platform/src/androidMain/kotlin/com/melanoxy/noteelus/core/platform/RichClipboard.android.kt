package com.melanoxy.noteelus.core.platform

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

actual fun richClipEntryOf(plain: String, html: String): ClipEntry? =
    ClipEntry(ClipData.newHtmlText("", plain, html))

actual fun plainTextOfClipEntry(entry: ClipEntry?): String? =
    entry?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

actual fun writeNativeRichClipboard(plain: String, html: String): Boolean = false
