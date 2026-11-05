package com.melanoxy.noteelus.data.local.domain.model

import kotlin.time.Instant

// A note of the Corbeille, as its list shows it
data class TrashedNote(
    val noteId: Long,
    val title: String,
    val folderName: String,
    val deletedAt: Instant,
)
