package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

// The Mac: the folder the user chose in Réglages
class DesktopBackupFolder : BackupFolder {
    override val isChosenByTheUser = true

    override suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean = withContext(Dispatchers.IO) {
        val directory = folder?.let(::File)?.takeIf { it.isDirectory } ?: return@withContext false
        try {
            // Written beside, then put in place, so a backup cut short never takes the name
            val partial = File(directory, "$fileName.partial")
            partial.writeBytes(bytes)
            val target = File(directory, fileName)
            if (target.exists()) target.delete()
            partial.renameTo(target)
        } catch (e: IOException) {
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
