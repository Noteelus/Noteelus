package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.importing.ImportRefused
import com.melanoxy.noteelus.data.importing.ImportVerbatim
import com.melanoxy.noteelus.data.importing.ImportedNote
import com.melanoxy.noteelus.data.importing.readImportedFile
import java.nio.charset.StandardCharsets

internal fun extractAttachmentTextFromBytes(bytes: ByteArray, fileName: String, ext: String): String? {
    if (ext in setOf("pdf", "docx", "odt", "rtf", "html", "htm", "xhtml")) {
        return when (val outcome = readImportedFile(bytes, fileName)) {
            is ImportedNote -> outcome.document.text { null }
            is ImportVerbatim -> outcome.text
            is ImportRefused -> null
        }
    }
    return runCatching { bytes.toString(StandardCharsets.UTF_8) }.getOrNull()
}
