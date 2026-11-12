package com.melanoxy.noteelus.ui.components.fileDrop

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile

// A phone takes no drag of files from another app yet
actual fun Modifier.filesDropTarget(
    canDrop: () -> Boolean,
    onMove: (Offset) -> Unit,
    onExit: () -> Unit,
    onDrop: (files: List<PlatformFile>, at: Offset) -> Unit,
): Modifier = this
