package com.melanoxy.noteelus.ui.theme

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

// The syntax colours that go with a theme
fun codeThemeOf(colors: NoteeColors): com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme =
    if (colors.isDark) com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType.NoteeDark.theme
    else com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType.NoteeLight.theme
