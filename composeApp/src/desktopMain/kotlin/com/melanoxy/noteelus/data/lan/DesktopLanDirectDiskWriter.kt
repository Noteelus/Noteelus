package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class DesktopLanDirectDiskWriter : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = true

    private fun defaultDownloadsDir(): File {
        val home = System.getProperty("user.home").orEmpty()
        return File(home, "Downloads")
    }

    override fun defaultFolderLabel(): String = defaultDownloadsDir().absolutePath

    override suspend fun saveFile(
        fileName: String,
        bytes: ByteArray,
        customFolder: String?,
    ): LanDiskSaveResult? = withContext(Dispatchers.IO) {
        val dir = customFolder
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::File)
            ?.takeIf { it.isDirectory && it.canWrite() }
            ?: defaultDownloadsDir().apply { mkdirs() }
        if (!dir.isDirectory) return@withContext null

        val dirCanonical = runCatching { dir.canonicalFile }.getOrNull() ?: return@withContext null
        val sanitized = sanitizeLanDirectFileName(fileName)
        val finalName = uniqueLanDirectFileName(sanitized) { name ->
            File(dirCanonical, name).exists()
        }
        val target = File(dirCanonical, finalName).canonicalFile
        if (target.parentFile != dirCanonical) return@withContext null

        val partial = File(dirCanonical, "$finalName.partial-${System.nanoTime()}")
        try {
            partial.writeBytes(bytes)
            try {
                Files.move(
                    partial.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    partial.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            LanDiskSaveResult(
                savedName = finalName,
                locationLabel = dirCanonical.absolutePath,
            )
        } catch (_: Exception) {
            runCatching { partial.delete() }
            null
        }
    }
}
