package com.melanoxy.noteelus.data.importing

private const val MAX_RTF_GROUP_DEPTH = 256
private const val MAX_RTF_UC = 64

// Parses RTF bytes in one linear pass using explicit stacks, capped at 256 nested groups.
internal fun readRtf(
    bytes: ByteArray,
    room: Long,
): ImportOutcome {
    if (room <= 0L || bytes.size.toLong() > room / 3L) {
        return ImportRefused(ImportRefusal.TooBig)
    }
    val startOffset = findRtfStartOffset(bytes) ?: return ImportRefused(ImportRefusal.Unreadable)

    val losses = LossCounter()
    val pictures = PictureCollector()
    val parser = RtfParser(bytes = bytes, losses = losses, pictures = pictures)
    parser.parse(startOffset)

    val defaultFontFamily = parser.defaultFontIndex?.let { parser.fontTable[it]?.family }
    val blocks = assembleOfficeBlocks(
        rawBlocks = parser.rawBlocks,
        defaultFontFamily = defaultFontFamily,
        defaultFontSizePt = 11f,
        allowLiteralLists = true,
        allowCheckboxGlyphs = false,
        losses = losses,
    )
    if (blocks.isEmpty()) return ImportRefused(ImportRefusal.Empty)

    val title = parser.metaTitle ?: firstHeadingText(blocks)
    return ImportedNote(
        ImportedDocument(
            title = title,
            pictures = pictures.pictures,
            readerLosses = losses.snapshot(),
            blocks = blocks,
        )
    )
}

private fun findRtfStartOffset(bytes: ByteArray): Int? {
    var i = 0
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        i = 3
    }
    while (i < bytes.size) {
        val u = bytes[i].toInt() and 0xFF
        if (u != ' '.code && u != '\t'.code && u != '\r'.code && u != '\n'.code) break
        i++
    }
    if (i + 5 > bytes.size) return null
    if (bytes[i] != '{'.code.toByte() || bytes[i + 1] != '\\'.code.toByte()) return null
    val r = (bytes[i + 2].toInt() and 0xFF).toChar().lowercaseChar()
    val t = (bytes[i + 3].toInt() and 0xFF).toChar().lowercaseChar()
    val f = (bytes[i + 4].toInt() and 0xFF).toChar().lowercaseChar()
    return if (r == 'r' && t == 't' && f == 'f') i else null
}

private enum class RtfGroupKind {
    Normal,
    PendingSub,
    Ignored,
    FontTbl,
    FontEntry,
    ColorTbl,
    StyleSheet,
    StyleEntry,
    Info,
    InfoEntry,
    InfoTitle,
    ListTable,
    ListDef,
    ListLevel,
    ListOverrideTable,
    ListOverride,
    HeaderFooter,
    HeaderFooterSub,
    Footnote,
    Annotation,
    Shp,
    ShpSub,
    ObjectGroup,
    Field,
    FldInst,
    FldRslt,
    Shppict,
    Pict,
    PicProp,
    PicPropSp,
    PicPropSn,
    PicPropSv,
}

private enum class RtfPictFormat {
    Unknown,
    Png,
    Jpg,
    Unsupported,
}

private data class RtfFontDef(
    val family: String,
    val isModern: Boolean,
)

private data class RtfListLevelDef(
    val kind: ItemKind,
    val start: Int,
)

private data class RtfColDef(
    val isMergedContinuation: Boolean,
)

private class RtfCharState(
    var bold: Boolean = false,
    var italic: Boolean = false,
    var underline: Boolean = false,
    var strike: Boolean = false,
    var hidden: Boolean = false,
    var fontIndex: Int? = null,
    var fontSizePt: Float? = null,
    var colorIndex: Int = 0,
    var highlightIndex: Int = 0,
    var cbIndex: Int = 0,
    var uc: Int = 1,
) {
    fun copy(): RtfCharState = RtfCharState(
        bold = bold,
        italic = italic,
        underline = underline,
        strike = strike,
        hidden = hidden,
        fontIndex = fontIndex,
        fontSizePt = fontSizePt,
        colorIndex = colorIndex,
        highlightIndex = highlightIndex,
        cbIndex = cbIndex,
        uc = uc,
    )

    fun resetPlain(defaultFontIdx: Int?) {
        bold = false
        italic = false
        underline = false
        strike = false
        hidden = false
        fontIndex = defaultFontIdx
        fontSizePt = null
        colorIndex = 0
        highlightIndex = 0
        cbIndex = 0
    }
}

private class RtfParaState(
    var alignment: TableAlignment = TableAlignment.None,
    var leftIndentTwips: Int? = null,
    var rightIndentTwips: Int? = null,
    var styleIndex: Int? = null,
    var lsId: Int = 0,
    var ilvl: Int = 0,
    var inTable: Boolean = false,
    var itap: Int = 1,
    var hasBorder: Boolean = false,
) {
    fun copy(): RtfParaState = RtfParaState(
        alignment = alignment,
        leftIndentTwips = leftIndentTwips,
        rightIndentTwips = rightIndentTwips,
        styleIndex = styleIndex,
        lsId = lsId,
        ilvl = ilvl,
        inTable = inTable,
        itap = itap,
        hasBorder = hasBorder,
    )

    fun resetPard() {
        alignment = TableAlignment.None
        leftIndentTwips = null
        rightIndentTwips = null
        styleIndex = null
        lsId = 0
        ilvl = 0
        inTable = false
        itap = 1
        hasBorder = false
    }
}

private class RtfFieldContext(
    val fieldDepth: Int,
) {
    val instrBuf = StringBuilder()
    var linkUrl: String? = null
    var inFldrslt: Boolean = false
}

private class RtfGroupFrame(
    var kind: RtfGroupKind,
    val charState: RtfCharState,
    val paraState: RtfParaState,
    var pendingStar: Boolean = false,
    // Font table entry state (for both nested {\f0 Arial;} and flat \fonttbl\f0 Arial;\f1 Times; forms).
    var fontNum: Int? = null,
    var fontIsModern: Boolean = false,
    val textBuf: StringBuilder = StringBuilder(),
    // Colour table state.
    var colorRed: Int = 0,
    var colorGreen: Int = 0,
    var colorBlue: Int = 0,
    var colorHasComponent: Boolean = false,
    // Stylesheet entry state.
    var styleNum: Int? = null,
    // List table / override state.
    var listId: Int? = null,
    var listLs: Int? = null,
    var listNfc: Int? = null,
    var listStartAt: Int = 1,
    var listLevels: MutableMap<Int, RtfListLevelDef>? = null,
    var nextLevelIdx: Int = 0,
    // Header/footer visible text tracking.
    var headerHasText: Boolean = false,
    // Shape text-box detection.
    var shpHasTextBox: Boolean = false,
    // Picture state.
    var pictFormat: RtfPictFormat = RtfPictFormat.Unknown,
    val pictBytes: MutableList<Byte> = ArrayList(),
    var pictHighNibble: Int = -1,
    var pictAltText: String? = null,
    // Picture property (\*\picprop{\sp{\sn ...}{\sv ...}}).
    var propName: String? = null,
    var propValue: String? = null,
)

private class RtfParser(
    private val bytes: ByteArray,
    private val losses: LossCounter,
    private val pictures: PictureCollector,
) {
    val fontTable = HashMap<Int, RtfFontDef>()
    val colorTable = ArrayList<Int?>()
    val paraStyles = HashMap<Int, String>()
    val listTable = HashMap<Int, Map<Int, RtfListLevelDef>>()
    val listOverrides = HashMap<Int, Int>()
    var defaultFontIndex: Int? = null
    var metaTitle: String? = null
    val rawBlocks = ArrayList<OfficeRawBlock>()

    private var pos = 0
    private val stack = ArrayList<RtfGroupFrame>(32)
    private var overflowDepth = 0
    private var cutShortRecorded = false
    private var pendingHighSurrogate = -1
    private val fieldStack = ArrayList<RtfFieldContext>()

    private val curPieces = ArrayList<InlinePiece>()
    private val curMetas = ArrayList<SizedRunMeta>()
    private val curCellParas = ArrayList<OfficeRawPara>()
    private var curCellHasNestedTable = false
    private val curRowCells = ArrayList<OfficeRawCell>()
    private val rowColDefs = ArrayList<RtfColDef>()
    private var pendingMergedContinuation = false
    private val curTableRows = ArrayList<List<OfficeRawCell>>()

    fun parse(startOffset: Int) {
        pos = startOffset
        while (pos < bytes.size) {
            val b = bytes[pos].toInt() and 0xFF
            when (b) {
                '{'.code -> {
                    pos++
                    pendingHighSurrogate = -1
                    openGroup()
                }
                '}'.code -> {
                    pos++
                    pendingHighSurrogate = -1
                    closeGroup()
                    if (stack.isEmpty() && overflowDepth == 0) break
                }
                '\r'.code, '\n'.code -> {
                    pos++
                }
                '\\'.code -> {
                    pos++
                    handleBackslash()
                }
                else -> {
                    pendingHighSurrogate = -1
                    val decoded = readRawTextRun()
                    if (decoded.isNotEmpty()) emitTextToCurrentDestination(decoded)
                }
            }
        }
        finalizeOpenStateAtEof()
    }

    private fun currentFrame(): RtfGroupFrame? = stack.lastOrNull()

    private fun openGroup() {
        val parent = stack.lastOrNull()
        if (parent != null && parent.pendingStar) {
            parent.pendingStar = false
            parent.kind = RtfGroupKind.Ignored
        }
        if (stack.size >= MAX_RTF_GROUP_DEPTH) {
            if (!cutShortRecorded) {
                losses.add(ImportLoss.CutShort)
                cutShortRecorded = true
            }
            overflowDepth++
            return
        }
        if (parent == null) {
            stack += RtfGroupFrame(
                kind = RtfGroupKind.Normal,
                charState = RtfCharState(fontIndex = defaultFontIndex),
                paraState = RtfParaState(),
            )
            return
        }

        val childKind = when (parent.kind) {
            RtfGroupKind.PendingSub,
            RtfGroupKind.Ignored, RtfGroupKind.Footnote, RtfGroupKind.Annotation,
            RtfGroupKind.ObjectGroup, RtfGroupKind.ColorTbl, RtfGroupKind.ListLevel,
            RtfGroupKind.ListOverride, RtfGroupKind.PicPropSn, RtfGroupKind.PicPropSv -> RtfGroupKind.Ignored
            RtfGroupKind.FontTbl -> RtfGroupKind.FontEntry
            RtfGroupKind.FontEntry -> RtfGroupKind.Ignored
            RtfGroupKind.StyleSheet -> RtfGroupKind.StyleEntry
            RtfGroupKind.StyleEntry -> RtfGroupKind.Ignored
            RtfGroupKind.Info -> RtfGroupKind.InfoEntry
            RtfGroupKind.InfoEntry, RtfGroupKind.InfoTitle -> RtfGroupKind.InfoTitle
            RtfGroupKind.ListTable -> RtfGroupKind.Ignored
            RtfGroupKind.ListDef -> RtfGroupKind.Ignored
            RtfGroupKind.ListOverrideTable -> RtfGroupKind.Ignored
            RtfGroupKind.HeaderFooter, RtfGroupKind.HeaderFooterSub -> RtfGroupKind.HeaderFooterSub
            RtfGroupKind.Shp, RtfGroupKind.ShpSub -> RtfGroupKind.ShpSub
            RtfGroupKind.Field -> RtfGroupKind.Ignored
            RtfGroupKind.FldInst -> RtfGroupKind.FldInst
            RtfGroupKind.FldRslt -> RtfGroupKind.Normal
            RtfGroupKind.Shppict -> RtfGroupKind.Normal
            RtfGroupKind.Pict -> RtfGroupKind.Ignored
            RtfGroupKind.PicProp -> RtfGroupKind.Ignored
            RtfGroupKind.PicPropSp -> RtfGroupKind.Ignored
            RtfGroupKind.Normal -> RtfGroupKind.Normal
        }
        // Container destinations let the first control word (or \*) in a child promote PendingSub.
        val effectiveKind = when (parent.kind) {
            RtfGroupKind.ListTable, RtfGroupKind.ListDef, RtfGroupKind.ListOverrideTable,
            RtfGroupKind.Field, RtfGroupKind.Pict, RtfGroupKind.PicProp, RtfGroupKind.PicPropSp -> {
                RtfGroupKind.PendingSub
            }
            else -> childKind
        }
        val frame = RtfGroupFrame(
            kind = effectiveKind,
            charState = parent.charState.copy(),
            paraState = parent.paraState.copy(),
        )
        stack += frame
    }

    private fun closeGroup() {
        if (overflowDepth > 0) {
            overflowDepth--
            return
        }
        val frame = stack.removeLastOrNull() ?: return
        when (frame.kind) {
            RtfGroupKind.FontEntry, RtfGroupKind.FontTbl -> commitPendingFont(frame)
            RtfGroupKind.StyleEntry -> {
                val id = frame.styleNum
                val name = frame.textBuf.toString().trim().trimEnd(';')
                if (id != null && name.isNotEmpty()) {
                    paraStyles[id] = name
                }
            }
            RtfGroupKind.InfoTitle -> {
                val title = frame.textBuf.toString().trim()
                if (title.isNotEmpty() && metaTitle == null) {
                    metaTitle = title
                }
            }
            RtfGroupKind.ListDef -> {
                val lid = frame.listId
                val levels = frame.listLevels
                if (lid != null && levels != null) {
                    listTable[lid] = levels
                }
            }
            RtfGroupKind.ListLevel -> {
                val parentDef = stack.lastOrNull { it.kind == RtfGroupKind.ListDef }
                if (parentDef != null) {
                    val idx = parentDef.nextLevelIdx++
                    val nfc = frame.listNfc
                    val kind = if (nfc == 23 || nfc == 255) ItemKind.Bullet else ItemKind.Numbered
                    val levels = parentDef.listLevels ?: LinkedHashMap<Int, RtfListLevelDef>().also {
                        parentDef.listLevels = it
                    }
                    levels[idx] = RtfListLevelDef(kind = kind, start = frame.listStartAt.coerceAtLeast(1))
                }
            }
            RtfGroupKind.ListOverride -> {
                val ls = frame.listLs
                val lid = frame.listId
                if (ls != null && ls > 0 && lid != null) {
                    listOverrides[ls] = lid
                }
            }
            RtfGroupKind.HeaderFooter -> {
                if (frame.headerHasText) {
                    losses.add(ImportLoss.HeadersAndFooters)
                }
            }
            RtfGroupKind.Shp -> {
                if (frame.shpHasTextBox) {
                    losses.add(ImportLoss.TextBoxes)
                } else {
                    losses.add(ImportLoss.Drawings)
                }
            }
            RtfGroupKind.Pict -> finalizePicture(frame)
            RtfGroupKind.PicPropSn -> {
                stack.lastOrNull { it.kind == RtfGroupKind.PicPropSp }?.propName = frame.textBuf.toString().trim()
            }
            RtfGroupKind.PicPropSv -> {
                stack.lastOrNull { it.kind == RtfGroupKind.PicPropSp }?.propValue = frame.textBuf.toString().trim()
            }
            RtfGroupKind.PicPropSp -> {
                if (frame.propName.equals("wzDescription", ignoreCase = true)) {
                    val alt = frame.propValue?.takeIf { it.isNotEmpty() }
                    if (alt != null) {
                        stack.lastOrNull { it.kind == RtfGroupKind.Pict }?.pictAltText = alt
                    }
                }
            }
            RtfGroupKind.FldInst -> {
                val f = fieldStack.lastOrNull()
                if (f != null && f.linkUrl == null) {
                    f.linkUrl = extractHyperlinkFromInstr(f.instrBuf.toString())
                }
            }
            RtfGroupKind.FldRslt -> {
                val f = fieldStack.lastOrNull()
                if (f != null && stack.size == f.fieldDepth) {
                    f.inFldrslt = false
                }
            }
            RtfGroupKind.Field -> {
                if (fieldStack.lastOrNull()?.fieldDepth == stack.size + 1) {
                    fieldStack.removeAt(fieldStack.lastIndex)
                }
            }
            else -> Unit
        }
    }

    private fun handleBackslash() {
        val frame = currentFrame() ?: return
        if (pos >= bytes.size) return
        val next = bytes[pos].toInt() and 0xFF
        if (next == '\r'.code || next == '\n'.code) {
            pos++
            if (next == '\r'.code && pos < bytes.size && bytes[pos] == '\n'.code.toByte()) {
                pos++
            }
            pendingHighSurrogate = -1
            if (frame.kind == RtfGroupKind.Normal) {
                flushParagraph(frame.paraState)
            }
            return
        }

        if (next.toChar() !in 'a'..'z' && next.toChar() !in 'A'..'Z') {
            handleControlSymbol(frame, next)
            return
        }

        val wordStart = pos
        while (pos < bytes.size) {
            val ch = (bytes[pos].toInt() and 0xFF).toChar()
            if ((ch in 'a'..'z' || ch in 'A'..'Z') && pos - wordStart < 64) {
                pos++
            } else {
                break
            }
        }
        val word = bytes.decodeToString(wordStart, pos).lowercase()

        var rawLongParam: Long? = null
        var hasSign = false
        var neg = false
        if (pos < bytes.size && bytes[pos] == '-'.code.toByte()) {
            hasSign = true
            neg = true
            pos++
        }
        val digitStart = pos
        var accum = 0L
        var digitsSeen = 0
        while (pos < bytes.size && bytes[pos].toInt() in '0'.code..'9'.code) {
            if (digitsSeen < 12) {
                accum = accum * 10L + ((bytes[pos].toInt() and 0xFF) - '0'.code)
                digitsSeen++
            }
            pos++
        }
        if (digitsSeen > 0) {
            rawLongParam = if (neg) -accum else accum
        } else if (hasSign) {
            pos = digitStart - 1
        }
        val param: Int? = rawLongParam?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())?.toInt()

        // RTF consumes one space immediately after a control word as its delimiter.
        if (pos < bytes.size && bytes[pos] == ' '.code.toByte()) {
            pos++
        }

        handleControlWord(frame, word, param, rawLongParam)
    }

    private fun handleControlSymbol(frame: RtfGroupFrame, symbol: Int) {
        pos++
        when (symbol) {
            '\''.code -> {
                pendingHighSurrogate = -1
                if (pos + 2 <= bytes.size) {
                    val h1 = hexValue(bytes[pos].toInt() and 0xFF)
                    val h2 = hexValue(bytes[pos + 1].toInt() and 0xFF)
                    if (h1 >= 0 && h2 >= 0) {
                        pos += 2
                        val decodedByte = (h1 shl 4) or h2
                        if (frame.pendingStar) {
                            frame.pendingStar = false
                            frame.kind = RtfGroupKind.Ignored
                        }
                        emitTextToCurrentDestination(windows1252ByteToChar(decodedByte).toString())
                    }
                }
            }
            '*'.code -> {
                pendingHighSurrogate = -1
                if (frame.kind != RtfGroupKind.Ignored && stack.size >= 2) {
                    frame.pendingStar = true
                }
            }
            '\\'.code, '{'.code, '}'.code -> {
                pendingHighSurrogate = -1
                emitTextToCurrentDestination(symbol.toChar().toString())
            }
            '~'.code -> {
                pendingHighSurrogate = -1
                emitTextToCurrentDestination("\u00A0")
            }
            '_'.code -> {
                pendingHighSurrogate = -1
                emitTextToCurrentDestination("-")
            }
            '-'.code -> {
                pendingHighSurrogate = -1
            }
            else -> {
                pendingHighSurrogate = -1
            }
        }
    }

    private fun handleControlWord(
        frame: RtfGroupFrame,
        word: String,
        param: Int?,
        rawLongParam: Long?,
    ) {
        if (word != "u") {
            pendingHighSurrogate = -1
        }

        // First control word after \* in a freshly opened child decides whether it is kept or ignored.
        if (frame.pendingStar) {
            frame.pendingStar = false
            val parentKind = stack.getOrNull(stack.size - 2)?.kind
            when (word) {
                "listtable" -> if (parentKind == RtfGroupKind.Normal) {
                    frame.kind = RtfGroupKind.ListTable
                    return
                }
                "listoverridetable" -> if (parentKind == RtfGroupKind.Normal) {
                    frame.kind = RtfGroupKind.ListOverrideTable
                    return
                }
                "fldinst" -> if (parentKind == RtfGroupKind.Field) {
                    frame.kind = RtfGroupKind.FldInst
                    return
                }
                "shppict" -> if (parentKind == RtfGroupKind.Normal || parentKind == RtfGroupKind.FldRslt) {
                    frame.kind = RtfGroupKind.Shppict
                    return
                }
                "picprop" -> if (parentKind == RtfGroupKind.Pict) {
                    frame.kind = RtfGroupKind.PicProp
                    return
                }
                "footnote" -> if (parentKind == RtfGroupKind.Normal || parentKind == RtfGroupKind.FldRslt) {
                    frame.kind = RtfGroupKind.Footnote
                    losses.add(ImportLoss.Footnotes)
                    return
                }
                "annotation" -> if (parentKind == RtfGroupKind.Normal || parentKind == RtfGroupKind.FldRslt) {
                    frame.kind = RtfGroupKind.Annotation
                    losses.add(ImportLoss.Comments)
                    return
                }
                "fonttbl" -> if (parentKind == RtfGroupKind.Normal) {
                    frame.kind = RtfGroupKind.FontTbl
                    return
                }
                "colortbl" -> if (parentKind == RtfGroupKind.Normal) {
                    frame.kind = RtfGroupKind.ColorTbl
                    return
                }
                "stylesheet" -> if (parentKind == RtfGroupKind.Normal) {
                    frame.kind = RtfGroupKind.StyleSheet
                    return
                }
                "info" -> if (parentKind == RtfGroupKind.Normal) {
                    frame.kind = RtfGroupKind.Info
                    return
                }
                "shptxt" -> {
                    markEnclosingShpHasTextBox()
                    frame.kind = RtfGroupKind.Ignored
                    return
                }
                else -> {
                    frame.kind = RtfGroupKind.Ignored
                    return
                }
            }
        }

        // Handle delayed group promotions inside ListTable / ListDef / ListOverrideTable / Field / Pict / PicProp.
        val parentKind = stack.getOrNull(stack.size - 2)?.kind
        if ((frame.kind == RtfGroupKind.PendingSub || frame.kind == RtfGroupKind.Ignored) && stack.size >= 2) {
            when {
                parentKind == RtfGroupKind.ListTable && word == "list" -> {
                    frame.kind = RtfGroupKind.ListDef
                    return
                }
                parentKind == RtfGroupKind.ListDef && word == "listlevel" -> {
                    frame.kind = RtfGroupKind.ListLevel
                    return
                }
                parentKind == RtfGroupKind.ListOverrideTable && word == "listoverride" -> {
                    frame.kind = RtfGroupKind.ListOverride
                    return
                }
                parentKind == RtfGroupKind.Field && word == "fldrslt" -> {
                    frame.kind = RtfGroupKind.FldRslt
                    fieldStack.lastOrNull()?.inFldrslt = true
                    return
                }
                parentKind == RtfGroupKind.PicProp && word == "sp" -> {
                    frame.kind = RtfGroupKind.PicPropSp
                    return
                }
                parentKind == RtfGroupKind.PicPropSp && word == "sn" -> {
                    frame.kind = RtfGroupKind.PicPropSn
                    return
                }
                parentKind == RtfGroupKind.PicPropSp && word == "sv" -> {
                    frame.kind = RtfGroupKind.PicPropSv
                    return
                }
                parentKind == RtfGroupKind.InfoEntry && word == "title" -> {
                    frame.kind = RtfGroupKind.InfoTitle
                    return
                }
            }
        }

        if (word == "bin") {
            val count = (rawLongParam ?: 0L).coerceAtLeast(0L)
            val available = (bytes.size - pos).toLong().coerceAtLeast(0L)
            val take = minOf(count, available).toInt()
            if (frame.kind == RtfGroupKind.Pict &&
                (frame.pictFormat == RtfPictFormat.Png || frame.pictFormat == RtfPictFormat.Jpg ||
                    frame.pictFormat == RtfPictFormat.Unknown)
            ) {
                for (i in 0 until take) {
                    frame.pictBytes += bytes[pos + i]
                }
            }
            pos += take
            return
        }

        if (word == "u") {
            val codeUnit = when {
                param == null -> null
                param < 0 -> (param + 65536).takeIf { it in 0..0xFFFF }
                param <= 0x10FFFF -> param
                else -> null
            }
            skipFallbackChars(frame.charState.uc.coerceIn(0, MAX_RTF_UC))
            emitUnicodeUnit(codeUnit, frame)
            return
        }

        if (word == "uc") {
            frame.charState.uc = (param ?: 1).coerceIn(0, MAX_RTF_UC)
            return
        }

        if (frame.kind == RtfGroupKind.ShpSub && word == "shptxt") {
            markEnclosingShpHasTextBox()
            return
        }
        if (frame.kind == RtfGroupKind.Ignored || frame.kind == RtfGroupKind.PendingSub) return

        // Destination switches at Normal level (only allowed on newly opened child group or unnested header).
        if (frame.kind == RtfGroupKind.Normal && stack.size >= 2) {
            when (word) {
                "fonttbl" -> { frame.kind = RtfGroupKind.FontTbl; return }
                "colortbl" -> { frame.kind = RtfGroupKind.ColorTbl; return }
                "stylesheet" -> { frame.kind = RtfGroupKind.StyleSheet; return }
                "info" -> { frame.kind = RtfGroupKind.Info; return }
                "title" -> if (parentKind == RtfGroupKind.Info || parentKind == RtfGroupKind.InfoEntry) {
                    frame.kind = RtfGroupKind.InfoTitle; return
                }
                "header", "headerl", "headerr", "headerf", "footer", "footerl", "footerr", "footerf" -> {
                    frame.kind = RtfGroupKind.HeaderFooter
                    return
                }
                "footnote" -> {
                    frame.kind = RtfGroupKind.Footnote
                    losses.add(ImportLoss.Footnotes)
                    return
                }
                "listtext", "pntext", "nonshppict" -> {
                    frame.kind = RtfGroupKind.Ignored
                    return
                }
                "shp", "shpgrp" -> {
                    frame.kind = RtfGroupKind.Shp
                    return
                }
                "object" -> {
                    frame.kind = RtfGroupKind.ObjectGroup
                    losses.add(ImportLoss.Drawings)
                    return
                }
                "pict" -> {
                    frame.kind = RtfGroupKind.Pict
                    return
                }
                "field" -> {
                    frame.kind = RtfGroupKind.Field
                    fieldStack += RtfFieldContext(fieldDepth = stack.size)
                    return
                }
            }
        }

        // Group-specific handling when inside metadata or specialized containers.
        when (frame.kind) {
            RtfGroupKind.FontTbl, RtfGroupKind.FontEntry -> {
                when (word) {
                    "f" -> if (param != null) {
                        if (frame.kind == RtfGroupKind.FontTbl && frame.fontNum != null && frame.textBuf.isNotEmpty()) {
                            commitPendingFont(frame)
                        }
                        frame.fontNum = param
                    }
                    "fmodern" -> frame.fontIsModern = true
                }
                return
            }
            RtfGroupKind.ColorTbl -> {
                when (word) {
                    "red" -> { frame.colorRed = (param ?: 0).coerceIn(0, 255); frame.colorHasComponent = true }
                    "green" -> { frame.colorGreen = (param ?: 0).coerceIn(0, 255); frame.colorHasComponent = true }
                    "blue" -> { frame.colorBlue = (param ?: 0).coerceIn(0, 255); frame.colorHasComponent = true }
                }
                return
            }
            RtfGroupKind.StyleSheet -> return
            RtfGroupKind.StyleEntry -> {
                if (word == "s" && param != null) frame.styleNum = param
                return
            }
            RtfGroupKind.InfoEntry -> {
                if (word == "title") frame.kind = RtfGroupKind.InfoTitle
                return
            }
            RtfGroupKind.Info, RtfGroupKind.InfoTitle -> {
                handleSpecialCharWord(word)?.let { emitTextToCurrentDestination(it) }
                return
            }
            RtfGroupKind.ListDef -> {
                if (word == "listid" && param != null) frame.listId = param
                return
            }
            RtfGroupKind.ListLevel -> {
                when (word) {
                    "levelnfc", "levelnfcn" -> if (param != null && frame.listNfc == null) frame.listNfc = param
                    "levelstartat" -> if (param != null) frame.listStartAt = param
                }
                return
            }
            RtfGroupKind.ListOverride -> {
                when (word) {
                    "listid" -> if (param != null) frame.listId = param
                    "ls" -> if (param != null) frame.listLs = param
                }
                return
            }
            RtfGroupKind.Pict -> {
                when (word) {
                    "pngblip" -> frame.pictFormat = RtfPictFormat.Png
                    "jpegblip" -> frame.pictFormat = RtfPictFormat.Jpg
                    "emfblip", "wmetafile", "macpict", "pmmetafile", "dibitmap", "wbitmap" -> {
                        frame.pictFormat = RtfPictFormat.Unsupported
                    }
                }
                return
            }
            RtfGroupKind.HeaderFooter, RtfGroupKind.HeaderFooterSub -> {
                when (word) {
                    "v" -> frame.charState.hidden = param != 0
                    "plain" -> frame.charState.resetPlain(defaultFontIndex)
                    else -> handleSpecialCharWord(word)?.let { emitTextToCurrentDestination(it) }
                }
                return
            }
            RtfGroupKind.Shp, RtfGroupKind.ShpSub -> {
                if (word == "shptxt") markEnclosingShpHasTextBox()
                return
            }
            RtfGroupKind.PendingSub, RtfGroupKind.Ignored, RtfGroupKind.Annotation, RtfGroupKind.Footnote, RtfGroupKind.ObjectGroup,
            RtfGroupKind.ListTable, RtfGroupKind.ListOverrideTable, RtfGroupKind.Field,
            RtfGroupKind.PicProp, RtfGroupKind.PicPropSp -> return
            RtfGroupKind.FldInst, RtfGroupKind.PicPropSn, RtfGroupKind.PicPropSv -> {
                handleSpecialCharWord(word)?.let { emitTextToCurrentDestination(it) }
                return
            }
            RtfGroupKind.FldRslt, RtfGroupKind.Shppict, RtfGroupKind.Normal -> Unit
        }

        // Normal body / field result control word dispatch.
        if (word == "deff" && stack.size == 1 && param != null) {
            defaultFontIndex = param
            if (frame.charState.fontIndex == null) frame.charState.fontIndex = param
            return
        }

        when (word) {
            "par" -> flushParagraph(frame.paraState)
            "page" -> {
                flushParagraph(frame.paraState)
                losses.add(ImportLoss.PageLayout)
            }
            "pagebb" -> if (param != 0) losses.add(ImportLoss.PageLayout)
            "cols" -> if (param != null && param > 1) losses.add(ImportLoss.PageLayout)
            "line" -> {
                if (!frame.charState.hidden) {
                    curPieces += InlinePiece.Break
                }
            }
            "tab" -> emitBodyText("\t", frame.charState)
            "plain" -> frame.charState.resetPlain(defaultFontIndex)
            "b" -> frame.charState.bold = param != 0
            "i" -> frame.charState.italic = param != 0
            "ul", "ulw", "uldb", "uld", "ulth", "ulwave", "uldash" -> frame.charState.underline = param != 0
            "ulnone" -> frame.charState.underline = false
            "strike", "striked" -> frame.charState.strike = param != 0
            "v" -> frame.charState.hidden = param != 0
            "f" -> if (param != null) frame.charState.fontIndex = param
            "fs" -> if (param != null && param > 0) frame.charState.fontSizePt = param / 2f
            "cf" -> frame.charState.colorIndex = (param ?: 0).coerceAtLeast(0)
            "highlight" -> frame.charState.highlightIndex = (param ?: 0).coerceAtLeast(0)
            "cb" -> frame.charState.cbIndex = (param ?: 0).coerceAtLeast(0)
            "pard" -> frame.paraState.resetPard()
            "ql", "qj" -> frame.paraState.alignment = TableAlignment.None
            "qc" -> frame.paraState.alignment = TableAlignment.Center
            "qr" -> frame.paraState.alignment = TableAlignment.Right
            "li" -> frame.paraState.leftIndentTwips = param ?: 0
            "ri" -> frame.paraState.rightIndentTwips = param ?: 0
            "s" -> frame.paraState.styleIndex = param
            "ls" -> frame.paraState.lsId = (param ?: 0).coerceAtLeast(0)
            "ilvl" -> frame.paraState.ilvl = (param ?: 0).coerceIn(0, 8)
            "intbl" -> frame.paraState.inTable = param != 0
            "itap" -> {
                val lvl = (param ?: 1).coerceAtLeast(0)
                frame.paraState.itap = lvl
                if (lvl >= 2 && frame.paraState.inTable && !curCellHasNestedTable) {
                    losses.add(ImportLoss.NestedTables)
                    curCellHasNestedTable = true
                }
            }
            "brdrt", "brdrb" -> frame.paraState.hasBorder = true
            "trowd" -> {
                rowColDefs.clear()
                pendingMergedContinuation = false
            }
            "clmgf", "clvmgf" -> pendingMergedContinuation = false
            "clmrg", "clvmrg" -> pendingMergedContinuation = true
            "cellx" -> {
                rowColDefs += RtfColDef(isMergedContinuation = pendingMergedContinuation)
                pendingMergedContinuation = false
            }
            "nestcell", "nestrow" -> {
                if (!curCellHasNestedTable) {
                    losses.add(ImportLoss.NestedTables)
                    curCellHasNestedTable = true
                }
                if (curPieces.isNotEmpty() && !isParagraphTextEmptyAndBlank(curPieces)) {
                    curCellParas += buildRawPara(frame.paraState, forceInTable = true)
                }
                curPieces.clear()
                curMetas.clear()
            }
            "cell" -> finishOuterCell(frame.paraState)
            "row" -> finishOuterRow(frame.paraState)
            else -> handleSpecialCharWord(word)?.let { emitBodyText(it, frame.charState) }
        }
    }

    private fun handleSpecialCharWord(word: String): String? = when (word) {
        "emdash" -> "—"
        "endash" -> "–"
        "lquote" -> "‘"
        "rquote" -> "’"
        "ldblquote" -> "“"
        "rdblquote" -> "”"
        "bullet" -> "•"
        "enspace" -> "\u2002"
        "emspace" -> "\u2003"
        "qmspace" -> "\u2005"
        else -> null
    }

    private fun markEnclosingShpHasTextBox() {
        stack.lastOrNull { it.kind == RtfGroupKind.Shp }?.shpHasTextBox = true
    }

    private fun skipFallbackChars(count: Int) {
        var remaining = count
        while (remaining > 0 && pos < bytes.size) {
            val u = bytes[pos].toInt() and 0xFF
            if (u == '\r'.code || u == '\n'.code) {
                pos++
                continue
            }
            if (u == '{'.code || u == '}'.code) break
            if (u == '\\'.code) {
                if (pos + 3 < bytes.size &&
                    bytes[pos + 1] == '\''.code.toByte() &&
                    hexValue(bytes[pos + 2].toInt() and 0xFF) >= 0 &&
                    hexValue(bytes[pos + 3].toInt() and 0xFF) >= 0
                ) {
                    pos += 4
                    remaining--
                    continue
                }
                break
            }
            if (u >= 0x80) {
                val len = utf8SequenceLengthOrOne(bytes, pos)
                pos += len
                remaining--
            } else {
                pos++
                remaining--
            }
        }
    }

    private fun emitUnicodeUnit(codeUnit: Int?, frame: RtfGroupFrame) {
        if (codeUnit == null) {
            pendingHighSurrogate = -1
            return
        }
        if (codeUnit in 0xD800..0xDBFF) {
            pendingHighSurrogate = codeUnit
            return
        }
        if (codeUnit in 0xDC00..0xDFFF) {
            if (pendingHighSurrogate in 0xD800..0xDBFF) {
                val cp = 0x10000 + ((pendingHighSurrogate - 0xD800) shl 10) + (codeUnit - 0xDC00)
                pendingHighSurrogate = -1
                emitTextToCurrentDestination(codePointToString(cp))
            } else {
                pendingHighSurrogate = -1
            }
            return
        }
        pendingHighSurrogate = -1
        if (codeUnit == 0x2028) {
            if (frame.kind == RtfGroupKind.Normal || frame.kind == RtfGroupKind.FldRslt || frame.kind == RtfGroupKind.Shppict) {
                if (!frame.charState.hidden) curPieces += InlinePiece.Break
            } else {
                emitTextToCurrentDestination(" ")
            }
            return
        }
        if (codeUnit == 0x2029) {
            if (frame.kind == RtfGroupKind.Normal) {
                flushParagraph(frame.paraState)
            } else {
                emitTextToCurrentDestination(" ")
            }
            return
        }
        if (codeUnit < 0x20 && codeUnit != '\t'.code) return
        if (codeUnit in 0x7F..0x9F) return
        emitTextToCurrentDestination(codePointToString(codeUnit))
    }

    private fun readRawTextRun(): String {
        val sb = StringBuilder()
        while (pos < bytes.size) {
            val u = bytes[pos].toInt() and 0xFF
            if (u == '{'.code || u == '}'.code || u == '\\'.code || u == '\r'.code || u == '\n'.code) break
            if (u < 0x80) {
                pos++
                if (u >= 0x20 || u == '\t'.code) sb.append(u.toChar())
            } else {
                val cp = tryDecodeUtf8At(bytes, pos)
                if (cp != null) {
                    val (scalar, len) = cp
                    pos += len
                    if (scalar >= 0x20 && scalar !in 0x7F..0x9F) {
                        if (scalar == 0x2028) {
                            // Handled as inline break if in body; return text up to here and handle via break if needed.
                            sb.append('\u2028')
                        } else {
                            sb.append(codePointToString(scalar))
                        }
                    }
                } else {
                    pos++
                    sb.append(windows1252ByteToChar(u))
                }
            }
        }
        return sb.toString()
    }

    private fun emitTextToCurrentDestination(text: String) {
        val frame = currentFrame() ?: return
        when (frame.kind) {
            RtfGroupKind.FontTbl, RtfGroupKind.FontEntry -> {
                for (ch in text) {
                    if (ch == ';') {
                        commitPendingFont(frame)
                    } else {
                        frame.textBuf.append(ch)
                    }
                }
            }
            RtfGroupKind.ColorTbl -> {
                for (ch in text) {
                    if (ch == ';') {
                        if (frame.colorHasComponent) {
                            val rgb = ((frame.colorRed and 0xFF) shl 16) or
                                ((frame.colorGreen and 0xFF) shl 8) or
                                (frame.colorBlue and 0xFF)
                            colorTable += rgb
                        } else {
                            colorTable += null
                        }
                        frame.colorRed = 0
                        frame.colorGreen = 0
                        frame.colorBlue = 0
                        frame.colorHasComponent = false
                    }
                }
            }
            RtfGroupKind.StyleEntry, RtfGroupKind.InfoTitle,
            RtfGroupKind.PicPropSn, RtfGroupKind.PicPropSv -> {
                frame.textBuf.append(text)
            }
            RtfGroupKind.FldInst -> {
                fieldStack.lastOrNull()?.instrBuf?.append(text)
            }
            RtfGroupKind.HeaderFooter, RtfGroupKind.HeaderFooterSub -> {
                if (!frame.charState.hidden && text.any { !it.isWhitespace() }) {
                    stack.lastOrNull { it.kind == RtfGroupKind.HeaderFooter }?.headerHasText = true
                }
            }
            RtfGroupKind.Pict -> {
                if (frame.pictFormat == RtfPictFormat.Png || frame.pictFormat == RtfPictFormat.Jpg ||
                    frame.pictFormat == RtfPictFormat.Unknown
                ) {
                    for (ch in text) {
                        val nib = hexValue(ch.code)
                        if (nib >= 0) {
                            if (frame.pictHighNibble < 0) {
                                frame.pictHighNibble = nib
                            } else {
                                frame.pictBytes += ((frame.pictHighNibble shl 4) or nib).toByte()
                                frame.pictHighNibble = -1
                            }
                        }
                    }
                }
            }
            RtfGroupKind.Normal, RtfGroupKind.FldRslt, RtfGroupKind.Shppict -> {
                emitBodyText(text, frame.charState)
            }
            else -> Unit
        }
    }

    private fun emitBodyText(text: String, charState: RtfCharState) {
        if (charState.hidden || text.isEmpty()) return
        if ('\u2028' in text) {
            val parts = text.split('\u2028')
            for (idx in parts.indices) {
                if (idx > 0) curPieces += InlinePiece.Break
                if (parts[idx].isNotEmpty()) appendStyledText(parts[idx], charState)
            }
        } else {
            appendStyledText(text, charState)
        }
    }

    private fun appendStyledText(text: String, charState: RtfCharState) {
        val activeLink = fieldStack.asReversed().firstOrNull { it.inFldrslt }?.linkUrl
        val fontDef = charState.fontIndex?.let { fontTable[it] }
        val family = fontDef?.family
        val isMono = fontDef?.isModern == true || (family != null && isMonospaceFamily(family))
        val colour = if (activeLink != null) {
            null
        } else {
            colorTable.getOrNull(charState.colorIndex)?.let { rgb -> resolveOfficeRunColour(rgb, losses) }
        }
        val highlight = isHighlightActive(charState)
        val style = TextStyle(
            bold = charState.bold,
            italic = charState.italic,
            underline = charState.underline,
            strike = charState.strike,
            highlight = highlight,
            colour = colour,
            code = isMono,
            link = activeLink,
        )
        curPieces += InlinePiece.Text(text, style)
        curMetas += SizedRunMeta(
            text = text,
            bold = charState.bold,
            code = isMono,
            fontFamily = family,
            fontSizePt = charState.fontSizePt,
        )
    }

    private fun isHighlightActive(charState: RtfCharState): Boolean {
        val hlIdx = charState.highlightIndex
        if (hlIdx > 0) {
            if (hlIdx < colorTable.size) {
                val c = colorTable[hlIdx]
                if (c != null && !isWhiteRgb(c)) return true
            } else {
                return true
            }
        }
        val cbIdx = charState.cbIndex
        if (cbIdx > 0) {
            val c = colorTable.getOrNull(cbIdx)
            if (c != null && !isWhiteRgb(c)) return true
        }
        return false
    }

    private fun commitPendingFont(frame: RtfGroupFrame) {
        val id = frame.fontNum
        val family = frame.textBuf.toString().trim().trimEnd(';')
        if (id != null && family.isNotEmpty()) {
            fontTable[id] = RtfFontDef(
                family = family,
                isModern = frame.fontIsModern || isMonospaceFamily(family),
            )
        }
        frame.fontNum = null
        frame.fontIsModern = false
        frame.textBuf.clear()
    }

    private fun finalizePicture(frame: RtfGroupFrame) {
        when (frame.pictFormat) {
            RtfPictFormat.Png, RtfPictFormat.Jpg -> {
                val data = frame.pictBytes.toByteArray()
                val idx = pictures.add(data, suggestedName = null, losses = losses)
                if (idx != null) {
                    curPieces += InlinePiece.Picture(idx, frame.pictAltText.orEmpty())
                }
            }
            RtfPictFormat.Unsupported, RtfPictFormat.Unknown -> {
                losses.add(ImportLoss.PicturesNotKept)
            }
        }
    }

    private fun flushParagraph(paraState: RtfParaState) {
        if (paraState.inTable) {
            if (curPieces.isNotEmpty()) {
                curCellParas += buildRawPara(paraState, forceInTable = true)
            }
            curPieces.clear()
            curMetas.clear()
            return
        }
        flushPendingTable()
        if (curPieces.isNotEmpty() || paraState.hasBorder) {
            rawBlocks += OfficeRawBlock.Para(buildRawPara(paraState, forceInTable = false))
        }
        curPieces.clear()
        curMetas.clear()
    }

    private fun finishOuterCell(paraState: RtfParaState) {
        val colIdx = curRowCells.size
        val isMergedContinuation = rowColDefs.getOrNull(colIdx)?.isMergedContinuation == true
        if (isMergedContinuation) {
            losses.add(ImportLoss.MergedCells)
            curRowCells += OfficeRawCell(emptyList(), TableAlignment.None, hasNonEmptyContent = false)
        } else {
            if (curPieces.isNotEmpty()) {
                curCellParas += buildRawPara(paraState, forceInTable = true)
            }
            val hasContent = curCellParas.any { !isParagraphTextEmptyAndBlank(it.pieces) }
            val cellAlign = curCellParas.firstOrNull { !isParagraphTextEmptyAndBlank(it.pieces) }?.alignment
                ?: curCellParas.firstOrNull()?.alignment
                ?: paraState.alignment
            curRowCells += OfficeRawCell(curCellParas.toList(), cellAlign, hasContent)
        }
        curCellParas.clear()
        curCellHasNestedTable = false
        curPieces.clear()
        curMetas.clear()
    }

    private fun finishOuterRow(paraState: RtfParaState) {
        val hasTrailingVisiblePieces = curCellParas.isNotEmpty() ||
            curPieces.any { piece -> piece !is InlinePiece.Text || piece.text.any { !it.isWhitespace() } }
        if (hasTrailingVisiblePieces) {
            finishOuterCell(paraState)
        } else {
            curCellParas.clear()
            curCellHasNestedTable = false
            curPieces.clear()
            curMetas.clear()
        }
        if (curRowCells.isNotEmpty()) {
            curTableRows += curRowCells.toList()
            curRowCells.clear()
        }
    }

    private fun flushPendingTable() {
        if (curRowCells.isNotEmpty()) {
            curTableRows += curRowCells.toList()
            curRowCells.clear()
        }
        if (curTableRows.isNotEmpty()) {
            rawBlocks += OfficeRawBlock.Table(curTableRows.toList())
            curTableRows.clear()
        }
        curCellParas.clear()
        curCellHasNestedTable = false
    }

    private fun buildRawPara(paraState: RtfParaState, forceInTable: Boolean): OfficeRawPara {
        val inTbl = forceInTable || paraState.inTable
        val styleName = paraState.styleIndex?.let { paraStyles[it] }
        val explicitHeading = if (!inTbl) headingLevelFromStyleName(styleName) else null
        val isCodeStyle = !inTbl && explicitHeading == null && isCodeStyleName(styleName)
        val isQuoteStyle = !inTbl && explicitHeading == null && isQuoteStyleName(styleName)
        val isAppleQuote = !inTbl && explicitHeading == null &&
            isAppleBlockquoteIndents(paraState.leftIndentTwips, paraState.rightIndentTwips)

        val explicitList = if (!inTbl && explicitHeading == null && paraState.lsId > 0) {
            val listId = listOverrides[paraState.lsId]
            val levelDef = listId?.let { lid -> listTable[lid]?.get(paraState.ilvl) ?: listTable[lid]?.get(0) }
            OfficeListSpec(
                listKey = "rtfLs:${paraState.lsId}",
                level = paraState.ilvl.coerceIn(0, 7),
                kind = levelDef?.kind ?: ItemKind.Bullet,
                startNumber = levelDef?.start ?: 1,
            )
        } else {
            null
        }

        return OfficeRawPara(
            explicitHeadingLevel = explicitHeading,
            isCodeStyle = isCodeStyle,
            isQuoteStyle = isQuoteStyle,
            isAppleQuote = isAppleQuote,
            explicitList = explicitList,
            leftIndentTwips = paraState.leftIndentTwips,
            inTable = inTbl,
            hasBorderOrHr = !inTbl && paraState.hasBorder,
            checkboxCheckedHint = null,
            runsMeta = curMetas.toList(),
            pieces = curPieces.toList(),
            alignment = paraState.alignment,
        )
    }

    private fun finalizeOpenStateAtEof() {
        while (stack.isNotEmpty()) {
            val top = stack.last()
            val lastPara = top.paraState.copy()
            closeGroup()
            if (stack.isEmpty()) {
                flushParagraph(lastPara)
                flushPendingTable()
            }
        }
        flushPendingTable()
        if (curPieces.isNotEmpty()) {
            flushParagraph(RtfParaState())
            flushPendingTable()
        }
    }
}

private fun hexValue(b: Int): Int = when (b) {
    in '0'.code..'9'.code -> b - '0'.code
    in 'a'.code..'f'.code -> b - 'a'.code + 10
    in 'A'.code..'F'.code -> b - 'A'.code + 10
    else -> -1
}

private fun utf8SequenceLengthOrOne(bytes: ByteArray, index: Int): Int {
    return tryDecodeUtf8At(bytes, index)?.second ?: 1
}

private fun tryDecodeUtf8At(bytes: ByteArray, index: Int): Pair<Int, Int>? {
    if (index >= bytes.size) return null
    val b0 = bytes[index].toInt() and 0xFF
    return when {
        b0 in 0xC2..0xDF -> {
            if (index + 1 >= bytes.size) return null
            val b1 = bytes[index + 1].toInt() and 0xFF
            if ((b1 and 0xC0) != 0x80) return null
            val cp = ((b0 and 0x1F) shl 6) or (b1 and 0x3F)
            cp to 2
        }
        b0 in 0xE0..0xEF -> {
            if (index + 2 >= bytes.size) return null
            val b1 = bytes[index + 1].toInt() and 0xFF
            val b2 = bytes[index + 2].toInt() and 0xFF
            if ((b1 and 0xC0) != 0x80 || (b2 and 0xC0) != 0x80) return null
            val cp = ((b0 and 0x0F) shl 12) or ((b1 and 0x3F) shl 6) or (b2 and 0x3F)
            if (cp < 0x800 || cp in 0xD800..0xDFFF) return null
            cp to 3
        }
        b0 in 0xF0..0xF4 -> {
            if (index + 3 >= bytes.size) return null
            val b1 = bytes[index + 1].toInt() and 0xFF
            val b2 = bytes[index + 2].toInt() and 0xFF
            val b3 = bytes[index + 3].toInt() and 0xFF
            if ((b1 and 0xC0) != 0x80 || (b2 and 0xC0) != 0x80 || (b3 and 0xC0) != 0x80) return null
            val cp = ((b0 and 0x07) shl 18) or ((b1 and 0x3F) shl 12) or ((b2 and 0x3F) shl 6) or (b3 and 0x3F)
            if (cp < 0x10000 || cp > 0x10FFFF) return null
            cp to 4
        }
        else -> null
    }
}
