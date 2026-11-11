package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
    // The one sound of the pane that plays or is paused: a player shows its time only when it is its
    // own file. Kept out of the items, so that the note is not read again at every tick
    val playback: StateFlow<NoteePlayback?> = noPlayback,
    // False for a sound the app cannot decode: its play button opens it in the system's player
    val playsItself: Boolean = true,
    val onOpen: (NoteeAttachedFile) -> Unit = {},
    val onPlayOrPause: (NoteeAttachedFile) -> Unit = {},
    // What its menu's Modifier la légende and Supprimer do to one of its files, null when read-only
    val onEditCaption: ((NoteeAttachedFile) -> Unit)? = null,
    val onDelete: ((NoteeAttachedFile) -> Unit)? = null,
)

private val noPlayback: StateFlow<NoteePlayback?> = MutableStateFlow(null)

// One file of a note
data class NoteeAttachedFile(
    val alt: String,
    val name: String, // the storage name, as the note holds it
    val path: String, // where the file is on this device
    // Whether a {…} follows the embed: v1 keeps it in the note and ignores it
    val hasIgnoredAttributes: Boolean,
    // Where its embed is in the paragraph that holds it, for the menu's writes
    val place: NoteeEmbedPlace? = null,
)

// An embed of a paragraph: the line that holds it, from lineStart until lineEnd in the paragraph's
// text, and its rank among the embeds of that line
data class NoteeEmbedPlace(val lineStart: Int, val lineEnd: Int, val index: Int)

// The sound loaded in the pane, playing or paused
data class NoteePlayback(
    val path: String,
    val isPlaying: Boolean,
    val positionMillis: Long,
    val durationMillis: Long,
)
