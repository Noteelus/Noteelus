package com.melanoxy.noteelus.feature.shell.noteeTab

sealed class AdditionalTabAction {
    object OnPreviousNoteClicked : AdditionalTabAction()
    object OnNextNoteClicked : AdditionalTabAction()
    object OnToggleMaximiseMinimiseEditorClicked : AdditionalTabAction()
    object OnToggleSearchBarForEditorClicked : AdditionalTabAction()
    object OnNewNoteClicked: AdditionalTabAction()
}