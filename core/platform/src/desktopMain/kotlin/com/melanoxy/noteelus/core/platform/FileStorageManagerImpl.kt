package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.appDataDirectory
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import kotlin.concurrent.Volatile

class FileStorageManagerImpl : FileStorageManager {

    private val fileDir: File
        get() = appDataDirectory()

    override fun getStoragePath(): String {
        return fileDir.absolutePath
    }

    override suspend fun saveFile(fileName: String, data: ByteArray): String =
        saveWhole(fileDir, storageFileName(fileName)) { it.write(data) }

    override suspend fun saveFileNamed(fileName: String, data: ByteArray): String =
        saveWhole(fileDir, fileName) { it.write(data) }

    override suspend fun saveFileNamed(fileName: String, data: ByteReadChannel, size: Long?): String =
        saveWhole(fileDir, fileName, size) { data.copyWholeTo(it) }

    override suspend fun saveTempFile(fileName: String, data: ByteArray): String =
        saveWhole(File(getTempStoragePath()), fileName) { it.write(data) }

    override suspend fun saveTempFile(fileName: String, data: ByteReadChannel, size: Long?): String =
        saveWhole(File(getTempStoragePath()), fileName, size) { data.copyWholeTo(it) }

    override suspend fun tempFileExists(fileName: String): Boolean = withContext(Dispatchers.IO) {
        requirePlainFileName(fileName)
        val file = File(getTempStoragePath(), fileName)
        file.isFile && isFileInAppDirectory(file)
    }

    override suspend fun deleteTempFile(fileName: String): Boolean = withContext(Dispatchers.IO) {
        requirePlainFileName(fileName)
        val file = File(getTempStoragePath(), fileName)
        if (isFileInAppDirectory(file)) {
            letGoOfVideos(file.path)
            file.delete()
        } else false
    }

    override suspend fun clearTempFiles() {
        withContext(Dispatchers.IO) {
            val tempDir = File(getTempStoragePath())
            if (!tempDir.exists()) return@withContext
            letGoOfVideos(tempDir.absolutePath)
            tempDir.deleteRecursively()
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

    override suspend fun fileSize(filePath: String): Long? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (file.isFile && isFileInAppDirectory(file)) file.length() else null
    }

    override suspend fun readPiece(filePath: String, offset: Long, length: Int): ByteArray? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.isFile || !isFileInAppDirectory(file)) return@withContext null
        java.io.RandomAccessFile(file, "r").use { opened ->
            val start = minOf(offset, opened.length())
            val piece = ByteArray(minOf(length.toLong(), opened.length() - start).toInt())
            opened.seek(start)
            opened.readFully(piece)
            piece
        }
    }

    override suspend fun deleteFile(filePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)
            if (isFileInAppDirectory(file)) {
                // A video's player lets its file go first: Windows deletes no file that is held
                letGoOfVideos(file.path)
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

    override suspend fun existingStorageAndTempFileNames(): Pair<Set<String>, Set<String>> = namesInStorageAndTemp(::scanPlainFileNames)

    override suspend fun existingStorageAndTempFileNames(among: Set<String>): Pair<Set<String>, Set<String>> =
        namesInStorageAndTemp { dir, canonicalBase ->
            among.filterTo(HashSet()) { name ->
                isNameInAFolder(name) && try {
                    dir.toPath().resolve(name).let { entry -> isPlainFile(entry, canonicalBase) && hasExactName(entry, name) }
                } catch (_: InvalidPathException) { // a name this system gives to no file
                    false
                }
            }
        }

    private suspend fun namesInStorageAndTemp(namesIn: (File, String) -> Set<String>): Pair<Set<String>, Set<String>> = withContext(Dispatchers.IO) {
        val baseDir = fileDir
        if (!baseDir.exists()) return@withContext emptySet<String>() to emptySet<String>()
        val canonicalBase = canonicalBasePath(baseDir)
        val storageNames = namesIn(baseDir, canonicalBase)
        val tempDir = File(getTempStoragePath())
        val tempNames = if (tempDir.isDirectory && isWithinCanonicalBase(tempDir, canonicalBase)) {
            namesIn(tempDir, canonicalBase)
        } else {
            emptySet()
        }
        storageNames to tempNames
    }

    override fun releaseFilesIn(path: String) {
        kotlinx.coroutines.runBlocking { letGoOfVideos(path) }
    }

    private val crashLogLock = Any()

    override fun appendToCrashLog(entry: String) {
        synchronized(crashLogLock) {
            fileDir.mkdirs()
            val crashLog = File(fileDir, CRASH_LOG_FILE_NAME)
            val log = if (crashLog.exists()) crashLog.readBytes() else ByteArray(0)
            crashLog.writeBytes(keepCrashLogEnd(log + entry.encodeToByteArray()))
        }
    }

    override fun writePendingCrashReport(entry: String) {
        synchronized(crashLogLock) {
            fileDir.mkdirs()
            val pending = File(fileDir, PENDING_CRASH_FILE_NAME)
            pending.writeBytes(capPendingCrashBytes(entry.encodeToByteArray()))
        }
    }

    @Volatile
    private var cachedCanonicalBase: Pair<String, String>? = null

    private fun canonicalBasePath(baseDir: File = fileDir): String {
        val rawPath = baseDir.path
        val cached = cachedCanonicalBase
        if (cached != null && cached.first == rawPath) return cached.second
        val resolved = baseDir.canonicalPath.trimEnd(File.separatorChar)
        if (baseDir.exists()) {
            cachedCanonicalBase = rawPath to resolved
        }
        return resolved
    }

    private fun isWithinCanonicalBase(file: File, canonicalBase: String): Boolean {
        return try {
            val target = file.canonicalPath
            target == canonicalBase || target.startsWith("$canonicalBase${File.separatorChar}")
        } catch (e: Exception) {
            false
        }
    }

    private fun isFileInAppDirectory(file: File): Boolean {
        return try {
            isWithinCanonicalBase(file, canonicalBasePath())
        } catch (e: Exception) {
            false
        }
    }

    // On a file system that ignores case, a name written in another case is not this file's name:
    // the folder listing answered by exact names, and so does this
    private fun hasExactName(entry: Path, name: String): Boolean = try {
        entry.toRealPath(LinkOption.NOFOLLOW_LINKS).fileName?.toString() == name
    } catch (_: Exception) {
        false
    }

    // A file of the folder it is in, or a link to one that stays inside the app's folder
    private fun isPlainFile(entry: Path, canonicalBase: String): Boolean {
        val attrs = try {
            Files.readAttributes(entry, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        } catch (_: Exception) {
            return false
        }
        return attrs.isRegularFile ||
            (attrs.isSymbolicLink && Files.exists(entry) && isWithinCanonicalBase(entry.toFile(), canonicalBase))
    }

    private fun scanPlainFileNames(dir: File, canonicalBase: String): Set<String> {
        if (!dir.isDirectory) return emptySet()
        val result = HashSet<String>()
        try {
            Files.newDirectoryStream(dir.toPath()).use { stream ->
                for (entry in stream) {
                    if (isPlainFile(entry, canonicalBase)) result += entry.fileName.toString()
                }
            }
        } catch (_: Exception) {
        }
        return result
    }
}

// Written aside, then put in place whole: a file cut by a crash, a full disk or a network that goes
// in the middle must not look there, as sync would then never bring it again. Nothing is left aside
@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
private suspend fun saveWhole(folder: File, fileName: String, size: Long? = null, write: suspend (java.io.OutputStream) -> Unit): String {
    requirePlainFileName(fileName)
    return withContext(Dispatchers.IO) {
        folder.mkdirs()
        val file = File(folder, fileName)
        val part = File(folder, "$fileName.${kotlin.uuid.Uuid.random()}.part")
        try {
            part.outputStream().use { write(it) }
            if (size != null && part.length() != size) throw WrongSizeException(size, part.length())
            moveIntoPlace(part.toPath(), file.toPath())
            file.absolutePath
        } catch (cancelled: CancellationException) {
            part.delete()
            throw cancelled
        } catch (wrongSize: WrongSizeException) {
            part.delete()
            throw wrongSize
        } catch (e: Exception) {
            part.delete()
            throw Exception("Failed to save file: ${e.message}")
        }
    }
}

// Atomic where the system can, as on the app's own disk; a plain replace where it cannot, as on
// some network or FAT disks, which would otherwise never take a file
internal fun moveIntoPlace(
    from: java.nio.file.Path,
    to: java.nio.file.Path,
    move: (java.nio.file.Path, java.nio.file.Path, Array<java.nio.file.CopyOption>) -> Unit = { a, b, options -> java.nio.file.Files.move(a, b, *options) },
) {
    try {
        move(from, to, arrayOf(java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE))
    } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
        move(from, to, arrayOf(java.nio.file.StandardCopyOption.REPLACE_EXISTING))
    }
}

// The stream to the disk a piece at a time. A stream the network cut ends with its cause, never as if
// it were whole
private suspend fun ByteReadChannel.copyWholeTo(out: java.io.OutputStream) {
    val buffer = ByteArray(64 * 1024)
    while (true) {
        currentCoroutineContext().ensureActive()
        val read = readAvailable(buffer, 0, buffer.size)
        if (read == -1) break
        out.write(buffer, 0, read)
    }
    closedCause?.let { throw it }
}
