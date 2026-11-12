package com.melanoxy.noteelus.data.services

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class FileStorageManagerImpl(
    private val context: Context
) : FileStorageManager {

    private val fileDir: File
        get() = context.filesDir

    override fun getStoragePath(): String {
        return fileDir.absolutePath
    }

    override suspend fun saveFile(fileName: String, data: ByteArray): String = withContext(
        Dispatchers.IO) {
        try {
            val file = File(fileDir, storageFileName(fileName))
            file.writeBytes(data)
            file.absolutePath
        } catch (e: Exception) {
            throw Exception("Failed to save file: ${e.message}")
        }
    }

    override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
        requirePlainFileName(fileName)
        return withContext(Dispatchers.IO) {
            try {
                // Written aside, then put in place whole: a file cut by a crash or a full disk must
                // not look there, as sync would then never bring it again
                val file = File(fileDir, fileName)
                val part = File(fileDir, "$fileName.part")
                part.writeBytes(data)
                java.nio.file.Files.move(
                    part.toPath(), file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                )
                file.absolutePath
            } catch (e: Exception) {
                throw Exception("Failed to save file: ${e.message}")
            }
        }
    }

    override suspend fun readFile(filePath: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)
            if (file.exists() && isFileInAppDirectory(file)) {
                file.readBytes()
            } else null
        } catch (e: Exception) {
            throw Exception("Failed to read file: ${e.message}")
        }
    }

    override suspend fun deleteFile(filePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)
            if (isFileInAppDirectory(file)) {
                file.delete()
            } else false
        } catch (e: Exception) {
            throw Exception("Failed to delete file: ${e.message}")
        }
    }

    override suspend fun fileExists(filePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(filePath)
        file.exists() && isFileInAppDirectory(file)
    }

    override fun appendToCrashLog(entry: String) {
        val crashLog = File(fileDir, CRASH_LOG_FILE_NAME)
        val log = if (crashLog.exists()) crashLog.readBytes() else ByteArray(0)
        crashLog.writeBytes(keepCrashLogEnd(log + entry.encodeToByteArray()))
    }

    private fun isFileInAppDirectory(file: File): Boolean {
        return try {
            file.canonicalPath.startsWith(fileDir.canonicalPath)
        } catch (e: Exception) {
            false
        }
    }
}