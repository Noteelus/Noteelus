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

    // The room left where the files go; null when it is not known
    suspend fun freeBytes(customFolder: String?): Long? = null

    // A file to write piece by piece. null when nothing can be written there
    suspend fun createFile(fileName: String, customFolder: String?): LanDiskFile?
}

/**
 * A file being received: under another name, or hidden, until [finish] shows it whole.
 */
interface LanDiskFile {
    // Throws when the disk refuses the bytes
    suspend fun write(bytes: ByteArray)

    // The name it got, which another file of the same name changes. null when it could not be kept
    suspend fun finish(): LanDiskSaveResult?

    // Leaves nothing behind. Does nothing once finished
    fun discard()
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
    override suspend fun createFile(fileName: String, customFolder: String?): LanDiskFile? = null
}

class InMemoryLanDirectDiskWriter(
    override val canChooseFolder: Boolean = true,
    private val defaultLabel: String = "Downloads",
    private val freeBytes: Long? = null,
) : LanDirectDiskWriter {
    val savedFiles = linkedMapOf<String, ByteArray>()
    val savedLocations = linkedMapOf<String, String>()

    override fun defaultFolderLabel(): String = defaultLabel

    override suspend fun freeBytes(customFolder: String?): Long? = freeBytes

    override suspend fun createFile(fileName: String, customFolder: String?): LanDiskFile = object : LanDiskFile {
        private val received = mutableListOf<ByteArray>()

        override suspend fun write(bytes: ByteArray) {
            received += bytes.copyOf()
        }

        override suspend fun finish(): LanDiskSaveResult {
            val whole = ByteArray(received.sumOf { it.size })
            received.fold(0) { at, piece -> piece.copyInto(whole, at); at + piece.size }
            val unique = uniqueLanDirectFileName(sanitizeLanDirectFileName(fileName)) { it in savedFiles }
            val location = customFolder?.takeIf { it.isNotBlank() } ?: defaultLabel
            savedFiles[unique] = whole
            savedLocations[unique] = location
            return LanDiskSaveResult(savedName = unique, locationLabel = location)
        }

        override fun discard() = received.clear()
    }
}
