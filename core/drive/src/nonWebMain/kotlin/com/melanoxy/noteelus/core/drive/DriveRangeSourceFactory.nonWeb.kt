package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.SealedFileReader

internal actual fun openDriveRangeSource(
    drive: DriveClient,
    fileId: String,
    size: Long,
): RandomAccessByteSource? = DriveRangeSource(drive, fileId, size)

internal actual fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int,
): RandomAccessByteSource = asThreadSafeSourceWithPrefetch(prefetchChunks)
