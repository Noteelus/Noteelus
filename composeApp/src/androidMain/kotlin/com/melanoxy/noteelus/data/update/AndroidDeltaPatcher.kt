package com.melanoxy.noteelus.data.update

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

private const val ANDROID_NBD1_OP_END = 0
private const val ANDROID_NBD1_OP_COPY = 1
private const val ANDROID_NBD1_OP_INSERT = 2
private const val ANDROID_PATCH_BUFFER_SIZE = 65_536
private val ANDROID_NBD1_MAGIC = byteArrayOf('N'.code.toByte(), 'B'.code.toByte(), 'D'.code.toByte(), '1'.code.toByte())

/**
 * Reconstructs [outFile] from [oldFile] (the installed APK) and an `NBD1` gzip-compressed binary
 * patch [patchFile]. Verifies old and output size/SHA-256 strictly and deletes [outFile] on error.
 */
internal fun applyAndroidNbd1Patch(
    oldFile: File,
    patchFile: File,
    outFile: File,
    expectedOutputSha256: String? = null,
): Boolean {
    if (!oldFile.isFile || !patchFile.isFile) return false
    return try {
        patchFile.inputStream().use { raw ->
            GZIPInputStream(BufferedInputStream(raw, ANDROID_PATCH_BUFFER_SIZE)).use { gz ->
                val dataIn = DataInputStream(BufferedInputStream(gz, ANDROID_PATCH_BUFFER_SIZE))
                val magic = ByteArray(4)
                dataIn.readFully(magic)
                if (!magic.contentEquals(ANDROID_NBD1_MAGIC)) return false

                val oldSize = dataIn.readLong()
                val oldSha = ByteArray(32).also { dataIn.readFully(it) }
                val newSize = dataIn.readLong()
                val newSha = ByteArray(32).also { dataIn.readFully(it) }
                if (oldSize < 0L || newSize < 0L) return false

                if (oldFile.length() != oldSize) return false
                if (!sha256Bytes(oldFile).contentEquals(oldSha)) return false

                outFile.parentFile?.mkdirs()
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(ANDROID_PATCH_BUFFER_SIZE)
                var written = 0L

                RandomAccessFile(oldFile, "r").use { oldRaf ->
                    BufferedOutputStream(outFile.outputStream(), ANDROID_PATCH_BUFFER_SIZE).use { out ->
                        while (true) {
                            val op = dataIn.read()
                            if (op < 0) return failAndDelete(outFile)
                            when (op) {
                                ANDROID_NBD1_OP_END -> break
                                ANDROID_NBD1_OP_COPY -> {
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
                                ANDROID_NBD1_OP_INSERT -> {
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
                    val actualHex = actualSha.joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(expectedOutputSha256.trim(), ignoreCase = true)) {
                        return failAndDelete(outFile)
                    }
                }
                true
            }
        }
    } catch (_: Exception) {
        outFile.delete()
        false
    }
}

private fun sha256Bytes(file: File): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(ANDROID_PATCH_BUFFER_SIZE)
    file.inputStream().buffered(ANDROID_PATCH_BUFFER_SIZE).use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
    }
    return digest.digest()
}

private fun failAndDelete(file: File): Boolean {
    file.delete()
    return false
}
