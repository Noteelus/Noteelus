package com.melanoxy.noteelus.data.local.domain.model

import kotlin.time.Instant

// A note of the Corbeille, as its list shows it
data class TrashedNote(
    val noteId: Long,
    val title: String,
    val folderName: String?, // null for a note directly in a container
    val containerName: String?, // null for a note of a folder of the root
    val deletedAt: Instant,
    val spaceId: Long? = null,
    val spaceName: String? = null,
    val containerColor: ContainerColor? = null,
    val spaceAccentColor: AccentColor? = null,
) {
    // Where Restaurer puts it back: « <conteneur> / <dossier> », either alone when the other is none
    val cameFrom: String get() = listOfNotNull(containerName, folderName).joinToString(" / ")
}
