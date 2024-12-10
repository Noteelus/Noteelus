package com.melanoxy.noteelus.ui.components.items.noteeTab

data class NoteTabStateItem (
    val index: Int,
    val noteId: Long,
    val title: String,
    val selected: Boolean,
    //todo currentPosition in the note
)