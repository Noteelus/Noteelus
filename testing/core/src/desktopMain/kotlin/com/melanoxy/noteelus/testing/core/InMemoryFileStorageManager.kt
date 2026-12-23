package com.melanoxy.noteelus.testing.core

import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.PENDING_CRASH_FILE_NAME
import com.melanoxy.noteelus.core.platform.capPendingCrashBytes
import com.melanoxy.noteelus.core.platform.decodeAudioWaveform
import com.melanoxy.noteelus.core.platform.encodeAudioWaveform
import com.melanoxy.noteelus.core.platform.readPosterMillisMarker
import com.melanoxy.noteelus.core.platform.requirePlainFileName
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.core.platform.withPosterMillisMarker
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

    override suspend fun existingStorageAndTempFileNames(): Pair<Set<String>, Set<String>> {
        beforeExists()
        val storagePrefix = "${getStoragePath()}/"
        val tempPrefix = "${getTempStoragePath()}/"
        val storageNames = HashSet<String>()
        val tempNames = HashSet<String>()
        for (key in files.keys) {
            if (key.startsWith(storagePrefix)) {
                val rel = key.removePrefix(storagePrefix)
                if ('/' !in rel) storageNames += rel
            } else if (key.startsWith(tempPrefix)) {
                val rel = key.removePrefix(tempPrefix)
                if ('/' !in rel) tempNames += rel
            }
        }
        return storageNames to tempNames
    }

    override suspend fun storedFileSizes(): Map<String, Long> {
        val prefix = "${getStoragePath()}/"
        return files.entries
            .filter { it.key.startsWith(prefix) && '/' !in it.key.removePrefix(prefix) }
            .associate { it.key.substringAfterLast('/') to it.value.size.toLong() }
    }

    override suspend fun saveTempFile(fileName: String, data: ByteArray): String {
        requirePlainFileName(fileName)
        beforeWrite()
        writeFailure?.let { throw it }
        val path = "${getTempStoragePath()}/$fileName"
        files[path] = data
        if (folder != "/memory") {
            java.io.File(getTempStoragePath()).mkdirs()
            java.io.File(path).writeBytes(data)
        }
        return path
    }

    override suspend fun tempFileExists(fileName: String): Boolean {
        requirePlainFileName(fileName)
        beforeExists()
        return files.containsKey("${getTempStoragePath()}/$fileName")
    }

    override suspend fun deleteTempFile(fileName: String): Boolean {
        requirePlainFileName(fileName)
        val path = "${getTempStoragePath()}/$fileName"
        if (folder != "/memory") java.io.File(path).delete()
        return files.remove(path) != null
    }

    override suspend fun promoteTempFile(fileName: String): String? {
        requirePlainFileName(fileName)
        val tempPath = "${getTempStoragePath()}/$fileName"
        val bytes = files.remove(tempPath) ?: return null
        val permPath = "${getStoragePath()}/$fileName"
        files[permPath] = bytes
        if (folder != "/memory") {
            java.io.File(tempPath).delete()
            java.io.File(permPath).writeBytes(bytes)
        }
        return permPath
    }

    override suspend fun clearTempFiles() {
        val prefix = "${getTempStoragePath()}/"
        files.keys.filter { it.startsWith(prefix) }.forEach { files.remove(it) }
        if (folder != "/memory") java.io.File(getTempStoragePath()).deleteRecursively()
    }

    override suspend fun clearTempFilesExcept(keepNames: Set<String>) {
        if (keepNames.isEmpty()) {
            clearTempFiles()
            return
        }
        val prefix = "${getTempStoragePath()}/"
        files.keys.filter { it.startsWith(prefix) && it.removePrefix(prefix) !in keepNames }.forEach { files.remove(it) }
        if (folder != "/memory") {
            java.io.File(getTempStoragePath()).listFiles()?.forEach { child ->
                if (child.name !in keepNames) child.deleteRecursively()
            }
        }
    }

    override suspend fun posterFileExists(storedName: String): Boolean {
        requirePlainFileName(storedName)
        return files.containsKey(posterPathOf(storedName))
    }

    override suspend fun posterMillisOf(storedName: String): Long? {
        requirePlainFileName(storedName)
        val bytes = files[posterPathOf(storedName)] ?: return null
        return readPosterMillisMarker(bytes)
    }

    override suspend fun savePosterFile(storedName: String, data: ByteArray, posterMillis: Long?): String {
        requirePlainFileName(storedName)
        val payload = if (posterMillis != null) withPosterMillisMarker(data, posterMillis) else data
        val path = posterPathOf(storedName)
        files[path] = payload
        if (folder != "/memory") {
            java.io.File(getPosterStoragePath()).mkdirs()
            java.io.File(path).writeBytes(payload)
        }
        return path
    }

    override suspend fun prunePosterFiles(keepUuids: Set<String>) {
        val prefix = "${getPosterStoragePath()}/"
        files.keys.filter { it.startsWith(prefix) && it.endsWith(".jpg") }.forEach { path ->
            val stored = path.removePrefix(prefix).removeSuffix(".jpg")
            if (stored.substringBefore('.').lowercase() !in keepUuids) {
                files.remove(path)
                if (folder != "/memory") java.io.File(path).delete()
            }
        }
    }

    // Kept as entries for the tests that count them, and as a file where the real ones write it
    override fun appendToCrashLog(entry: String) {
        crashLogFailure?.let { throw it }
        crashLog += entry
        val path = "${getStoragePath()}/$CRASH_LOG_FILE_NAME"
        files[path] = (files[path] ?: ByteArray(0)) + entry.encodeToByteArray()
    }

    override fun writePendingCrashReport(entry: String) {
        crashLogFailure?.let { throw it }
        val path = "${getStoragePath()}/$PENDING_CRASH_FILE_NAME"
        files[path] = capPendingCrashBytes(entry.encodeToByteArray())
    }

    override suspend fun readNoteSnapshotsJson(key: String): String? {
        requirePlainFileName(key)
        val path = "${getNoteSnapshotsPath()}/$key.json"
        return files[path]?.decodeToString()
            ?: if (folder != "/memory") java.io.File(path).takeIf { it.exists() }?.readText() else null
    }

    override suspend fun writeNoteSnapshotsJson(key: String, json: String) {
        requirePlainFileName(key)
        val path = "${getNoteSnapshotsPath()}/$key.json"
        files[path] = json.encodeToByteArray()
        if (folder != "/memory") {
            java.io.File(getNoteSnapshotsPath()).mkdirs()
            java.io.File(path).writeText(json)
        }
    }

    override suspend fun deleteNoteSnapshots(key: String) {
        requirePlainFileName(key)
        val path = "${getNoteSnapshotsPath()}/$key.json"
        files.remove(path)
        if (folder != "/memory") java.io.File(path).delete()
    }

    override suspend fun readWaveformFile(storedName: String): AudioWaveform? {
        requirePlainFileName(storedName)
        val bytes = files[waveformPathOf(storedName)]
            ?: if (folder != "/memory") java.io.File(waveformPathOf(storedName)).takeIf { it.exists() }?.readBytes() else null
        return bytes?.let(::decodeAudioWaveform)
    }

    override suspend fun saveWaveformFile(storedName: String, waveform: AudioWaveform): String {
        requirePlainFileName(storedName)
        val payload = encodeAudioWaveform(waveform)
        val path = waveformPathOf(storedName)
        files[path] = payload
        if (folder != "/memory") {
            java.io.File(getWaveformStoragePath()).mkdirs()
            java.io.File(path).writeBytes(payload)
        }
        return path
    }
}
