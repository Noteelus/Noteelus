package com.melanoxy.noteelus.core.filekit

import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.core.filekit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.core.filekit.core.PlatformDirectory

data class AppConfiguration(
    val screenWidthInDp: Dp,
    val screenHeightInDp: Dp,
    val platformSettings: FileKitPlatformSettings? = null,
)
