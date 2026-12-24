package com.melanoxy.noteelus.ui.screens.editor

sealed class EditorEvent {
    object OpenPickerFiles : EditorEvent()
    object OpenPickerMediaToEdit : EditorEvent()
    //data class SaveFile(val pathToSave: String) : EditorEvent()
}