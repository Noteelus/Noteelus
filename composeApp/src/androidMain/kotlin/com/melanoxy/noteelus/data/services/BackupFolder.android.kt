package com.melanoxy.noteelus.data.services

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Documents/Noteelus, which the Files app shows. From Android 10 the app writes there through
// MediaStore without any permission; before, it keeps them in its own Documents folder
class AndroidBackupFolder(private val context: Context) : BackupFolder {
    override val isChosenByTheUser = false

    private val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/Noteelus/"
    private val collection get() = MediaStore.Files.getContentUri("external")

    private fun olderFolder(): File? =
        context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "Noteelus").apply { mkdirs() } }

    override suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val directory = olderFolder() ?: return@runCatching false
                File(directory, fileName).writeBytes(bytes)
                return@runCatching true
            }
            delete(fileName, folder) // a second backup the same day replaces the first
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
            val uri = context.contentResolver.insert(collection, values) ?: return@runCatching false
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    override suspend fun list(folder: String?): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@runCatching olderFolder()?.list()?.toList() ?: emptyList()
            val names = mutableListOf<String>()
            context.contentResolver.query(
                collection, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(relativePath), null,
            )?.use { cursor -> while (cursor.moveToNext()) names += cursor.getString(0) }
            names
        }.getOrDefault(emptyList())
    }

    // Only the app's own files: one written by an earlier install is left, as Android asks
    override suspend fun delete(fileName: String, folder: String?) {
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    olderFolder()?.let { File(it, fileName).delete() }
                } else {
                    context.contentResolver.delete(
                        collection,
                        "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                        arrayOf(relativePath, fileName),
                    )
                }
            }
        }
    }
}
