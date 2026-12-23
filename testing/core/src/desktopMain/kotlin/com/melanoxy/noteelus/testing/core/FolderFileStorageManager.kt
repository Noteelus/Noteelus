package com.melanoxy.noteelus.testing.core

import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.requirePlainFileName
import com.melanoxy.noteelus.core.platform.storageFileName
import java.io.File
import java.io.RandomAccessFile

// The app's files in a folder of the disk a test chose, as the real ones keep them: what a vault
// over that same folder sees, and what a measure reads
class FolderFileStorageManager(private val folder: File) : FileStorageManager {

    // How many times a file was read whole
    val wholeReads = java.util.concurrent.atomic.AtomicInteger()

    override fun getStoragePath(): String = folder.path

    override suspend fun saveFile(fileName: String, data: ByteArray): String =
        File(folder, storageFileName(fileName)).apply { writeBytes(data) }.path

    override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
        requirePlainFileName(fileName)
        return File(folder, fileName).apply { writeBytes(data) }.path
    }

    override suspend fun readFile(filePath: String): ByteArray? =
        File(filePath).takeIf { it.isFile }?.readBytes()?.also { wholeReads.incrementAndGet() }

    override suspend fun fileSize(filePath: String): Long? = File(filePath).takeIf { it.isFile }?.length()

    override suspend fun readPiece(filePath: String, offset: Long, length: Int): ByteArray? {
        val file = File(filePath)
        if (!file.isFile) return null
        return RandomAccessFile(file, "r").use { opened ->
            val start = minOf(offset, opened.length())
            val piece = ByteArray(minOf(length.toLong(), opened.length() - start).toInt())
            opened.seek(start)
            opened.readFully(piece)
            piece
        }
    }

    override suspend fun deleteFile(filePath: String): Boolean = File(filePath).delete()

    override suspend fun fileExists(filePath: String): Boolean = File(filePath).exists()

    override suspend fun existingStorageAndTempFileNames(): Pair<Set<String>, Set<String>> {
        val storageNames = folder.listFiles()?.asSequence()
            ?.filter { it.isFile }
            ?.mapTo(HashSet()) { it.name }
            ?: emptySet()
        val tempNames = File(getTempStoragePath()).listFiles()?.asSequence()
            ?.filter { it.isFile }
            ?.mapTo(HashSet()) { it.name }
            ?: emptySet()
        return storageNames to tempNames
    }

    override fun appendToCrashLog(entry: String) {}
}
