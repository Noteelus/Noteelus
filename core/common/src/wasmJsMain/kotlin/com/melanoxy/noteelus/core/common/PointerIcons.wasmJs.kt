package com.melanoxy.noteelus.core.common

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.fromKeyword

@OptIn(ExperimentalComposeUiApi::class)
actual fun horizontalResizePointerIcon(): PointerIcon = PointerIcon.fromKeyword("col-resize")

@OptIn(ExperimentalComposeUiApi::class)
actual fun verticalResizePointerIcon(): PointerIcon = PointerIcon.fromKeyword("row-resize")
