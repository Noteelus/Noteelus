package com.melanoxy.noteelus.data.lan

data class LanDiskSaveResult(
    val savedName: String,
    val locationLabel: String,
)

/**
 * Writes files received directly over LAN to the device's disk storage.
 */
interface LanDirectDiskWriter {
    val canChooseFolder: Boolean
    fun defaultFolderLabel(): String
    suspend fun saveFile(fileName: String, bytes: ByteArray, customFolder: String?): LanDiskSaveResult?
}

private val WINDOWS_RESERVED_NAMES = setOf(
    "CON", "PRN", "AUX", "NUL",
    "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
    "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
)

/**
 * Sanitizes an untrusted sender-supplied filename so it cannot escape its target directory.
 */
fun sanitizeLanDirectFileName(raw: String): String {
    val stripped = raw
        .replace('\\', '/')
        .substringAfterLast('/')
        .replace("..", "")
    val cleaned = buildString(stripped.length) {
        for (ch in stripped) {
            if (ch.code < 0x20 || ch == '\u007F' || ch in "<>:\"|?*") {
                append('_')
            } else {
                append(ch)
            }
        }
    }.trim().trimStart('.').trim()
    val rawCandidate = cleaned.ifBlank { "file" }
    val stem = rawCandidate.substringBefore('.').trim().uppercase()
    val candidate = if (stem in WINDOWS_RESERVED_NAMES) "_$rawCandidate" else rawCandidate
    if (candidate.length <= 180) return candidate
    val dot = candidate.lastIndexOf('.')
    return if (dot > 0 && candidate.length - dot <= 16) {
        val ext = candidate.substring(dot)
        candidate.substring(0, 180 - ext.length).trimEnd() + ext
    } else {
        candidate.substring(0, 180).trimEnd()
    }
}

/**
 * Appends ` (2)`, ` (3)`, ... before the extension when [desired] already exists.
 */
fun uniqueLanDirectFileName(desired: String, exists: (String) -> Boolean): String {
    if (!exists(desired)) return desired
    val dot = desired.lastIndexOf('.')
    val hasExt = dot > 0 && desired.length - dot <= 16
    val base = if (hasExt) desired.substring(0, dot) else desired
    val ext = if (hasExt) desired.substring(dot) else ""
    var counter = 2
    while (counter < 10_000) {
        val candidate = "$base ($counter)$ext"
        if (!exists(candidate)) return candidate
        counter++
    }
    return "$base ($counter)$ext"
}

class UnavailableLanDirectDiskWriter : LanDirectDiskWriter {
    override val canChooseFolder: Boolean = false
    override fun defaultFolderLabel(): String = "Downloads"
    override suspend fun saveFile(fileName: String, bytes: ByteArray, customFolder: String?): LanDiskSaveResult? = null
}

class InMemoryLanDirectDiskWriter(
    override val canChooseFolder: Boolean = true,
    private val defaultLabel: String = "Downloads",
) : LanDirectDiskWriter {
    val savedFiles = linkedMapOf<String, ByteArray>()
    val savedLocations = linkedMapOf<String, String>()

    override fun defaultFolderLabel(): String = defaultLabel

    override suspend fun saveFile(fileName: String, bytes: ByteArray, customFolder: String?): LanDiskSaveResult {
        val safe = sanitizeLanDirectFileName(fileName)
        val unique = uniqueLanDirectFileName(safe) { it in savedFiles }
        val location = customFolder?.takeIf { it.isNotBlank() } ?: defaultLabel
        savedFiles[unique] = bytes.copyOf()
        savedLocations[unique] = location
        return LanDiskSaveResult(savedName = unique, locationLabel = location)
    }
}
