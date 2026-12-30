package com.melanoxy.noteelus.data.notes.services

import android.media.MediaDataSource
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.SealedFileReader
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.drive.asThreadSafeSource
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import java.io.IOException

// Streams any RandomAccessByteSource (Drive HTTP Range or decrypted stream) to Android MediaPlayer/MediaMetadataRetriever
internal class RandomAccessMediaDataSource(
    private val source: RandomAccessByteSource,
    private val closeUnderlying: Boolean = true,
) : MediaDataSource() {

    private var closed = false
    private var reportedError = false

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0) return -1
        if (size == 0) return 0
        return try {
            source.readAt(position, buffer, offset, size)
        } catch (e: Exception) {
            if (!closed && !reportedError) {
                reportedError = true
                AppDiagnostics.recordError(
                    tag = "android-media",
                    event = "datasource_read_failed",
                    details = "pos=$position size=$size",
                    throwable = e,
                    reportToTelemetry = true,
                )
            }
            close()
            throw IOException("stream media read failed", e)
        }
    }

    @Synchronized
    override fun getSize(): Long = if (closed) -1L else runCatching { source.size }.getOrDefault(-1L)

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        if (closeUnderlying) runCatching { source.close() }
    }
}

// Streams a sealed attachment chunk by chunk to Android's MediaPlayer and MediaMetadataRetriever
// with multi-chunk LRU caching and sequential read-ahead, without ever writing plaintext to disk
internal class SealedMediaDataSource(reader: SealedFileReader) : MediaDataSource() {

    private val buffered: RandomAccessByteSource = reader.asThreadSafeSource()
    private var closed = false
    private var reportedError = false

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0) return -1
        if (size == 0) return 0
        return try {
            buffered.readAt(position, buffer, offset, size)
        } catch (e: Exception) {
            if (!closed && !reportedError) {
                reportedError = true
                AppDiagnostics.recordError(
                    tag = "android-media",
                    event = "datasource_read_failed",
                    details = "pos=$position size=$size",
                    throwable = e,
                    reportToTelemetry = true,
                )
            }
            close()
            throw IOException("sealed media read failed", e)
        }
    }

    @Synchronized
    override fun getSize(): Long = if (closed) -1L else runCatching { buffered.size }.getOrDefault(-1L)

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { buffered.close() }
    }
}

internal suspend fun openSealedMediaDataSource(vault: ContainerVault?, path: String): SealedMediaDataSource? {
    if (vault == null || !vault.isSealedPath(path)) return null
    val reader = vault.openSealedFileReader(path) ?: throw IOException("sealed media cannot be opened")
    return SealedMediaDataSource(reader)
}
