package com.melanoxy.noteelus.app.services

import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.readNativeClipboardHtml
import com.melanoxy.noteelus.core.platform.writeNativeRichClipboard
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
import java.awt.datatransfer.StringSelection

// The computer's clipboard, as the lock of an encrypted container reads and empties it
class AwtSystemClipboard : SystemClipboard {
    override fun text(): String? {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        return if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) clipboard.getData(DataFlavor.stringFlavor) as? String else null
    }

    override fun html(): String? = readNativeClipboardHtml()

    override fun clear() {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(""), null)
    }

    override fun copy(text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }

    override fun copyRich(text: String, html: String): Boolean =
        writeNativeRichClipboard(text, html)

    override fun copySensitive(text: String) {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") {
            copy(text)
            return
        }
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val written = when {
            "mac" in os -> copyMacConcealed(text)
            "win" in os -> copyWindowsConcealed(text)
            "linux" in os -> {
                com.melanoxy.noteelus.feature.capture.data.LinuxCapturePlatform.recordConcealedClipboardText(text)
                false
            }
            else -> false
        }
        if (!written) copy(text)
    }

    private fun copyMacConcealed(text: String): Boolean = runCatching {
        NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
        val pasteboard = Foundation.invoke("NSPasteboard", "generalPasteboard")
        if (Foundation.isNil(pasteboard)) return false
        Foundation.invoke(pasteboard, "clearContents")
        val ok = Foundation.invoke(pasteboard, "setString:forType:", Foundation.nsString(text), Foundation.nsString("public.utf8-plain-text")).booleanValue()
        if (!ok) return false
        val emptyData = Foundation.invoke("NSData", "data")
        for (marker in MAC_CONCEALED_TYPES) {
            Foundation.invoke(pasteboard, "setData:forType:", emptyData, Foundation.nsString(marker))
        }
        true
    }.getOrDefault(false)

    private fun copyWindowsConcealed(text: String): Boolean = runCatching {
        val user32 = WinClipboardUser32.INSTANCE
        val kernel32 = WinClipboardKernel32.INSTANCE
        if (!user32.OpenClipboard(null)) return false
        try {
            user32.EmptyClipboard()
            val utf16 = (text + "\u0000").toByteArray(Charsets.UTF_16LE)
            val hText = kernel32.GlobalAlloc(GMEM_MOVEABLE, BaseTSD.SIZE_T(utf16.size.toLong()))
                ?: return false
            val pText = kernel32.GlobalLock(hText)
            if (pText == null) {
                kernel32.GlobalFree(hText)
                return false
            }
            try {
                pText.write(0, utf16, 0, utf16.size)
            } finally {
                kernel32.GlobalUnlock(hText)
            }
            if (user32.SetClipboardData(CF_UNICODETEXT, hText) == null) {
                kernel32.GlobalFree(hText)
                return false
            }
            // Ask Windows Clipboard History & Cloud Sync to ignore this secret
            setWindowsZeroDwordFormat(user32, kernel32, "ExcludeClipboardContentFromMonitorProcessing")
            setWindowsZeroDwordFormat(user32, kernel32, "CanIncludeInClipboardHistory")
            setWindowsZeroDwordFormat(user32, kernel32, "CanUploadDataToCloudClipboard")
            true
        } finally {
            user32.CloseClipboard()
        }
    }.getOrDefault(false)

    private fun setWindowsZeroDwordFormat(
        user32: WinClipboardUser32,
        kernel32: WinClipboardKernel32,
        formatName: String,
    ) {
        val formatId = user32.RegisterClipboardFormatW(formatName)
        if (formatId == 0) return
        val hMem = kernel32.GlobalAlloc(GMEM_MOVEABLE or GMEM_ZEROINIT, BaseTSD.SIZE_T(4)) ?: return
        val pMem = kernel32.GlobalLock(hMem)
        if (pMem == null) {
            kernel32.GlobalFree(hMem)
            return
        }
        try {
            pMem.setInt(0, 0)
        } finally {
            kernel32.GlobalUnlock(hMem)
        }
        if (user32.SetClipboardData(formatId, hMem) == null) {
            kernel32.GlobalFree(hMem)
        }
    }

    private interface WinClipboardUser32 : StdCallLibrary {
        fun OpenClipboard(hWndNewOwner: WinDef.HWND?): Boolean
        fun EmptyClipboard(): Boolean
        fun CloseClipboard(): Boolean
        fun SetClipboardData(uFormat: Int, hMem: WinNT.HANDLE): WinNT.HANDLE?
        fun RegisterClipboardFormatW(lpszFormat: String): Int

        companion object {
            val INSTANCE: WinClipboardUser32 by lazy {
                Native.load("user32", WinClipboardUser32::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }
        }
    }

    private interface WinClipboardKernel32 : StdCallLibrary {
        fun GlobalAlloc(uFlags: Int, dwBytes: BaseTSD.SIZE_T): WinNT.HANDLE?
        fun GlobalLock(hMem: WinNT.HANDLE): Pointer?
        fun GlobalUnlock(hMem: WinNT.HANDLE): Boolean
        fun GlobalFree(hMem: WinNT.HANDLE): WinNT.HANDLE?

        companion object {
            val INSTANCE: WinClipboardKernel32 by lazy {
                Native.load("kernel32", WinClipboardKernel32::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }
        }
    }

    companion object {
        private val MAC_CONCEALED_TYPES = listOf(
            "org.nspasteboard.TransientType",
            "org.nspasteboard.ConcealedType",
            "org.nspasteboard.AutoGeneratedType",
        )
        private const val CF_UNICODETEXT = 13
        private const val GMEM_MOVEABLE = 0x0002
        private const val GMEM_ZEROINIT = 0x0040
    }
}
