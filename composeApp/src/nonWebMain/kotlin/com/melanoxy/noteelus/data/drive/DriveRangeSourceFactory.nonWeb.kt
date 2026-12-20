package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.cipher.SealedFileReader

internal actual fun openDriveRangeSource(
    drive: DriveClient,
    fileId: String,
    size: Long,
): RandomAccessByteSource? = DriveRangeSource(drive, fileId, size)

internal actual fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int,
): RandomAccessByteSource = asThreadSafeSourceWithPrefetch(prefetchChunks)
