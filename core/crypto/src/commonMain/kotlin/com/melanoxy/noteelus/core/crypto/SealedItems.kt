package com.melanoxy.noteelus.data.drive

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

// The files of an encrypted container on Google Drive (docs/design/encrypted-containers.md, §6), as
// sync writes and reads them: small JSON texts holding the sealed pieces in Base64. They hold
// nothing in clear: a head and a body are sealed by the vault, bound to their container, kind and
// uuid, so a file put in another's place is refused when it opens, never read wrong

const val SEALED_NOTE_EXTENSION = ".nnote"
const val SEALED_FOLDER_EXTENSION = ".nfolder"
const val CONTAINER_KEY_EXTENSION = ".nkey"
const val SEALED_FILE_EXTENSION = ".nfile"
const val SEALED_POSTER_EXTENSION = ".nposter"

private const val SEALED_FORMAT = 1

@Serializable
private class NoteFileJson(val v: Int, val head: String, val body: String)

@Serializable
private class FolderFileJson(val v: Int, val head: String)

private val json = Json { ignoreUnknownKeys = true }

// A sealed note's two pieces
class SealedNoteBytes(val head: ByteArray, val body: ByteArray)

// Always the same text for the same bytes: what both devices compare is its SHA-256
fun sealedNoteFile(head: ByteArray, body: ByteArray): String =
    """{"v":$SEALED_FORMAT,"head":"${Base64.encode(head)}","body":"${Base64.encode(body)}"}"""

fun sealedFolderFile(head: ByteArray): String = """{"v":$SEALED_FORMAT,"head":"${Base64.encode(head)}"}"""

// null for a file that is not one: damaged, or of a newer format, which this version never writes over
fun sealedNoteOf(text: String): SealedNoteBytes? = runCatching {
    val read = json.decodeFromString<NoteFileJson>(text)
    if (read.v != SEALED_FORMAT) null else SealedNoteBytes(Base64.decode(read.head), Base64.decode(read.body))
}.getOrNull()

fun sealedFolderOf(text: String): ByteArray? = runCatching {
    val read = json.decodeFromString<FolderFileJson>(text)
    if (read.v != SEALED_FORMAT) null else Base64.decode(read.head)
}.getOrNull()

// SHA-256 (FIPS 180-4) of a text's UTF-8, in hex: what a sealed item's sync row remembers of its
// bytes. Written here because the cipher's own is the platform's, and iOS, which has none, must
// still move sealed bytes. Its input is ciphertext or a key file, never a text in clear
fun sha256Hex(text: String): String = sha256(text.encodeToByteArray()).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

private val ROUND = intArrayOf(
    0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
    -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
    -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
    -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0xbf1ca7b, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e,
)

internal fun sha256(data: ByteArray): ByteArray {
    val h = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
    val bitLength = data.size.toLong() * 8
    val padded = ByteArray(((data.size + 9 + 63) / 64) * 64)
    data.copyInto(padded)
    padded[data.size] = 0x80.toByte()
    for (i in 0 until 8) padded[padded.size - 1 - i] = (bitLength ushr (8 * i)).toByte()
    val w = IntArray(64)
    for (block in padded.indices step 64) {
        for (t in 0 until 16) {
            val at = block + 4 * t
            w[t] = ((padded[at].toInt() and 0xff) shl 24) or ((padded[at + 1].toInt() and 0xff) shl 16) or
                ((padded[at + 2].toInt() and 0xff) shl 8) or (padded[at + 3].toInt() and 0xff)
        }
        for (t in 16 until 64) {
            val s0 = w[t - 15].rotateRight(7) xor w[t - 15].rotateRight(18) xor (w[t - 15] ushr 3)
            val s1 = w[t - 2].rotateRight(17) xor w[t - 2].rotateRight(19) xor (w[t - 2] ushr 10)
            w[t] = w[t - 16] + s0 + w[t - 7] + s1
        }
        var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
        var e = h[4]; var f = h[5]; var g = h[6]; var k = h[7]
        for (t in 0 until 64) {
            val t1 = k + (e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)) + ((e and f) xor (e.inv() and g)) + ROUND[t] + w[t]
            val t2 = (a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)) + ((a and b) xor (a and c) xor (b and c))
            k = g; g = f; f = e; e = d + t1
            d = c; c = b; b = a; a = t1 + t2
        }
        h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += k
    }
    return ByteArray(32) { (h[it / 4] ushr (24 - 8 * (it % 4))).toByte() }
}
