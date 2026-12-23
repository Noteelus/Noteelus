package com.melanoxy.noteelus.data.importing

import kotlin.coroutines.cancellation.CancellationException

internal const val MAX_PDF_PAGES = 5000

internal enum class PdfRefusal { NotPdf, Encrypted, Unreadable, TooBig }

internal sealed interface PdfOpening {
    class Opened(val document: PdfSource) : PdfOpening
    class Refused(val why: PdfRefusal) : PdfOpening
}

internal fun openPdf(bytes: ByteArray, room: Long): PdfOpening = try {
    val structure = parsePdfStructure(bytes, room)
    val refusal = structure.refusal
    if (refusal != null) {
        PdfOpening.Refused(refusal)
    } else {
        PdfOpening.Opened(PdfSource(structure))
    }
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    PdfOpening.Refused(PdfRefusal.Unreadable)
}

internal class PdfSource(
    private val structure: PdfDocumentStructure,
) {
    val title: String? = structure.title
    val pageCount: Int = structure.pages.size
    val pagesBeyondLimit: Int = structure.pagesBeyondLimit

    fun readPage(index: Int): PdfPageContent = try {
        if (index !in 0 until pageCount) {
            emptyPdfPageContent(index, width = 0.0, height = 0.0)
        } else {
            interpretPdfPage(structure, index)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        val node = structure.pages.getOrNull(index)
        emptyPdfPageContent(index, width = node?.width ?: 0.0, height = node?.height ?: 0.0, contentUnreadable = 1)
    }
}

internal class PdfTextPiece(
    val text: String,
    val x: Double,
    val baseline: Double,
    val endX: Double,
    val fontSize: Double,
    val bold: Boolean,
    val italic: Boolean,
    val monospace: Boolean,
    val fontId: Int,
    val invisible: Boolean,
)

internal class PdfImagePiece(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val jpeg: ByteArray?,
    val pixelsWide: Int,
    val pixelsHigh: Int,
)

internal class PdfLinkArea(
    val left: Double,
    val bottom: Double,
    val right: Double,
    val top: Double,
    val uri: String,
)

internal class PdfPageContent(
    val index: Int,
    val width: Double,
    val height: Double,
    val pieces: List<PdfTextPiece>,
    val images: List<PdfImagePiece>,
    val links: List<PdfLinkArea>,
    val textNotRead: Int,
    val rotatedNotRead: Int,
    val imagesNotKept: Int,
    val formFields: Int,
    val annotations: Int,
    val linksNotKept: Int,
    val contentUnreadable: Int,
    val cutShort: Boolean,
)

internal fun emptyPdfPageContent(
    index: Int,
    width: Double,
    height: Double,
    contentUnreadable: Int = 0,
): PdfPageContent = PdfPageContent(
    index = index,
    width = width,
    height = height,
    pieces = emptyList(),
    images = emptyList(),
    links = emptyList(),
    textNotRead = 0,
    rotatedNotRead = 0,
    imagesNotKept = 0,
    formFields = 0,
    annotations = 0,
    linksNotKept = 0,
    contentUnreadable = contentUnreadable,
    cutShort = false,
)
