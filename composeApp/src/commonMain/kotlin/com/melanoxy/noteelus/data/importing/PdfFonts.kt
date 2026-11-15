package com.melanoxy.noteelus.data.importing

internal class PdfDecodedRun(
    val text: String?,
    val advanceEm: Double,
    val readableCodes: Int,
    val totalCodes: Int,
    val singleByteSpaceCount: Int = 0,
)

internal class PdfFont(
    val id: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val monospace: Boolean = false,
    private val isComposite: Boolean = false,
    private val encodingCMap: PdfCMap? = null,
    private val toUnicode: PdfCMap? = null,
    private val simpleCharMap: Array<String?>? = null,
    private val simpleFirstChar: Int = 0,
    private val simpleLastChar: Int = -1,
    private val simpleWidths: DoubleArray? = null,
    private val simpleMatrixScale: Double = 0.001,
    private val simpleMissingWidth: Double = 0.0,
    private val simpleFallbackDefaultWidth: Double = 0.0,
    private val cidWidths: Map<Int, Double> = emptyMap(),
    private val cidDefaultWidth: Double = 1000.0,
    private val fallbackIdentity2Byte: Boolean = false,
) {
    fun decodeString(bytes: ByteArray): PdfDecodedRun {
        if (bytes.isEmpty()) return PdfDecodedRun("", 0.0, 0, 0, 0)
        val sb = StringBuilder(bytes.size)
        var pos = 0
        var totalCodes = 0
        var readableCodes = 0
        var spaceCodes = 0
        var advanceEm = 0.0

        while (pos < bytes.size) {
            val codeLen = nextCodeLength(bytes, pos)
            val code = bytesToIntCode(bytes, pos, codeLen)
            pos += codeLen
            totalCodes++

            if (codeLen == 1 && code == 0x20) {
                spaceCodes++
            }

            advanceEm += widthEmOf(codeLen, code)

            val rawUnicode = lookupUnicode(codeLen, code)
            if (isReadableMapping(rawUnicode)) {
                readableCodes++
                sb.append(rawUnicode)
            }
        }

        val text = if (totalCodes > 0 && readableCodes * 2 >= totalCodes) {
            decomposeLigatures(sb.toString())
        } else {
            null
        }
        return PdfDecodedRun(
            text = text,
            advanceEm = advanceEm,
            readableCodes = readableCodes,
            totalCodes = totalCodes,
            singleByteSpaceCount = spaceCodes,
        )
    }

    private fun nextCodeLength(bytes: ByteArray, offset: Int): Int {
        if (!isComposite) return 1
        if (encodingCMap != null) return encodingCMap.nextCodeLength(bytes, offset, 2)
        if (fallbackIdentity2Byte) return minOf(2, bytes.size - offset)
        if (toUnicode != null) return toUnicode.nextCodeLength(bytes, offset, 2)
        return 1
    }

    private fun lookupUnicode(codeLen: Int, code: Int): String? {
        if (toUnicode != null) {
            return toUnicode.unicodeOf(codeLen, code)
        }
        if (!isComposite && simpleCharMap != null && code in 0..255) {
            return simpleCharMap[code]
        }
        return null
    }

    private fun widthEmOf(codeLen: Int, code: Int): Double {
        if (!isComposite) {
            val widths = simpleWidths
            if (widths != null) {
                val rawWidth = if (code in simpleFirstChar..simpleLastChar) {
                    val idx = code - simpleFirstChar
                    if (idx in widths.indices) widths[idx] else simpleMissingWidth
                } else {
                    simpleMissingWidth
                }
                return rawWidth * simpleMatrixScale
            }
            return if (simpleMissingWidth > 0.0) {
                simpleMissingWidth * simpleMatrixScale
            } else {
                simpleFallbackDefaultWidth
            }
        }
        val cid = encodingCMap?.cidOf(codeLen, code) ?: code
        val w = cidWidths[cid] ?: cidDefaultWidth
        return w / 1000.0
    }
}

private fun isReadableMapping(mapped: String?): Boolean {
    if (mapped == null || mapped.isEmpty()) return false
    if (mapped.length == 1 && (mapped[0] == '\uFFFD' || mapped[0] == '\uFFFF')) return false
    return true
}

internal fun buildPdfFont(
    fontId: Int,
    fontDict: PdfObj.Dict,
    resolveObj: (PdfObj?) -> PdfObj? = { it },
    decodeStream: (PdfObj.Stream) -> ByteArray? = { null },
): PdfFont {
    val subtype = (resolveObj(fontDict.entries["Subtype"]) as? PdfObj.Name)?.value ?: ""
    val toUniStream = resolveObj(fontDict.entries["ToUnicode"]) as? PdfObj.Stream
    val toUnicode = toUniStream?.let { stm ->
        decodeStream(stm)?.let { parsePdfCMap(it) }?.takeIf { it.hasUnicodeMappings }
    }

    if (subtype == "Type0") {
        val encObj = resolveObj(fontDict.entries["Encoding"])
        var encodingCMap: PdfCMap? = null
        var isIdentity2Byte = false
        when (encObj) {
            is PdfObj.Name -> {
                if (encObj.value == "Identity-H" || encObj.value == "Identity-V") {
                    isIdentity2Byte = true
                }
            }
            is PdfObj.Stream -> {
                encodingCMap = decodeStream(encObj)?.let { parsePdfCMap(it) }
            }
            else -> Unit
        }

        val descendants = resolveObj(fontDict.entries["DescendantFonts"]) as? PdfObj.Array
        val cidDict = descendants?.items?.firstOrNull()?.let { resolveObj(it) as? PdfObj.Dict }
        val dw = pdfNumberValue(resolveObj(cidDict?.entries?.get("DW"))) ?: 1000.0
        val cidWidths = parseCidWidths(resolveObj(cidDict?.entries?.get("W")), resolveObj)

        val descriptor = resolveObj(cidDict?.entries?.get("FontDescriptor") ?: fontDict.entries["FontDescriptor"]) as? PdfObj.Dict
        val baseFont = (resolveObj(fontDict.entries["BaseFont"]) as? PdfObj.Name)?.value
            ?: (resolveObj(cidDict?.entries?.get("BaseFont")) as? PdfObj.Name)?.value
            ?: (resolveObj(descriptor?.entries?.get("FontName")) as? PdfObj.Name)?.value
            ?: ""
        val style = detectFontStyle(baseFont, descriptor, resolveObj)

        return PdfFont(
            id = fontId,
            bold = style.bold,
            italic = style.italic,
            monospace = style.monospace,
            isComposite = true,
            encodingCMap = encodingCMap,
            toUnicode = toUnicode,
            cidWidths = cidWidths,
            cidDefaultWidth = dw,
            fallbackIdentity2Byte = isIdentity2Byte,
        )
    }

    val descriptor = resolveObj(fontDict.entries["FontDescriptor"]) as? PdfObj.Dict
    val baseFont = (resolveObj(fontDict.entries["BaseFont"]) as? PdfObj.Name)?.value
        ?: (resolveObj(descriptor?.entries?.get("FontName")) as? PdfObj.Name)?.value
        ?: ""
    val flags = (resolveObj(descriptor?.entries?.get("Flags")) as? PdfObj.IntNum)?.value?.toInt() ?: 0
    val symbolic = (flags and 0x04) != 0
    val style = detectFontStyle(baseFont, descriptor, resolveObj)

    val charMap = if (toUnicode == null) {
        buildSimpleCharMap(subtype, symbolic, resolveObj(fontDict.entries["Encoding"]), resolveObj)
    } else {
        null
    }

    val firstChar = (resolveObj(fontDict.entries["FirstChar"]) as? PdfObj.IntNum)?.value?.toInt() ?: 0
    val lastChar = (resolveObj(fontDict.entries["LastChar"]) as? PdfObj.IntNum)?.value?.toInt() ?: -1
    val widthsArr = resolveObj(fontDict.entries["Widths"]) as? PdfObj.Array
    val widths = widthsArr?.let { arr ->
        DoubleArray(arr.items.size) { idx ->
            pdfNumberValue(resolveObj(arr.items[idx])) ?: 0.0
        }
    }
    val missingWidth = pdfNumberValue(resolveObj(descriptor?.entries?.get("MissingWidth"))) ?: 0.0

    val matrixScale = if (subtype == "Type3") {
        val matArr = resolveObj(fontDict.entries["FontMatrix"]) as? PdfObj.Array
        matArr?.items?.firstOrNull()?.let { pdfNumberValue(resolveObj(it)) }?.takeIf { it > 0.0 } ?: 0.001
    } else {
        0.001
    }

    val fallbackWidth = if (widths == null && missingWidth == 0.0) {
        if (style.monospace) 0.6 else 0.5
    } else {
        0.0
    }

    return PdfFont(
        id = fontId,
        bold = style.bold,
        italic = style.italic,
        monospace = style.monospace,
        isComposite = false,
        toUnicode = toUnicode,
        simpleCharMap = charMap,
        simpleFirstChar = firstChar,
        simpleLastChar = lastChar,
        simpleWidths = widths,
        simpleMatrixScale = matrixScale,
        simpleMissingWidth = missingWidth,
        simpleFallbackDefaultWidth = fallbackWidth,
    )
}

private class FontStyleFlags(
    val bold: Boolean,
    val italic: Boolean,
    val monospace: Boolean,
)

private fun detectFontStyle(
    rawBaseFont: String,
    descriptor: PdfObj.Dict?,
    resolveObj: (PdfObj?) -> PdfObj?,
): FontStyleFlags {
    val cleanName = stripSubsetPrefix(rawBaseFont).lowercase()
    val flags = (resolveObj(descriptor?.entries?.get("Flags")) as? PdfObj.IntNum)?.value?.toInt() ?: 0

    val bold = (flags and 0x40000) != 0 ||
        cleanName.contains("bold") ||
        cleanName.contains("black") ||
        cleanName.contains("heavy") ||
        cleanName.contains("semibold") ||
        cleanName.contains("demi")

    val italic = (flags and 0x40) != 0 ||
        cleanName.contains("italic") ||
        cleanName.contains("oblique")

    val monospace = (flags and 0x01) != 0 ||
        cleanName.contains("courier") ||
        cleanName.contains("mono") ||
        cleanName.contains("consolas") ||
        cleanName.contains("menlo") ||
        cleanName.contains("monaco") ||
        cleanName.contains("inconsolata")

    return FontStyleFlags(bold = bold, italic = italic, monospace = monospace)
}

private fun stripSubsetPrefix(name: String): String {
    if (name.length > 7 && name[6] == '+') {
        var allUpper = true
        for (i in 0..5) {
            if (name[i] !in 'A'..'Z') {
                allUpper = false
                break
            }
        }
        if (allUpper) return name.substring(7)
    }
    return name
}

private fun buildSimpleCharMap(
    subtype: String,
    symbolic: Boolean,
    encObj: PdfObj?,
    resolveObj: (PdfObj?) -> PdfObj?,
): Array<String?> {
    fun baseFromName(name: String): Array<String?>? = when (name) {
        "WinAnsiEncoding" -> Array(256) { i -> WIN_ANSI_TABLE[i]?.toString() }
        "MacRomanEncoding" -> Array(256) { i -> MAC_ROMAN_TABLE[i]?.toString() }
        "StandardEncoding" -> Array(256) { i -> STANDARD_ENCODING_TABLE[i]?.toString() }
        "PDFDocEncoding" -> Array(256) { i -> PDF_DOC_ENCODING_TABLE[i]?.toString() }
        else -> null
    }

    return when (encObj) {
        is PdfObj.Name -> baseFromName(encObj.value) ?: arrayOfNulls(256)
        is PdfObj.Dict -> {
            val baseName = (resolveObj(encObj.entries["BaseEncoding"]) as? PdfObj.Name)?.value
            val table = when {
                baseName != null -> baseFromName(baseName) ?: arrayOfNulls(256)
                symbolic -> arrayOfNulls(256)
                else -> Array(256) { i -> STANDARD_ENCODING_TABLE[i]?.toString() }
            }
            val diffs = resolveObj(encObj.entries["Differences"]) as? PdfObj.Array
            if (diffs != null) {
                var code = 0
                for (item in diffs.items) {
                    when (val r = resolveObj(item)) {
                        is PdfObj.IntNum -> code = r.value.toInt()
                        is PdfObj.Name -> {
                            if (code in 0..255) {
                                table[code] = glyphNameToUnicode(r.value)
                            }
                            code++
                        }
                        else -> Unit
                    }
                }
            }
            table
        }
        null -> when {
            symbolic -> arrayOfNulls(256)
            subtype == "TrueType" -> Array(256) { i -> WIN_ANSI_TABLE[i]?.toString() }
            else -> Array(256) { i -> STANDARD_ENCODING_TABLE[i]?.toString() }
        }
        else -> arrayOfNulls(256)
    }
}

private fun parseCidWidths(
    wObj: PdfObj?,
    resolveObj: (PdfObj?) -> PdfObj?,
): Map<Int, Double> {
    val arr = wObj as? PdfObj.Array ?: return emptyMap()
    val map = HashMap<Int, Double>()
    var i = 0
    while (i + 1 < arr.items.size) {
        val cFirst = (resolveObj(arr.items[i]) as? PdfObj.IntNum)?.value?.toInt()
        if (cFirst == null) {
            i++
            continue
        }
        val second = resolveObj(arr.items[i + 1])
        if (second is PdfObj.Array) {
            for (k in second.items.indices) {
                val w = pdfNumberValue(resolveObj(second.items[k])) ?: continue
                map[cFirst + k] = w
            }
            i += 2
        } else if (second is PdfObj.IntNum && i + 2 < arr.items.size) {
            val cLast = second.value.toInt()
            val w = pdfNumberValue(resolveObj(arr.items[i + 2]))
            if (w != null && cLast >= cFirst && cLast - cFirst < 65_536) {
                for (cid in cFirst..cLast) {
                    map[cid] = w
                }
            }
            i += 3
        } else {
            i += 2
        }
    }
    return map
}

internal fun pdfNumberValue(obj: PdfObj?): Double? = when (obj) {
    is PdfObj.IntNum -> obj.value.toDouble()
    is PdfObj.RealNum -> if (obj.value.isFinite()) obj.value else null
    else -> null
}
