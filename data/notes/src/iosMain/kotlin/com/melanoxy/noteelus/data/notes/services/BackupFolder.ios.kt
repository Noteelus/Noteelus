package com.melanoxy.noteelus.data.notes.services

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.writeToFile

// The phone's Documents/Backups, which Files shows in On My iPhone › Noteelus (Info.plist sets
// UIFileSharingEnabled and LSSupportsOpeningDocumentsInPlace). The database lives elsewhere
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosBackupFolder : BackupFolder {
    override val isChosenByTheUser = false

    private fun directory(): String? {
        val fileManager = NSFileManager.defaultManager
        val documents = fileManager.URLForDirectory(
            directory = NSDocumentDirectory, inDomain = NSUserDomainMask, appropriateForURL = null, create = true, error = null,
        )?.path ?: return null
        val path = "$documents/Backups"
        val legacyPath = "$documents/Sauvegardes"
        if (!fileManager.fileExistsAtPath(path) && fileManager.fileExistsAtPath(legacyPath)) {
            fileManager.moveItemAtPath(legacyPath, toPath = path, error = null)
        }
        fileManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
        return path
    }

    override suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean {
        val path = directory() ?: return false
        val data = if (bytes.isEmpty()) NSData() else bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        return data.writeToFile("$path/$fileName", atomically = true)
    }

    override suspend fun list(folder: String?): List<String> {
        val path = directory() ?: return emptyList()
        return NSFileManager.defaultManager.contentsOfDirectoryAtPath(path, error = null)?.filterIsInstance<String>() ?: emptyList()
    }

    override suspend fun delete(fileName: String, folder: String?) {
        val path = directory() ?: return
        NSFileManager.defaultManager.removeItemAtPath("$path/$fileName", error = null)
    }
}
