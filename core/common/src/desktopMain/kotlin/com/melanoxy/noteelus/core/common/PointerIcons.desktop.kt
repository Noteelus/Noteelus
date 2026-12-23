package com.melanoxy.noteelus.utils

import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.Cursor

actual fun horizontalResizePointerIcon(): PointerIcon =
    PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))

actual fun verticalResizePointerIcon(): PointerIcon =
    PointerIcon(Cursor(Cursor.N_RESIZE_CURSOR))
