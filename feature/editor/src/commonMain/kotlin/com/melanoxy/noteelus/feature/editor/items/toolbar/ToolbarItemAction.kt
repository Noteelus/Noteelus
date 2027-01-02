package com.melanoxy.noteelus.feature.editor.items.toolbar

import com.melanoxy.noteelus.core.notee.format.TextColor
import com.melanoxy.noteelus.data.localai.WritingAssistAction

sealed class ToolbarItemAction {
    data class OnHeadingButtonClicked(val level: Int) : ToolbarItemAction() // 0 (normal),1,2,3
    object OnBoldButtonClicked : ToolbarItemAction()
    object OnItalicButtonClicked : ToolbarItemAction()
    object OnUnderlineButtonClicked : ToolbarItemAction()
    object OnStrikethroughButtonClicked : ToolbarItemAction()
    data class OnColorTextButtonClicked(val color: TextColor) : ToolbarItemAction()
    object OnHighlightTextButtonClicked : ToolbarItemAction() // one colour only, :hl[…]
    object OnCheckBoxButtonClicked : ToolbarItemAction()
    object OnUndoButtonClicked : ToolbarItemAction()
    object OnRedoButtonClicked : ToolbarItemAction()
    object OnCollapsedSectionButtonClicked : ToolbarItemAction()
    object OnBlockquoteButtonClicked : ToolbarItemAction()
    object OnMediaButtonClicked : ToolbarItemAction()
    object OnCodeButtonClicked : ToolbarItemAction()
    object OnGraphButtonClicked : ToolbarItemAction()
    object OnMapButtonClicked : ToolbarItemAction()
    object OnInsertNewWhiteboardClicked : ToolbarItemAction()
    object OnEmbedExistingWhiteboardClicked : ToolbarItemAction()
    object OnTableButtonClicked : ToolbarItemAction()
    object OnFieldButtonClicked : ToolbarItemAction()
    object OnLinkButtonClicked : ToolbarItemAction()
    object OnNoteLinkButtonClicked : ToolbarItemAction() // « Lier une note »: the picker of the notes
    object OnRemoveSyntaxClicked : ToolbarItemAction()
    object OnJoinFileButtonClicked : ToolbarItemAction()
    // Local AI assistant & translation tools
    object OnOpenLocalTranslatorClicked : ToolbarItemAction()
    object OnTranslateSelectionClicked : ToolbarItemAction()
    object OnTranslateEntireNoteClicked : ToolbarItemAction()
    data class OnWritingAssistClicked(val action: WritingAssistAction) : ToolbarItemAction()
    object OnExtractTasksToAgendaClicked : ToolbarItemAction()
    object OnAutoOrganizeNoteClicked : ToolbarItemAction()
}
