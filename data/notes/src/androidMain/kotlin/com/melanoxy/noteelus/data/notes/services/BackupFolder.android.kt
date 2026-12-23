package com.melanoxy.noteelus.data.notes.services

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
    override val isInTheAppsOwnFolder get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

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
            // Written under a name of its own and pending, so nothing lists it half written. Only once
            // it is whole does a backup of the same day go and this one take the name
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.partial")
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@runCatching false
            val written = runCatching { resolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false }.getOrDefault(false)
            if (!written) {
                resolver.delete(uri, null, null)
                return@runCatching false
            }
            delete(fileName, folder)
            resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null)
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
