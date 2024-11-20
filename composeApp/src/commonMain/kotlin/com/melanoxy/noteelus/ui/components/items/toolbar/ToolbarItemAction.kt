package com.melanoxy.noteelus.ui.components.items.toolbar

sealed class ToolbarItemAction {
    data class OnHeadingButtonClicked(val level: Int) : ToolbarItemAction() // 0 (normal),1,2,3
    object OnBoldButtonClicked : ToolbarItemAction()
    object OnItalicButtonClicked : ToolbarItemAction()
    object OnUnderlineButtonClicked : ToolbarItemAction()
    object OnStrikethroughButtonClicked : ToolbarItemAction()
    data class OnColorTextButtonClicked(val color: ToolbarColorSelection) : ToolbarItemAction()
    data class OnHighlightTextButtonClicked(val color: ToolbarColorSelection) : ToolbarItemAction()
    object OnCheckBoxButtonClicked : ToolbarItemAction()
    object OnUndoButtonClicked : ToolbarItemAction()
    object OnRedoButtonClicked : ToolbarItemAction()
    object OnCollapsedSectionButtonClicked : ToolbarItemAction()
    object OnBlockquoteButtonClicked : ToolbarItemAction()
    object OnMediaButtonClicked : ToolbarItemAction()
    object OnCodeButtonClicked : ToolbarItemAction()
    object OnGraphButtonClicked : ToolbarItemAction()
    object OnTableButtonClicked : ToolbarItemAction()
    object OnRemoveSyntaxClicked : ToolbarItemAction()
    object OnJoinFileButtonClicked : ToolbarItemAction()
}

enum class ToolbarColorSelection {
    Red, Green, Blue
}