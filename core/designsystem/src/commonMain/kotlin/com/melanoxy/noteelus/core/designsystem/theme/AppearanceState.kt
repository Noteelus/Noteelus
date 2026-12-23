package com.melanoxy.noteelus.core.designsystem.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// The theme in use, for what colours text outside composition: the editor's highlighting and the
// rendered pane's. The app publishes it once NoteeTheme has resolved Système, Clair or Sombre
class AppearanceState {
    private val colorsMutableStateFlow = MutableStateFlow(lightNoteeColors())
    val colorsStateFlow: StateFlow<NoteeColors> = colorsMutableStateFlow.asStateFlow()

    fun publish(colors: NoteeColors) {
        colorsMutableStateFlow.value = colors
    }
}
