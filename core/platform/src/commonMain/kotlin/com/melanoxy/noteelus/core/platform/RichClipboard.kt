package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.platform.ClipEntry

// Builds a platform ClipEntry carrying both plain text and HTML when supported by Compose's
// clipboard abstraction on the current platform.
expect fun richClipEntryOf(plain: String, html: String): ClipEntry?

// Extracts plain text from a ClipEntry without performing any clipboard side effects.
expect fun plainTextOfClipEntry(entry: ClipEntry?): String?

// Writes both plain text and HTML directly to the native OS pasteboard/clipboard where Compose's
// ClipEntry/AWT path drops or corrupts HTML (macOS NSPasteboard, Windows CF_HTML, iOS UIPasteboard,
// Web ClipboardItem). Returns true when written natively so callers must not overwrite it with plain text.
expect fun writeNativeRichClipboard(plain: String, html: String): Boolean
