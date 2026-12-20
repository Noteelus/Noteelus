package com.melanoxy.noteelus.data.drive

internal actual suspend fun openWebPlainDriveStream(
    fileId: String,
    storedName: String,
    size: Long,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource? = null

internal actual suspend fun openWebSealedDriveStream(
    fileId: String,
    storedName: String,
    sealedSize: Long,
    containerUuid: String,
    fileUuid: String,
    keyBytesProvider: suspend () -> ByteArray?,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource? = null

internal actual fun revokeWebSealedStreams(containerUuid: String) = Unit

internal actual fun clearAllWebStreams() = Unit
