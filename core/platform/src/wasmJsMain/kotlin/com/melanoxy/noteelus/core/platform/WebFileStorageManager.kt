package com.melanoxy.noteelus.core.platform

import okio.Path.Companion.toPath

private const val WEB_STORAGE_ROOT = "/noteelus"

/**
 * Ephemeral RAM-only [FileStorageManager] backed by [webInMemoryFileSystem].
 * All stored attachments and temp files vanish immediately on sign-out or tab close.
 */
class WebFileStorageManager(
    private val fs: InMemoryFileSystem = webInMemoryFileSystem,
) : FileStorageManager {

    init {
        fs.createDirectories(WEB_STORAGE_ROOT.toPath())
    }

    override fun getStoragePath(): String = WEB_STORAGE_ROOT

    override suspend fun saveFile(fileName: String, data: ByteArray): String {
        val storedName = storageFileName(fileName)
        return saveFileNamed(storedName, data)
    }

    override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
        requirePlainFileName(fileName)
        val target = WEB_STORAGE_ROOT.toPath() / fileName
        fs.createDirectories(WEB_STORAGE_ROOT.toPath())
        fs.write(target) { write(data) }
        return target.toString()
    }

    override suspend fun readFile(filePath: String): ByteArray? =
        fs.readBytesOrNull(filePath.toPath())

    override suspend fun fileSize(filePath: String): Long? =
        fs.metadataOrNull(filePath.toPath())?.size

    override suspend fun deleteFile(filePath: String): Boolean {
        val p = filePath.toPath()
        if (!fs.exists(p)) return false
        fs.delete(p, mustExist = false)
        return true
    }

    override suspend fun fileExists(filePath: String): Boolean =
        fs.exists(filePath.toPath())

    override suspend fun existingStorageAndTempFileNames(): Pair<Set<String>, Set<String>> {
        val storageNames = fs.listOrNull(WEB_STORAGE_ROOT.toPath())
            ?.filter { fs.metadataOrNull(it)?.isRegularFile == true }
            ?.mapTo(HashSet()) { it.name }
            ?: emptySet()
        val tempNames = fs.listOrNull(getTempStoragePath().toPath())
            ?.filter { fs.metadataOrNull(it)?.isRegularFile == true }
            ?.mapTo(HashSet()) { it.name }
            ?: emptySet()
        return storageNames to tempNames
    }

    override suspend fun existingStorageAndTempFileNames(among: Set<String>): Pair<Set<String>, Set<String>> {
        fun namesIn(folder: String) = among.filterTo(HashSet()) {
            isNameInAFolder(it) && fs.metadataOrNull("$folder/$it".toPath())?.isRegularFile == true
        }
        return namesIn(WEB_STORAGE_ROOT) to namesIn(getTempStoragePath())
    }

    override fun appendToCrashLog(entry: String) {
        // Ephemeral web session: never persist crash logs to disk.
    }

    fun wipeAll() {
        fs.clearAll()
        fs.createDirectories(WEB_STORAGE_ROOT.toPath())
    }
}
