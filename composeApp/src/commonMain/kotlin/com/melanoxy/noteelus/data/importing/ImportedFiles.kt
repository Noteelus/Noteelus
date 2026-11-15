package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.data.services.ZipProblem
import com.melanoxy.noteelus.data.services.ZipProblemKind
import com.melanoxy.noteelus.data.services.memoryForAnImport
import com.melanoxy.noteelus.notee.noteeVersionOf
import kotlin.coroutines.cancellation.CancellationException

private val OLD_WORD_MAGIC = byteArrayOf(
    0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
    0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(),
)

private val HTML_EXTENSIONS = setOf("html", "htm", "xhtml")
private val MARKDOWN_EXTENSIONS = setOf("md", "markdown")

// Reads untrusted file bytes into an ImportedNote, ImportVerbatim, or ImportRefused without touching disk.
fun readImportedFile(
    bytes: ByteArray,
    fileName: String,
    room: Long = memoryForAnImport(),
): ImportOutcome = try {
    readImportedFileImpl(bytes, fileName, room)
} catch (e: CancellationException) {
    throw e
} catch (_: ImportTooBigException) {
    ImportRefused(ImportRefusal.TooBig)
} catch (_: Throwable) {
    ImportRefused(ImportRefusal.Unreadable)
}

private fun readImportedFileImpl(
    bytes: ByteArray,
    fileName: String,
    room: Long,
): ImportOutcome {
    if (bytes.isEmpty()) return ImportRefused(ImportRefusal.Empty)
    if (room <= 0L || bytes.size.toLong() > room / 3L) return ImportRefused(ImportRefusal.TooBig)

    sniffBinaryFormat(bytes)?.let { return it }

    val decodedRaw = decodeImportedText(bytes) ?: return ImportRefused(ImportRefusal.Unreadable)
    val verbatimText = decodedRaw.removePrefix("\uFEFF")
    if (verbatimText.isBlank()) return ImportRefused(ImportRefusal.Empty)

    if (verbatimText.trimStart().startsWith("{\\rtf", ignoreCase = true)) {
        return ImportRefused(ImportRefusal.NotYet)
    }

    // Notee's own files always come back verbatim, whatever their file extension.
    if (noteeVersionOf(verbatimText) != null) {
        return ImportVerbatim(verbatimText)
    }

    val ext = fileName.substringAfterLast('.', "").lowercase()
    if (isHtmlContent(verbatimText) || (ext in HTML_EXTENSIONS && ext !in MARKDOWN_EXTENSIONS)) {
        val htmlText = decodeHtmlBytes(bytes) ?: return ImportRefused(ImportRefusal.Unreadable)
        return readHtmlDocument(htmlText)
    }

    if (ext in MARKDOWN_EXTENSIONS) {
        return ImportVerbatim(verbatimText)
    }

    return readPlainTextDocument(verbatimText)
}

private fun sniffBinaryFormat(bytes: ByteArray): ImportOutcome? {
    if (startsWithPdfSignature(bytes)) return ImportRefused(ImportRefusal.Pdf)
    if (bytes.size >= OLD_WORD_MAGIC.size && OLD_WORD_MAGIC.indices.all { bytes[it] == OLD_WORD_MAGIC[it] }) {
        return ImportRefused(ImportRefusal.OldWord)
    }
    if (isZipHeader(bytes)) {
        return classifyZipFormat(bytes)
    }
    if (sniffPictureExtension(bytes) != null) {
        return ImportRefused(ImportRefusal.Unreadable)
    }
    if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
        return ImportRefused(ImportRefusal.Unreadable)
    }
    return null
}

private fun startsWithPdfSignature(bytes: ByteArray): Boolean {
    var i = 0
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        i = 3
    }
    val limit = minOf(bytes.size - 5, 32)
    while (i <= limit) {
        if (bytes[i] == '%'.code.toByte() &&
            bytes[i + 1] == 'P'.code.toByte() &&
            bytes[i + 2] == 'D'.code.toByte() &&
            bytes[i + 3] == 'F'.code.toByte() &&
            bytes[i + 4] == '-'.code.toByte()
        ) {
            return true
        }
        val u = bytes[i].toInt() and 0xFF
        if (u != ' '.code && u != '\t'.code && u != '\r'.code && u != '\n'.code) return false
        i++
    }
    return false
}

private fun isZipHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 4 || bytes[0] != 0x50.toByte() || bytes[1] != 0x4B.toByte()) return false
    val b2 = bytes[2].toInt() and 0xFF
    val b3 = bytes[3].toInt() and 0xFF
    return (b2 == 0x03 && b3 == 0x04) || (b2 == 0x05 && b3 == 0x06)
}

private fun classifyZipFormat(bytes: ByteArray): ImportOutcome {
    val archive = try {
        ZipArchive.of(bytes)
    } catch (e: ZipProblem) {
        return when (e.kind) {
            ZipProblemKind.TooBig -> ImportRefused(ImportRefusal.TooBig)
            ZipProblemKind.Unreadable, ZipProblemKind.Unsafe -> ImportRefused(ImportRefusal.Unreadable)
        }
    }
    val paths = archive.entries.mapTo(HashSet()) { it.path.lowercase() }
    val isDocx = "word/document.xml" in paths
    val isOdt = "content.xml" in paths && ("mimetype" in paths || "meta-inf/manifest.xml" in paths)
    return if (isDocx || isOdt) ImportRefused(ImportRefusal.NotYet) else ImportRefused(ImportRefusal.Unreadable)
}
