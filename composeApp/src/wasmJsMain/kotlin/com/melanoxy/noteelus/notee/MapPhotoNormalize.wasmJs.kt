package com.melanoxy.noteelus.notee

internal actual suspend fun normalizeMapPhotoForDisplay(
    fileName: String,
    bytes: ByteArray,
): Pair<String, ByteArray> = fileName to bytes
