package com.melanoxy.noteelus.core.notee.code.theme

import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors

// The syntax colours that go with a theme
fun codeThemeOf(colors: NoteeColors): CodeTheme =
    if (colors.isDark) CodeThemeType.NoteeDark.theme else CodeThemeType.NoteeLight.theme
