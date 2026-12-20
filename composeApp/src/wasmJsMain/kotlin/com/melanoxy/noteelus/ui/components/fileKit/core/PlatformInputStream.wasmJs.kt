package com.melanoxy.noteelus.ui.components.fileKit.core

public actual class PlatformInputStream(
    private val bytes: ByteArray,
) : AutoCloseable {
    private var offset = 0
    private var closed = false

    public actual fun hasBytesAvailable(): Boolean = !closed && offset < bytes.size

    public actual suspend fun readInto(buffer: ByteArray, maxBytes: Int): Int {
        if (closed || offset >= bytes.size || maxBytes <= 0) return -1
        val count = minOf(maxBytes, buffer.size, bytes.size - offset)
        bytes.copyInto(buffer, destinationOffset = 0, startIndex = offset, endIndex = offset + count)
        offset += count
        return count
    }

    public actual override fun close() {
        closed = true
    }
}
