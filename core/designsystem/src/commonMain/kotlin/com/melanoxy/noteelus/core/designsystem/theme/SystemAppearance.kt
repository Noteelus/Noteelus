package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.database.model.ThemeMode

// The system's part of the theme: the phone's bars, iOS's light or dark style. themeMode as set in
// Réglages, isDark as resolved, Système included
@Composable
expect fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean)
