package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.unit.Dp

data class AppConfiguration(
    val windowSizeClass: WindowSizeClass,
    val screenWidthInDp: Dp,
    val screenHeightInDp: Dp
)