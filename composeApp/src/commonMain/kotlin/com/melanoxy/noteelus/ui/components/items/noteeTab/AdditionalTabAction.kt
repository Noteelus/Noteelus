package com.melanoxy.noteelus.ui.components.items.noteeTab

sealed class AdditionalTabAction {
    object OnPreviousNoteClicked : AdditionalTabAction()
    object OnNextNoteClicked : AdditionalTabAction()
    object OnToggleMaximiseMinimiseEditorClicked : AdditionalTabAction()
    // From Minimal straight to the rendered pane alone
    object OnToRenderedClicked : AdditionalTabAction()
    object OnToggleSearchBarForEditorClicked : AdditionalTabAction()
    object OnNewNoteClicked: AdditionalTabAction()
}