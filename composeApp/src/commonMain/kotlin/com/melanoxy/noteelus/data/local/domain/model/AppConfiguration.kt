package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory

data class AppConfiguration(
    val screenWidthInDp: Dp,
    val screenHeightInDp: Dp,
    val platformSettings: FileKitPlatformSettings? = null,
)
