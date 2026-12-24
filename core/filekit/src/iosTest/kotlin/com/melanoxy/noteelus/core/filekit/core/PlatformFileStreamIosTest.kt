package com.melanoxy.noteelus.core.filekit.core

import kotlinx.coroutines.runBlocking
import platform.Foundation.NSInputStream
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PlatformFileStreamIosTest {

    private fun fileUrl(name: String) = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)

    @Test
    fun getStreamReadsMarkdownTableAcrossMultipleChunksAndReturnsMinusOneAtEof() = runBlocking {
        val url = fileUrl("lecture-stream-test.md")
        val markdown = buildString {
            appendLine("## LECTURE")
            appendLine()
            appendLine("|     |     |     |")
            appendLine("| --- | --- | --- |")
            appendLine("| Titre | Tome lu | <br> |")
            appendLine("| Bug hunter\u00A0<br> | 1<br> | <br> |")
            appendLine("| Conan le Cimmérien | (13) | <br> |")
            appendLine("| Elfes | 25 | [https://black-book-editions.fr/forums.php?topic\\_id=19713](https://black-book-editions.fr/forums.php?topic_id=19713)<br> |")
        }
        val expected = markdown.encodeToByteArray()
        writeBytesArrayToNsUrl(expected, url)

        val file = PlatformFile(url)
        assertEquals(expected.size.toLong(), file.getSize())
        assertContentEquals(expected, file.readBytes())

        val collected = ArrayList<Byte>(expected.size)
        val buffer = ByteArray(64)
        file.getStream().use { stream ->
            while (true) {
                val read = stream.readInto(buffer, buffer.size)
                if (read == -1) break
                for (i in 0 until read) collected.add(buffer[i])
            }
            assertEquals(-1, stream.readInto(buffer, buffer.size))
        }
        assertContentEquals(expected, collected.toByteArray())
    }

    @Test
    fun getStreamOnEmptyFileReturnsMinusOneImmediately() = runBlocking {
        val url = fileUrl("empty-stream-test.md")
        writeBytesArrayToNsUrl(ByteArray(0), url)

        val file = PlatformFile(url)
        assertEquals(0L, file.getSize())
        file.getStream().use { stream ->
            assertEquals(-1, stream.readInto(ByteArray(64), 64))
        }
    }

    @Test
    fun getStreamOnMissingFileThrowsInsteadOfReturningEmpty() {
        val url = fileUrl("does-not-exist-noteelus-stream-test.md")
        assertFailsWith<IllegalStateException> {
            PlatformFile(url).getStream()
        }
    }

    @Test
    fun streamOnCloseRunsOnceEvenWhenClosedTwice() {
        val url = fileUrl("on-close-once-test.md")
        writeBytesArrayToNsUrl("hello".encodeToByteArray(), url)

        var closeCount = 0
        val stream = PlatformInputStream(NSInputStream(url)) { closeCount++ }
        stream.close()
        stream.close()
        assertEquals(1, closeCount)
    }

    @Test
    fun streamOnCloseRunsWhenOpeningBrokenStreamFails() {
        val url = fileUrl("broken-open-on-close-test.md")
        var closeCount = 0
        assertFailsWith<IllegalStateException> {
            PlatformInputStream(NSInputStream(url)) { closeCount++ }
        }
        assertEquals(1, closeCount)
    }

    @Test
    fun readIntoWithZeroMaxBytesReturnsZeroWithoutTouchingEmptyBuffer() = runBlocking {
        val url = fileUrl("zero-limit-stream-test.md")
        writeBytesArrayToNsUrl("hello".encodeToByteArray(), url)

        PlatformFile(url).getStream().use { stream ->
            assertEquals(0, stream.readInto(ByteArray(0), 0))
        }
    }
}
