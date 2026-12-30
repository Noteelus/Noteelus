package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipProblem
import com.melanoxy.noteelus.core.platform.ZipProblemKind
import com.melanoxy.noteelus.core.platform.memoryForAnImport
import com.melanoxy.noteelus.core.notee.noteeVersionOf
import kotlin.coroutines.cancellation.CancellationException

private val OLD_WORD_MAGIC = byteArrayOf(
    0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
    0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(),
)

private val HTML_EXTENSIONS = setOf("html", "htm", "xhtml")
private val MARKDOWN_EXTENSIONS = setOf("md", "markdown")
private val PLAIN_EMPTY_VERBATIM_EXTENSIONS = setOf("md", "markdown", "txt")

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
} catch (e: ZipProblem) {
    if (e.kind == ZipProblemKind.TooBig) ImportRefused(ImportRefusal.TooBig)
    else ImportRefused(ImportRefusal.Unreadable)
} catch (t: Throwable) {
    AppDiagnostics.recordError(
        tag = "import",
        event = "read_unexpected",
        throwable = t,
        reportToTelemetry = true,
    )
    ImportRefused(ImportRefusal.Unreadable)
}

private fun readImportedFileImpl(
    bytes: ByteArray,
    fileName: String,
    room: Long,
): ImportOutcome {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    if (bytes.isEmpty()) {
        return if (ext in PLAIN_EMPTY_VERBATIM_EXTENSIONS) ImportVerbatim("") else ImportRefused(ImportRefusal.Empty)
    }
    if (room <= 0L || bytes.size.toLong() > room / 3L) return ImportRefused(ImportRefusal.TooBig)

    sniffBinaryFormat(bytes, room)?.let { return it }

    val decodedRaw = decodeImportedText(bytes) ?: return ImportRefused(ImportRefusal.Unreadable)
    val verbatimText = decodedRaw.removePrefix("\uFEFF")

    if (verbatimText.trimStart().startsWith("{\\rtf", ignoreCase = true)) {
        return readRtf(bytes, room)
    }

    if (verbatimText.isBlank()) {
        return if (ext in PLAIN_EMPTY_VERBATIM_EXTENSIONS) {
            ImportVerbatim(verbatimText)
        } else {
            ImportRefused(ImportRefusal.Empty)
        }
    }

    // Notee's own files always come back verbatim, whatever their file extension.
    if (noteeVersionOf(verbatimText) != null) {
        return ImportVerbatim(verbatimText)
    }

    if (ext == "json") {
        return readJsonDocument(verbatimText, room)
    }

    if (isHtmlContent(verbatimText) || (ext in HTML_EXTENSIONS && ext !in MARKDOWN_EXTENSIONS)) {
        val htmlText = decodeHtmlBytes(bytes) ?: return ImportRefused(ImportRefusal.Unreadable)
        return readHtmlDocument(htmlText)
    }

    if (ext in MARKDOWN_EXTENSIONS) {
        return ImportVerbatim(verbatimText)
    }

    return readPlainTextDocument(verbatimText)
}

private fun sniffBinaryFormat(bytes: ByteArray, room: Long): ImportOutcome? {
    if (startsWithPdfSignature(bytes)) return readPdf(bytes, room)
    if (bytes.size >= OLD_WORD_MAGIC.size && OLD_WORD_MAGIC.indices.all { bytes[it] == OLD_WORD_MAGIC[it] }) {
        return ImportRefused(ImportRefusal.OldWord)
    }
    if (isZipHeader(bytes)) {
        return classifyZipFormat(bytes, room)
    }
    if (sniffPictureExtension(bytes) != null) {
        return ImportRefused(ImportRefusal.Unreadable)
    }
    if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
        return ImportRefused(ImportRefusal.Unreadable)
    }
    if (startsWithRtfSignature(bytes)) {
        return readRtf(bytes, room)
    }
    return null
}

private fun startsWithRtfSignature(bytes: ByteArray): Boolean {
    var i = 0
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        i = 3
    }
    while (i < bytes.size) {
        val u = bytes[i].toInt() and 0xFF
        if (u != ' '.code && u != '\t'.code && u != '\r'.code && u != '\n'.code) break
        i++
    }
    if (i + 5 > bytes.size) return false
    if (bytes[i] != '{'.code.toByte() || bytes[i + 1] != '\\'.code.toByte()) return false
    val r = (bytes[i + 2].toInt() and 0xFF).toChar().lowercaseChar()
    val t = (bytes[i + 3].toInt() and 0xFF).toChar().lowercaseChar()
    val f = (bytes[i + 4].toInt() and 0xFF).toChar().lowercaseChar()
    return r == 'r' && t == 't' && f == 'f'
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

private fun classifyZipFormat(bytes: ByteArray, room: Long): ImportOutcome {
    val zipByteSize = bytes.size.toLong()
    val archive = try {
        ZipArchive.of(bytes)
    } catch (e: ZipProblem) {
        return when (e.kind) {
            ZipProblemKind.TooBig -> ImportRefused(ImportRefusal.TooBig)
            ZipProblemKind.Unreadable, ZipProblemKind.Unsafe -> ImportRefused(ImportRefusal.Unreadable)
        }
    }

    val byLowerPath = LinkedHashMap<String, ZipArchive.Entry>(archive.entries.size)
    for (entry in archive.entries) {
        if (!entry.isDirectory) {
            val key = entry.path.lowercase()
            if (key !in byLowerPath) byLowerPath[key] = entry
        }
    }

    val mimeEntry = byLowerPath["mimetype"]
    if (mimeEntry != null) {
        if (mimeEntry.size > OFFICE_XML_PART_MAX_BYTES || zipByteSize + 8L * mimeEntry.size > room / 2L) {
            return ImportRefused(ImportRefusal.TooBig)
        }
        val mime = try {
            if (mimeEntry.size > 4096L) "" else mimeEntry.bytes().decodeToString().trim().lowercase()
        } catch (e: ZipProblem) {
            return if (e.kind == ZipProblemKind.TooBig) ImportRefused(ImportRefusal.TooBig) else ImportRefused(ImportRefusal.Unreadable)
        }
        if (mime == "application/vnd.oasis.opendocument.text" ||
            mime == "application/vnd.oasis.opendocument.text-template"
        ) {
            return if ("content.xml" in byLowerPath) {
                readOdt(archive, room, zipByteSize)
            } else {
                ImportRefused(ImportRefusal.Unreadable)
            }
        }
        if (mime.startsWith("application/vnd.oasis.opendocument.")) {
            return ImportRefused(ImportRefusal.Unreadable)
        }
    }

    val ctEntry = byLowerPath["[content_types].xml"]
    if (ctEntry != null) {
        if (ctEntry.size > OFFICE_XML_PART_MAX_BYTES || zipByteSize + 8L * ctEntry.size > room / 2L) {
            return ImportRefused(ImportRefusal.TooBig)
        }
        val ctDoc = try {
            val ctXml = decodeXmlBytes(ctEntry.bytes())
            parseXml(ctXml, maxNodes = xmlNodeBudget(room))
        } catch (_: ImportTooBigException) {
            return ImportRefused(ImportRefusal.TooBig)
        } catch (e: ZipProblem) {
            return if (e.kind == ZipProblemKind.TooBig) ImportRefused(ImportRefusal.TooBig) else ImportRefused(ImportRefusal.Unreadable)
        } catch (_: Throwable) {
            return ImportRefused(ImportRefusal.Unreadable)
        }

        val contentTypes = buildList {
            for (el in ctDoc.root.elements()) {
                el.attr("ContentType")?.lowercase()?.let { add(it) }
            }
        }
        if (contentTypes.any { "spreadsheetml" in it || "presentationml" in it }) {
            return ImportRefused(ImportRefusal.Unreadable)
        }
        if (contentTypes.any {
                "wordprocessingml.document" in it ||
                    "wordprocessingml.template" in it ||
                    "macroenabled.main" in it
            }
        ) {
            return readDocx(archive, room, zipByteSize)
        }
    }

    return ImportRefused(ImportRefusal.Unreadable)
}
