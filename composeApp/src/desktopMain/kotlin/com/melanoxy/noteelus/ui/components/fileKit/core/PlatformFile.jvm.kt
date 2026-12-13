package com.melanoxy.noteelus.ui.components.fileKit.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

public actual data class PlatformFile(
    val file: File,
) {
    public actual val name: String =
        file.name

    public actual val path: String? =
        file.absolutePath

    public actual suspend fun readBytes(): ByteArray =
        withContext(Dispatchers.IO) { file.readBytes() }

    public actual fun getStream(): PlatformInputStream {
        return PlatformInputStream(file.inputStream())
    }

    public actual fun getSize(): Long? = Files.size(file.toPath())

    public actual fun supportsStreams(): Boolean = true

    public actual fun canWriteBack(): Boolean =
        runCatching { file.exists() && file.isFile && file.canWrite() }.getOrDefault(false)

    public actual suspend fun writeText(text: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            file.writeText(text, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }
}

public actual data class PlatformDirectory(
    val file: File,
) {
    public actual val path: String? =
        file.absolutePath
}
