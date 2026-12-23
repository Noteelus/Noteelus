package com.melanoxy.noteelus.ui.components.fileKit.core

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption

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

    public actual suspend fun openRandomAccess(): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        runCatching {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            val totalSize = try {
                channel.size()
            } catch (t: Throwable) {
                runCatching { channel.close() }
                throw t
            }
            object : RandomAccessByteSource {
                override val size: Long = totalSize

                override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                    if (length <= 0 || position < 0L || position >= size) return 0
                    val want = minOf(length.toLong(), size - position).toInt()
                    val bb = ByteBuffer.wrap(buffer, offset, want)
                    val n = channel.read(bb, position)
                    return if (n < 0) 0 else n
                }

                override fun close() {
                    runCatching { channel.close() }
                }
            }
        }.getOrNull()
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
