package com.melanoxy.noteelus.data.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Paths
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile

private const val NBD1_OP_END = 0
private const val NBD1_OP_COPY = 1
private const val NBD1_OP_INSERT = 2
private const val PATCH_BUFFER_SIZE = 65_536
private val NBD1_MAGIC = byteArrayOf('N'.code.toByte(), 'B'.code.toByte(), 'D'.code.toByte(), '1'.code.toByte())
private val deltaJson = Json { ignoreUnknownKeys = true }

@Serializable
internal data class Ntd1Manifest(
    val format: String,
    val fromVersion: String = "",
    val toVersion: String = "",
    val platform: String = "",
    val entries: List<Ntd1Entry> = emptyList(),
)

@Serializable
internal data class Ntd1Entry(
    val path: String,
    val op: String,
    val oldPath: String? = null,
    val oldSha256: String? = null,
    val sha256: String? = null,
    val patchEntry: String? = null,
    val dataEntry: String? = null,
    val target: String? = null,
    val mode: Int? = null,
)

/**
 * Reconstructs [outFile] from [oldFile] and an `NBD1` gzip-compressed binary patch [patchFile].
 * Verifies old file size/SHA-256 before patching and output size/SHA-256 before returning true.
 * Deletes [outFile] on any failure.
 */
internal fun applyNbd1Patch(
    oldFile: File,
    patchFile: File,
    outFile: File,
    expectedOutputSha256: String? = null,
): Boolean {
    return try {
        patchFile.inputStream().use { raw ->
            GZIPInputStream(BufferedInputStream(raw, PATCH_BUFFER_SIZE)).use { gz ->
                applyNbd1PatchStream(oldFile, gz, outFile, expectedOutputSha256)
            }
        }
    } catch (_: Exception) {
        outFile.delete()
        false
    }
}

internal fun applyNbd1PatchStream(
    oldFile: File,
    gzStream: InputStream,
    outFile: File,
    expectedOutputSha256: String? = null,
): Boolean {
    if (!oldFile.isFile) return false
    return try {
        val dataIn = DataInputStream(BufferedInputStream(gzStream, PATCH_BUFFER_SIZE))
        val magic = ByteArray(4)
        dataIn.readFully(magic)
        if (!magic.contentEquals(NBD1_MAGIC)) return false

        val oldSize = dataIn.readLong()
        val oldSha = ByteArray(32).also { dataIn.readFully(it) }
        val newSize = dataIn.readLong()
        val newSha = ByteArray(32).also { dataIn.readFully(it) }
        if (oldSize < 0L || newSize < 0L) return false

        if (oldFile.length() != oldSize) return false
        if (!sha256Bytes(oldFile).contentEquals(oldSha)) return false

        outFile.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(PATCH_BUFFER_SIZE)
        var written = 0L

        RandomAccessFile(oldFile, "r").use { oldRaf ->
            BufferedOutputStream(outFile.outputStream(), PATCH_BUFFER_SIZE).use { out ->
                while (true) {
                    val op = dataIn.read()
                    if (op < 0) return failAndDelete(outFile)
                    when (op) {
                        NBD1_OP_END -> break
                        NBD1_OP_COPY -> {
                            val offset = dataIn.readLong()
                            val length = dataIn.readInt()
                            if (offset < 0L || length <= 0 || offset + length.toLong() > oldSize) {
                                return failAndDelete(outFile)
                            }
                            oldRaf.seek(offset)
                            var rem = length
                            while (rem > 0) {
                                val toRead = minOf(rem, buffer.size)
                                val read = oldRaf.read(buffer, 0, toRead)
                                if (read <= 0) return failAndDelete(outFile)
                                out.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                written += read
                                rem -= read
                            }
                        }
                        NBD1_OP_INSERT -> {
                            val length = dataIn.readInt()
                            if (length <= 0) return failAndDelete(outFile)
                            var rem = length
                            while (rem > 0) {
                                val toRead = minOf(rem, buffer.size)
                                try {
                                    dataIn.readFully(buffer, 0, toRead)
                                } catch (_: EOFException) {
                                    return failAndDelete(outFile)
                                }
                                out.write(buffer, 0, toRead)
                                digest.update(buffer, 0, toRead)
                                written += toRead
                                rem -= toRead
                            }
                        }
                        else -> return failAndDelete(outFile)
                    }
                }
                out.flush()
            }
        }

        if (written != newSize) return failAndDelete(outFile)
        val actualSha = digest.digest()
        if (!actualSha.contentEquals(newSha)) return failAndDelete(outFile)
        if (!expectedOutputSha256.isNullOrBlank()) {
            val actualHex = actualSha.toHexLower()
            if (!actualHex.equals(expectedOutputSha256.trim(), ignoreCase = true)) {
                return failAndDelete(outFile)
            }
        }
        true
    } catch (_: Exception) {
        outFile.delete()
        false
    }
}

/**
 * Reconstructs [outRootDir] from [oldRootDir] and an `NTD1` ZIP tree delta [deltaZipFile].
 * Rejects any path traversal or symlink escape, verifies every file's SHA-256, and deletes
 * [outRootDir] on any failure.
 */
internal fun applyNtd1TreePatch(
    oldRootDir: File,
    deltaZipFile: File,
    outRootDir: File,
    applyPosixPermissions: Boolean,
): Boolean {
    if (!oldRootDir.isDirectory || !deltaZipFile.isFile) return false
    return try {
        outRootDir.deleteRecursively()
        if (!outRootDir.mkdirs()) return false
        val oldCanonical = oldRootDir.canonicalFile
        val outCanonical = outRootDir.canonicalFile

        ZipFile(deltaZipFile).use { zip ->
            val manifestEntry = zip.getEntry("manifest.json") ?: return failDir(outRootDir)
            val manifestText = zip.getInputStream(manifestEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val manifest = deltaJson.decodeFromString(Ntd1Manifest.serializer(), manifestText)
            if (manifest.format != "NTD1") return failDir(outRootDir)

            for (entry in manifest.entries) {
                val destFile = resolveSafeChild(outCanonical, entry.path) ?: return failDir(outRootDir)
                destFile.parentFile?.mkdirs()

                when (entry.op) {
                    "symlink" -> {
                        val target = entry.target ?: return failDir(outRootDir)
                        if (!isSafeSymlinkTarget(outCanonical, destFile, target)) return failDir(outRootDir)
                        Files.createSymbolicLink(destFile.toPath(), Paths.get(target))
                    }
                    "copy" -> {
                        val expectedSha = entry.sha256?.takeIf { isValidSha256(it) } ?: return failDir(outRootDir)
                        val srcFile = resolveSafeChild(oldCanonical, entry.path) ?: return failDir(outRootDir)
                        if (!srcFile.isFile) return failDir(outRootDir)
                        val copiedSha = copyFileWithSha256(srcFile, destFile) ?: return failDir(outRootDir)
                        if (!copiedSha.equals(expectedSha, ignoreCase = true)) return failDir(outRootDir)
                        if (applyPosixPermissions) applyExecutableFlag(destFile, entry.mode)
                    }
                    "patch" -> {
                        val expectedSha = entry.sha256?.takeIf { isValidSha256(it) } ?: return failDir(outRootDir)
                        val oldRel = entry.oldPath ?: entry.path
                        val srcFile = resolveSafeChild(oldCanonical, oldRel) ?: return failDir(outRootDir)
                        if (!srcFile.isFile) return failDir(outRootDir)
                        val patchName = entry.patchEntry ?: return failDir(outRootDir)
                        val zipEntry = zip.getEntry(patchName) ?: return failDir(outRootDir)
                        val ok = zip.getInputStream(zipEntry).use { raw ->
                            GZIPInputStream(BufferedInputStream(raw, PATCH_BUFFER_SIZE)).use { gz ->
                                applyNbd1PatchStream(srcFile, gz, destFile, expectedOutputSha256 = expectedSha)
                            }
                        }
                        if (!ok) return failDir(outRootDir)
                        if (applyPosixPermissions) applyExecutableFlag(destFile, entry.mode)
                    }
                    "add" -> {
                        val expectedSha = entry.sha256?.takeIf { isValidSha256(it) } ?: return failDir(outRootDir)
                        val dataName = entry.dataEntry ?: return failDir(outRootDir)
                        val zipEntry = zip.getEntry(dataName) ?: return failDir(outRootDir)
                        val actualSha = zip.getInputStream(zipEntry).use { input ->
                            writeStreamWithSha256(input, destFile)
                        } ?: return failDir(outRootDir)
                        if (!actualSha.equals(expectedSha, ignoreCase = true)) return failDir(outRootDir)
                        if (applyPosixPermissions) applyExecutableFlag(destFile, entry.mode)
                    }
                    else -> return failDir(outRootDir)
                }
            }
        }
        true
    } catch (_: Exception) {
        outRootDir.deleteRecursively()
        false
    }
}

private fun resolveSafeChild(rootCanonical: File, relPath: String): File? {
    if (relPath.isEmpty() || relPath.startsWith('/') || '\\' in relPath) return null
    val parts = relPath.split('/')
    if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
    val resolved = File(rootCanonical, relPath).toPath().normalize().toFile()
    val rootPath = rootCanonical.toPath().normalize()
    if (resolved.toPath() == rootPath || !resolved.toPath().startsWith(rootPath)) return null
    return resolved
}

private fun isSafeSymlinkTarget(outCanonical: File, linkFile: File, target: String): Boolean {
    if (target.isEmpty() || target.startsWith('/') || '\\' in target) return false
    val linkParent = linkFile.parentFile?.toPath()?.normalize() ?: return false
    val resolvedTarget = linkParent.resolve(target).normalize()
    return resolvedTarget.startsWith(outCanonical.toPath().normalize())
}

private fun applyExecutableFlag(file: File, mode: Int?) {
    if (mode != null && (mode and 0b001_001_001) != 0) {
        file.setExecutable(true, false)
    }
}

private fun copyFileWithSha256(src: File, dst: File): String? =
    src.inputStream().use { writeStreamWithSha256(it, dst) }

private fun writeStreamWithSha256(input: InputStream, dst: File): String? {
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(PATCH_BUFFER_SIZE)
        BufferedOutputStream(dst.outputStream(), PATCH_BUFFER_SIZE).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) {
                    out.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                }
            }
            out.flush()
        }
        digest.digest().toHexLower()
    } catch (_: Exception) {
        dst.delete()
        null
    }
}

private fun sha256Bytes(file: File): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(PATCH_BUFFER_SIZE)
    file.inputStream().buffered(PATCH_BUFFER_SIZE).use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
    }
    return digest.digest()
}

private fun ByteArray.toHexLower(): String = joinToString("") { "%02x".format(it) }

private fun failAndDelete(file: File): Boolean {
    file.delete()
    return false
}

private fun failDir(dir: File): Boolean {
    dir.deleteRecursively()
    return false
}
