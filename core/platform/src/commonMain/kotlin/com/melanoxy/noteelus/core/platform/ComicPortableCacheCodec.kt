package com.melanoxy.noteelus.core.platform

import okio.BufferedSink
import okio.BufferedSource
import okio.EOFException

const val PORTABLE_COMIC_CACHE_DIR = ".noteelus-comics"
const val PORTABLE_COMIC_INDEX_FILE = "index.json"
const val PORTABLE_COMIC_COVERS_FILE = "covers.ncov"
const val MAX_PORTABLE_INDEX_BYTES = 64L * 1024L * 1024L

private val PORTABLE_COVERS_MAGIC = "NCOV0001".encodeToByteArray()
private const val MAX_PORTABLE_COVER_RECORDS = 250_000
private const val MAX_PORTABLE_KEY_BYTES = 128
private const val MIN_PORTABLE_JPEG_BYTES = 2
private const val MAX_PORTABLE_JPEG_BYTES = 2_097_152 // 2 MiB
private const val EXPECTED_FP_HEX_LENGTH = 24

/**
 * Validates that [key] is strictly a canonical lowercase hex content fingerprint (`fp_<24-hex>`).
 * Rejects any path separators, traversal sequences, uppercase variants, or legacy path keys.
 */
fun isValidPortableComicKey(key: String): Boolean {
    val prefix = CONTENT_FINGERPRINT_KEY_PREFIX
    if (key.length != prefix.length + EXPECTED_FP_HEX_LENGTH) return false
    if (!key.startsWith(prefix)) return false
    for (i in prefix.length until key.length) {
        val c = key[i]
        val isLowerHex = (c in '0'..'9') || (c in 'a'..'f')
        if (!isLowerHex) return false
    }
    return true
}

private fun hasJpegSoi(bytes: ByteArray): Boolean =
    bytes.size >= MIN_PORTABLE_JPEG_BYTES &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte()

/**
 * Streams records from a binary `covers.ncov` pack:
 * - Header: 8-byte ASCII magic `"NCOV0001"`
 * - Repeated record: `u16 keyLen` (BE) + `UTF-8 key` + `i32 dataLen` (BE) + `JPEG bytes`
 *
 * Records whose key fails [isValidPortableComicKey] or [shouldDecode] are skipped via
 * [BufferedSource.skip] with zero JPEG allocation. Truncated tails stop cleanly without
 * discarding already-imported covers.
 */
suspend fun readPortableCoversStream(
    source: BufferedSource,
    shouldDecode: (String) -> Boolean,
    onCover: suspend (String, ByteArray) -> Unit,
): Int {
    val magic = try {
        source.readByteArray(PORTABLE_COVERS_MAGIC.size.toLong())
    } catch (_: EOFException) {
        return 0
    } catch (_: Exception) {
        return 0
    }
    if (!magic.contentEquals(PORTABLE_COVERS_MAGIC)) return 0

    var imported = 0
    for (recordIdx in 0 until MAX_PORTABLE_COVER_RECORDS) {
        val exhausted = try {
            source.exhausted()
        } catch (_: Exception) {
            break
        }
        if (exhausted) break

        val keyLen = try {
            source.readShort().toInt() and 0xFFFF
        } catch (_: EOFException) {
            break
        } catch (_: Exception) {
            break
        }
        if (keyLen !in 1..MAX_PORTABLE_KEY_BYTES) break

        val key = try {
            source.readUtf8(keyLen.toLong())
        } catch (_: EOFException) {
            break
        } catch (_: Exception) {
            break
        }

        val dataLen = try {
            source.readInt()
        } catch (_: EOFException) {
            break
        } catch (_: Exception) {
            break
        }
        if (dataLen !in MIN_PORTABLE_JPEG_BYTES..MAX_PORTABLE_JPEG_BYTES) break

        if (isValidPortableComicKey(key) && shouldDecode(key)) {
            val jpeg = try {
                source.readByteArray(dataLen.toLong())
            } catch (_: EOFException) {
                break
            } catch (_: Exception) {
                break
            }
            if (hasJpegSoi(jpeg)) {
                onCover(key, jpeg)
                imported++
            }
        } else {
            try {
                source.skip(dataLen.toLong())
            } catch (_: EOFException) {
                break
            } catch (_: Exception) {
                break
            }
        }
    }
    return imported
}

/**
 * Streams unique valid JPEG cover thumbnails into a binary `covers.ncov` pack.
 * Returns the number of covers written.
 */
suspend fun writePortableCoversStream(
    sink: BufferedSink,
    keys: List<String>,
    readCoverBytes: suspend (String) -> ByteArray?,
): Int {
    sink.write(PORTABLE_COVERS_MAGIC)
    val seen = HashSet<String>(keys.size)
    var written = 0
    for (key in keys) {
        if (!isValidPortableComicKey(key)) continue
        if (!seen.add(key)) continue
        val bytes = readCoverBytes(key) ?: continue
        if (bytes.size !in MIN_PORTABLE_JPEG_BYTES..MAX_PORTABLE_JPEG_BYTES) continue
        if (!hasJpegSoi(bytes)) continue
        val keyBytes = key.encodeToByteArray()
        if (keyBytes.size !in 1..MAX_PORTABLE_KEY_BYTES) continue
        sink.writeShort(keyBytes.size)
        sink.write(keyBytes)
        sink.writeInt(bytes.size)
        sink.write(bytes)
        written++
    }
    sink.flush()
    return written
}
