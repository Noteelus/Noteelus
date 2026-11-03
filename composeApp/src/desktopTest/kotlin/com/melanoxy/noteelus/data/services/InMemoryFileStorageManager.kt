package com.melanoxy.noteelus.data.services

import java.util.concurrent.ConcurrentHashMap

// Named like the real ones, kept in memory. Lets a test make the disk fail
class InMemoryFileStorageManager : FileStorageManager {

    val files = ConcurrentHashMap<String, ByteArray>()
    var writeFailure: Throwable? = null
    var beforeWrite: suspend () -> Unit = {}

    override fun getStoragePath(): String = "/memory"

    override suspend fun saveFile(fileName: String, data: ByteArray): String {
        beforeWrite()
        writeFailure?.let { throw it }
        val path = "${getStoragePath()}/${storageFileName(fileName)}"
        files[path] = data
        return path
    }

    override suspend fun readFile(filePath: String): ByteArray? = files[filePath]

    override suspend fun deleteFile(filePath: String): Boolean = files.remove(filePath) != null

    override suspend fun fileExists(filePath: String): Boolean = files.containsKey(filePath)
}
