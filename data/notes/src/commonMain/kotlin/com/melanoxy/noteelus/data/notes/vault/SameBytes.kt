package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.crypto.OpenedFileSink
import com.melanoxy.noteelus.core.platform.storedExtensionOf

// A file added to a note: the stored name its line is written with, and whether it was there
// already with these very bytes, so that no second copy was made (docs/design/note-files.md)
data class AddedFile(val storedName: String, val wasThere: Boolean)

// The stored name of a file already there, by its uuid, with the extension a new copy of
// originalName would have had: a sealed file keeps no extension, its note's line gives it
internal fun storedNameWithUuid(uuid: String, originalName: String): String {
    val extension = storedExtensionOf(originalName)
    return if (extension.isEmpty()) uuid else "$uuid.$extension"
}

// Thrown by the comparison at the first byte that differs: the opening stops there
internal object NotTheSameBytes : Exception()

// Where a sealed file is opened to be compared with the bytes of a file being added: each chunk,
// checked by the cipher before it comes here, is compared and dropped. Nothing is kept
internal class SameBytesSink(private val expected: ByteArray) : OpenedFileSink {
    private var at = 0

    // Every byte came and was the same: with the cipher's Opened, the very same file
    val isWhole: Boolean get() = at == expected.size

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        if (length > expected.size - at) throw NotTheSameBytes
        for (index in 0 until length) {
            if (buffer[offset + index] != expected[at + index]) throw NotTheSameBytes
        }
        at += length
    }

    override fun discard() {}
}
