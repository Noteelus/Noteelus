package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource

/**
 * A [RandomAccessByteSource] backed by a browser-native streaming URL (e.g. our RAM-only
 * Service Worker `./__noteelus_stream/<id>/<name>` endpoint) so `<video>` and `<audio>` stream
 * large plain and encrypted Drive files on demand via HTTP Range requests without buffering the
 * file in Wasm memory.
 */
interface DirectUrlByteSource : RandomAccessByteSource {
    val streamUrl: String
}

expect suspend fun openWebPlainDriveStream(
    fileId: String,
    storedName: String,
    size: Long,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource?

expect suspend fun openWebSealedDriveStream(
    fileId: String,
    storedName: String,
    sealedSize: Long,
    containerUuid: String,
    fileUuid: String,
    keyBytesProvider: suspend () -> ByteArray?,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource?

expect fun revokeWebSealedStreams(containerUuid: String)

expect fun clearAllWebStreams()
