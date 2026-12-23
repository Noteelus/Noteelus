package com.melanoxy.noteelus.core.drive

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.SealedFileReader

actual fun openDriveRangeSource(
    drive: DriveClient,
    fileId: String,
    size: Long,
): RandomAccessByteSource? = DriveRangeSource(drive, fileId, size)

actual fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int,
): RandomAccessByteSource = asThreadSafeSourceWithPrefetch(prefetchChunks)
