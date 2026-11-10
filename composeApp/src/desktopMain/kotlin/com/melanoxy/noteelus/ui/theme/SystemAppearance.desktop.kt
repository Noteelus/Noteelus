package com.melanoxy.noteelus.ui.theme

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode

// The Mac's title bar is handled with its window, in main.kt
@Composable
actual fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean) = Unit
