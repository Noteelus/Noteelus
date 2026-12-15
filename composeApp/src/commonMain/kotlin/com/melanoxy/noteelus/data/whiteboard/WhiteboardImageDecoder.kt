package com.melanoxy.noteelus.data.whiteboard

import androidx.compose.ui.graphics.ImageBitmap

internal expect fun decodeWhiteboardImageBitmap(bytes: ByteArray): ImageBitmap?
