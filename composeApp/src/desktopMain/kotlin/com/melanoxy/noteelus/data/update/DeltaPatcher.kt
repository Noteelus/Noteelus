package com.melanoxy.noteelus.data.update

import com.github.luben.zstd.ZstdInputStream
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
private const val NBDZ_MAX_FILE_BYTES = 1L shl 28 // 256 MiB max window for zstd --patch-from
private val NBD1_MAGIC = byteArrayOf('N'.code.toByte(), 'B'.code.toByte(), 'D'.code.toByte(), '1'.code.toByte())
private val NBDZ_MAGIC = byteArrayOf('N'.code.toByte(), 'B'.code.toByte(), 'D'.code.toByte(), 'Z'.code.toByte())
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
    val sha256: String? = null,
    val patchEntry: String? = null,
    val dataEntry: String? = null,
    val target: String? = null,
    val mode: Int? = null,
)

/**
 * Reconstructs [outFile] from [oldFile] and an `NBD1` (gzip) or `NBDZ` (zstd `--patch-from`) binary
 * patch [patchFile]. Verifies old file size/SHA-256 before patching and output size/SHA-256 before
 * returning true. Deletes [outFile] on any failure.
 */
internal fun applyNbd1Patch(
    oldFile: File,
    patchFile: File,
    outFile: File,
    expectedOutputSha256: String? = null,
    isCancelled: () -> Boolean = { false },
    onFailure: ((String) -> Unit)? = null,
): Boolean {
    return try {
        patchFile.inputStream().use { raw ->
            applyPatchStream(oldFile, raw, outFile, expectedOutputSha256, isCancelled, onFailure)
        }
    } catch (t: Throwable) {
        outFile.delete()
        if (!isCancelled()) onFailure?.invoke("patch exception: ${t::class.simpleName}: ${t.message}")
        false
    }
}

internal fun applyPatchStream(
    oldFile: File,
    rawStream: InputStream,
    outFile: File,
    expectedOutputSha256: String? = null,
    isCancelled: () -> Boolean = { false },
    onFailure: ((String) -> Unit)? = null,
): Boolean {
    if (isCancelled()) return false
    if (!oldFile.isFile) {
        onFailure?.invoke("old file missing")
        return false
    }
    return try {
        val buffered = BufferedInputStream(rawStream, PATCH_BUFFER_SIZE)
        buffered.mark(4)
        val header = ByteArray(4)
        var readTotal = 0
        while (readTotal < 4) {
            val n = buffered.read(header, readTotal, 4 - readTotal)
            if (n < 0) {
                onFailure?.invoke("patch stream shorter than 4 bytes")
                return false
            }
            readTotal += n
        }
        buffered.reset()
        when {
            header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte() ->
                GZIPInputStream(buffered).use { gz ->
                    applyNbd1PatchStream(oldFile, gz, outFile, expectedOutputSha256, isCancelled, onFailure)
                }
            header.contentEquals(NBDZ_MAGIC) ->
                applyNbdzPatchStream(oldFile, buffered, outFile, expectedOutputSha256, isCancelled, onFailure)
            else -> {
                onFailure?.invoke("unknown patch magic")
                false
            }
        }
    } catch (t: Throwable) {
        outFile.delete()
        if (!isCancelled()) onFailure?.invoke("patch stream exception: ${t::class.simpleName}: ${t.message}")
        false
    }
}

internal fun applyNbdzPatchStream(
    oldFile: File,
    rawStream: InputStream,
    outFile: File,
    expectedOutputSha256: String? = null,
    isCancelled: () -> Boolean = { false },
    onFailure: ((String) -> Unit)? = null,
): Boolean {
    if (isCancelled()) return false
    if (!oldFile.isFile) {
        onFailure?.invoke("old file missing")
        return false
    }
    return try {
        val dataIn = DataInputStream(rawStream)
        val magic = ByteArray(4)
        dataIn.readFully(magic)
        if (!magic.contentEquals(NBDZ_MAGIC)) {
            onFailure?.invoke("invalid NBDZ magic")
            return false
        }

        val oldSize = dataIn.readLong()
        val oldSha = ByteArray(32).also { dataIn.readFully(it) }
        val newSize = dataIn.readLong()
        val newSha = ByteArray(32).also { dataIn.readFully(it) }
        val windowLog = dataIn.readUnsignedByte()
        if (oldSize < 0L || newSize < 0L || oldSize > NBDZ_MAX_FILE_BYTES || newSize > NBDZ_MAX_FILE_BYTES * 2L || windowLog !in 10..28) {
            onFailure?.invoke("invalid NBDZ header bounds (old=$oldSize new=$newSize wlog=$windowLog)")
            return false
        }

        val actualOldSize = oldFile.length()
        if (actualOldSize != oldSize) {
            onFailure?.invoke("NBDZ old size mismatch ($actualOldSize != $oldSize)")
            return false
        }
        if (!sha256Bytes(oldFile).contentEquals(oldSha)) {
            onFailure?.invoke("NBDZ old sha256 mismatch")
            return false
        }

        val oldBytes = oldFile.readBytes()
        outFile.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(PATCH_BUFFER_SIZE)
        var written = 0L

        ZstdInputStream(dataIn).use { zstdIn ->
            zstdIn.setLongMax(windowLog)
            zstdIn.setDict(oldBytes)
            BufferedOutputStream(outFile.outputStream(), PATCH_BUFFER_SIZE).use { out ->
                while (true) {
                    if (isCancelled()) return failAndDelete(outFile)
                    val read = zstdIn.read(buffer)
                    if (read < 0) break
                    if (read > 0) {
                        written += read
                        if (written > newSize) {
                            onFailure?.invoke("NBDZ output exceeded expected size ($written > $newSize)")
                            return failAndDelete(outFile)
                        }
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                    }
                }
                out.flush()
            }
        }

        if (isCancelled()) return failAndDelete(outFile)
        if (written != newSize) {
            onFailure?.invoke("NBDZ output size mismatch ($written != $newSize)")
            return failAndDelete(outFile)
        }
        val actualSha = digest.digest()
        if (!actualSha.contentEquals(newSha)) {
            onFailure?.invoke("NBDZ output sha256 mismatch")
            return failAndDelete(outFile)
        }
        if (!expectedOutputSha256.isNullOrBlank()) {
            val actualHex = actualSha.toHexLower()
            if (!actualHex.equals(expectedOutputSha256.trim(), ignoreCase = true)) {
                onFailure?.invoke("NBDZ output sha256 mismatch against expected hash")
                return failAndDelete(outFile)
            }
        }
        true
    } catch (t: Throwable) {
        outFile.delete()
        if (!isCancelled()) onFailure?.invoke("NBDZ exception: ${t::class.simpleName}: ${t.message}")
        false
    }
}

internal fun applyNbd1PatchStream(
    oldFile: File,
    gzStream: InputStream,
    outFile: File,
    expectedOutputSha256: String? = null,
    isCancelled: () -> Boolean = { false },
    onFailure: ((String) -> Unit)? = null,
): Boolean {
    if (isCancelled()) return false
    if (!oldFile.isFile) {
        onFailure?.invoke("old file missing")
        return false
    }
    return try {
        val dataIn = DataInputStream(BufferedInputStream(gzStream, PATCH_BUFFER_SIZE))
        val magic = ByteArray(4)
        dataIn.readFully(magic)
        if (!magic.contentEquals(NBD1_MAGIC)) {
            onFailure?.invoke("invalid NBD1 magic")
            return false
        }

        val oldSize = dataIn.readLong()
        val oldSha = ByteArray(32).also { dataIn.readFully(it) }
        val newSize = dataIn.readLong()
        val newSha = ByteArray(32).also { dataIn.readFully(it) }
        if (oldSize < 0L || newSize < 0L || newSize > NBDZ_MAX_FILE_BYTES * 2L) {
            onFailure?.invoke("invalid NBD1 header bounds (old=$oldSize new=$newSize)")
            return false
        }

        val actualOldSize = oldFile.length()
        if (actualOldSize != oldSize) {
            onFailure?.invoke("NBD1 old size mismatch ($actualOldSize != $oldSize)")
            return false
        }
        if (!sha256Bytes(oldFile).contentEquals(oldSha)) {
            onFailure?.invoke("NBD1 old sha256 mismatch")
            return false
        }

        outFile.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(PATCH_BUFFER_SIZE)
        var written = 0L

        RandomAccessFile(oldFile, "r").use { oldRaf ->
            BufferedOutputStream(outFile.outputStream(), PATCH_BUFFER_SIZE).use { out ->
                while (true) {
                    if (isCancelled()) return failAndDelete(outFile)
                    val op = dataIn.read()
                    if (op < 0) {
                        onFailure?.invoke("NBD1 unexpected EOF reading op")
                        return failAndDelete(outFile)
                    }
                    when (op) {
                        NBD1_OP_END -> break
                        NBD1_OP_COPY -> {
                            val offset = dataIn.readLong()
                            val length = dataIn.readInt()
                            if (offset < 0L || length <= 0 || length.toLong() > oldSize - offset || length.toLong() > newSize - written) {
                                onFailure?.invoke("NBD1 out-of-bounds OP_COPY")
                                return failAndDelete(outFile)
                            }
                            oldRaf.seek(offset)
                            var rem = length
                            while (rem > 0) {
                                if (isCancelled()) return failAndDelete(outFile)
                                val toRead = minOf(rem, buffer.size)
                                val read = oldRaf.read(buffer, 0, toRead)
                                if (read <= 0) {
                                    onFailure?.invoke("NBD1 unexpected EOF reading old file")
                                    return failAndDelete(outFile)
                                }
                                out.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                written += read
                                rem -= read
                            }
                        }
                        NBD1_OP_INSERT -> {
                            val length = dataIn.readInt()
                            if (length <= 0 || length.toLong() > newSize - written) {
                                onFailure?.invoke("NBD1 out-of-bounds OP_INSERT")
                                return failAndDelete(outFile)
                            }
                            var rem = length
                            while (rem > 0) {
                                if (isCancelled()) return failAndDelete(outFile)
                                val toRead = minOf(rem, buffer.size)
                                try {
                                    dataIn.readFully(buffer, 0, toRead)
                                } catch (_: EOFException) {
                                    onFailure?.invoke("NBD1 unexpected EOF in OP_INSERT")
                                    return failAndDelete(outFile)
                                }
                                out.write(buffer, 0, toRead)
                                digest.update(buffer, 0, toRead)
                                written += toRead
                                rem -= toRead
                            }
                        }
                        else -> {
                            onFailure?.invoke("NBD1 unknown op $op")
                            return failAndDelete(outFile)
                        }
                    }
                }
                out.flush()
            }
        }

        if (isCancelled()) return failAndDelete(outFile)
        if (written != newSize) {
            onFailure?.invoke("NBD1 output size mismatch ($written != $newSize)")
            return failAndDelete(outFile)
        }
        val actualSha = digest.digest()
        if (!actualSha.contentEquals(newSha)) {
            onFailure?.invoke("NBD1 output sha256 mismatch")
            return failAndDelete(outFile)
        }
        if (!expectedOutputSha256.isNullOrBlank()) {
            val actualHex = actualSha.toHexLower()
            if (!actualHex.equals(expectedOutputSha256.trim(), ignoreCase = true)) {
                onFailure?.invoke("NBD1 output sha256 mismatch against expected hash")
                return failAndDelete(outFile)
            }
        }
        true
    } catch (e: Exception) {
        outFile.delete()
        if (!isCancelled()) onFailure?.invoke("NBD1 exception: ${e::class.simpleName}: ${e.message}")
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
    isCancelled: () -> Boolean = { false },
    onFailure: ((String) -> Unit)? = null,
): Boolean {
    if (isCancelled()) return false
    if (!oldRootDir.isDirectory || !deltaZipFile.isFile) {
        onFailure?.invoke("NTD1 old dir or delta zip missing")
        return false
    }
    return try {
        outRootDir.deleteRecursively()
        if (!outRootDir.mkdirs()) {
            onFailure?.invoke("NTD1 could not create output dir")
            return false
        }
        val oldCanonical = oldRootDir.canonicalFile
        val outCanonical = outRootDir.canonicalFile

        val outReal = outCanonical.toPath().toRealPath()

        ZipFile(deltaZipFile).use { zip ->
            val manifestEntry = zip.getEntry("manifest.json") ?: run {
                onFailure?.invoke("NTD1 manifest.json missing")
                return failDir(outRootDir)
            }
            val manifestBytes = zip.getInputStream(manifestEntry).use { input ->
                val cap = 8 * 1024 * 1024 + 1
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16_384)
                var total = 0
                while (true) {
                    if (isCancelled()) return failDir(outRootDir)
                    val r = input.read(chunk)
                    if (r < 0) break
                    total += r
                    if (total > cap) {
                        onFailure?.invoke("NTD1 manifest.json exceeds size cap")
                        return failDir(outRootDir)
                    }
                    buf.write(chunk, 0, r)
                }
                buf.toByteArray()
            }
            val manifestText = manifestBytes.toString(Charsets.UTF_8)
            val manifest = deltaJson.decodeFromString(Ntd1Manifest.serializer(), manifestText)
            if (manifest.format != "NTD1") {
                onFailure?.invoke("NTD1 unsupported format: ${manifest.format}")
                return failDir(outRootDir)
            }
            if (manifest.entries.size > 50_000) {
                onFailure?.invoke("NTD1 too many entries: ${manifest.entries.size}")
                return failDir(outRootDir)
            }

            val regularEntries = manifest.entries.filter { it.op != "symlink" }
            val symlinkEntries = manifest.entries.filter { it.op == "symlink" }
            var totalWritten = 0L
            val maxTotalBytes = 1024L * 1024 * 1024

            for (entry in regularEntries) {
                if (isCancelled()) return failDir(outRootDir)
                val destFile = resolveSafeChild(outCanonical, entry.path) ?: run {
                    onFailure?.invoke("NTD1 unsafe path: ${entry.path}")
                    return failDir(outRootDir)
                }
                val parentFile = destFile.parentFile ?: run {
                    onFailure?.invoke("NTD1 missing parent for: ${entry.path}")
                    return failDir(outRootDir)
                }
                parentFile.mkdirs()
                if (!parentFile.toPath().toRealPath().startsWith(outReal)) {
                    onFailure?.invoke("NTD1 parent escapes root: ${entry.path}")
                    return failDir(outRootDir)
                }
                if (Files.isSymbolicLink(destFile.toPath())) {
                    onFailure?.invoke("NTD1 destination is symlink: ${entry.path}")
                    return failDir(outRootDir)
                }
                val remainingBytes = maxTotalBytes - totalWritten
                if (remainingBytes < 0L) {
                    onFailure?.invoke("NTD1 exceeded max total bytes")
                    return failDir(outRootDir)
                }

                var entryReason: String? = null
                val ok = when (entry.op) {
                    "copy" -> materializeVerifiedFile(entry, applyPosixPermissions, destFile) { expectedSha ->
                        val srcFile = resolveSafeChild(oldCanonical, entry.path) ?: run {
                            entryReason = "unsafe source path"
                            return@materializeVerifiedFile false
                        }
                        if (!srcFile.isFile) {
                            entryReason = "source file missing"
                            return@materializeVerifiedFile false
                        }
                        val actual = copyFileWithSha256(srcFile, destFile, maxBytes = remainingBytes, isCancelled = isCancelled)
                        if (actual == null) {
                            if (!isCancelled()) entryReason = "copy read/write failed"
                            false
                        } else if (!actual.equals(expectedSha, ignoreCase = true)) {
                            entryReason = "copy sha256 mismatch"
                            false
                        } else {
                            true
                        }
                    }
                    "patch" -> materializeVerifiedFile(entry, applyPosixPermissions, destFile) { expectedSha ->
                        val srcFile = resolveSafeChild(oldCanonical, entry.oldPath ?: entry.path) ?: run {
                            entryReason = "unsafe oldPath"
                            return@materializeVerifiedFile false
                        }
                        val zipEntry = entry.patchEntry?.let(zip::getEntry) ?: run {
                            entryReason = "patchEntry missing in zip"
                            return@materializeVerifiedFile false
                        }
                        if (!srcFile.isFile) {
                            entryReason = "source file missing"
                            return@materializeVerifiedFile false
                        }
                        zip.getInputStream(zipEntry).use { raw ->
                            applyPatchStream(
                                oldFile = srcFile,
                                rawStream = raw,
                                outFile = destFile,
                                expectedOutputSha256 = expectedSha,
                                isCancelled = isCancelled,
                                onFailure = { r -> entryReason = r },
                            )
                        }
                    }
                    "add" -> materializeVerifiedFile(entry, applyPosixPermissions, destFile) { expectedSha ->
                        val zipEntry = entry.dataEntry?.let(zip::getEntry) ?: run {
                            entryReason = "dataEntry missing in zip"
                            return@materializeVerifiedFile false
                        }
                        val actual = zip.getInputStream(zipEntry).use { input ->
                            writeStreamWithSha256(input, destFile, maxBytes = remainingBytes, isCancelled = isCancelled)
                        }
                        if (actual == null) {
                            if (!isCancelled()) entryReason = "add read/write failed"
                            false
                        } else if (!actual.equals(expectedSha, ignoreCase = true)) {
                            entryReason = "add sha256 mismatch"
                            false
                        } else {
                            true
                        }
                    }
                    else -> {
                        entryReason = "unknown op ${entry.op}"
                        false
                    }
                }
                if (!ok) {
                    if (!isCancelled()) {
                        onFailure?.invoke("NTD1 entry failed (${entry.op} ${entry.path}): ${entryReason ?: "invalid sha256"}")
                    }
                    return failDir(outRootDir)
                }
                totalWritten += destFile.length()
                if (totalWritten > maxTotalBytes) {
                    onFailure?.invoke("NTD1 exceeded max total bytes")
                    return failDir(outRootDir)
                }
            }

            for (entry in symlinkEntries) {
                if (isCancelled()) return failDir(outRootDir)
                val destFile = resolveSafeChild(outCanonical, entry.path) ?: run {
                    onFailure?.invoke("NTD1 unsafe symlink path: ${entry.path}")
                    return failDir(outRootDir)
                }
                val parentFile = destFile.parentFile ?: run {
                    onFailure?.invoke("NTD1 missing symlink parent: ${entry.path}")
                    return failDir(outRootDir)
                }
                parentFile.mkdirs()
                if (!parentFile.toPath().toRealPath().startsWith(outReal)) {
                    onFailure?.invoke("NTD1 symlink parent escapes root: ${entry.path}")
                    return failDir(outRootDir)
                }
                val target = entry.target
                val ok = target != null && isSafeSymlinkTarget(outReal, destFile, target) && runCatching {
                    Files.createSymbolicLink(destFile.toPath(), Paths.get(target))
                    true
                }.getOrDefault(false)
                if (!ok) {
                    if (!isCancelled()) onFailure?.invoke("NTD1 unsafe/failed symlink: ${entry.path}")
                    return failDir(outRootDir)
                }
            }
        }
        if (isCancelled()) return failDir(outRootDir)
        true
    } catch (e: Exception) {
        outRootDir.deleteRecursively()
        if (!isCancelled()) onFailure?.invoke("NTD1 exception: ${e::class.simpleName}: ${e.message}")
        false
    }
}

private fun resolveSafeChild(rootCanonical: File, relPath: String): File? {
    if (relPath.isEmpty() || relPath.startsWith('/') || '\\' in relPath || ':' in relPath) return null
    val parts = relPath.split('/')
    if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
    val resolved = File(rootCanonical, relPath).toPath().normalize().toFile()
    val rootPath = rootCanonical.toPath().normalize()
    if (resolved.toPath() == rootPath || !resolved.toPath().startsWith(rootPath)) return null
    return resolved
}

private fun isSafeSymlinkTarget(outReal: java.nio.file.Path, linkFile: File, target: String): Boolean {
    if (target.isEmpty() || target.startsWith('/') || '\\' in target || ':' in target) return false
    val linkParentReal = runCatching { linkFile.parentFile?.toPath()?.toRealPath() }.getOrNull() ?: return false
    if (!linkParentReal.startsWith(outReal)) return false
    val resolvedTarget = linkParentReal.resolve(target).normalize()
    return resolvedTarget.startsWith(outReal)
}

private inline fun materializeVerifiedFile(
    entry: Ntd1Entry,
    applyPosixPermissions: Boolean,
    destFile: File,
    writeAndVerify: (expectedSha: String) -> Boolean,
): Boolean {
    val expectedSha = entry.sha256?.takeIf { isValidSha256(it) } ?: return false
    if (!writeAndVerify(expectedSha)) return false
    if (applyPosixPermissions) applyExecutableFlag(destFile, entry.mode)
    return true
}

private fun applyExecutableFlag(file: File, mode: Int?) {
    if (mode != null && (mode and 0b001_001_001) != 0) {
        val ownerOnly = (mode and 0b000_001_001) == 0
        file.setExecutable(true, ownerOnly)
    }
}

private fun copyFileWithSha256(
    src: File,
    dst: File,
    maxBytes: Long = Long.MAX_VALUE,
    isCancelled: () -> Boolean = { false },
): String? =
    src.inputStream().use { writeStreamWithSha256(it, dst, maxBytes, isCancelled) }

private fun writeStreamWithSha256(
    input: InputStream,
    dst: File,
    maxBytes: Long = Long.MAX_VALUE,
    isCancelled: () -> Boolean = { false },
): String? {
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(PATCH_BUFFER_SIZE)
        var written = 0L
        BufferedOutputStream(dst.outputStream(), PATCH_BUFFER_SIZE).use { out ->
            while (true) {
                if (isCancelled()) {
                    out.close()
                    dst.delete()
                    return null
                }
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) {
                    written += read
                    if (written > maxBytes) {
                        out.close()
                        dst.delete()
                        return null
                    }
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
