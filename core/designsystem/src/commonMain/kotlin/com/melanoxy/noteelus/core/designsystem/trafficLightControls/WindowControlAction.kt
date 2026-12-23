package com.melanoxy.noteelus.ui.components.items.trafficLightControls

sealed class WindowControlAction {
    object OnFoldEditorClick : WindowControlAction()
    object OnFoldCompositionScreenClick : WindowControlAction()
    object OnToggleCompositionScreenExpansionClick : WindowControlAction()
}