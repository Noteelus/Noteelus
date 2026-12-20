package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.cipher.SealedFileReader

internal const val DEFAULT_SEALED_PREFETCH_CHUNKS = 32

internal expect fun openDriveRangeSource(
    drive: DriveClient,
    fileId: String,
    size: Long,
): RandomAccessByteSource?

internal expect fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int = DEFAULT_SEALED_PREFETCH_CHUNKS,
): RandomAccessByteSource
