package com.melanoxy.noteelus.data.drive

private const val GOOGLE_DRIVE_FILE_URL_PREFIX = "https://drive.google.com/file/d/"
private const val GOOGLE_DRIVE_FOLDER_URL_PREFIX = "https://drive.google.com/drive/folders/"

private val DRIVE_ID_REGEX = Regex("^[A-Za-z0-9_-]{10,128}$")
private val FILE_PATH_REGEX = Regex("drive\\.google\\.com/(?:file/d|document/d)/([A-Za-z0-9_-]+)")
private val FOLDER_PATH_REGEX = Regex("drive\\.google\\.com/drive/(?:u/\\d+/)?folders/([A-Za-z0-9_-]+)")
private val QUERY_ID_REGEX = Regex("[?&]id=([A-Za-z0-9_-]+)")

fun driveShareUrl(fileId: String, kind: String): String = when (kind) {
    com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE ->
        "$GOOGLE_DRIVE_FILE_URL_PREFIX$fileId/view?usp=sharing"
    else ->
        "$GOOGLE_DRIVE_FOLDER_URL_PREFIX$fileId?usp=sharing"
}

// Extracts a Google Drive file or folder ID from a Drive sharing URL or a raw file ID.
fun parseDriveFileId(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    FOLDER_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    FILE_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    if ("drive.google.com" in trimmed) {
        QUERY_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }
    return trimmed.takeIf { DRIVE_ID_REGEX.matches(it) }
}

// Encodes "<storedName>|<driveFileId>" under "sa:<index>" in a note's Drive appProperties.
// Total length stays well below Google Drive's 124-byte UTF-8 key+value limit.
fun encodeSharedAttachmentProps(attachments: Map<String, String>): Map<String, String> =
    attachments.entries
        .sortedBy { it.key }
        .mapIndexed { index, (storedName, fileId) -> "$SHARED_ATTACHMENT_PROP_PREFIX$index" to "$storedName|$fileId" }
        .toMap()

// Reads "<storedName> -> <driveFileId>" pairs from a note's "sa:*" appProperties.
fun parseSharedAttachmentProps(appProperties: Map<String, String>): Map<String, String> {
    val result = linkedMapOf<String, String>()
    appProperties.entries
        .filter { it.key.startsWith(SHARED_ATTACHMENT_PROP_PREFIX) }
        .sortedBy { it.key }
        .forEach { (_, value) ->
            val sep = value.indexOf('|')
            if (sep > 0 && sep < value.length - 1) {
                val name = value.substring(0, sep)
                val fileId = value.substring(sep + 1)
                result[name] = fileId
            }
        }
    return result
}
