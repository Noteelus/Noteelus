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
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.getBytes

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

    private fun isFileInAppDirectory(fileURL: NSURL): Boolean {
        val base = getAppSupportDirectory().URLByResolvingSymlinksInPath?.path?.trimEnd('/') ?: return false
        val target = fileURL.URLByResolvingSymlinksInPath?.path?.trimEnd('/') ?: return false
        return target == base || target.startsWith("$base/")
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