package com.melanoxy.noteelus.data.local.domain.entities.folder

import androidx.room.Embedded
import androidx.room.Relation
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

data class FolderWithNotesEntity(
    @Embedded
    val folderEntity: FolderEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = FOLDER_ID_ALIAS_FK
    )
    val notesEntity: List<NoteEntity>,
)