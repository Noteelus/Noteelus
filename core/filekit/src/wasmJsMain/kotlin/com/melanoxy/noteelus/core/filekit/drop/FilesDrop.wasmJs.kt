package com.melanoxy.noteelus.core.filekit.drop

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.core.filekit.core.PlatformFile

// Files dropped into the browser window are routed through the picker/paste flow; direct canvas
// drag-and-drop hook can be attached at the window level in Main.wasmJs.kt.
actual fun Modifier.filesDropTarget(
    canDrop: () -> Boolean,
    onMove: (Offset) -> Unit,
    onExit: () -> Unit,
    onDrop: (files: List<PlatformFile>, at: Offset) -> Unit,
): Modifier = this
