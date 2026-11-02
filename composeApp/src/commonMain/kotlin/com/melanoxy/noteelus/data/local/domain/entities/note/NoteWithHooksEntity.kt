package com.melanoxy.noteelus.data.local.domain.entities.note

import androidx.room3.Embedded
import androidx.room3.Relation
import com.melanoxy.noteelus.data.local.domain.entities.HookEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.ui.components.fileTree.HookElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement

data class NoteWithHooksEntity(
    @Embedded
    val noteEntity: NoteEntity,
    @Relation(
        parentColumns = ["id"],
        entityColumns = [NOTE_ID_ALIAS_FK]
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