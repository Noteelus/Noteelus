package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.database.model.ThemeMode

// The Mac's title bar is handled with its window, in main.kt
@Composable
actual fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean) = Unit
