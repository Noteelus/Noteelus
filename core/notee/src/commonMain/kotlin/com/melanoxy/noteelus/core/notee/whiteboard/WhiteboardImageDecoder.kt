package com.melanoxy.noteelus.core.notee.whiteboard

import androidx.compose.ui.graphics.ImageBitmap

expect fun decodeWhiteboardImageBitmap(bytes: ByteArray): ImageBitmap?
