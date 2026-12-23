package com.melanoxy.noteelus.core.notee

/**
 * Converts a picked map photo to a Skia-renderable format when needed (e.g. HEIC -> JPEG on macOS)
 * after EXIF metadata has already been extracted from the original bytes.
 */
expect suspend fun normalizeMapPhotoForDisplay(fileName: String, bytes: ByteArray): Pair<String, ByteArray>
