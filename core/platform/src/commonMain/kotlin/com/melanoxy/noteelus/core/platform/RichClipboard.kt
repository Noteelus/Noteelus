package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

// Builds a platform ClipEntry carrying both plain text and HTML when supported by Compose's
// clipboard abstraction on the current platform.
expect fun richClipEntryOf(plain: String, html: String): ClipEntry?

// Extracts plain text from a ClipEntry without performing any clipboard side effects.
expect fun plainTextOfClipEntry(entry: ClipEntry?): String?

// Extracts HTML from a ClipEntry when present (e.g. text/html flavor on Desktop, htmlText on Android).
expect fun htmlOfClipEntry(entry: ClipEntry?): String?

// Reads HTML directly from the native OS clipboard where Compose's ClipEntry strips or omits it
// (macOS NSPasteboard, Windows CF_HTML, iOS UIPasteboard). Returns null on Android (reads only from
// ClipEntry / AndroidSystemClipboard on explicit user Paste) and when headless/unavailable.
expect fun readNativeClipboardHtml(): String?

// Writes both plain text and HTML directly to the native OS pasteboard/clipboard where Compose's
// ClipEntry/AWT path drops or corrupts HTML (macOS NSPasteboard, Windows CF_HTML, iOS UIPasteboard,
// Web ClipboardItem). Returns true when written natively so callers must not overwrite it with plain text.
expect fun writeNativeRichClipboard(plain: String, html: String): Boolean

// Wraps the platform Clipboard to intercept setClipEntry while preserving platform identity.
// On Android this implements AndroidClipboard so Compose Foundation's getNativeClipboardManager()
// never throws IllegalArgumentException.
expect fun wrapPlatformClipboard(
    delegate: Clipboard,
    onSetClipEntry: suspend (ClipEntry?) -> Boolean,
    onGetClipEntry: suspend (ClipEntry?) -> Boolean = { false },
): Clipboard
