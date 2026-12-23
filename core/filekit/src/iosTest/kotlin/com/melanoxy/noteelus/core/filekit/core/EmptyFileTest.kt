package com.melanoxy.noteelus.ui.components.fileKit.core

import kotlinx.coroutines.runBlocking
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import kotlin.test.Test
import kotlin.test.assertContentEquals

// What Télécharger writes and Importer reads on iOS, down to an empty note. Built with the iOS
// code, it runs only on a simulator or an iPhone
class EmptyFileTest {

    private fun fileUrl(name: String) = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)

    @Test
    fun anEmptyNoteIsWrittenAndReadAsAnEmptyFile() = runBlocking {
        val url = fileUrl("Sans titre.md")

        writeBytesArrayToNsUrl(ByteArray(0), url)

        assertContentEquals(ByteArray(0), PlatformFile(url).readBytes())
    }

    @Test
    fun aNoteComesBackWhole() = runBlocking {
        val url = fileUrl("Note.md")
        val bytes = "début\r\nfin 🚀".encodeToByteArray()

        writeBytesArrayToNsUrl(bytes, url)

        assertContentEquals(bytes, PlatformFile(url).readBytes())
    }
}
