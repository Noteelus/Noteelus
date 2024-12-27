package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class FileStorageManagerImpl : FileStorageManager {

    private val fileDir: File
        get() {
            val appDataDir = when {
                System.getProperty("os.name").lowercase().contains("win") -> {
                    System.getenv("APPDATA")
                }
                System.getProperty("os.name").lowercase().contains("mac") -> {
                    System.getProperty("user.home") + "/Library/Application Support"
                }
                else -> {
                    System.getProperty("user.home") + "/.local/share"
                }
            }

            return File(appDataDir, "Noteelus").apply {
                mkdirs()
                if (System.getProperty("os.name").lowercase().contains("win")) {
                    Runtime.getRuntime().exec("attrib +h \"$absolutePath\"")
                }
            }
        }

    override fun getStoragePath(): String {
        return fileDir.absolutePath
    }

    override suspend fun saveFile(fileName: String, data: ByteArray): String = withContext(
        Dispatchers.IO) {
        try {
            val file = File(fileDir, fileName)
            file.writeBytes(data)
            file.absolutePath
        } catch (e: Exception) {
            throw Exception("Failed to save file: ${e.message}")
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

    private fun isFileInAppDirectory(file: File): Boolean {
        return try {
            file.canonicalPath.startsWith(fileDir.canonicalPath)
        } catch (e: Exception) {
            false
        }
    }
}