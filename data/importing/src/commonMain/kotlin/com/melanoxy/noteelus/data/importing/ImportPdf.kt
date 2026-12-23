package com.melanoxy.noteelus.data.importing

import kotlin.coroutines.cancellation.CancellationException

internal fun readPdf(bytes: ByteArray, room: Long): ImportOutcome {
    return try {
        when (val opening = openPdf(bytes, room)) {
            is PdfOpening.Refused -> when (opening.why) {
                PdfRefusal.NotPdf, PdfRefusal.Unreadable -> ImportRefused(ImportRefusal.Unreadable)
                PdfRefusal.TooBig -> ImportRefused(ImportRefusal.TooBig)
                PdfRefusal.Encrypted -> ImportRefused(ImportRefusal.Encrypted)
            }
            is PdfOpening.Opened -> {
                val source = opening.document
                val preparedPages = ArrayList<PdfPreparedPage>(source.pageCount)
                for (i in 0 until source.pageCount) {
                    preparedPages.add(preparePdfPage(source.readPage(i)))
                }
                val allLines = preparedPages.map { it.lines }
                val bodySize = dominantBodySize(allLines)
                val monoFraction = computeMonospaceCharFraction(allLines)
                val document = assemblePdfDocument(
                    pages = preparedPages,
                    bodySize = bodySize,
                    monospaceCharFraction = monoFraction,
                    pagesBeyondLimit = source.pagesBeyondLimit,
                    titleFromInfo = source.title,
                )
                if (document.blocks.isEmpty() && document.pictures.isEmpty()) {
                    ImportRefused(ImportRefusal.NothingReadable)
                } else {
                    ImportedNote(document)
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        ImportRefused(ImportRefusal.Unreadable)
    }
}
