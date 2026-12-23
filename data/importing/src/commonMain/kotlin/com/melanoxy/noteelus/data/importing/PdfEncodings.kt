package com.melanoxy.noteelus.data.importing

internal val WIN_ANSI_TABLE: Array<Char?> = buildWinAnsiTable()
internal val MAC_ROMAN_TABLE: Array<Char?> = buildMacRomanTable()
internal val STANDARD_ENCODING_TABLE: Array<Char?> = buildStandardEncodingTable()
internal val PDF_DOC_ENCODING_TABLE: Array<Char?> = buildPdfDocEncodingTable()

internal fun decodePdfTextString(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    // UTF-16BE with BOM (FE FF).
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        val sb = StringBuilder((bytes.size - 2) / 2)
        var i = 2
        while (i + 1 < bytes.size) {
            val unit = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
            i += 2
            if (unit != 0) sb.append(unit.toChar())
        }
        return sb.toString()
    }
    // PDF 2.0 UTF-8 BOM (EF BB BF).
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return try {
            bytes.copyOfRange(3, bytes.size).decodeToString(throwOnInvalidSequence = true)
        } catch (_: Exception) {
            decodeSingleByteString(bytes, 3, PDF_DOC_ENCODING_TABLE)
        }
    }
    return decodeSingleByteString(bytes, 0, PDF_DOC_ENCODING_TABLE)
}

private fun decodeSingleByteString(bytes: ByteArray, start: Int, table: Array<Char?>): String {
    val sb = StringBuilder(bytes.size - start)
    for (i in start until bytes.size) {
        val ch = table[bytes[i].toInt() and 0xFF]
        if (ch != null) sb.append(ch)
    }
    return sb.toString()
}

internal fun decomposeLigatures(text: String): String {
    var hasLigature = false
    for (ch in text) {
        if (ch in '\uFB00'..'\uFB06') {
            hasLigature = true
            break
        }
    }
    if (!hasLigature) return text
    val sb = StringBuilder(text.length + 4)
    for (ch in text) {
        when (ch) {
            '\uFB00' -> sb.append("ff")
            '\uFB01' -> sb.append("fi")
            '\uFB02' -> sb.append("fl")
            '\uFB03' -> sb.append("ffi")
            '\uFB04' -> sb.append("ffl")
            '\uFB05' -> sb.append("st")
            '\uFB06' -> sb.append("st")
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

internal fun glyphNameToUnicode(name: String): String? {
    if (name.isEmpty() || name == ".notdef" || isSyntheticGlyphName(name)) return null

    // Strip any stylistic dot suffix first if full name isn't matched directly.
    val direct = resolveSingleGlyphComponent(name)
    if (direct != null) return direct

    val dotIdx = name.indexOf('.')
    val stem = if (dotIdx > 0) name.substring(0, dotIdx) else name
    if (stem != name) {
        if (isSyntheticGlyphName(stem)) return null
        resolveSingleGlyphComponent(stem)?.let { return it }
    }

    if ('_' in stem) {
        val parts = stem.split('_')
        if (parts.isEmpty()) return null
        val sb = StringBuilder(parts.size)
        for (part in parts) {
            if (part.isEmpty() || isSyntheticGlyphName(part)) return null
            val sub = resolveSingleGlyphComponent(part) ?: return null
            sb.append(sub)
        }
        return if (sb.isNotEmpty()) sb.toString() else null
    }
    return null
}

private fun resolveSingleGlyphComponent(name: String): String? {
    AGL_MAP[name]?.let { return it }
    if (name.startsWith("uni") && name.length >= 7 && (name.length - 3) % 4 == 0) {
        val sb = StringBuilder((name.length - 3) / 4)
        var i = 3
        while (i < name.length) {
            val cp = parseUpperHex(name, i, 4) ?: return null
            if (cp in 0xD800..0xDFFF) return null
            sb.append(cp.toChar())
            i += 4
        }
        return sb.toString()
    }
    if (name.startsWith('u') && name.length in 5..7) {
        val cp = parseUpperHex(name, 1, name.length - 1) ?: return null
        if (cp !in 0..0x10FFFF || cp in 0xD800..0xDFFF) return null
        return codePointToUtf16(cp)
    }
    return null
}

private fun parseUpperHex(s: String, start: Int, count: Int): Int? {
    var acc = 0
    for (i in start until start + count) {
        val ch = s[i]
        val d = when (ch) {
            in '0'..'9' -> ch - '0'
            in 'A'..'F' -> ch - 'A' + 10
            else -> return null
        }
        acc = (acc shl 4) or d
    }
    return acc
}

internal fun codePointToUtf16(cp: Int): String =
    if (cp <= 0xFFFF) {
        cp.toChar().toString()
    } else {
        val u = cp - 0x10000
        val high = (0xD800 + (u ushr 10)).toChar()
        val low = (0xDC00 + (u and 0x3FF)).toChar()
        "$high$low"
    }

private fun isSyntheticGlyphName(name: String): Boolean {
    val digitsStart = when {
        name.startsWith("glyph") -> 5
        name.startsWith("cid") -> 3
        name.startsWith('g') || name.startsWith('G') -> 1
        else -> return false
    }
    if (digitsStart >= name.length) return false
    for (i in digitsStart until name.length) {
        if (name[i] !in '0'..'9') return false
    }
    return true
}

private fun buildWinAnsiTable(): Array<Char?> = arrayOfNulls<Char?>(256).apply {
    for (c in 0x20..0x7E) this[c] = c.toChar()
    this[0x80] = '\u20AC'
    this[0x82] = '\u201A'
    this[0x83] = '\u0192'
    this[0x84] = '\u201E'
    this[0x85] = '\u2026'
    this[0x86] = '\u2020'
    this[0x87] = '\u2021'
    this[0x88] = '\u02C6'
    this[0x89] = '\u2030'
    this[0x8A] = '\u0160'
    this[0x8B] = '\u2039'
    this[0x8C] = '\u0152'
    this[0x8E] = '\u017D'
    this[0x91] = '\u2018'
    this[0x92] = '\u2019'
    this[0x93] = '\u201C'
    this[0x94] = '\u201D'
    this[0x95] = '\u2022'
    this[0x96] = '\u2013'
    this[0x97] = '\u2014'
    this[0x98] = '\u02DC'
    this[0x99] = '\u2122'
    this[0x9A] = '\u0161'
    this[0x9B] = '\u203A'
    this[0x9C] = '\u0153'
    this[0x9E] = '\u017E'
    this[0x9F] = '\u0178'
    for (c in 0xA0..0xFF) this[c] = c.toChar()
}

private fun buildMacRomanTable(): Array<Char?> = arrayOfNulls<Char?>(256).apply {
    for (c in 0x20..0x7E) this[c] = c.toChar()
    val high = charArrayOf(
        '\u00C4', '\u00C5', '\u00C7', '\u00C9', '\u00D1', '\u00D6', '\u00DC', '\u00E1', // 80..87
        '\u00E0', '\u00E2', '\u00E4', '\u00E3', '\u00E5', '\u00E7', '\u00E9', '\u00E8', // 88..8F
        '\u00EA', '\u00EB', '\u00ED', '\u00EC', '\u00EE', '\u00EF', '\u00F1', '\u00F3', // 90..97
        '\u00F2', '\u00F4', '\u00F6', '\u00F5', '\u00FA', '\u00F9', '\u00FB', '\u00FC', // 98..9F
        '\u2020', '\u00B0', '\u00A2', '\u00A3', '\u00A7', '\u2022', '\u00B6', '\u00DF', // A0..A7
        '\u00AE', '\u00A9', '\u2122', '\u00B4', '\u00A8', '\u2260', '\u00C6', '\u00D8', // A8..AF
        '\u221E', '\u00B1', '\u2264', '\u2265', '\u00A5', '\u00B5', '\u2202', '\u2211', // B0..B7
        '\u220F', '\u03C0', '\u222B', '\u00AA', '\u00BA', '\u03A9', '\u00E6', '\u00F8', // B8..BF
        '\u00BF', '\u00A1', '\u00AC', '\u221A', '\u0192', '\u2248', '\u2206', '\u00AB', // C0..C7
        '\u00BB', '\u2026', '\u00A0', '\u00C0', '\u00C3', '\u00D5', '\u0152', '\u0153', // C8..CF
        '\u2013', '\u2014', '\u201C', '\u201D', '\u2018', '\u2019', '\u00F7', '\u25CA', // D0..D7
        '\u00FF', '\u0178', '\u2044', '\u20AC', '\u2039', '\u203A', '\uFB01', '\uFB02', // D8..DF
        '\u2021', '\u00B7', '\u201A', '\u201E', '\u2030', '\u00C2', '\u00CA', '\u00C1', // E0..E7
        '\u00CB', '\u00C8', '\u00CD', '\u00CE', '\u00CF', '\u00CC', '\u00D3', '\u00D4', // E8..EF
        '\u0000', '\u00D2', '\u00DA', '\u00DB', '\u00D9', '\u0131', '\u02C6', '\u02DC', // F0..F7
        '\u00AF', '\u02D8', '\u02D9', '\u02DA', '\u00B8', '\u02DD', '\u02DB', '\u02C7', // F8..FF
    )
    for (i in high.indices) {
        val code = 0x80 + i
        if (code != 0xF0) this[code] = high[i]
    }
}

private fun buildStandardEncodingTable(): Array<Char?> = arrayOfNulls<Char?>(256).apply {
    for (c in 0x20..0x7E) this[c] = c.toChar()
    this[0x27] = '\u2019'
    this[0x60] = '\u2018'
    this[0xA1] = '\u00A1'
    this[0xA2] = '\u00A2'
    this[0xA3] = '\u00A3'
    this[0xA4] = '\u2044'
    this[0xA5] = '\u00A5'
    this[0xA6] = '\u0192'
    this[0xA7] = '\u00A7'
    this[0xA8] = '\u00A4'
    this[0xA9] = '\''
    this[0xAA] = '\u201C'
    this[0xAB] = '\u00AB'
    this[0xAC] = '\u2039'
    this[0xAD] = '\u203A'
    this[0xAE] = '\uFB01'
    this[0xAF] = '\uFB02'
    this[0xB1] = '\u2013'
    this[0xB2] = '\u2020'
    this[0xB3] = '\u2021'
    this[0xB4] = '\u00B7'
    this[0xB6] = '\u00B6'
    this[0xB7] = '\u2022'
    this[0xB8] = '\u201A'
    this[0xB9] = '\u201E'
    this[0xBA] = '\u201D'
    this[0xBB] = '\u00BB'
    this[0xBC] = '\u2026'
    this[0xBD] = '\u2030'
    this[0xBF] = '\u00BF'
    this[0xC1] = '`'
    this[0xC2] = '\u00B4'
    this[0xC3] = '\u02C6'
    this[0xC4] = '\u02DC'
    this[0xC5] = '\u00AF'
    this[0xC6] = '\u02D8'
    this[0xC7] = '\u02D9'
    this[0xC8] = '\u00A8'
    this[0xCA] = '\u02DA'
    this[0xCB] = '\u00B8'
    this[0xCD] = '\u02DD'
    this[0xCE] = '\u02DB'
    this[0xCF] = '\u02C7'
    this[0xD0] = '\u2014'
    this[0xE1] = '\u00C6'
    this[0xE3] = '\u00AA'
    this[0xE8] = '\u0141'
    this[0xE9] = '\u00D8'
    this[0xEA] = '\u0152'
    this[0xEB] = '\u00BA'
    this[0xF1] = '\u00E6'
    this[0xF5] = '\u0131'
    this[0xF8] = '\u0142'
    this[0xF9] = '\u00F8'
    this[0xFA] = '\u0153'
    this[0xFB] = '\u00DF'
}

private fun buildPdfDocEncodingTable(): Array<Char?> = arrayOfNulls<Char?>(256).apply {
    this[0x09] = '\t'
    this[0x0A] = '\n'
    this[0x0D] = '\r'
    this[0x18] = '\u02D8'
    this[0x19] = '\u02C7'
    this[0x1A] = '\u02C6'
    this[0x1B] = '\u02D9'
    this[0x1C] = '\u02DD'
    this[0x1D] = '\u02DB'
    this[0x1E] = '\u02DA'
    this[0x1F] = '\u02DC'
    for (c in 0x20..0x7E) this[c] = c.toChar()
    val mid = charArrayOf(
        '\u2022', '\u2020', '\u2021', '\u2026', '\u2014', '\u2013', '\u0192', '\u2044', // 80..87
        '\u2039', '\u203A', '\u2212', '\u2030', '\u201E', '\u201C', '\u201D', '\u2018', // 88..8F
        '\u2019', '\u201A', '\u2122', '\uFB01', '\uFB02', '\u0141', '\u0152', '\u0160', // 90..97
        '\u0178', '\u017D', '\u0131', '\u0142', '\u0153', '\u0161', '\u017E', '\u0000', // 98..9F
    )
    for (i in mid.indices) {
        if (0x80 + i != 0x9F) this[0x80 + i] = mid[i]
    }
    this[0xA0] = '\u20AC'
    for (c in 0xA1..0xFF) {
        if (c != 0xAD) this[c] = c.toChar()
    }
}

private val AGL_MAP: Map<String, String> = buildMap {
    for (c in 'A'..'Z') put(c.toString(), c.toString())
    for (c in 'a'..'z') put(c.toString(), c.toString())
    val digits = arrayOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    for (i in digits.indices) put(digits[i], ('0'.code + i).toChar().toString())

    put("space", " ")
    put("nbspace", "\u00A0")
    put("nonbreakingspace", "\u00A0")
    put("exclam", "!")
    put("quotedbl", "\"")
    put("numbersign", "#")
    put("dollar", "$")
    put("percent", "%")
    put("ampersand", "&")
    put("quotesingle", "'")
    put("parenleft", "(")
    put("parenright", ")")
    put("asterisk", "*")
    put("plus", "+")
    put("comma", ",")
    put("hyphen", "-")
    put("sfthyphen", "\u00AD")
    put("softhyphen", "\u00AD")
    put("period", ".")
    put("slash", "/")
    put("colon", ":")
    put("semicolon", ";")
    put("less", "<")
    put("equal", "=")
    put("greater", ">")
    put("question", "?")
    put("at", "@")
    put("bracketleft", "[")
    put("backslash", "\\")
    put("bracketright", "]")
    put("asciicircum", "^")
    put("underscore", "_")
    put("grave", "`")
    put("braceleft", "{")
    put("bar", "|")
    put("braceright", "}")
    put("asciitilde", "~")

    // Quotes, dashes, typography, symbols.
    put("Euro", "\u20AC")
    put("euro", "\u20AC")
    put("quoteleft", "\u2018")
    put("quoteright", "\u2019")
    put("quotedblleft", "\u201C")
    put("quotedblright", "\u201D")
    put("quotesinglbase", "\u201A")
    put("quotedblbase", "\u201E")
    put("guilsinglleft", "\u2039")
    put("guilsinglright", "\u203A")
    put("guillemotleft", "\u00AB")
    put("guillemotright", "\u00BB")
    put("endash", "\u2013")
    put("emdash", "\u2014")
    put("figuredash", "\u2012")
    put("ellipsis", "\u2026")
    put("bullet", "\u2022")
    put("dagger", "\u2020")
    put("daggerdbl", "\u2021")
    put("perthousand", "\u2030")
    put("trademark", "\u2122")
    put("florin", "\u0192")
    put("fraction", "\u2044")
    put("minus", "\u2212")
    put("exclamdown", "\u00A1")
    put("cent", "\u00A2")
    put("sterling", "\u00A3")
    put("currency", "\u00A4")
    put("yen", "\u00A5")
    put("brokenbar", "\u00A6")
    put("section", "\u00A7")
    put("dieresis", "\u00A8")
    put("copyright", "\u00A9")
    put("ordfeminine", "\u00AA")
    put("logicalnot", "\u00AC")
    put("registered", "\u00AE")
    put("macron", "\u00AF")
    put("degree", "\u00B0")
    put("plusminus", "\u00B1")
    put("twosuperior", "\u00B2")
    put("threesuperior", "\u00B3")
    put("acute", "\u00B4")
    put("mu", "\u00B5")
    put("paragraph", "\u00B6")
    put("periodcentered", "\u00B7")
    put("cedilla", "\u00B8")
    put("onesuperior", "\u00B9")
    put("ordmasculine", "\u00BA")
    put("onequarter", "\u00BC")
    put("onehalf", "\u00BD")
    put("threequarters", "\u00BE")
    put("questiondown", "\u00BF")
    put("multiply", "\u00D7")
    put("divide", "\u00F7")

    // Spacing modifiers & diacritics.
    put("breve", "\u02D8")
    put("caron", "\u02C7")
    put("circumflex", "\u02C6")
    put("dotaccent", "\u02D9")
    put("hungarumlaut", "\u02DD")
    put("ogonek", "\u02DB")
    put("ring", "\u02DA")
    put("tilde", "\u02DC")

    // Ligatures.
    put("ff", "\uFB00")
    put("fi", "\uFB01")
    put("fl", "\uFB02")
    put("ffi", "\uFB03")
    put("ffl", "\uFB04")
    put("longs_t", "\uFB05")

    // Latin-1 & European extended Latin letters.
    put("Agrave", "\u00C0"); put("Aacute", "\u00C1"); put("Acircumflex", "\u00C2")
    put("Atilde", "\u00C3"); put("Adieresis", "\u00C4"); put("Aring", "\u00C5")
    put("AE", "\u00C6"); put("Ccedilla", "\u00C7"); put("Egrave", "\u00C8")
    put("Eacute", "\u00C9"); put("Ecircumflex", "\u00CA"); put("Edieresis", "\u00CB")
    put("Igrave", "\u00CC"); put("Iacute", "\u00CD"); put("Icircumflex", "\u00CE")
    put("Idieresis", "\u00CF"); put("Eth", "\u00D0"); put("Ntilde", "\u00D1")
    put("Ograve", "\u00D2"); put("Oacute", "\u00D3"); put("Ocircumflex", "\u00D4")
    put("Otilde", "\u00D5"); put("Odieresis", "\u00D6"); put("Oslash", "\u00D8")
    put("Ugrave", "\u00D9"); put("Uacute", "\u00DA"); put("Ucircumflex", "\u00DB")
    put("Udieresis", "\u00DC"); put("Yacute", "\u00DD"); put("Thorn", "\u00DE")
    put("germandbls", "\u00DF")
    put("agrave", "\u00E0"); put("aacute", "\u00E1"); put("acircumflex", "\u00E2")
    put("atilde", "\u00E3"); put("adieresis", "\u00E4"); put("aring", "\u00E5")
    put("ae", "\u00E6"); put("ccedilla", "\u00E7"); put("egrave", "\u00E8")
    put("eacute", "\u00E9"); put("ecircumflex", "\u00EA"); put("edieresis", "\u00EB")
    put("igrave", "\u00EC"); put("iacute", "\u00ED"); put("icircumflex", "\u00EE")
    put("idieresis", "\u00EF"); put("eth", "\u00F0"); put("ntilde", "\u00F1")
    put("ograve", "\u00F2"); put("oacute", "\u00F3"); put("ocircumflex", "\u00F4")
    put("otilde", "\u00F5"); put("odieresis", "\u00F6"); put("oslash", "\u00F8")
    put("ugrave", "\u00F9"); put("uacute", "\u00FA"); put("ucircumflex", "\u00FB")
    put("udieresis", "\u00FC"); put("yacute", "\u00FD"); put("thorn", "\u00FE")
    put("ydieresis", "\u00FF")

    put("OE", "\u0152"); put("oe", "\u0153")
    put("Scaron", "\u0160"); put("scaron", "\u0161")
    put("Ydieresis", "\u0178")
    put("Zcaron", "\u017D"); put("zcaron", "\u017E")
    put("Lslash", "\u0141"); put("lslash", "\u0142")
    put("dotlessi", "\u0131")
    put("Cacute", "\u0106"); put("cacute", "\u0107")
    put("Ccaron", "\u010C"); put("ccaron", "\u010D")
    put("Dcaron", "\u010E"); put("dcaron", "\u010F")
    put("Ecaron", "\u011A"); put("ecaron", "\u011B")
    put("Nacute", "\u0143"); put("nacute", "\u0144")
    put("Ncaron", "\u0147"); put("ncaron", "\u0148")
    put("Rcaron", "\u0158"); put("rcaron", "\u0159")
    put("Sacute", "\u015A"); put("sacute", "\u015B")
    put("Scedilla", "\u015E"); put("scedilla", "\u015F")
    put("Tcaron", "\u0164"); put("tcaron", "\u0165")
    put("Uring", "\u016E"); put("uring", "\u016F")
    put("Zdotaccent", "\u017B"); put("zdotaccent", "\u017C")
    put("Gbreve", "\u011E"); put("gbreve", "\u011F")
    put("Idotaccent", "\u0130")

    // Math and Greek symbols commonly appearing in MacRoman / Symbol / Standard fonts.
    put("notequal", "\u2260")
    put("lessequal", "\u2264")
    put("greaterequal", "\u2265")
    put("infinity", "\u221E")
    put("partialdiff", "\u2202")
    put("summation", "\u2211")
    put("product", "\u220F")
    put("integral", "\u222B")
    put("radical", "\u221A")
    put("approxequal", "\u2248")
    put("lozenge", "\u25CA")
    put("increment", "\u2206")
    put("Delta", "\u0394")
    put("Omega", "\u03A9")
    put("Alpha", "\u0391"); put("Beta", "\u0392"); put("Gamma", "\u0393")
    put("Epsilon", "\u0395"); put("Zeta", "\u0396"); put("Eta", "\u0397")
    put("Theta", "\u0398"); put("Iota", "\u0399"); put("Kappa", "\u039A")
    put("Lambda", "\u039B"); put("Mu", "\u039C"); put("Nu", "\u039D")
    put("Xi", "\u039E"); put("Omicron", "\u039F"); put("Pi", "\u03A0")
    put("Rho", "\u03A1"); put("Sigma", "\u03A3"); put("Tau", "\u03A4")
    put("Upsilon", "\u03A5"); put("Phi", "\u03A6"); put("Chi", "\u03A7")
    put("Psi", "\u03A8")
    put("alpha", "\u03B1"); put("beta", "\u03B2"); put("gamma", "\u03B3")
    put("delta", "\u03B4"); put("epsilon", "\u03B5"); put("zeta", "\u03B6")
    put("eta", "\u03B7"); put("theta", "\u03B8"); put("iota", "\u03B9")
    put("kappa", "\u03BA"); put("lambda", "\u03BB"); put("nu", "\u03BD")
    put("xi", "\u03BE"); put("omicron", "\u03BF"); put("pi", "\u03C0")
    put("rho", "\u03C1"); put("sigma1", "\u03C2"); put("sigma", "\u03C3")
    put("tau", "\u03C4"); put("upsilon", "\u03C5"); put("phi", "\u03C6")
    put("chi", "\u03C7"); put("psi", "\u03C8"); put("omega", "\u03C9")

    put("arrowleft", "\u2190"); put("arrowup", "\u2191")
    put("arrowright", "\u2192"); put("arrowdown", "\u2193")
    put("checkmark", "\u2713")
}
