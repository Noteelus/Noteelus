package com.melanoxy.noteelus.data.local.domain.entities.folder

import androidx.room3.Embedded
import androidx.room3.Relation
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

data class FolderWithNotesEntity(
    @Embedded
    val folderEntity: FolderEntity,
    @Relation(
        parentColumns = ["id"],
        entityColumns = [FOLDER_ID_ALIAS_FK]
    )
    val notesEntity: List<NoteEntity>,
)