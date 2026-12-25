package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource

/**
 * Platform-specific decoder bridge for native/non-ZIP comic archive formats (`.cbr` RAR4/RAR5 and
 * `.cb7` 7-Zip). Pure-Kotlin formats (`.cbz`, `.cbt`) and `.pdf` are handled directly in
 * [DefaultComicBookOpener].
 */
interface NativeComicArchiveDriver {
    fun supportsFormat(format: ComicFormat): Boolean
    suspend fun openPath(path: String, format: ComicFormat): ComicBookSession?
    suspend fun openBytes(bytes: ByteArray, format: ComicFormat): ComicBookSession? = null
    suspend fun openSource(source: RandomAccessByteSource, format: ComicFormat): ComicBookSession? = null
}

object UnsupportedNativeComicArchiveDriver : NativeComicArchiveDriver {
    override fun supportsFormat(format: ComicFormat): Boolean = false
    override suspend fun openPath(path: String, format: ComicFormat): ComicBookSession? = null
}

expect fun createNativeComicArchiveDriver(): NativeComicArchiveDriver
