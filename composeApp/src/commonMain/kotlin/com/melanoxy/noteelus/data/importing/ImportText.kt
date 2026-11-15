package com.melanoxy.noteelus.data.importing

// Maps Windows-1252 bytes 0x80..0x9F to Unicode; '\u0000' marks the five undefined slots.
private val WINDOWS_1252_HIGH = charArrayOf(
    '\u20AC', '\u0000', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020', '\u2021',
    '\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\u0000', '\u017D', '\u0000',
    '\u0000', '\u2018', '\u2019', '\u201C', '\u201D', '\u2022', '\u2013', '\u2014',
    '\u02DC', '\u2122', '\u0161', '\u203A', '\u0153', '\u0000', '\u017E', '\u0178',
)

// Decodes untrusted text bytes using BOM, strict UTF-8, or Windows-1252, returning null if bytes look binary.
internal fun decodeImportedText(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return ""

    // Reject UTF-32 BOMs rather than misreading them as UTF-16 + NULs.
    if (bytes.size >= 4 &&
        ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() && bytes[2] == 0x00.toByte() && bytes[3] == 0x00.toByte()) ||
            (bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() && bytes[2] == 0xFE.toByte() && bytes[3] == 0xFF.toByte()))
    ) {
        return null
    }

    val raw = when {
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
            decodeStrictUtf8OrNull(bytes, start = 3)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
            decodeUtf16OrNull(bytes, start = 2, bigEndian = true)
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
            decodeUtf16OrNull(bytes, start = 2, bigEndian = false)
        else -> decodeStrictUtf8OrNull(bytes, start = 0) ?: decodeWindows1252OrNull(bytes, start = 0)
    } ?: return null

    return normalizeLineEndings(raw.removePrefix("\uFEFF"))
}

internal fun decodeStrictUtf8OrNull(bytes: ByteArray, start: Int = 0): String? {
    val decoded = try {
        bytes.decodeToString(startIndex = start, endIndex = bytes.size, throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        return null
    }
    return if (hasBinaryControlChar(decoded)) null else decoded
}

// Decodes a single Windows-1252 byte, falling back to Latin-1 for undefined 0x80..0x9F slots.
internal fun windows1252ByteToChar(unsignedByte: Int): Char {
    val u = unsignedByte and 0xFF
    return when {
        u < 0x80 -> u.toChar()
        u <= 0x9F -> WINDOWS_1252_HIGH[u - 0x80].let { if (it == '\u0000') u.toChar() else it }
        else -> u.toChar()
    }
}

internal fun decodeWindows1252OrNull(bytes: ByteArray, start: Int = 0): String? {
    val sb = StringBuilder(bytes.size - start)
    for (i in start until bytes.size) {
        val u = bytes[i].toInt() and 0xFF
        val ch = when {
            u < 0x80 -> u.toChar()
            u <= 0x9F -> {
                val mapped = WINDOWS_1252_HIGH[u - 0x80]
                if (mapped == '\u0000') return null
                mapped
            }
            else -> u.toChar()
        }
        if (isDisallowedControlChar(ch)) return null
        sb.append(ch)
    }
    return sb.toString()
}

internal fun decodeLatin1OrNull(bytes: ByteArray, start: Int = 0): String? {
    val sb = StringBuilder(bytes.size - start)
    for (i in start until bytes.size) {
        val ch = (bytes[i].toInt() and 0xFF).toChar()
        if (isDisallowedControlChar(ch)) return null
        sb.append(ch)
    }
    return sb.toString()
}

private fun decodeUtf16OrNull(bytes: ByteArray, start: Int, bigEndian: Boolean): String? {
    val len = bytes.size - start
    if (len % 2 != 0) return null
    val sb = StringBuilder(len / 2)
    var i = start
    var pendingHigh = -1
    while (i < bytes.size) {
        val b0 = bytes[i].toInt() and 0xFF
        val b1 = bytes[i + 1].toInt() and 0xFF
        val unit = if (bigEndian) (b0 shl 8) or b1 else (b1 shl 8) or b0
        val ch = unit.toChar()
        when {
            ch.isHighSurrogate() -> {
                if (pendingHigh >= 0) return null
                pendingHigh = unit
            }
            ch.isLowSurrogate() -> {
                if (pendingHigh < 0) return null
                sb.append(pendingHigh.toChar())
                sb.append(ch)
                pendingHigh = -1
            }
            else -> {
                if (pendingHigh >= 0) return null
                if (isDisallowedControlChar(ch)) return null
                sb.append(ch)
            }
        }
        i += 2
    }
    return if (pendingHigh >= 0) null else sb.toString()
}

private fun hasBinaryControlChar(text: String): Boolean {
    for (ch in text) {
        if (isDisallowedControlChar(ch)) return true
    }
    return false
}

private fun isDisallowedControlChar(ch: Char): Boolean {
    val c = ch.code
    if (c == 0x09 || c == 0x0A || c == 0x0D || c == 0x0C) return false
    return c < 0x20 || c == 0x7F
}

internal fun normalizeLineEndings(text: String): String =
    text.replace("\r\n", "\n").replace('\r', '\n').replace('\u000C', '\n')

// Builds an ImportedDocument from plain decoded text while preserving paragraph breaks and line breaks.
internal fun readPlainTextDocument(text: String): ImportOutcome {
    if (text.isBlank()) return ImportRefused(ImportRefusal.Empty)
    val lines = text.split('\n')
    val blocks = mutableListOf<ImportBlock>()
    val current = mutableListOf<InlinePiece>()

    fun flush() {
        if (current.isEmpty()) return
        blocks += ImportBlock.Paragraph(current.toList())
        current.clear()
    }

    for (line in lines) {
        if (line.isBlank()) {
            flush()
        } else {
            if (current.isNotEmpty()) current += InlinePiece.Break
            current += InlinePiece.Text(line, TextStyle())
        }
    }
    flush()
    if (blocks.isEmpty()) return ImportRefused(ImportRefusal.Empty)
    return ImportedNote(
        ImportedDocument(
            title = null,
            pictures = emptyList(),
            readerLosses = emptyMap(),
            blocks = blocks,
        )
    )
}
