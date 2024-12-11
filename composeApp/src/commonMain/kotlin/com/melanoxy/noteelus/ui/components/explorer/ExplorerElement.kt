package com.melanoxy.noteelus.ui.components.explorer

abstract class ExplorerElement {
    abstract val id: Long
    abstract val name: String
    open val children: List<ExplorerElement>? = null
}

data class FolderElement(
    override val id: Long,
    override val name: String,
    override val children: List<NoteElement>,
) : ExplorerElement()

data class NoteElement(
    override val id: Long,
    override val name: String,
    override val children: List<HookElement>,
): ExplorerElement()

data class HookElement(
    override val id: Long,
    override val name: String,
): ExplorerElement()