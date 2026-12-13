package com.melanoxy.noteelus.ui.components.fileKit.core

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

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
