package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.cipher.SealedFileReader

// Browser media players download on demand into RAM / Blob URLs rather than blocking Range sockets.
internal actual fun openDriveRangeSource(
    drive: DriveClient,
    fileId: String,
    size: Long,
): RandomAccessByteSource? = null

internal actual fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int,
): RandomAccessByteSource = object : RandomAccessByteSource {
    override val size: Long get() = this@asThreadSafeSource.size

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
        this@asThreadSafeSource.readAt(position, buffer, offset, length)

    override fun close() {
        this@asThreadSafeSource.close()
    }
}
