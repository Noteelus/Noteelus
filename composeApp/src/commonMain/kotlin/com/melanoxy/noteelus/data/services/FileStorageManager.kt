package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.utils.randomUUID
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.toByteArray

private val PLAIN_EXTENSION = Regex("[A-Za-z0-9]{1,16}")
private val PLAIN_FILE_NAME = Regex("[A-Za-z0-9._-]+")

interface FileStorageManager {
    fun getStoragePath(): String
    // Returns where the file went: it is not stored under fileName, see storageFileName
    suspend fun saveFile(fileName: String, data: ByteArray): String
    // Writes fileName in the storage folder, replacing any file of that name
    suspend fun saveFileNamed(fileName: String, data: ByteArray): String
    // The same from a stream, as a file comes from Drive: the platforms that override it never hold
    // the file whole, so a large video cannot run the phone out of memory. In place once whole only,
    // and, given a size, only at that size: a stream that ended early is never taken for the file
    suspend fun saveFileNamed(fileName: String, data: ByteReadChannel, size: Long? = null): String {
        val bytes = data.toByteArray()
        if (size != null && bytes.size.toLong() != size) throw WrongSizeException(size, bytes.size.toLong())
        return saveFileNamed(fileName, bytes)
    }
    suspend fun readFile(filePath: String): ByteArray?
    suspend fun deleteFile(filePath: String): Boolean
    suspend fun fileExists(filePath: String): Boolean
    // Called while the app is crashing, see CrashNet
    fun appendToCrashLog(entry: String)
}

// A file that came at another size than the one it was said to have: thrown away, never put in place
class WrongSizeException(expected: Long, got: Long) : Exception("expected $expected bytes, got $got")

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
