package com.melanoxy.noteelus.data.local.domain.entities.note

import androidx.room.Embedded
import androidx.room.Relation
import com.melanoxy.noteelus.data.local.domain.entities.HookEntity

data class NoteWithHooksEntity(
    @Embedded
    val noteEntity: NoteEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = NOTE_ID_ALIAS_FK
    )
    val hooksEntity: List<HookEntity>,
)