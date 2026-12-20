package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource

/**
 * A [RandomAccessByteSource] backed by a browser-native streaming URL (e.g. our RAM-only
 * Service Worker `./__noteelus_stream/<id>/<name>` endpoint) so `<video>` and `<audio>` stream
 * large plain and encrypted Drive files on demand via HTTP Range requests without buffering the
 * file in Wasm memory.
 */
internal interface DirectUrlByteSource : RandomAccessByteSource {
    val streamUrl: String
}

internal expect suspend fun openWebPlainDriveStream(
    fileId: String,
    storedName: String,
    size: Long,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource?

internal expect suspend fun openWebSealedDriveStream(
    fileId: String,
    storedName: String,
    sealedSize: Long,
    containerUuid: String,
    fileUuid: String,
    keyBytesProvider: suspend () -> ByteArray?,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource?

internal expect fun revokeWebSealedStreams(containerUuid: String)

internal expect fun clearAllWebStreams()
