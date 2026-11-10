package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

// What an embed, ![légende](nom.ext), or a run of picture embeds shows as
enum class NoteeAttachmentKind {
    Gallery, // pictures that follow each other, side by side
    Audio, // a sound, in a player
    File, // any other file, in a chip that opens it
    Missing, // a file that is not on this device
}

// An attachment: one file, or the pictures of a gallery
data class NoteeAttachmentUiState(
    val kind: NoteeAttachmentKind,
    val files: List<NoteeAttachedFile>,
)

// One file of a note
data class NoteeAttachedFile(
    val alt: String,
    val name: String, // the storage name, as the note holds it
    val path: String, // where the file is on this device
    // Whether a {…} follows the embed: v1 keeps it in the note and ignores it
    val hasIgnoredAttributes: Boolean,
)
