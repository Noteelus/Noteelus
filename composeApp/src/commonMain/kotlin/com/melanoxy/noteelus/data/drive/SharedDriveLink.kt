package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.core.drive.kind
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.random.Random

const val SHARE_MANIFEST_VERSION = 1
private const val NTLS_PREFIX = "NTLS1:"
private const val NTLS_NONCE_BYTES = 8

private const val GOOGLE_DRIVE_FILE_URL_PREFIX = "https://drive.google.com/file/d/"
private val DRIVE_ID_REGEX = Regex("^[A-Za-z0-9_-]{10,128}$")
private val FILE_PATH_REGEX = Regex("drive\\.google\\.com/(?:file/d|document/d)/([A-Za-z0-9_-]+)")
private val FOLDER_PATH_REGEX = Regex("drive\\.google\\.com/drive/(?:u/\\d+/)?folders/([A-Za-z0-9_-]+)")
private val NOTEELUS_SHARE_REGEX = Regex("noteelus://(?:share|contrib)/([A-Za-z0-9_-]+)")
private val QUERY_ID_REGEX = Regex("[?&]id=([A-Za-z0-9_-]+)")

private val manifestJson = Json { ignoreUnknownKeys = true }

@Serializable
data class ShareManifestAttachment(
    val storedName: String,
    val driveFileId: String,
)

@Serializable
data class ShareManifestNote(
    val uuid: String,
    val title: String,
    val driveFileId: String,
    val revision: String = "",
    val updatedAtMillis: Long = 0L,
    val folderUuid: String? = null,
    val position: Int = 0,
    val contentMd5: String = "",
    val baseContentMd5: String = "",
    val inlineContent: String? = null,
)

@Serializable
data class ShareManifestFolder(
    val uuid: String,
    val name: String,
    val position: Int = 0,
)

@Serializable
data class ShareManifest(
    val v: Int = SHARE_MANIFEST_VERSION,
    val kind: String,
    val uuid: String,
    val title: String,
    val color: String? = null,
    val ownerEmail: String? = null,
    val updatedAtMillis: Long = 0L,
    val folders: List<ShareManifestFolder> = emptyList(),
    val notes: List<ShareManifestNote> = emptyList(),
    val attachments: List<ShareManifestAttachment> = emptyList(),
    val accessMode: String = SHARED_MODE_READ_ONLY,
    val isContribution: Boolean = false,
    val targetManifestFileId: String? = null,
)

fun drivePublicShareUrl(fileId: String): String =
    "$GOOGLE_DRIVE_FILE_URL_PREFIX$fileId/view?usp=sharing"

fun noteelusShareUrl(fileId: String): String = "noteelus://share/$fileId"

fun drivePublicFolderUrl(folderId: String): String =
    "https://drive.google.com/drive/folders/$folderId?usp=sharing"

// Extracts a Google Drive file/manifest ID from a Drive URL, noteelus://share|contrib/<id>, or raw ID.
fun parseDriveFileId(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    NOTEELUS_SHARE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    FOLDER_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    FILE_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    if ("drive.google.com" in trimmed || "drive.usercontent.google.com" in trimmed) {
        QUERY_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }
    return trimmed.takeIf { DRIVE_ID_REGEX.matches(it) }
}

private val ntlsBase64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

fun encodeShareManifest(manifest: ShareManifest): String {
    val jsonBytes = manifestJson.encodeToString(manifest).encodeToByteArray()
    val nonce = Random.Default.nextBytes(NTLS_NONCE_BYTES)
    val masked = applyNtlsKeystream(nonce, jsonBytes)
    val combined = ByteArray(nonce.size + masked.size)
    nonce.copyInto(combined, destinationOffset = 0)
    masked.copyInto(combined, destinationOffset = nonce.size)
    return NTLS_PREFIX + ntlsBase64.encode(combined)
}

fun tryParseShareManifest(raw: String): ShareManifest? {
    val trimmed = raw.trim()
    val jsonText = when {
        trimmed.startsWith(NTLS_PREFIX) -> {
            val payload = runCatching { ntlsBase64.decode(trimmed.removePrefix(NTLS_PREFIX)) }.getOrNull() ?: return null
            if (payload.size <= NTLS_NONCE_BYTES) return null
            val nonce = payload.copyOfRange(0, NTLS_NONCE_BYTES)
            val masked = payload.copyOfRange(NTLS_NONCE_BYTES, payload.size)
            runCatching { applyNtlsKeystream(nonce, masked).decodeToString() }.getOrNull() ?: return null
        }
        trimmed.startsWith("{") -> trimmed
        else -> return null
    }
    val parsed = runCatching { manifestJson.decodeFromString<ShareManifest>(jsonText) }.getOrNull() ?: return null
    if (parsed.v != SHARE_MANIFEST_VERSION) return null
    if (parsed.kind !in setOf(SHARED_KIND_NOTE, SHARED_KIND_FOLDER, SHARED_KIND_CONTAINER)) return null
    if (parsed.uuid.isBlank()) return null
    return parsed
}

private fun applyNtlsKeystream(nonce: ByteArray, input: ByteArray): ByteArray {
    val nonceHex = buildString(nonce.size * 2) {
        for (b in nonce) {
            val v = b.toInt() and 0xff
            append(HEX_CHARS[v ushr 4])
            append(HEX_CHARS[v and 0x0f])
        }
    }
    val out = ByteArray(input.size)
    var offset = 0
    var blockIndex = 0
    while (offset < input.size) {
        val blockHex = md5Hex("noteelus-ntls-v1:$nonceHex:$blockIndex")
        val take = minOf(16, input.size - offset)
        for (i in 0 until take) {
            val hi = hexDigit(blockHex[i * 2])
            val lo = hexDigit(blockHex[i * 2 + 1])
            val keyByte = ((hi shl 4) or lo).toByte()
            out[offset + i] = (input[offset + i].toInt() xor keyByte.toInt()).toByte()
        }
        offset += take
        blockIndex++
    }
    return out
}

private const val HEX_CHARS = "0123456789abcdef"

private fun hexDigit(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> 0
}

/**
 * Transparent 3-way auto-merge for collaborative Drive sharing (`read_write`).
 * Never inserts conflict markers (`<<<<<<<`) or blocks the user with modal dialogs:
 * - Fast-forwards when only one side changed relative to [base]
 * - Cleanly combines non-overlapping line edits made concurrently by both peers
 * - Falls back to deterministic last-write-wins for overlapping edits on the same lines
 */
fun autoMergeSharedNoteText(
    base: String?,
    mine: String,
    theirs: String,
    mineUpdatedAt: Long,
    theirsUpdatedAt: Long,
): String {
    if (mine == theirs) return mine
    if (base != null) {
        if (mine == base) return theirs
        if (theirs == base) return mine
        mergeNonOverlappingLines(base, mine, theirs)?.let { return it }
    }
    return when {
        theirsUpdatedAt > mineUpdatedAt -> theirs
        mineUpdatedAt > theirsUpdatedAt -> mine
        else -> maxOf(mine, theirs)
    }
}

private fun mergeNonOverlappingLines(base: String, mine: String, theirs: String): String? {
    val baseLines = base.split('\n')
    val mineLines = mine.split('\n')
    val theirsLines = theirs.split('\n')

    val mineDiff = changedSpanInBase(baseLines, mineLines) ?: return null
    val theirDiff = changedSpanInBase(baseLines, theirsLines) ?: return null

    // Overlap check on half-open base intervals [start, end). Pure insertions at distinct lines are allowed;
    // touching/overlapping edits on the same line fall back to transparent LWW.
    val mineFirst = mineDiff.baseEnd < theirDiff.baseStart ||
        (mineDiff.baseEnd == theirDiff.baseStart && (mineDiff.baseStart != mineDiff.baseEnd || theirDiff.baseStart != theirDiff.baseEnd))
    val theirFirst = theirDiff.baseEnd < mineDiff.baseStart ||
        (theirDiff.baseEnd == mineDiff.baseStart && (theirDiff.baseStart != theirDiff.baseEnd || mineDiff.baseStart != mineDiff.baseEnd))
    if (!mineFirst && !theirFirst) return null

    val result = mutableListOf<String>()
    if (mineFirst) {
        result += baseLines.subList(0, mineDiff.baseStart)
        result += mineDiff.replacement
        result += baseLines.subList(mineDiff.baseEnd, theirDiff.baseStart)
        result += theirDiff.replacement
        result += baseLines.subList(theirDiff.baseEnd, baseLines.size)
    } else {
        result += baseLines.subList(0, theirDiff.baseStart)
        result += theirDiff.replacement
        result += baseLines.subList(theirDiff.baseEnd, mineDiff.baseStart)
        result += mineDiff.replacement
        result += baseLines.subList(mineDiff.baseEnd, baseLines.size)
    }
    return result.joinToString("\n")
}

private data class LineSpanDiff(
    val baseStart: Int,
    val baseEnd: Int,
    val replacement: List<String>,
)

private fun changedSpanInBase(base: List<String>, modified: List<String>): LineSpanDiff? {
    var prefix = 0
    val minSize = minOf(base.size, modified.size)
    while (prefix < minSize && base[prefix] == modified[prefix]) {
        prefix++
    }
    var suffix = 0
    val maxSuffix = minOf(base.size - prefix, modified.size - prefix)
    while (suffix < maxSuffix && base[base.size - 1 - suffix] == modified[modified.size - 1 - suffix]) {
        suffix++
    }
    val baseEnd = base.size - suffix
    val modEnd = modified.size - suffix
    if (prefix == baseEnd && prefix == modEnd) return null
    return LineSpanDiff(prefix, baseEnd, modified.subList(prefix, modEnd))
}
