package com.melanoxy.noteelus.data.notes.services

import java.nio.file.StandardCopyOption
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

// The Mac: the folder the user chose in Réglages
class DesktopBackupFolder : BackupFolder {
    override val isChosenByTheUser = true

    override suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean = withContext(Dispatchers.IO) {
        val directory = folder?.let(::File)?.takeIf { it.isDirectory } ?: return@withContext false
        // Written beside, then put in place in one step, which replaces a backup of the same day:
        // a backup cut short never takes the name, and never leaves its part behind
        val partial = File(directory, "$fileName.partial")
        try {
            partial.writeBytes(bytes)
            Files.move(partial.toPath(), File(directory, fileName).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (e: IOException) {
            partial.delete()
            false
        }
    }

    override suspend fun list(folder: String?): List<String> = withContext(Dispatchers.IO) {
        folder?.let(::File)?.list()?.toList() ?: emptyList()
    }

    override suspend fun delete(fileName: String, folder: String?) {
        withContext(Dispatchers.IO) { folder?.let { File(it, fileName).delete() } }
    }
}
