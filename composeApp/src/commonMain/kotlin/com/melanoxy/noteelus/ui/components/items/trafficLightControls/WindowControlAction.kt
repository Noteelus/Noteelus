package com.melanoxy.noteelus.ui.components.items.trafficLightControls

sealed class WindowControlAction {
    object OnFoldCompositionScreenClick : WindowControlAction()
    object OnToggleCompositionScreenExpansionClick : WindowControlAction()
    // From the pane alone straight to the editor alone, Minimal
    object OnToMinimalClick : WindowControlAction()
}