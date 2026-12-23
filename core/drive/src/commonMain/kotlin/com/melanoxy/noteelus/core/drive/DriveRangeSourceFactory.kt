package com.melanoxy.noteelus.core.drive

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.SealedFileReader

internal const val DEFAULT_SEALED_PREFETCH_CHUNKS = 32

expect fun openDriveRangeSource(
    drive: DriveClient,
    fileId: String,
    size: Long,
): RandomAccessByteSource?

expect fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int = DEFAULT_SEALED_PREFETCH_CHUNKS,
): RandomAccessByteSource
