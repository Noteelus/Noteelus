package com.melanoxy.noteelus.data.lan

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

private const val FOLDER_LABEL = "Downloads/Noteelus"

class AndroidLanDirectDiskWriter(private val context: Context) : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = false

    private val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Noteelus/"

    override fun defaultFolderLabel(): String = FOLDER_LABEL

    private fun legacyDir(): File? =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, "Noteelus").apply { mkdirs() } }

    override suspend fun freeBytes(customFolder: String?): Long? = withContext(Dispatchers.IO) {
        runCatching { StatFs(Environment.getExternalStorageDirectory().path).availableBytes }.getOrNull()
    }

    override suspend fun createFile(fileName: String, customFolder: String?): LanDiskFile? = withContext(Dispatchers.IO) {
        val sanitized = sanitizeLanDirectFileName(fileName)
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) createInOwnFolder(sanitized) else createInDownloads(sanitized)
        }.getOrNull()
    }

    private fun createInOwnFolder(name: String): LanDiskFile? {
        val dir = legacyDir() ?: return null
        val partial = File(dir, "$name.partial-${System.nanoTime()}")
        return PartialFile(dir, name, partial, FileOutputStream(partial))
    }

    // Hidden from the other apps until it is whole. Android deletes by itself one that never is
    private fun createInDownloads(name: String): LanDiskFile? {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val existingNames = buildSet {
            resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(relativePath),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
        val unique = uniqueLanDirectFileName(name) { it in existingNames }
        val ext = unique.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, unique)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        val output = runCatching { resolver.openOutputStream(uri) }.getOrNull()
        if (output == null) {
            resolver.delete(uri, null, null)
            return null
        }
        return PendingDownload(resolver, uri, unique, output)
    }

    private class PartialFile(
        private val dir: File,
        private val name: String,
        private val partial: File,
        private val output: FileOutputStream,
    ) : LanDiskFile {
        override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) { output.write(bytes) }

        override suspend fun finish(): LanDiskSaveResult? = withContext(Dispatchers.IO) {
            val isWritten = runCatching { output.close() }.isSuccess
            val unique = uniqueLanDirectFileName(name) { File(dir, it).exists() }
            if (isWritten && partial.renameTo(File(dir, unique))) {
                LanDiskSaveResult(savedName = unique, locationLabel = FOLDER_LABEL)
            } else {
                discard()
                null
            }
        }

        override fun discard() {
            runCatching { output.close() }
            runCatching { partial.delete() }
        }
    }

    private class PendingDownload(
        private val resolver: ContentResolver,
        private val uri: Uri,
        private val name: String,
        private val output: OutputStream,
    ) : LanDiskFile {
        private var isFinished = false

        override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) { output.write(bytes) }

        override suspend fun finish(): LanDiskSaveResult? = withContext(Dispatchers.IO) {
            try {
                output.close()
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                isFinished = true
                LanDiskSaveResult(savedName = shownName() ?: name, locationLabel = FOLDER_LABEL)
            } catch (_: Exception) {
                discard()
                null
            }
        }

        // Android gives another name when a file took this one meanwhile
        private fun shownName(): String? = runCatching {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

        override fun discard() {
            if (isFinished) return
            runCatching { output.close() }
            runCatching { resolver.delete(uri, null, null) }
        }
    }
}
