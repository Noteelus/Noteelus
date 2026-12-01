package com.melanoxy.noteelus.data.local.domain.model

const val MEDIA_STORAGE_LOCAL = "LOCAL"
const val MEDIA_STORAGE_ONLINE_ONLY = "ONLINE_ONLY"

enum class NoteMediaStorage(val wireValue: String) {
    LOCAL(MEDIA_STORAGE_LOCAL),
    ONLINE_ONLY(MEDIA_STORAGE_ONLINE_ONLY),
}

fun noteMediaStorageOf(raw: String?): NoteMediaStorage =
    if (raw == MEDIA_STORAGE_ONLINE_ONLY) NoteMediaStorage.ONLINE_ONLY else NoteMediaStorage.LOCAL
