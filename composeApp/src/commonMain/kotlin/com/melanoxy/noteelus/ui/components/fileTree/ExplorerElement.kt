package com.melanoxy.noteelus.ui.components.fileTree

import com.melanoxy.noteelus.data.local.domain.entities.HookEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

abstract class ExplorerElement {
    abstract val id: Long
    abstract val name: String
    abstract val folderEntity: FolderEntity
    open val children: List<ExplorerElement>? = null
}

data class FolderElement(
    override val id: Long,
    override val name: String,
    override val children: List<NoteElement>,
    override val folderEntity: FolderEntity,
) : ExplorerElement()

data class NoteElement(
    override val id: Long,
    override val name: String,
    override val children: List<HookElement>,
    override val folderEntity: FolderEntity,
    val noteEntity: NoteEntity,
): ExplorerElement()

data class HookElement(
    override val id: Long,
    override val name: String,
    override val folderEntity: FolderEntity,
    val hookEntity: HookEntity,
): ExplorerElement()