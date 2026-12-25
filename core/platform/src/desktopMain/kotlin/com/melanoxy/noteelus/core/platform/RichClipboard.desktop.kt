package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard
import com.melanoxy.noteelus.core.filekit.core.platform.mac.foundation.Foundation
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.Reader
import java.io.StringReader

// Transferable carrying both UTF-8 HTML (String, Reader, InputStream flavors) and plain text so
// rich targets (browsers, LibreOffice, Word, Mail, Notes) keep formatting while plain targets read text.
class RichTextTransferable(
    val plain: String,
    val html: String,
) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = FLAVORS.copyOf()

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
        FLAVORS.any { it.equals(flavor) }

    override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
        HTML_STRING_FLAVOR -> html
        HTML_READER_FLAVOR -> StringReader(html)
        HTML_STREAM_FLAVOR -> ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
        DataFlavor.stringFlavor -> plain
        else -> throw UnsupportedFlavorException(flavor)
    }

    companion object {
        val HTML_STRING_FLAVOR = DataFlavor("text/html;class=java.lang.String;charset=utf-8")
        val HTML_READER_FLAVOR = DataFlavor("text/html;class=java.io.Reader;charset=utf-8")
        val HTML_STREAM_FLAVOR = DataFlavor("text/html;class=java.io.InputStream;charset=utf-8")
        private val FLAVORS = arrayOf(
            HTML_STRING_FLAVOR,
            HTML_READER_FLAVOR,
            HTML_STREAM_FLAVOR,
            DataFlavor.stringFlavor,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
actual fun richClipEntryOf(plain: String, html: String): ClipEntry? =
    ClipEntry(RichTextTransferable(plain, html))

@OptIn(ExperimentalComposeUiApi::class)
actual fun plainTextOfClipEntry(entry: ClipEntry?): String? {
    val transferable = entry?.nativeClipEntry as? Transferable ?: return null
    if (!transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) return null
    return runCatching { transferable.getTransferData(DataFlavor.stringFlavor) as? String }.getOrNull()
}

@OptIn(ExperimentalComposeUiApi::class)
actual fun htmlOfClipEntry(entry: ClipEntry?): String? {
    val transferable = entry?.nativeClipEntry as? Transferable ?: return null
    return readHtmlFromTransferable(transferable)
}

actual fun readNativeClipboardHtml(): String? {
    if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") {
        return null
    }
    val awtHtml = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getContents(null)?.let(::readHtmlFromTransferable)
    }.getOrNull()
    if (!awtHtml.isNullOrEmpty()) return awtHtml
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return if ("mac" in os) readMacClipboardHtml() else null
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

private fun readHtmlFromTransferable(transferable: Transferable): String? {
    val flavors = runCatching { transferable.transferDataFlavors }.getOrNull() ?: return null
    val preferred = listOf(
        RichTextTransferable.HTML_STRING_FLAVOR,
        RichTextTransferable.HTML_READER_FLAVOR,
        RichTextTransferable.HTML_STREAM_FLAVOR,
    )
    val candidates = preferred.filter { transferable.isDataFlavorSupported(it) } +
        flavors.filter { it.mimeType.startsWith("text/html", ignoreCase = true) }
    for (flavor in candidates) {
        val raw = runCatching {
            when (val data = transferable.getTransferData(flavor)) {
                is String -> data
                is Reader -> data.use { it.readText() }
                is InputStream -> data.use { it.readBytes().toString(Charsets.UTF_8) }
                else -> null
            }
        }.getOrNull()?.trimEnd('\u0000')
        if (!raw.isNullOrEmpty()) return stripCfHtmlHeader(raw)
    }
    return null
}

private fun stripCfHtmlHeader(raw: String): String {
    if (!raw.startsWith("Version:")) return raw
    val startIdx = Regex("""StartHTML:\s*(\d+)""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
    val endIdx = Regex("""EndHTML:\s*(\d+)""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
    val bytes = raw.toByteArray(Charsets.UTF_8)
    if (startIdx != null && endIdx != null && startIdx in 0 until endIdx && endIdx <= bytes.size) {
        return bytes.copyOfRange(startIdx, endIdx).toString(Charsets.UTF_8)
    }
    val htmlTag = raw.indexOf("<html", ignoreCase = true)
    if (htmlTag >= 0) return raw.substring(htmlTag)
    val fragStart = raw.indexOf("<!--StartFragment-->")
    return if (fragStart >= 0) raw.substring(fragStart) else raw
}

private fun readMacClipboardHtml(): String? = runCatching {
    NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
    val pasteboard = Foundation.invoke("NSPasteboard", "generalPasteboard")
    if (Foundation.isNil(pasteboard)) return null
    val str = Foundation.invoke(pasteboard, "stringForType:", Foundation.nsString("public.html"))
    if (Foundation.isNil(str)) return null
    Foundation.toStringViaUTF8(str)?.takeIf { it.isNotEmpty() }
}.getOrNull()

actual fun writeNativeRichClipboard(plain: String, html: String): Boolean {
    if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") {
        return false
    }
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        "mac" in os -> writeMacRichClipboard(plain, html)
        "win" in os -> writeWindowsRichClipboard(plain, html)
        else -> runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(RichTextTransferable(plain, html), null)
            true
        }.getOrDefault(false)
    }
}

// Writes public.html as raw UTF-8 NSData (avoiding OpenJDK's flavormap terminators=1 trailing NUL)
// alongside public.utf8-plain-text on macOS NSPasteboard.
private fun writeMacRichClipboard(plain: String, html: String): Boolean = runCatching {
    NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
    val pasteboard = Foundation.invoke("NSPasteboard", "generalPasteboard")
    writeMacRichToPasteboard(pasteboard, plain, html)
}.getOrDefault(false)

internal fun writeMacRichToPasteboard(
    pasteboard: com.melanoxy.noteelus.core.filekit.core.platform.mac.foundation.ID,
    plain: String,
    html: String,
): Boolean {
    if (Foundation.isNil(pasteboard)) return false
    Foundation.invoke(pasteboard, "clearContents")
    val plainOk = Foundation.invoke(
        pasteboard,
        "setString:forType:",
        Foundation.nsString(plain),
        Foundation.nsString("public.utf8-plain-text"),
    ).booleanValue()
    if (!plainOk) return false
    val nsHtml = Foundation.nsString(html)
    val htmlData = Foundation.invoke(nsHtml, "dataUsingEncoding:", NS_UTF8_STRING_ENCODING)
    if (!Foundation.isNil(htmlData)) {
        Foundation.invoke(pasteboard, "setData:forType:", htmlData, Foundation.nsString("public.html"))
    }
    return true
}

private const val NS_UTF8_STRING_ENCODING = 4L

// Builds a Microsoft CF_HTML (Version:0.9) UTF-8 payload with exact 10-digit byte offsets.
internal fun buildCfHtmlPayload(html: String): ByteArray {
    val startMarker = "<!--StartFragment-->"
    val endMarker = "<!--EndFragment-->"
    val htmlBytes = html.toByteArray(Charsets.UTF_8)
    val headerTemplate = buildString {
        append("Version:0.9\r\n")
        append("StartHTML:0000000000\r\n")
        append("EndHTML:0000000000\r\n")
        append("StartFragment:0000000000\r\n")
        append("EndFragment:0000000000\r\n")
    }
    val startHtml = headerTemplate.toByteArray(Charsets.UTF_8).size
    val endHtml = startHtml + htmlBytes.size
    val startMarkerBytes = startMarker.toByteArray(Charsets.UTF_8)
    val endMarkerBytes = endMarker.toByteArray(Charsets.UTF_8)
    val startMarkerIdx = indexOfSubArray(htmlBytes, startMarkerBytes)
    val endMarkerIdx = if (startMarkerIdx >= 0) indexOfSubArray(htmlBytes, endMarkerBytes, startMarkerIdx + startMarkerBytes.size) else -1
    val startFragment = if (startMarkerIdx >= 0) startHtml + startMarkerIdx + startMarkerBytes.size else startHtml
    val endFragment = if (endMarkerIdx >= 0) startHtml + endMarkerIdx else endHtml
    val header = buildString {
        append("Version:0.9\r\n")
        append("StartHTML:").append(startHtml.toString().padStart(10, '0')).append("\r\n")
        append("EndHTML:").append(endHtml.toString().padStart(10, '0')).append("\r\n")
        append("StartFragment:").append(startFragment.toString().padStart(10, '0')).append("\r\n")
        append("EndFragment:").append(endFragment.toString().padStart(10, '0')).append("\r\n")
    }.toByteArray(Charsets.UTF_8)
    return ByteArray(header.size + htmlBytes.size).also { out ->
        header.copyInto(out, 0)
        htmlBytes.copyInto(out, header.size)
    }
}

private fun indexOfSubArray(haystack: ByteArray, needle: ByteArray, fromIndex: Int = 0): Int {
    if (needle.isEmpty()) return fromIndex
    outer@ for (i in fromIndex..(haystack.size - needle.size)) {
        for (j in needle.indices) {
            if (haystack[i + j] != needle[j]) continue@outer
        }
        return i
    }
    return -1
}

private fun writeWindowsRichClipboard(plain: String, html: String): Boolean = runCatching {
    val user32 = WinRichClipboardUser32.INSTANCE
    val kernel32 = WinRichClipboardKernel32.INSTANCE
    if (!user32.OpenClipboard(null)) return false
    try {
        user32.EmptyClipboard()
        val utf16 = (plain + "\u0000").toByteArray(Charsets.UTF_16LE)
        val plainOk = setWindowsClipboardBytes(user32, kernel32, CF_UNICODETEXT, utf16)
        if (!plainOk) return false
        val cfHtmlId = user32.RegisterClipboardFormatW("HTML Format")
        if (cfHtmlId != 0) {
            val payload = buildCfHtmlPayload(html)
            val nullTerminated = payload.copyOf(payload.size + 1)
            setWindowsClipboardBytes(user32, kernel32, cfHtmlId, nullTerminated)
        }
        true
    } finally {
        user32.CloseClipboard()
    }
}.getOrDefault(false)

private fun setWindowsClipboardBytes(
    user32: WinRichClipboardUser32,
    kernel32: WinRichClipboardKernel32,
    format: Int,
    bytes: ByteArray,
): Boolean {
    val hMem = kernel32.GlobalAlloc(GMEM_MOVEABLE, BaseTSD.SIZE_T(bytes.size.toLong())) ?: return false
    val pMem = kernel32.GlobalLock(hMem)
    if (pMem == null) {
        kernel32.GlobalFree(hMem)
        return false
    }
    try {
        pMem.write(0, bytes, 0, bytes.size)
    } finally {
        kernel32.GlobalUnlock(hMem)
    }
    if (user32.SetClipboardData(format, hMem) == null) {
        kernel32.GlobalFree(hMem)
        return false
    }
    return true
}

private interface WinRichClipboardUser32 : StdCallLibrary {
    fun OpenClipboard(hWndNewOwner: WinDef.HWND?): Boolean
    fun EmptyClipboard(): Boolean
    fun CloseClipboard(): Boolean
    fun SetClipboardData(uFormat: Int, hMem: WinNT.HANDLE): WinNT.HANDLE?
    fun RegisterClipboardFormatW(lpszFormat: String): Int

    companion object {
        val INSTANCE: WinRichClipboardUser32 by lazy {
            Native.load("user32", WinRichClipboardUser32::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }
    }
}

private interface WinRichClipboardKernel32 : StdCallLibrary {
    fun GlobalAlloc(uFlags: Int, dwBytes: BaseTSD.SIZE_T): WinNT.HANDLE?
    fun GlobalLock(hMem: WinNT.HANDLE): Pointer?
    fun GlobalUnlock(hMem: WinNT.HANDLE): Boolean
    fun GlobalFree(hMem: WinNT.HANDLE): WinNT.HANDLE?

    companion object {
        val INSTANCE: WinRichClipboardKernel32 by lazy {
            Native.load("kernel32", WinRichClipboardKernel32::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }
    }
}

private const val CF_UNICODETEXT = 13
private const val GMEM_MOVEABLE = 0x0002
