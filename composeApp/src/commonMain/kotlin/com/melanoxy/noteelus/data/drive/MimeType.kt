package com.melanoxy.noteelus.data.drive

// What Drive is told a file is, so that its site shows it; any other is plain bytes
internal fun mimeTypeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "heic" -> "image/heic"
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "m4a", "aac" -> "audio/mp4"
    "flac" -> "audio/flac"
    "aif", "aiff" -> "audio/aiff"
    "ogg" -> "audio/ogg"
    "au" -> "audio/basic"
    "caf" -> "audio/x-caf"
    "mp4", "m4v" -> "video/mp4"
    "mov" -> "video/quicktime"
    "webm" -> "video/webm"
    "pdf" -> "application/pdf"
    else -> "application/octet-stream"
}
