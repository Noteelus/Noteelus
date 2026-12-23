package com.melanoxy.noteelus.ui.components.fileKit.core

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.data.services.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

actual data class PlatformFile(
    val uri: Uri,
    private val context: Context,
) {
    internal var preloadedBytes: ByteArray? = null

    actual val name: String by lazy {
        context.getFileName(uri) ?: throw IllegalStateException("Failed to get file name")
    }

    // On some devices uri.path doesn't seem to work and instead this OpenableColumns.DISPLAY_NAME
    // monstrosity has to be used.
    actual val path: String?
        get() = context.contentResolver.let {
            it.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                cursor.moveToFirst()
                val name = cursor.getString(nameIndex)
                File(context.filesDir, name).path
            }
        }

    actual suspend fun readBytes(): ByteArray = withContext(Dispatchers.IO) {
        preloadedBytes?.let { return@withContext it }
        context
            .contentResolver
            .openInputStream(uri)
            .use { stream -> stream?.readBytes() }
            ?: throw IllegalStateException("Failed to read file")
    }

    actual fun getStream(): PlatformInputStream {
        preloadedBytes?.let { return PlatformInputStream(ByteArrayInputStream(it)) }
        return context
            .contentResolver
            .openInputStream(uri)?.let {
                PlatformInputStream(it)
            } ?: throw IllegalStateException("Failed to open stream")
    }

    actual suspend fun openRandomAccess(): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        preloadedBytes?.let { return@withContext ByteArrayRandomAccessSource(it) }
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
            val fis = runCatching { FileInputStream(pfd.fileDescriptor) }.getOrNull()
            val channel = fis?.channel
            if (channel != null) {
                val seekable = runCatching {
                    val sz = channel.size()
                    if (sz < 0L) return@runCatching false
                    if (sz > 0L) {
                        val probe = ByteBuffer.allocate(1)
                        if (channel.read(probe, 0L) < 0) return@runCatching false
                    }
                    true
                }.getOrDefault(false)
                if (seekable) {
                    val totalSize = channel.size()
                    return@withContext object : RandomAccessByteSource {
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
                            runCatching { fis.close() }
                            runCatching { pfd.close() }
                        }
                    }
                }
                runCatching { channel.close() }
            }
            runCatching { fis?.close() }
            runCatching { pfd.close() }
        }
        // Fallback for non-seekable providers (e.g. cloud document pipes): stream into a temp file.
        var tmp: File? = null
        try {
            tmp = File.createTempFile("noteelus_zip_", ".tmp", context.cacheDir)
            val input = context.contentResolver.openInputStream(uri) ?: run {
                tmp.delete()
                return@withContext null
            }
            input.use { src ->
                FileOutputStream(tmp).use { dst ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buf)
                        if (n <= 0) break
                        dst.write(buf, 0, n)
                    }
                }
            }
            val channel = FileChannel.open(tmp.toPath(), StandardOpenOption.READ)
            val totalSize = channel.size()
            val tempFile = tmp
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
                    runCatching { tempFile.delete() }
                }
            }
        } catch (_: Throwable) {
            runCatching { tmp?.delete() }
            null
        }
    }

    actual fun getSize(): Long? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)
            ?.use { cursor ->
                cursor.moveToFirst()
                cursor.getColumnIndex(OpenableColumns.SIZE).let(cursor::getLong)
            }
    }.getOrNull()

    actual fun supportsStreams(): Boolean = true

    actual fun canWriteBack(): Boolean = when (uri.scheme) {
        ContentResolver.SCHEME_FILE -> uri.path?.let { File(it).canWrite() } == true
        ContentResolver.SCHEME_CONTENT -> true
        else -> false
    }

    actual suspend fun writeText(text: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = text.encodeToByteArray()
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val target = uri.path?.let(::File) ?: return@runCatching false
                target.writeBytes(bytes)
            } else {
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: context.contentResolver.openOutputStream(uri, "w")
                    ?: return@runCatching false
                out.use { it.write(bytes) }
            }
            if (preloadedBytes != null) preloadedBytes = bytes
            true
        }.getOrDefault(false)
    }

    private fun Context.getFileName(uri: Uri): String? = when (uri.scheme) {
        ContentResolver.SCHEME_CONTENT -> getContentFileName(uri)
        else -> uri.path?.let(::File)?.name
    }

    private fun Context.getContentFileName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            cursor.moveToFirst()
            return@use cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)
                .let(cursor::getString)
        }
    }.getOrNull()
}

actual data class PlatformDirectory(
    val uri: Uri,
) {
    actual val path: String? =
        uri.path
}
