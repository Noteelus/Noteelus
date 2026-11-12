package com.melanoxy.noteelus.ui.components.fileDrop

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

// What Cmd+V takes as files or a picture, and what it leaves to the field as text. Never the
// system's clipboard, which the person and the other apps share: contents made here
class ClipboardPasteTest {

    private class Contents(private val data: Map<DataFlavor, Any>) : Transferable {
        override fun getTransferDataFlavors() = data.keys.toTypedArray()
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor in data
        override fun getTransferData(flavor: DataFlavor) = data[flavor] ?: throw UnsupportedFlavorException(flavor)
    }

    private val picture = BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB)

    @Test
    fun textWithAPictureOfItStaysText() {
        // A spreadsheet's cells give both
        assertNull(pasteOf(Contents(mapOf(DataFlavor.stringFlavor to "12,5", DataFlavor.imageFlavor to picture))))
        assertNull(pasteOf(Contents(mapOf(DataFlavor.stringFlavor to "Bonjour"))))
    }

    @Test
    fun filesCopiedInTheFinderComeFirst() {
        val file = File("photo.png")
        val paste = pasteOf(Contents(mapOf(
            DataFlavor.javaFileListFlavor to listOf(file), DataFlavor.stringFlavor to "photo.png", DataFlavor.imageFlavor to picture,
        )))
        assertEquals(listOf("photo.png"), assertIs<ClipboardPaste.Files>(paste).files.map { it.name })
    }

    @Test
    fun aPictureAloneOrWithItsAddressIsAPng() {
        for (contents in listOf(
            Contents(mapOf(DataFlavor.imageFlavor to picture)),
            Contents(mapOf(DataFlavor.imageFlavor to picture, DataFlavor.stringFlavor to "https://example.org/a.png")),
        )) {
            val paste = assertIs<ClipboardPaste.Picture>(pasteOf(contents))
            assert(paste.fileName.endsWith(".png"))
            val read = ImageIO.read(ByteArrayInputStream(paste.png))
            assertEquals(3 to 2, read.width to read.height)
        }
    }
}
