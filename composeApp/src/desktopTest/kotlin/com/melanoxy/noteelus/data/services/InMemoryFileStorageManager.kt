package com.melanoxy.noteelus.data.services

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

// Named like the real ones, kept in memory. Lets a test make the disk fail
class InMemoryFileStorageManager : FileStorageManager {

    val files = ConcurrentHashMap<String, ByteArray>()
    val crashLog = CopyOnWriteArrayList<String>()
    var crashLogFailure: Throwable? = null
    var writeFailure: Throwable? = null
    var beforeWrite: suspend () -> Unit = {}
    // As a disk slow to answer whether a file is there
    var beforeExists: suspend () -> Unit = {}

    // A folder on the disk instead, for a test whose pictures must decode: Coil reads them there
    var folder = "/memory"

    override fun getStoragePath(): String = folder

    override suspend fun saveFile(fileName: String, data: ByteArray): String {
        beforeWrite()
        writeFailure?.let { throw it }
        val path = "${getStoragePath()}/${storageFileName(fileName)}"
        files[path] = data
        // On the disk too, where a test's pictures decode: Coil reads them there
        if (folder != "/memory") java.io.File(path).writeBytes(data)
        return path
    }

    override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
        requirePlainFileName(fileName)
        beforeWrite()
        writeFailure?.let { throw it }
        val path = "${getStoragePath()}/$fileName"
        files[path] = data
        return path
    }

    // How many times a file was read whole, which an upload never does
    val wholeReads = java.util.concurrent.atomic.AtomicInteger()

    override suspend fun readFile(filePath: String): ByteArray? = files[filePath]?.also { wholeReads.incrementAndGet() }

    override suspend fun fileSize(filePath: String): Long? = files[filePath]?.size?.toLong()

    override suspend fun readPiece(filePath: String, offset: Long, length: Int): ByteArray? = files[filePath]?.let { whole ->
        val start = minOf(offset, whole.size.toLong()).toInt()
        whole.copyOfRange(start, minOf(start.toLong() + length, whole.size.toLong()).toInt())
    }

    override suspend fun deleteFile(filePath: String): Boolean = files.remove(filePath) != null

    override suspend fun fileExists(filePath: String): Boolean {
        beforeExists()
        return files.containsKey(filePath)
    }

    override suspend fun storedFileSizes(): Map<String, Long> =
        files.entries.filter { it.key.startsWith("${getStoragePath()}/") }.associate { it.key.substringAfterLast('/') to it.value.size.toLong() }

    // Kept as entries for the tests that count them, and as a file where the real ones write it
    override fun appendToCrashLog(entry: String) {
        crashLogFailure?.let { throw it }
        crashLog += entry
        val path = "${getStoragePath()}/$CRASH_LOG_FILE_NAME"
        files[path] = (files[path] ?: ByteArray(0)) + entry.encodeToByteArray()
    }
}
