package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val SHARE_MANIFEST_VERSION = 1

private const val GOOGLE_DRIVE_FILE_URL_PREFIX = "https://drive.google.com/file/d/"
private val DRIVE_ID_REGEX = Regex("^[A-Za-z0-9_-]{10,128}$")
private val FILE_PATH_REGEX = Regex("drive\\.google\\.com/(?:file/d|document/d)/([A-Za-z0-9_-]+)")
private val FOLDER_PATH_REGEX = Regex("drive\\.google\\.com/drive/(?:u/\\d+/)?folders/([A-Za-z0-9_-]+)")
private val NOTEELUS_SHARE_REGEX = Regex("noteelus://share/([A-Za-z0-9_-]+)")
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
)

fun drivePublicShareUrl(fileId: String): String =
    "$GOOGLE_DRIVE_FILE_URL_PREFIX$fileId/view?usp=sharing"

// Extracts a Google Drive file/manifest ID from a Drive URL, noteelus://share/<id>, or raw ID.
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

fun encodeShareManifest(manifest: ShareManifest): String = manifestJson.encodeToString(manifest)

fun tryParseShareManifest(raw: String): ShareManifest? {
    val trimmed = raw.trimStart()
    if (!trimmed.startsWith("{")) return null
    val parsed = runCatching { manifestJson.decodeFromString<ShareManifest>(trimmed) }.getOrNull() ?: return null
    if (parsed.v != SHARE_MANIFEST_VERSION) return null
    if (parsed.kind !in setOf(SHARED_KIND_NOTE, SHARED_KIND_FOLDER, SHARED_KIND_CONTAINER)) return null
    if (parsed.uuid.isBlank()) return null
    return parsed
}
