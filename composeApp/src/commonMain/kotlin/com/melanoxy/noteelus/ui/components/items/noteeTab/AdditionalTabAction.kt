package com.melanoxy.noteelus.ui.components.items.noteeTab

sealed class AdditionalTabAction {
    object OnPreviousNoteClicked : AdditionalTabAction()
    object OnNextNoteClicked : AdditionalTabAction()
    object OnToggleMaximiseMinimiseEditorClicked : AdditionalTabAction()
    object OnToggleSearchBarForEditorClicked : AdditionalTabAction()
    object OnNewNoteClicked: AdditionalTabAction()
}