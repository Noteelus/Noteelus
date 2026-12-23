package com.melanoxy.noteelus.data.lan

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AndroidLanDirectDiskWriter(private val context: Context) : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = false

    private val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Noteelus/"

    override fun defaultFolderLabel(): String = "Downloads/Noteelus"

    private fun legacyDir(): File? =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, "Noteelus").apply { mkdirs() } }

    override suspend fun saveFile(
        fileName: String,
        bytes: ByteArray,
        customFolder: String?,
    ): LanDiskSaveResult? = withContext(Dispatchers.IO) {
        val sanitized = sanitizeLanDirectFileName(fileName)
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val dir = legacyDir() ?: return@runCatching null
                val unique = uniqueLanDirectFileName(sanitized) { File(dir, it).exists() }
                File(dir, unique).writeBytes(bytes)
                return@runCatching LanDiskSaveResult(savedName = unique, locationLabel = defaultFolderLabel())
            }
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
            val unique = uniqueLanDirectFileName(sanitized) { it in existingNames }
            val ext = unique.substringAfterLast('.', "").lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, unique)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@runCatching null
            val wrote = runCatching {
                resolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false
            }.getOrDefault(false)
            if (!wrote) {
                resolver.delete(uri, null, null)
                return@runCatching null
            }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            LanDiskSaveResult(savedName = unique, locationLabel = defaultFolderLabel())
        }.getOrNull()
    }
}
