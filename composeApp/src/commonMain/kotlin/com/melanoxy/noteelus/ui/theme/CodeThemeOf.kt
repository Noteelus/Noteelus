package com.melanoxy.noteelus.ui.theme

import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeThemeType

// The syntax colours that go with a theme
fun codeThemeOf(colors: NoteeColors): CodeTheme =
    if (colors.isDark) CodeThemeType.NoteeDark.theme else CodeThemeType.NoteeLight.theme
