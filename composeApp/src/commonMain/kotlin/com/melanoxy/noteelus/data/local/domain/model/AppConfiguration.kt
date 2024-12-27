package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory

data class AppConfiguration(
    val windowSizeClass: WindowSizeClass,
    val screenWidthInDp: Dp,
    val screenHeightInDp: Dp,
    val platformSettings: FileKitPlatformSettings? = null,
)

val WindowSizeClass.isExpanded: Boolean
    get() {
        return this.widthSizeClass == WindowWidthSizeClass.Expanded
    }