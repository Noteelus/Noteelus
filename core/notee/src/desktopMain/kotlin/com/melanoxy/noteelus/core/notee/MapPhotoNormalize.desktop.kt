package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.core.filekit.exif.isHeifContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

internal actual suspend fun normalizeMapPhotoForDisplay(fileName: String, bytes: ByteArray): Pair<String, ByteArray> {
    if (!isHeifContainer(bytes)) return fileName to bytes
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    if (!osName.contains("mac")) return fileName to bytes

    return withContext(Dispatchers.IO) {
        val baseName = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').ifBlank { "photo" }
        var inputFile: File? = null
        var outputFile: File? = null
        try {
            inputFile = File.createTempFile("noteelus-heic-", ".heic").apply { writeBytes(bytes) }
            outputFile = File.createTempFile("noteelus-heic-", ".jpg")
            val process = ProcessBuilder("/usr/bin/sips", "-s", "format", "jpeg", inputFile.absolutePath, "--out", outputFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@withContext fileName to bytes
            }
            if (process.exitValue() == 0 && outputFile.length() > 0L) {
                "$baseName.jpg" to outputFile.readBytes()
            } else {
                fileName to bytes
            }
        } catch (_: Throwable) {
            fileName to bytes
        } finally {
            runCatching { inputFile?.delete() }
            runCatching { outputFile?.delete() }
        }
    }
}
