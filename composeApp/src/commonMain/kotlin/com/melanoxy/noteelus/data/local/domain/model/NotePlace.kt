package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

// Where a note is: in a folder, or directly in a container. Never both, never neither
sealed interface NotePlace {
    data class Folder(val folderId: Long) : NotePlace
    data class Container(val containerId: Long) : NotePlace
}

val NoteEntity.place: NotePlace
    get() = folderId?.let { NotePlace.Folder(it) }
        ?: NotePlace.Container(checkNotNull(containerId) { "note $id has no folder and no container" })

val NotePlace.folderId: Long? get() = (this as? NotePlace.Folder)?.folderId

val NotePlace.containerId: Long? get() = (this as? NotePlace.Container)?.containerId
