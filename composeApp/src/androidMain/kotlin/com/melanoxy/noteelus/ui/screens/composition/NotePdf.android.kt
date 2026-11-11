package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.layer.GraphicsLayer

// Android keeps the PDF of pictures. Its layer holds a RenderNode, which a PDF page's canvas cannot
// draw: it would run the note's drawing again, and drawContent throws outside the frame that drew it
internal actual val DRAWS_PDF = false

internal actual suspend fun drawnPdfOf(content: GraphicsLayer, raster: NoteRaster, pageEnds: List<Int>): ByteArray? = null
