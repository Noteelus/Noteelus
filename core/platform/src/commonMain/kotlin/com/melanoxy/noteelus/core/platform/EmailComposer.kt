package com.melanoxy.noteelus.data.services

/**
 * A file attached to an outgoing native email draft.
 */
data class EmailAttachment(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EmailAttachment) return false
        return fileName == other.fileName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

/**
 * A ready-to-compose email draft handed off to the device's native mail client.
 */
data class EmailDraft(
    val subject: String,
    val plainBody: String? = null,
    val htmlBody: String? = null,
    val attachments: List<EmailAttachment> = emptyList(),
)

sealed interface EmailComposeResult {
    data object Opened : EmailComposeResult
    data object NoEmailClient : EmailComposeResult
    data class Failed(val cause: Throwable? = null) : EmailComposeResult
}

/**
 * Opens the platform's native email client pre-filled with [EmailDraft].
 * Zero configuration required: no SMTP/IMAP credentials or OAuth tokens.
 */
interface EmailComposer {
    suspend fun compose(draft: EmailDraft): EmailComposeResult
}

fun mimeTypeForFileName(fileName: String): String =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "heic" -> "image/heic"
        "svg" -> "image/svg+xml"
        "mp4" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "txt" -> "text/plain"
        "md", "markdown" -> "text/markdown"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        "zip" -> "application/zip"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "rtf" -> "application/rtf"
        else -> "application/octet-stream"
    }
