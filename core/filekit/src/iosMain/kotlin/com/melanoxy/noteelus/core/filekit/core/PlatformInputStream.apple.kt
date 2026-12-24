package com.melanoxy.noteelus.core.filekit.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSInputStream
import platform.Foundation.NSStreamStatusError
import platform.Foundation.NSStreamStatusNotOpen

actual class PlatformInputStream(
    private val nsInputStream: NSInputStream,
    private val onClose: (() -> Unit)? = null,
) : AutoCloseable {
    private var closed = false

    init {
        if (nsInputStream.streamStatus == NSStreamStatusNotOpen) {
            nsInputStream.open()
        }
        if (nsInputStream.streamStatus == NSStreamStatusError) {
            val description = nsInputStream.streamError?.localizedDescription ?: "unknown error"
            close()
            throw IllegalStateException("Failed to open input stream: $description")
        }
    }

    actual fun hasBytesAvailable(): Boolean {
        return nsInputStream.hasBytesAvailable
    }

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun readInto(buffer: ByteArray, maxBytes: Int): Int {
        val limit = minOf(maxBytes, buffer.size)
        if (limit <= 0) return 0
        return withContext(Dispatchers.IO) {
            val numRead = buffer.usePinned { pinned ->
                nsInputStream.read(pinned.addressOf(0).reinterpret(), limit.toULong()).toInt()
            }
            when {
                numRead < 0 -> throw IllegalStateException(
                    "Failed to read input stream: ${nsInputStream.streamError?.localizedDescription ?: "unknown error"}"
                )
                numRead == 0 -> -1
                else -> numRead
            }
        }
    }

    actual override fun close() {
        if (closed) return
        closed = true
        try {
            nsInputStream.close()
        } finally {
            onClose?.invoke()
        }
    }
}