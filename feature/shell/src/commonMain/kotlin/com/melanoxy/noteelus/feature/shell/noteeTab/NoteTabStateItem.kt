package com.melanoxy.noteelus.feature.shell.noteeTab

data class NoteTabStateItem (
    val index: Int,
    val noteId: Long,
    val title: String,
    val selected: Boolean,
    val isFavorite: Boolean = false,
    val icon: String? = null,
    val isReadOnly: Boolean = false,
    //todo currentPosition in the note
)