package com.melanoxy.noteelus.data.services

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingMappedIfSafe
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeRegular
import platform.Foundation.NSFileTypeSymbolicLink
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.getBytes
import platform.Foundation.writeToFile

class FileStorageManagerImpl : FileStorageManager {
    private val fileManager = NSFileManager.defaultManager()

    @OptIn(ExperimentalForeignApi::class)
    private fun getAppSupportDirectory(): NSURL {
        val paths = NSSearchPathForDirectoriesInDomains(
            NSApplicationSupportDirectory,
            NSUserDomainMask,
            true
        )
        val appSupportPath = (paths.firstOrNull() as? String)?.let { path ->
            "$path/${NSBundle.mainBundle.bundleIdentifier() ?: "app"}"
        } ?: throw Exception("Could not get app support path")

        val url = NSURL.fileURLWithPath(appSupportPath)
        if (!fileManager.fileExistsAtPath(appSupportPath)) {
            try {
                fileManager.createDirectoryAtPath(
                    appSupportPath,
                    true,
                    null,
                    null
                )
            } catch (e: Exception) {
                throw Exception("Failed to create app support directory: ${e.message}")
            }
        }

        return url
    }

    override fun getStoragePath(): String {
        return getAppSupportDirectory().path ?: throw Exception("Could not get app support path")
    }

    override suspend fun saveFile(fileName: String, data: ByteArray): String = withContext(Dispatchers.Default) {
        try {
            val directory = getAppSupportDirectory()
            val filePath = directory.URLByAppendingPathComponent(storageFileName(fileName))?.path
                ?: throw Exception("Failed to create file path")

            val nsData = data.toNSData()
            if (!nsData.writeToFile(filePath, atomically = true)) {
                throw Exception("The file was not written")
            }

            filePath
        } catch (e: Exception) {
            throw Exception("Failed to save file: ${e.message}")
        }
    }

    override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
        requirePlainFileName(fileName)
        return withContext(Dispatchers.Default) {
            try {
                val directory = getAppSupportDirectory()
                val filePath = directory.URLByAppendingPathComponent(fileName)?.path
                    ?: throw Exception("Failed to create file path")

                val nsData = data.toNSData()
                if (!nsData.writeToFile(filePath, atomically = true)) {
                    throw Exception("The file was not written")
                }

                filePath
            } catch (e: Exception) {
                throw Exception("Failed to save file: ${e.message}")
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun readFile(filePath: String): ByteArray? = withContext(Dispatchers.Default) {
        try {
            val fileURL = NSURL.fileURLWithPath(filePath)
            if (!isFileInAppDirectory(fileURL)) {
                throw Exception("Attempted to access file outside app directory")
            }

            NSData.dataWithContentsOfFile(filePath, NSDataReadingMappedIfSafe, null)?.toByteArray()
        } catch (e: Exception) {
            throw Exception("Failed to read file: ${e.message}")
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun deleteFile(filePath: String): Boolean = withContext(Dispatchers.Default) {
        try {
            val fileURL = NSURL.fileURLWithPath(filePath)
            if (!isFileInAppDirectory(fileURL)) {
                throw Exception("Attempted to delete file outside app directory")
            }

            fileManager.removeItemAtPath(filePath, null)
            true
        } catch (e: Exception) {
            throw Exception("Failed to delete file: ${e.message}")
        }
    }

    override suspend fun fileExists(filePath: String): Boolean = withContext(Dispatchers.Default) {
        val fileURL = NSURL.fileURLWithPath(filePath)
        fileManager.fileExistsAtPath(filePath) && isFileInAppDirectory(fileURL)
    }

    override suspend fun existingStorageAndTempFileNames(): Pair<Set<String>, Set<String>> = namesInStorageAndTemp(::scanPlainFileNamesIos)

    override suspend fun existingStorageAndTempFileNames(among: Set<String>): Pair<Set<String>, Set<String>> =
        namesInStorageAndTemp { dirPath, canonicalBase ->
            among.filterTo(HashSet()) { isNameInAFolder(it) && isPlainFile("$dirPath/$it", canonicalBase) }
        }

    private suspend fun namesInStorageAndTemp(namesIn: (String, String) -> Set<String>): Pair<Set<String>, Set<String>> = withContext(Dispatchers.Default) {
        val baseDirUrl = getAppSupportDirectory()
        val basePath = baseDirUrl.path ?: return@withContext emptySet<String>() to emptySet<String>()
        val canonicalBase = canonicalBasePath(baseDirUrl) ?: return@withContext emptySet<String>() to emptySet<String>()
        val storageNames = namesIn(basePath, canonicalBase)
        val tempPath = getTempStoragePath()
        val tempResolved = NSURL.fileURLWithPath(tempPath).URLByResolvingSymlinksInPath?.path?.trimEnd('/')
        val tempNames = if (tempResolved != null && (tempResolved == canonicalBase || tempResolved.startsWith("$canonicalBase/"))) {
            namesIn(tempPath, canonicalBase)
        } else {
            emptySet()
        }
        storageNames to tempNames
    }

    override fun appendToCrashLog(entry: String) {
        try {
            val path = getAppSupportDirectory().URLByAppendingPathComponent(CRASH_LOG_FILE_NAME)?.path ?: return
            val existing = NSData.dataWithContentsOfFile(path)?.toByteArray() ?: ByteArray(0)
            val updated = keepCrashLogEnd(existing + entry.encodeToByteArray())
            fileManager.createFileAtPath(path, contents = updated.toNSData(), attributes = null)
        } catch (_: Throwable) {
        }
    }

    override fun writePendingCrashReport(entry: String) {
        try {
            val path = getAppSupportDirectory().URLByAppendingPathComponent(PENDING_CRASH_FILE_NAME)?.path ?: return
            val bytes = capPendingCrashBytes(entry.encodeToByteArray())
            fileManager.createFileAtPath(path, contents = bytes.toNSData(), attributes = null)
        } catch (_: Throwable) {
        }
    }

    @kotlin.concurrent.Volatile
    private var cachedCanonicalBase: Pair<String, String>? = null

    private fun canonicalBasePath(baseDirUrl: NSURL = getAppSupportDirectory()): String? {
        val rawPath = baseDirUrl.path ?: return null
        val cached = cachedCanonicalBase
        if (cached != null && cached.first == rawPath) return cached.second
        val resolved = baseDirUrl.URLByResolvingSymlinksInPath?.path?.trimEnd('/') ?: return null
        if (fileManager.fileExistsAtPath(rawPath)) {
            cachedCanonicalBase = rawPath to resolved
        }
        return resolved
    }

    private fun isFileInAppDirectory(fileURL: NSURL): Boolean {
        val base = canonicalBasePath() ?: return false
        val target = fileURL.URLByResolvingSymlinksInPath?.path?.trimEnd('/') ?: return false
        return target == base || target.startsWith("$base/")
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun scanPlainFileNamesIos(dirPath: String, canonicalBase: String): Set<String> {
        val entries = fileManager.contentsOfDirectoryAtPath(dirPath, error = null) ?: return emptySet()
        val result = HashSet<String>(entries.size)
        for (rawEntry in entries) {
            val name = rawEntry as? String ?: continue
            if (isPlainFile("$dirPath/$name", canonicalBase)) result += name
        }
        return result
    }

    // A file of the folder it is in, or a link to one that stays inside the app's folder
    @OptIn(ExperimentalForeignApi::class)
    private fun isPlainFile(itemPath: String, canonicalBase: String): Boolean {
        val attrs = fileManager.attributesOfItemAtPath(itemPath, error = null) ?: return false
        return when (attrs[NSFileType] as? String) {
            NSFileTypeRegular -> true
            NSFileTypeSymbolicLink -> {
                val resolved = if (!fileManager.fileExistsAtPath(itemPath)) null
                    else NSURL.fileURLWithPath(itemPath).URLByResolvingSymlinksInPath?.path?.trimEnd('/')
                resolved != null && (resolved == canonicalBase || resolved.startsWith("$canonicalBase/"))
            }
            else -> false
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
fun ByteArray.toNSData(): NSData = memScoped {
    this@toNSData.usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), this@toNSData.size.toULong())
    }
}

@OptIn(ExperimentalForeignApi::class)
fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).apply {
    usePinned {
        memScoped {
            this@toByteArray.getBytes(it.addressOf(0))
        }
    }
}