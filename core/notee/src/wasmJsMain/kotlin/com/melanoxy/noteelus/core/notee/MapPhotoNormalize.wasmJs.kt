package com.melanoxy.noteelus.core.notee

actual suspend fun normalizeMapPhotoForDisplay(
    fileName: String,
    bytes: ByteArray,
): Pair<String, ByteArray> = fileName to bytes
