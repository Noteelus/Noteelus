package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.common.randomUUID
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath

private val PLAIN_EXTENSION = Regex("[A-Za-z0-9]{1,16}")
private val PLAIN_FILE_NAME = Regex("[A-Za-z0-9._-]+")

// Whether a name can only be that of a file right in a folder, never a way out of it
fun isNameInAFolder(name: String) = name.isNotBlank() && '/' !in name && '\\' !in name && name != "." && name != ".."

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
    // The size of a file, and length bytes of it from offset (fewer at its end), null when it is not
    // there: what a file going up to Drive reads, a piece at a time. The platforms that override
    // them never read the file whole
    suspend fun fileSize(filePath: String): Long? = readFile(filePath)?.size?.toLong()
    suspend fun readPiece(filePath: String, offset: Long, length: Int): ByteArray? = readFile(filePath)?.let { whole ->
        val start = minOf(offset, whole.size.toLong()).toInt()
        whole.copyOfRange(start, minOf(start.toLong() + length, whole.size.toLong()).toInt())
    }
    suspend fun deleteFile(filePath: String): Boolean
    suspend fun fileExists(filePath: String): Boolean
    // Single-pass snapshot of plain file names currently in storage and temp-media, or null when
    // a platform or test stub does not support batch scanning (callers fall back to fileExists).
    suspend fun existingStorageAndTempFileNames(): Pair<Set<String>, Set<String>>? = null
    // The same for these names alone, those a note embeds: the platforms that override it look at
    // these files and list no folder, so its cost does not grow with the files of the other notes
    suspend fun existingStorageAndTempFileNames(among: Set<String>): Pair<Set<String>, Set<String>>? =
        existingStorageAndTempFileNames()?.let { (stored, temp) -> among.filterTo(HashSet()) { it in stored } to among.filterTo(HashSet()) { it in temp } }
    // The files of the storage folder by name, with their sizes, folders left out: where a file
    // being added looks for one of its size, and what the launch's clean-up looks over
    // (docs/design/note-files.md). One listing and one size per file, nothing read
    suspend fun storedFileSizes(): Map<String, Long> = withContext(Dispatchers.Default) {
        val folder = getStoragePath().toPath()
        val system = platformFileSystem
        if (!system.exists(folder)) return@withContext emptyMap()
        system.list(folder).mapNotNull { path ->
            val metadata = system.metadataOrNull(path) ?: return@mapNotNull null
            if (!metadata.isRegularFile) null else path.name to (metadata.size ?: return@mapNotNull null)
        }.toMap()
    }
    // When each file of the storage folder was last written, by name, in milliseconds: the gallery's
    // order for a file with no row on this device (one that came from Drive). Nothing read
    suspend fun storedFileTimes(): Map<String, Long> = withContext(Dispatchers.Default) {
        val folder = getStoragePath().toPath()
        val system = platformFileSystem
        if (!system.exists(folder)) return@withContext emptyMap()
        system.list(folder).mapNotNull { path ->
            val metadata = system.metadataOrNull(path) ?: return@mapNotNull null
            if (!metadata.isRegularFile) null else path.name to (metadata.lastModifiedAtMillis ?: return@mapNotNull null)
        }.toMap()
    }
    // Releases any open native player or file handle held inside path before deletion
    fun releaseFilesIn(path: String) {}
    // Called while the app is crashing, see CrashNet
    fun appendToCrashLog(entry: String)
    // Stores the latest uncaught crash alone so the next launch can offer to report it
    fun writePendingCrashReport(entry: String) {}

    // Temporary folder for on-demand streaming/viewing of ONLINE_ONLY attachments; never counted as
    // permanent local files in storedFileSizes() and cleared when leaving the note or app.
    fun getTempStoragePath(): String = "${getStoragePath()}/temp-media"

    suspend fun saveTempFile(fileName: String, data: ByteArray): String = withContext(Dispatchers.Default) {
        requirePlainFileName(fileName)
        val system = platformFileSystem
        val folder = getTempStoragePath().toPath()
        system.createDirectories(folder)
        val target = folder / fileName
        val part = folder / "$fileName.$randomUUID.part"
        try {
            system.write(part) { write(data) }
            system.atomicMove(part, target)
            target.toString()
        } catch (t: Throwable) {
            runCatching { system.delete(part, mustExist = false) }
            throw t
        }
    }

    suspend fun saveTempFile(fileName: String, data: ByteReadChannel, size: Long? = null): String {
        val bytes = data.toByteArray()
        if (size != null && bytes.size.toLong() != size) throw WrongSizeException(size, bytes.size.toLong())
        return saveTempFile(fileName, bytes)
    }

    suspend fun tempFileExists(fileName: String): Boolean = withContext(Dispatchers.Default) {
        requirePlainFileName(fileName)
        val path = (getTempStoragePath().toPath() / fileName).toString()
        fileExists(path)
    }

    suspend fun deleteTempFile(fileName: String): Boolean = withContext(Dispatchers.Default) {
        requirePlainFileName(fileName)
        val path = (getTempStoragePath().toPath() / fileName).toString()
        releaseFilesIn(path)
        deleteFile(path)
    }

    // Moves a verified temp file into permanent storage without loading it into memory.
    suspend fun promoteTempFile(fileName: String): String? = withContext(Dispatchers.Default) {
        requirePlainFileName(fileName)
        val system = platformFileSystem
        val temp = getTempStoragePath().toPath() / fileName
        if (!system.exists(temp)) return@withContext null
        val target = getStoragePath().toPath() / fileName
        releaseFilesIn(temp.toString())
        try {
            system.atomicMove(temp, target)
            target.toString()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun clearTempFiles() {
        withContext(Dispatchers.Default) {
            val tempPath = getTempStoragePath()
            releaseFilesIn(tempPath)
            val folder = tempPath.toPath()
            val system = platformFileSystem
            if (system.exists(folder)) {
                runCatching { system.deleteRecursively(folder, mustExist = false) }
            }
        }
    }

    suspend fun clearTempFilesExcept(keepNames: Set<String>) {
        if (keepNames.isEmpty()) {
            clearTempFiles()
            return
        }
        withContext(Dispatchers.Default) {
            val folder = getTempStoragePath().toPath()
            val system = platformFileSystem
            if (!system.exists(folder)) return@withContext
            runCatching {
                for (entry in system.list(folder)) {
                    if (entry.name !in keepNames) {
                        releaseFilesIn(entry.toString())
                        system.deleteRecursively(entry, mustExist = false)
                    }
                }
            }
        }
    }

    // Persistent JPEG thumbnail posters for videos (including online-only videos whose full video is evicted).
    fun getPosterStoragePath(): String = "${getStoragePath()}/video-posters"

    fun posterPathOf(storedName: String): String {
        requirePlainFileName(storedName)
        return (getPosterStoragePath().toPath() / "$storedName.jpg").toString()
    }

    suspend fun posterFileExists(storedName: String): Boolean = withContext(Dispatchers.Default) {
        fileExists(posterPathOf(storedName))
    }

    suspend fun posterMillisOf(storedName: String): Long? = withContext(Dispatchers.Default) {
        requirePlainFileName(storedName)
        val system = platformFileSystem
        val target = getPosterStoragePath().toPath() / "$storedName.jpg"
        if (!system.exists(target)) return@withContext null
        runCatching {
            val header = ByteArray(64)
            var total = 0
            system.read(target) {
                while (total < header.size) {
                    val n = read(header, total, header.size - total)
                    if (n <= 0) break
                    total += n
                }
            }
            readPosterMillisMarker(if (total == header.size) header else header.copyOf(total))
        }.getOrNull()
    }

    suspend fun savePosterFile(storedName: String, data: ByteArray, posterMillis: Long? = null): String = withContext(Dispatchers.Default) {
        requirePlainFileName(storedName)
        val payload = if (posterMillis != null) withPosterMillisMarker(data, posterMillis) else data
        val system = platformFileSystem
        val folder = getPosterStoragePath().toPath()
        system.createDirectories(folder)
        val target = folder / "$storedName.jpg"
        val part = folder / "$storedName.jpg.$randomUUID.part"
        try {
            system.write(part) { write(payload) }
            system.atomicMove(part, target)
            target.toString()
        } catch (t: Throwable) {
            runCatching { system.delete(part, mustExist = false) }
            throw t
        }
    }

    suspend fun prunePosterFiles(keepUuids: Set<String>) {
        withContext(Dispatchers.Default) {
            val system = platformFileSystem
            val folder = getPosterStoragePath().toPath()
            if (!system.exists(folder)) return@withContext
            val entries = runCatching { system.list(folder) }.getOrNull() ?: return@withContext
            for (path in entries) {
                val fileName = path.name
                if (!fileName.endsWith(".jpg")) continue
                val stored = fileName.removeSuffix(".jpg")
                val uuid = stored.substringBefore('.').lowercase()
                if (uuid !in keepUuids) {
                    runCatching { deleteFile(path.toString()) }
                }
            }
        }
    }

    // Persistent JPEG cover thumbnails for Library comics (including external folder sources).
    fun getComicCoverStoragePath(): String = "${getStoragePath()}/comic-covers"

    fun comicCoverPathOf(cacheKey: String): String {
        requirePlainFileName(cacheKey)
        return (getComicCoverStoragePath().toPath() / "$cacheKey.jpg").toString()
    }

    suspend fun comicCoverExists(cacheKey: String): Boolean = withContext(IoDispatcher) {
        fileExists(comicCoverPathOf(cacheKey))
    }

    suspend fun existingComicCoverKeys(): Set<String> = withContext(IoDispatcher) {
        val system = platformFileSystem
        val folder = getComicCoverStoragePath().toPath()
        if (!system.exists(folder)) return@withContext emptySet()
        val entries = runCatching { system.list(folder) }.getOrNull() ?: return@withContext emptySet()
        val keys = HashSet<String>(entries.size)
        for (path in entries) {
            val fileName = path.name
            if (fileName.endsWith(".jpg")) {
                keys += fileName.removeSuffix(".jpg")
            }
        }
        keys
    }

    suspend fun readComicCoverBytes(cacheKey: String): ByteArray? = withContext(IoDispatcher) {
        requirePlainFileName(cacheKey)
        val system = platformFileSystem
        val target = getComicCoverStoragePath().toPath() / "$cacheKey.jpg"
        if (!system.exists(target)) return@withContext null
        runCatching { system.read(target) { readByteArray() } }.getOrNull()
    }

    suspend fun saveComicCover(cacheKey: String, data: ByteArray): String = withContext(IoDispatcher) {
        requirePlainFileName(cacheKey)
        val system = platformFileSystem
        val folder = getComicCoverStoragePath().toPath()
        system.createDirectories(folder)
        comicCoverKeyLock(cacheKey).withLock {
            val target = folder / "$cacheKey.jpg"
            val part = folder / "$cacheKey.jpg.$randomUUID.part"
            try {
                system.write(part) { write(data) }
                system.atomicMove(part, target)
                target.toString()
            } catch (t: Throwable) {
                runCatching { system.delete(part, mustExist = false) }
                throw t
            }
        }
    }

    suspend fun saveComicCoverBatch(
        covers: Map<String, ByteArray>,
        existingKeys: Set<String>? = null,
    ): Map<String, String> = withContext(IoDispatcher) {
        if (covers.isEmpty()) return@withContext emptyMap()
        val pending = ArrayList<Map.Entry<String, ByteArray>>(covers.size)
        for (entry in covers.entries) {
            requirePlainFileName(entry.key)
            if (existingKeys == null || entry.key !in existingKeys) {
                pending += entry
            }
        }
        if (pending.isEmpty()) return@withContext emptyMap()
        val system = platformFileSystem
        val folder = getComicCoverStoragePath().toPath()
        system.createDirectories(folder)
        val semaphore = Semaphore(4)
        val saved = coroutineScope {
            pending.map { (cacheKey, data) ->
                async {
                    comicCoverKeyLock(cacheKey).withLock {
                        semaphore.withPermit {
                            val target = folder / "$cacheKey.jpg"
                            if (system.exists(target)) return@withPermit null
                            val part = folder / "$cacheKey.jpg.$randomUUID.part"
                            try {
                                system.write(part) { write(data) }
                                if (system.exists(target)) {
                                    runCatching { system.delete(part, mustExist = false) }
                                    return@withPermit null
                                }
                                system.atomicMove(part, target)
                                cacheKey to target.toString()
                            } catch (t: Throwable) {
                                runCatching { system.delete(part, mustExist = false) }
                                throw t
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        val out = HashMap<String, String>(saved.size)
        for (pair in saved) {
            if (pair != null) out[pair.first] = pair.second
        }
        out
    }

    suspend fun pruneComicCovers(
        keepKeys: Set<String>,
        onlyPrefixes: Set<String> = emptySet(),
    ) {
        withContext(IoDispatcher) {
            val system = platformFileSystem
            val folder = getComicCoverStoragePath().toPath()
            if (!system.exists(folder)) return@withContext
            val entries = runCatching { system.list(folder) }.getOrNull() ?: return@withContext
            for (path in entries) {
                val fileName = path.name
                if (!fileName.endsWith(".jpg")) continue
                val key = fileName.removeSuffix(".jpg")
                if (onlyPrefixes.isNotEmpty() && onlyPrefixes.none { key.startsWith(it) }) continue
                if (key !in keepKeys) {
                    runCatching { deleteFile(path.toString()) }
                }
            }
        }
    }

    // Persistent quantized peak/RMS waveform cache for local & evicted audio files (never sealed files).
    fun getWaveformStoragePath(): String = "${getStoragePath()}/audio-waveforms"

    fun waveformPathOf(storedName: String): String {
        requirePlainFileName(storedName)
        return (getWaveformStoragePath().toPath() / "$storedName.wave").toString()
    }

    suspend fun readWaveformFile(storedName: String): AudioWaveform? = withContext(Dispatchers.Default) {
        requirePlainFileName(storedName)
        val system = platformFileSystem
        val target = getWaveformStoragePath().toPath() / "$storedName.wave"
        if (!system.exists(target)) return@withContext null
        runCatching {
            val bytes = system.read(target) { readByteArray() }
            decodeAudioWaveform(bytes)
        }.getOrNull()
    }

    suspend fun saveWaveformFile(storedName: String, waveform: AudioWaveform): String = withContext(Dispatchers.Default) {
        requirePlainFileName(storedName)
        val payload = encodeAudioWaveform(waveform)
        val system = platformFileSystem
        val folder = getWaveformStoragePath().toPath()
        system.createDirectories(folder)
        val target = folder / "$storedName.wave"
        val part = folder / "$storedName.wave.$randomUUID.part"
        try {
            system.write(part) { write(payload) }
            system.atomicMove(part, target)
            target.toString()
        } catch (t: Throwable) {
            runCatching { system.delete(part, mustExist = false) }
            throw t
        }
    }

    // Copies a bounded remote byte source into a unique scratch file inside temp-media/ for
    // one-shot waveform extraction; caller must delete the returned path in a finally block.
    suspend fun writeScratchMediaCopy(
        storedName: String,
        source: RandomAccessByteSource,
        maxBytes: Long,
    ): String? = withContext(Dispatchers.Default) {
        val total = source.size
        if (total <= 0L || total > maxBytes) return@withContext null
        val ext = storedName.substringAfterLast('.', "").takeIf { PLAIN_EXTENSION.matches(it) } ?: "bin"
        val system = platformFileSystem
        val folder = getTempStoragePath().toPath()
        system.createDirectories(folder)
        val target = folder / "wf_$randomUUID.$ext"
        try {
            var offset = 0L
            val buf = ByteArray(64 * 1024)
            system.write(target) {
                while (offset < total) {
                    val want = minOf(buf.size.toLong(), total - offset).toInt()
                    val read = source.readAt(offset, buf, 0, want)
                    if (read <= 0) break
                    write(buf, 0, read)
                    offset += read
                }
            }
            if (offset != total) {
                runCatching { system.delete(target, mustExist = false) }
                return@withContext null
            }
            target.toString()
        } catch (t: Throwable) {
            runCatching { system.delete(target, mustExist = false) }
            if (t is kotlinx.coroutines.CancellationException) throw t
            null
        }
    }

    // Device-local note version snapshots & external-conflict metadata, stored outside the root
    // storage folder so storedFileSizes() ignores them and no Room schema migration is needed.
    fun getNoteSnapshotsPath(): String = "${getStoragePath()}/note-snapshots"

    suspend fun readNoteSnapshotsJson(key: String): String? = withContext(Dispatchers.Default) {
        requirePlainFileName(key)
        val system = platformFileSystem
        val target = getNoteSnapshotsPath().toPath() / "$key.json"
        if (!system.exists(target)) return@withContext null
        runCatching { system.read(target) { readUtf8() } }.getOrNull()
    }

    suspend fun writeNoteSnapshotsJson(key: String, json: String) {
        withContext(Dispatchers.Default) {
            requirePlainFileName(key)
            val system = platformFileSystem
            val folder = getNoteSnapshotsPath().toPath()
            system.createDirectories(folder)
            val target = folder / "$key.json"
            val part = folder / "$key.json.$randomUUID.part"
            try {
                system.write(part) { writeUtf8(json) }
                system.atomicMove(part, target)
            } catch (t: Throwable) {
                runCatching { system.delete(part, mustExist = false) }
                throw t
            }
        }
    }

    suspend fun deleteNoteSnapshots(key: String) {
        withContext(Dispatchers.Default) {
            requirePlainFileName(key)
            val system = platformFileSystem
            val target = getNoteSnapshotsPath().toPath() / "$key.json"
            if (system.exists(target)) {
                runCatching { system.delete(target, mustExist = false) }
            }
        }
    }
}

private val comicCoverKeyLocks = Array(32) { Mutex() }

private fun comicCoverKeyLock(cacheKey: String): Mutex =
    comicCoverKeyLocks[(cacheKey.hashCode() and 0x7fffffff) % comicCoverKeyLocks.size]

// A file that came at another size than the one it was said to have: thrown away, never put in place
class WrongSizeException(expected: Long, got: Long) : Exception("expected $expected bytes, got $got")

// A random name, so that two files never share one, with nothing of the original name but a plain
// extension, so that no name can lead out of the storage folder
fun storageFileName(fileName: String): String {
    val extension = storedExtensionOf(fileName)
    return if (extension.isNotEmpty()) "$randomUUID.$extension" else randomUUID
}

// The extension a file of this name is stored with, "" when it has none or one that is not plain
fun storedExtensionOf(fileName: String): String {
    val extension = fileName.substringAfterLast('.', "")
    return if (PLAIN_EXTENSION.matches(extension)) extension else ""
}

// Refuses any name that could lead out of the storage folder or is not a plain file name
fun requirePlainFileName(fileName: String) {
    require(PLAIN_FILE_NAME.matches(fileName) && ".." !in fileName && fileName != ".") {
        "Invalid file name: $fileName"
    }
}

private const val WAVEFORM_MAGIC_0 = 'N'.code.toByte()
private const val WAVEFORM_MAGIC_1 = 'W'.code.toByte()
private const val WAVEFORM_MAGIC_2 = 'V'.code.toByte()
private const val WAVEFORM_MAGIC_3 = '1'.code.toByte()
private const val WAVEFORM_HEADER_BYTES = 16
private const val WAVEFORM_MAX_BUCKETS = 2048

fun encodeAudioWaveform(waveform: AudioWaveform): ByteArray {
    val count = minOf(waveform.peaks.size, waveform.rms.size).coerceIn(1, WAVEFORM_MAX_BUCKETS)
    val out = ByteArray(WAVEFORM_HEADER_BYTES + count * 2)
    out[0] = WAVEFORM_MAGIC_0
    out[1] = WAVEFORM_MAGIC_1
    out[2] = WAVEFORM_MAGIC_2
    out[3] = WAVEFORM_MAGIC_3
    val dur = waveform.durationMillis.coerceAtLeast(0L)
    for (i in 0 until 8) {
        out[4 + i] = ((dur ushr ((7 - i) * 8)) and 0xFFL).toByte()
    }
    out[12] = ((count ushr 24) and 0xFF).toByte()
    out[13] = ((count ushr 16) and 0xFF).toByte()
    out[14] = ((count ushr 8) and 0xFF).toByte()
    out[15] = (count and 0xFF).toByte()
    for (i in 0 until count) {
        val peakByte = (waveform.peaks[i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val rmsByte = (waveform.rms[i].coerceIn(0f, waveform.peaks[i].coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, peakByte)
        out[WAVEFORM_HEADER_BYTES + i] = peakByte.toByte()
        out[WAVEFORM_HEADER_BYTES + count + i] = rmsByte.toByte()
    }
    return out
}

fun decodeAudioWaveform(bytes: ByteArray): AudioWaveform? {
    if (bytes.size < WAVEFORM_HEADER_BYTES + 2) return null
    if (bytes[0] != WAVEFORM_MAGIC_0 ||
        bytes[1] != WAVEFORM_MAGIC_1 ||
        bytes[2] != WAVEFORM_MAGIC_2 ||
        bytes[3] != WAVEFORM_MAGIC_3
    ) return null
    var durationMillis = 0L
    for (i in 0 until 8) {
        durationMillis = (durationMillis shl 8) or (bytes[4 + i].toLong() and 0xFFL)
    }
    val count = ((bytes[12].toInt() and 0xFF) shl 24) or
        ((bytes[13].toInt() and 0xFF) shl 16) or
        ((bytes[14].toInt() and 0xFF) shl 8) or
        (bytes[15].toInt() and 0xFF)
    if (count !in 1..WAVEFORM_MAX_BUCKETS) return null
    if (bytes.size != WAVEFORM_HEADER_BYTES + count * 2) return null
    val peaks = FloatArray(count)
    val rms = FloatArray(count)
    for (i in 0 until count) {
        val peak = (bytes[WAVEFORM_HEADER_BYTES + i].toInt() and 0xFF) / 255f
        val r = (bytes[WAVEFORM_HEADER_BYTES + count + i].toInt() and 0xFF) / 255f
        peaks[i] = peak
        rms[i] = r.coerceAtMost(peak)
    }
    return AudioWaveform(peaks = peaks, rms = rms, durationMillis = durationMillis.coerceAtLeast(0L))
}
