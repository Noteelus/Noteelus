package com.melanoxy.noteelus.data.local.domain.entities.note

import androidx.room.Embedded
import androidx.room.Relation
import com.melanoxy.noteelus.data.local.domain.entities.HookEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.ui.components.explorer.HookElement
import com.melanoxy.noteelus.ui.components.explorer.NoteElement

data class NoteWithHooksEntity(
    @Embedded
    val noteEntity: NoteEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = NOTE_ID_ALIAS_FK
    )
    val hooksEntity: List<HookEntity>,
)

fun NoteWithHooksEntity.toExplorerElement(folderEntity: FolderEntity): NoteElement {
    return NoteElement(
        id = noteEntity.id,
        name = noteEntity.title,
        children = hooksEntity.map { hookEntity ->
            HookElement(
                id = hookEntity.id,
                name = hookEntity.name,
                folderEntity = folderEntity,
                hookEntity = hookEntity
            )
        },
        folderEntity = folderEntity,
        noteEntity = noteEntity

    )
}