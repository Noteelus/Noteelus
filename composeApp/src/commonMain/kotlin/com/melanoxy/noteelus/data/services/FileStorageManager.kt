package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.utils.randomUUID

private val PLAIN_EXTENSION = Regex("[A-Za-z0-9]{1,16}")

interface FileStorageManager {
    fun getStoragePath(): String
    // Returns where the file went: it is not stored under fileName, see storageFileName
    suspend fun saveFile(fileName: String, data: ByteArray): String
    suspend fun readFile(filePath: String): ByteArray?
    suspend fun deleteFile(filePath: String): Boolean
    suspend fun fileExists(filePath: String): Boolean
    // Called while the app is crashing, see CrashNet
    fun appendToCrashLog(entry: String)
}

// A random name, so that two files never share one, with nothing of the original name but a plain
// extension, so that no name can lead out of the storage folder
internal fun storageFileName(fileName: String): String {
    val extension = fileName.substringAfterLast('.', "")
    return if (PLAIN_EXTENSION.matches(extension)) "$randomUUID.$extension" else randomUUID
}
