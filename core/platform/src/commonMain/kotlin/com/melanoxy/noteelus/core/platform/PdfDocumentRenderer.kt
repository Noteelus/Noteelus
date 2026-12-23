package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.ImageBitmap

data class PdfPageImage(
    val picture: ImageBitmap,
    val width: Int,
    val height: Int,
)

data class PdfDocumentInfo(
    val pageCount: Int,
    val firstPageAspectRatio: Float?,
)

interface PdfDocumentRenderer {
    val isSupported: Boolean
    val supportsBytes: Boolean get() = false

    suspend fun infoOf(path: String): PdfDocumentInfo?
    suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage?

    suspend fun infoOfBytes(bytes: ByteArray): PdfDocumentInfo? = null
    suspend fun renderPageBytes(bytes: ByteArray, pageIndex: Int, maxWidthPx: Int): PdfPageImage? = null
}

object UnsupportedPdfDocumentRenderer : PdfDocumentRenderer {
    override val isSupported: Boolean = false
    override suspend fun infoOf(path: String): PdfDocumentInfo? = null
    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? = null
}
