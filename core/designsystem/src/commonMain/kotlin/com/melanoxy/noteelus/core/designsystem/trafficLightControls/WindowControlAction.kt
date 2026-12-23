package com.melanoxy.noteelus.core.designsystem.trafficLightControls

sealed class WindowControlAction {
    object OnFoldEditorClick : WindowControlAction()
    object OnFoldCompositionScreenClick : WindowControlAction()
    object OnToggleCompositionScreenExpansionClick : WindowControlAction()
}