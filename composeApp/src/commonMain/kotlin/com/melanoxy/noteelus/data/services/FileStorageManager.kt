package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.utils.randomUUID

private val PLAIN_EXTENSION = Regex("[A-Za-z0-9]{1,16}")
private val PLAIN_FILE_NAME = Regex("[A-Za-z0-9._-]+")

interface FileStorageManager {
    fun getStoragePath(): String
    // Returns where the file went: it is not stored under fileName, see storageFileName
    suspend fun saveFile(fileName: String, data: ByteArray): String
    // Writes fileName in the storage folder, replacing any file of that name
    suspend fun saveFileNamed(fileName: String, data: ByteArray): String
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

// Refuses any name that could lead out of the storage folder or is not a plain file name
internal fun requirePlainFileName(fileName: String) {
    require(PLAIN_FILE_NAME.matches(fileName) && ".." !in fileName && fileName != ".") {
        "Invalid file name: $fileName"
    }
}
