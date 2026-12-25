package com.melanoxy.noteelus.core.platform

import java.awt.datatransfer.DataFlavor
import java.io.InputStream
import java.io.Reader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RichClipboardTest {

    @Test
    fun transferableExposesHtmlAndPlainTextFlavors() {
        val plain = "Bonjour monde"
        val html = "<!DOCTYPE html><html><body><!--StartFragment--><strong>Bonjour</strong> monde<!--EndFragment--></body></html>"
        val transferable = RichTextTransferable(plain, html)

        assertTrue(transferable.isDataFlavorSupported(DataFlavor.stringFlavor))
        assertTrue(transferable.isDataFlavorSupported(RichTextTransferable.HTML_STRING_FLAVOR))
        assertTrue(transferable.isDataFlavorSupported(RichTextTransferable.HTML_READER_FLAVOR))
        assertTrue(transferable.isDataFlavorSupported(RichTextTransferable.HTML_STREAM_FLAVOR))

        assertEquals(plain, transferable.getTransferData(DataFlavor.stringFlavor))
        assertEquals(html, transferable.getTransferData(RichTextTransferable.HTML_STRING_FLAVOR))
        assertEquals(html, (transferable.getTransferData(RichTextTransferable.HTML_READER_FLAVOR) as Reader).readText())
        assertEquals(html, (transferable.getTransferData(RichTextTransferable.HTML_STREAM_FLAVOR) as InputStream).readBytes().decodeToString())
    }

    @Test
    fun cfHtmlPayloadComputesExactUtf8ByteOffsetsWithAccentsAndArrows() {
        val fragment = "<strong>Café → résumé €</strong>"
        val html = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body><!--StartFragment-->$fragment<!--EndFragment--></body></html>"
        val payload = buildCfHtmlPayload(html)
        val headerText = payload.decodeToString()

        fun offset(name: String): Int {
            val match = Regex("$name:(\\d{10})").find(headerText) ?: error("Missing $name in $headerText")
            return match.groupValues[1].toInt()
        }

        val startHtml = offset("StartHTML")
        val endHtml = offset("EndHTML")
        val startFragment = offset("StartFragment")
        val endFragment = offset("EndFragment")

        assertEquals(html, payload.copyOfRange(startHtml, endHtml).decodeToString())
        assertEquals(fragment, payload.copyOfRange(startFragment, endFragment).decodeToString())
        assertEquals(payload.size, endHtml)
    }

    @Test
    fun macPasteboardWritesExactUtf8HtmlWithoutTrailingNul() {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" !in os) return
        com.sun.jna.NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
        val f = com.melanoxy.noteelus.core.filekit.core.platform.mac.foundation.Foundation
        val pbName = f.nsString("com.melanoxy.noteelus.test.richclipboard.${System.nanoTime()}")
        val pb = f.invoke("NSPasteboard", "pasteboardWithName:", pbName)
        try {
            val plain = "Café → résumé €"
            val html = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body><!--StartFragment--><strong>Café → résumé €</strong><!--EndFragment--></body></html>"
            assertTrue(writeMacRichToPasteboard(pb, plain, html))
            val readPlain = f.toStringViaUTF8(f.invoke(pb, "stringForType:", f.nsString("public.utf8-plain-text")))
            assertEquals(plain, readPlain)
            val data = f.invoke(pb, "dataForType:", f.nsString("public.html"))
            assertTrue(!f.isNil(data), "public.html NSData must not be nil")
            val len = f.invoke(data, "length").toInt()
            val ptr = com.sun.jna.Pointer(f.invoke(data, "bytes").toLong())
            val bytes = ptr.getByteArray(0, len)
            assertEquals(html, bytes.decodeToString())
            assertTrue(bytes.none { it == 0.toByte() }, "public.html must not contain a trailing NUL byte")
        } finally {
            f.invoke(pb, "releaseGlobally")
        }
    }
}
