package com.melanoxy.noteelus.core.database.model

import com.melanoxy.noteelus.core.common.FileType

const val MEDIA_STORAGE_LOCAL = "LOCAL"
const val MEDIA_STORAGE_ONLINE_ONLY = "ONLINE_ONLY"
const val MEDIA_STORAGE_ONLINE_ONLY_LARGE = "ONLINE_ONLY_LARGE"
const val LARGE_ATTACHMENT_THRESHOLD_BYTES: Long = 3L * 1024L * 1024L

enum class NoteMediaStorage(val wireValue: String) {
    LOCAL(MEDIA_STORAGE_LOCAL),
    ONLINE_ONLY(MEDIA_STORAGE_ONLINE_ONLY),
    ONLINE_ONLY_LARGE(MEDIA_STORAGE_ONLINE_ONLY_LARGE),
}

fun noteMediaStorageOf(raw: String?): NoteMediaStorage = when (raw) {
    MEDIA_STORAGE_ONLINE_ONLY -> NoteMediaStorage.ONLINE_ONLY
    MEDIA_STORAGE_ONLINE_ONLY_LARGE -> NoteMediaStorage.ONLINE_ONLY_LARGE
    else -> NoteMediaStorage.LOCAL
}

fun NoteMediaStorage.isAttachmentOnlineOnly(storedName: String, sizeBytes: Long?): Boolean = when (this) {
    NoteMediaStorage.LOCAL -> false
    NoteMediaStorage.ONLINE_ONLY -> true
    NoteMediaStorage.ONLINE_ONLY_LARGE -> when (FileType.fromExtension(storedName.substringAfterLast('.', ""))) {
        FileType.PICTURE -> false
        FileType.VIDEO -> true
        FileType.AUDIO, FileType.PDF, FileType.COMIC, FileType.RAW -> sizeBytes != null && sizeBytes >= LARGE_ATTACHMENT_THRESHOLD_BYTES
    }
}
