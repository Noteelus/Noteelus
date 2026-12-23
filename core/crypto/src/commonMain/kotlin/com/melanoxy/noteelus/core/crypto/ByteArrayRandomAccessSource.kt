package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource

// Wraps an in-memory ByteArray as a RandomAccessByteSource.
internal class ByteArrayRandomAccessSource(private val bytes: ByteArray) : RandomAccessByteSource {
    override val size: Long = bytes.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0 || position < 0L || position >= size) return 0
        val pos = position.toInt()
        val take = minOf(length, bytes.size - pos)
        bytes.copyInto(buffer, offset, pos, pos + take)
        return take
    }

    override fun close() = Unit
}
