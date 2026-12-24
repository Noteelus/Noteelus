package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class DesktopLanDirectDiskWriter : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = true

    private fun defaultDownloadsDir(): File {
        val home = System.getProperty("user.home").orEmpty()
        return File(home, "Downloads")
    }

    override fun defaultFolderLabel(): String = defaultDownloadsDir().absolutePath

    private fun folder(customFolder: String?): File? {
        val dir = customFolder
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::File)
            ?.takeIf { it.isDirectory && it.canWrite() }
            ?: defaultDownloadsDir().apply { mkdirs() }
        return if (dir.isDirectory) runCatching { dir.canonicalFile }.getOrNull() else null
    }

    // A volume that does not say its room answers 0
    override suspend fun freeBytes(customFolder: String?): Long? = withContext(Dispatchers.IO) {
        folder(customFolder)?.usableSpace?.takeIf { it > 0L }
    }

    override suspend fun createFile(fileName: String, customFolder: String?): LanDiskFile? = withContext(Dispatchers.IO) {
        val dir = folder(customFolder) ?: return@withContext null
        val sanitized = sanitizeLanDirectFileName(fileName)
        if (File(dir, sanitized).canonicalFile.parentFile != dir) return@withContext null
        val partial = File(dir, "$sanitized.partial-${System.nanoTime()}")
        try {
            PartialFile(dir, sanitized, partial, FileOutputStream(partial))
        } catch (_: Exception) {
            null
        }
    }

    private class PartialFile(
        private val dir: File,
        private val name: String,
        private val partial: File,
        private val output: FileOutputStream,
    ) : LanDiskFile {
        init {
            // The app quit while it receives
            partial.deleteOnExit()
        }

        override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) { output.write(bytes) }

        override suspend fun finish(): LanDiskSaveResult? = withContext(Dispatchers.IO) {
            try {
                output.close()
                val finalName = uniqueLanDirectFileName(name) { File(dir, it).exists() }
                val target = File(dir, finalName).toPath()
                try {
                    Files.move(partial.toPath(), target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: Exception) {
                    Files.move(partial.toPath(), target, StandardCopyOption.REPLACE_EXISTING)
                }
                LanDiskSaveResult(savedName = finalName, locationLabel = dir.absolutePath)
            } catch (_: Exception) {
                discard()
                null
            }
        }

        override fun discard() {
            runCatching { output.close() }
            runCatching { partial.delete() }
        }
    }
}
