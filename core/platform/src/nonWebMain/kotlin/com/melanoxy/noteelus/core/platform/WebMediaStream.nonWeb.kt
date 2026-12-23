package com.melanoxy.noteelus.core.platform

actual suspend fun openWebPlainDriveStream(
    fileId: String,
    storedName: String,
    size: Long,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource? = null

actual suspend fun openWebSealedDriveStream(
    fileId: String,
    storedName: String,
    sealedSize: Long,
    containerUuid: String,
    fileUuid: String,
    keyBytesProvider: suspend () -> ByteArray?,
    tokenProvider: suspend (forceRefresh: Boolean) -> String?,
): DirectUrlByteSource? = null

actual fun revokeWebSealedStreams(containerUuid: String) = Unit

actual fun clearAllWebStreams() = Unit
