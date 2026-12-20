package com.melanoxy.noteelus.ui.components.fileKit.core

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource

actual class PlatformFile(
    actual val name: String,
    private val bytes: ByteArray,
    actual val path: String? = null,
) {
    actual suspend fun readBytes(): ByteArray = bytes.copyOf()

    actual fun getStream(): PlatformInputStream = PlatformInputStream(bytes)

    actual suspend fun openRandomAccess(): RandomAccessByteSource? = object : RandomAccessByteSource {
        override val size: Long = bytes.size.toLong()
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= bytes.size) return -1
            val count = minOf(length.toLong(), bytes.size.toLong() - position).toInt()
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }
        override fun close() {}
    }

    actual fun getSize(): Long? = bytes.size.toLong()

    actual fun supportsStreams(): Boolean = true

    actual fun canWriteBack(): Boolean = false

    actual suspend fun writeText(text: String): Boolean = false
}

actual class PlatformDirectory(
    public actual val path: String? = null,
)
