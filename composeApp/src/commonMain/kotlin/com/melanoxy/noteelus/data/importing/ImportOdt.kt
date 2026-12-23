package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipProblem
import com.melanoxy.noteelus.core.platform.ZipProblemKind
import kotlin.math.roundToInt

private const val MAX_ODT_STYLE_DEPTH = 16
private const val ODT_MAX_COLUMN_WIDTH = 1_000
private const val ODT_MAX_ROW_REPEATS = 10_000
private const val ODT_MAX_SPACE_RUN = 100

internal fun readOdt(
    archive: ZipArchive,
    room: Long,
    zipByteSize: Long = 0L,
): ImportOutcome {
    if (room <= 0L) return ImportRefused(ImportRefusal.TooBig)

    val entries = buildNormalizedEntryMap(archive)
    val budget = OfficeZipBudget(room = room, zipByteSize = zipByteSize)
    val nodeBudget = xmlNodeBudget(room)

    val mimetypeEntry = entries["mimetype"] ?: return ImportRefused(ImportRefusal.Unreadable)
    if (mimetypeEntry.size > OFFICE_XML_PART_MAX_BYTES) return ImportRefused(ImportRefusal.TooBig)
    val mimeBytes = try {
        mimetypeEntry.bytes()
    } catch (e: ZipProblem) {
        return ImportRefused(
            when (e.kind) {
                ZipProblemKind.TooBig -> ImportRefusal.TooBig
                ZipProblemKind.Unreadable, ZipProblemKind.Unsafe -> ImportRefusal.Unreadable
            }
        )
    }
    val mime = decodeStrictUtf8OrNull(mimeBytes)?.trim()?.lowercase()
    if (mime != "application/vnd.oasis.opendocument.text" &&
        mime != "application/vnd.oasis.opendocument.text-template"
    ) {
        return ImportRefused(ImportRefusal.Unreadable)
    }

    val contentEntry = entries["content.xml"] ?: return ImportRefused(ImportRefusal.Unreadable)
    val contentDoc = when (val res = readRequiredXmlPart(contentEntry, budget, nodeBudget)) {
        is XmlPartResult.Ok -> res.doc
        is XmlPartResult.Refuse -> return ImportRefused(res.why)
    }

    val stylesDoc = entries["styles.xml"]?.let { entry ->
        when (val res = readOptionalXmlPart(entry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> res.doc
            OptionalXmlResult.Skipped -> null
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }

    val metaDoc = entries["meta.xml"]?.let { entry ->
        when (val res = readOptionalXmlPart(entry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> res.doc
            OptionalXmlResult.Skipped -> null
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }

    val losses = LossCounter()
    val pictures = PictureCollector()

    val styleRegistry = parseOdtStylesAndFonts(stylesDoc?.root, contentDoc.root)
    stylesDoc?.root?.let { countOdtMasterHeadersAndFooters(it, losses) }

    val textBody = contentDoc.root
        .firstElement("body")
        ?.firstElement("text")
        ?: return ImportRefused(ImportRefusal.Empty)

    val parser = OdtBodyParser(
        entries = entries,
        budget = budget,
        styles = styleRegistry,
        losses = losses,
        pictures = pictures,
    )
    parser.parseOfficeText(textBody)?.let { return ImportRefused(it) }

    val blocks = assembleOfficeBlocks(
        rawBlocks = parser.rawBlocks,
        defaultFontFamily = styleRegistry.defaultFontFamily,
        defaultFontSizePt = styleRegistry.defaultFontSizePt ?: 11f,
        allowLiteralLists = false,
        allowCheckboxGlyphs = false,
        losses = losses,
    )
    if (blocks.isEmpty()) return ImportRefused(ImportRefusal.Empty)

    val metaTitle = metaDoc?.root?.let(::extractOdtMetaTitle)
    val title = metaTitle ?: firstHeadingText(blocks)
    return ImportedNote(
        ImportedDocument(
            title = title,
            pictures = pictures.pictures,
            readerLosses = losses.snapshot(),
            blocks = blocks,
        )
    )
}

private data class OdtFontFace(
    val family: String?,
    val isModern: Boolean,
)

private data class OdtTextProps(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strike: Boolean? = null,
    val colourRgb: Int? = null,
    val highlight: Boolean? = null,
    val fontSizePt: Float? = null,
    val fontName: String? = null,
    val fontFamily: String? = null,
    val hidden: Boolean? = null,
) {
    fun mergeOver(base: OdtTextProps): OdtTextProps = OdtTextProps(
        bold = bold ?: base.bold,
        italic = italic ?: base.italic,
        underline = underline ?: base.underline,
        strike = strike ?: base.strike,
        colourRgb = colourRgb ?: base.colourRgb,
        highlight = highlight ?: base.highlight,
        fontSizePt = fontSizePt ?: base.fontSizePt,
        fontName = fontName ?: base.fontName,
        fontFamily = fontFamily ?: base.fontFamily,
        hidden = hidden ?: base.hidden,
    )
}

private data class OdtParaProps(
    val alignment: TableAlignment? = null,
    val borderTopOrBottom: Boolean? = null,
    val pageBreak: Boolean = false,
    val leftIndentTwips: Int? = null,
    val rightIndentTwips: Int? = null,
) {
    fun mergeOver(base: OdtParaProps): OdtParaProps = OdtParaProps(
        alignment = alignment ?: base.alignment,
        borderTopOrBottom = borderTopOrBottom ?: base.borderTopOrBottom,
        pageBreak = pageBreak || base.pageBreak,
        leftIndentTwips = leftIndentTwips ?: base.leftIndentTwips,
        rightIndentTwips = rightIndentTwips ?: base.rightIndentTwips,
    )
}

private data class OdtStyleDef(
    val name: String,
    val displayName: String?,
    val family: String?,
    val parentName: String?,
    val para: OdtParaProps,
    val text: OdtTextProps,
)

private data class ResolvedOdtStyle(
    val names: List<String>,
    val para: OdtParaProps,
    val text: OdtTextProps,
)

private data class OdtListLevelSpec(
    val kind: ItemKind,
    val start: Int,
)

private class OdtStyleRegistry(
    val fontFaces: Map<String, OdtFontFace>,
    val defaultFontFamily: String?,
    val defaultFontSizePt: Float?,
    val defaultPara: OdtParaProps,
    val defaultText: OdtTextProps,
    private val resolved: Map<String, ResolvedOdtStyle>,
    private val listStyles: Map<String, Map<Int, OdtListLevelSpec>>,
) {
    fun style(name: String?): ResolvedOdtStyle? = name?.let { resolved[it] }

    fun listLevel(styleName: String?, levelZeroBased: Int): OdtListLevelSpec {
        val odtLevel = levelZeroBased + 1
        val found = styleName?.let { listStyles[it]?.get(odtLevel) }
        return found ?: OdtListLevelSpec(kind = ItemKind.Bullet, start = 1)
    }

    fun resolveFont(textProps: OdtTextProps): Pair<String?, Boolean> {
        val face = textProps.fontName?.let { fontFaces[it] }
        val family = face?.family ?: textProps.fontFamily ?: textProps.fontName
        val isMono = face?.isModern == true || (family != null && isMonospaceFamily(family))
        return family to isMono
    }
}

private fun parseOdtStylesAndFonts(stylesRoot: XmlElement?, contentRoot: XmlElement): OdtStyleRegistry {
    val fontFaces = LinkedHashMap<String, OdtFontFace>()
    stylesRoot?.firstElement("font-face-decls")?.let { collectFontFaces(it, fontFaces) }
    contentRoot.firstElement("font-face-decls")?.let { collectFontFaces(it, fontFaces) }

    var defaultPara = OdtParaProps()
    var defaultText = OdtTextProps()
    stylesRoot?.firstElement("styles")?.elementsNamed("default-style")?.forEach { ds ->
        if (attrByLocal(ds, "family").equals("paragraph", ignoreCase = true)) {
            ds.firstElement("paragraph-properties")?.let { defaultPara = parseOdtParaProps(it) }
            ds.firstElement("text-properties")?.let { defaultText = parseOdtTextProps(it) }
        }
    }

    val rawStyles = LinkedHashMap<String, OdtStyleDef>()
    val listStyles = LinkedHashMap<String, Map<Int, OdtListLevelSpec>>()

    stylesRoot?.firstElement("styles")?.let { collectStylesFromContainer(it, rawStyles, listStyles) }
    stylesRoot?.firstElement("automatic-styles")?.let { collectStylesFromContainer(it, rawStyles, listStyles) }
    contentRoot.firstElement("automatic-styles")?.let { collectStylesFromContainer(it, rawStyles, listStyles) }

    // Default paragraph style named "Standard" acts as base font size if no run/style overrides it.
    val resolved = HashMap<String, ResolvedOdtStyle>(rawStyles.size)
    for (name in rawStyles.keys) {
        val chain = ArrayList<OdtStyleDef>()
        val visited = HashSet<String>()
        var current: String? = name
        var steps = 0
        while (current != null && steps < MAX_ODT_STYLE_DEPTH && visited.add(current)) {
            val def = rawStyles[current] ?: break
            chain += def
            current = def.parentName
            steps++
        }
        val names = ArrayList<String>(chain.size * 2)
        for (def in chain) {
            names += def.name
            if (def.displayName != null) names += def.displayName
        }
        // Only paragraph styles inherit document default-style properties; text span styles leave unset attributes null so they inherit from their enclosing paragraph.
        val isParagraphFamily = chain.firstOrNull()?.family == "paragraph"
        var accPara = if (isParagraphFamily) defaultPara else OdtParaProps()
        var accText = if (isParagraphFamily) defaultText else OdtTextProps()
        for (idx in chain.lastIndex downTo 0) {
            val def = chain[idx]
            accPara = def.para.mergeOver(accPara)
            accText = def.text.mergeOver(accText)
        }
        resolved[name] = ResolvedOdtStyle(names = names, para = accPara, text = accText)
    }

    val defaultFaceFamily = defaultText.fontName?.let { fontFaces[it]?.family ?: it } ?: defaultText.fontFamily
    val standardStyle = resolved["Standard"]
    val effectiveDefaultFont = defaultFaceFamily
        ?: standardStyle?.text?.let { st ->
            st.fontName?.let { fontFaces[it]?.family ?: it } ?: st.fontFamily
        }
    val effectiveDefaultSize = defaultText.fontSizePt ?: standardStyle?.text?.fontSizePt

    return OdtStyleRegistry(
        fontFaces = fontFaces,
        defaultFontFamily = effectiveDefaultFont,
        defaultFontSizePt = effectiveDefaultSize,
        defaultPara = defaultPara,
        defaultText = defaultText,
        resolved = resolved,
        listStyles = listStyles,
    )
}

private fun collectFontFaces(decls: XmlElement, out: MutableMap<String, OdtFontFace>) {
    for (ff in decls.elementsNamed("font-face")) {
        val name = attrByLocal(ff, "name")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val rawFam = attrByLocal(ff, "font-family")?.trim()
            ?.removeSurrounding("'")
            ?.removeSurrounding("\"")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val generic = attrByLocal(ff, "font-family-generic")?.trim()?.lowercase()
        out[name] = OdtFontFace(family = rawFam, isModern = generic == "modern")
    }
}

private fun collectStylesFromContainer(
    container: XmlElement,
    stylesOut: MutableMap<String, OdtStyleDef>,
    listStylesOut: MutableMap<String, Map<Int, OdtListLevelSpec>>,
) {
    for (child in container.elements()) {
        when (child.localName) {
            "style" -> {
                val name = attrByLocal(child, "name") ?: continue
                val family = attrByLocal(child, "family")?.trim()?.lowercase()
                if (family != null && family != "paragraph" && family != "text") continue
                val displayName = attrByLocal(child, "display-name")
                val parent = attrByLocal(child, "parent-style-name")
                val para = child.firstElement("paragraph-properties")?.let(::parseOdtParaProps) ?: OdtParaProps()
                val text = child.firstElement("text-properties")?.let(::parseOdtTextProps) ?: OdtTextProps()
                stylesOut[name] = OdtStyleDef(name, displayName, family, parent, para, text)
            }
            "list-style" -> {
                val name = attrByLocal(child, "name") ?: continue
                val lvls = HashMap<Int, OdtListLevelSpec>()
                for (lvl in child.elements()) {
                    val lvlNum = attrByLocal(lvl, "level")?.toIntOrNull() ?: continue
                    when (lvl.localName) {
                        "list-level-style-bullet", "list-level-style-image" -> {
                            lvls[lvlNum] = OdtListLevelSpec(kind = ItemKind.Bullet, start = 1)
                        }
                        "list-level-style-number" -> {
                            val start = attrByLocal(lvl, "start-value")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            lvls[lvlNum] = OdtListLevelSpec(kind = ItemKind.Numbered, start = start)
                        }
                    }
                }
                listStylesOut[name] = lvls
            }
        }
    }
}

private fun parseOdtTextProps(el: XmlElement): OdtTextProps {
    var bold: Boolean? = null
    var italic: Boolean? = null
    var underline: Boolean? = null
    var strike: Boolean? = null
    var colourRgb: Int? = null
    var highlight: Boolean? = null
    var fontSizePt: Float? = null
    var fontName: String? = null
    var fontFamily: String? = null
    var hidden: Boolean? = null

    attrByLocal(el, "font-weight")?.trim()?.lowercase()?.let { w ->
        bold = when {
            w == "bold" || w == "bolder" -> true
            w == "normal" || w == "lighter" -> false
            else -> w.toIntOrNull()?.let { it >= 600 }
        }
    }
    attrByLocal(el, "font-style")?.trim()?.lowercase()?.let { st ->
        italic = when (st) {
            "italic", "oblique" -> true
            "normal" -> false
            else -> null
        }
    }
    attrByLocal(el, "text-underline-style")?.trim()?.lowercase()?.let { u ->
        underline = u != "none"
    }
    attrByLocal(el, "text-line-through-style")?.trim()?.lowercase()?.let { s ->
        strike = s != "none"
    }
    attrByLocal(el, "color")?.let { c ->
        parseHexRgb24(c)?.let { colourRgb = it }
    }
    attrByLocal(el, "background-color")?.trim()?.lowercase()?.let { bg ->
        highlight = when (bg) {
            "transparent" -> false
            else -> parseHexRgb24(bg)?.let { !isWhiteRgb(it) } ?: false
        }
    }
    attrByLocal(el, "font-size")?.let { sz ->
        decodeCssLengthToPt(sz)?.let { fontSizePt = it }
    }
    attrByLocal(el, "font-name")?.trim()?.takeIf { it.isNotEmpty() }?.let { fontName = it }
    attrByLocal(el, "font-family")?.trim()?.removeSurrounding("'")?.removeSurrounding("\"")
        ?.takeIf { it.isNotEmpty() }?.let { fontFamily = it }
    attrByLocal(el, "display")?.trim()?.lowercase()?.let { disp ->
        hidden = disp == "none"
    }

    return OdtTextProps(
        bold = bold,
        italic = italic,
        underline = underline,
        strike = strike,
        colourRgb = colourRgb,
        highlight = highlight,
        fontSizePt = fontSizePt,
        fontName = fontName,
        fontFamily = fontFamily,
        hidden = hidden,
    )
}

private fun parseOdtParaProps(el: XmlElement): OdtParaProps {
    val alignment = attrByLocal(el, "text-align")?.trim()?.lowercase()?.let { align ->
        when (align) {
            "center" -> TableAlignment.Center
            "end", "right" -> TableAlignment.Right
            else -> TableAlignment.None
        }
    }
    val borderTop = attrByLocal(el, "border-top")?.let(::isOdtBorderActive) == true
    val borderBottom = attrByLocal(el, "border-bottom")?.let(::isOdtBorderActive) == true
    val border = if (borderTop || borderBottom) true else null

    val breakBefore = attrByLocal(el, "break-before")?.trim()?.lowercase()
    val breakAfter = attrByLocal(el, "break-after")?.trim()?.lowercase()
    val pageBreak = breakBefore == "page" || breakBefore == "column" ||
        breakAfter == "page" || breakAfter == "column"

    val leftIndentTwips = parseOdtLengthToTwips(attrByLocal(el, "margin-left"))
    val rightIndentTwips = parseOdtLengthToTwips(attrByLocal(el, "margin-right"))

    return OdtParaProps(
        alignment = alignment,
        borderTopOrBottom = border,
        pageBreak = pageBreak,
        leftIndentTwips = leftIndentTwips,
        rightIndentTwips = rightIndentTwips,
    )
}

private fun parseOdtLengthToTwips(raw: String?): Int? {
    val s = raw?.trim()?.lowercase() ?: return null
    val pt = when {
        s.endsWith("pt") -> s.removeSuffix("pt").trim().toFloatOrNull()
        s.endsWith("in") -> s.removeSuffix("in").trim().toFloatOrNull()?.times(72f)
        s.endsWith("cm") -> s.removeSuffix("cm").trim().toFloatOrNull()?.times(72f / 2.54f)
        s.endsWith("mm") -> s.removeSuffix("mm").trim().toFloatOrNull()?.times(72f / 25.4f)
        else -> s.toFloatOrNull()
    } ?: return null
    if (!pt.isFinite()) return null
    return (pt * 20f).roundToInt()
}

private fun isOdtBorderActive(raw: String): Boolean {
    val norm = raw.trim().lowercase()
    return norm.isNotEmpty() && norm != "none" && !norm.startsWith("none ")
}

private fun extractOdtMetaTitle(root: XmlElement): String? =
    root.firstElement("meta")?.firstElement("title")?.textContent()?.trim()?.takeIf { it.isNotEmpty() }

private fun countOdtMasterHeadersAndFooters(stylesRoot: XmlElement, losses: LossCounter) {
    val masterStyles = stylesRoot.firstElement("master-styles") ?: return
    val headerFooterNames = setOf(
        "header", "header-left", "header-first",
        "footer", "footer-left", "footer-first",
    )
    for (page in masterStyles.elementsNamed("master-page")) {
        for (child in page.elements()) {
            if (child.localName in headerFooterNames) {
                if (attrByLocal(child, "display").equals("false", ignoreCase = true)) continue
                if (child.textContent().isNotBlank()) {
                    losses.add(ImportLoss.HeadersAndFooters)
                }
            }
        }
    }
}

private class OdtBodyParser(
    private val entries: Map<String, ZipArchive.Entry>,
    private val budget: OfficeZipBudget,
    private val styles: OdtStyleRegistry,
    private val losses: LossCounter,
    private val pictures: PictureCollector,
) {
    val rawBlocks = ArrayList<OfficeRawBlock>()
    private var listCounter = 0
    private val cachedPictures = HashMap<String, ByteArray?>()

    fun parseOfficeText(officeText: XmlElement): ImportRefusal? {
        return walkBlockChildren(officeText)
    }

    private fun walkBlockChildren(container: XmlElement): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "tracked-changes" -> {
                    val regions = child.elementsNamed("changed-region")
                    if (regions.isNotEmpty()) {
                        losses.add(ImportLoss.TrackedChanges, regions.size)
                    }
                }
                "section", "index-body", "table-of-content", "index-title" -> {
                    walkBlockChildren(child)?.let { return it }
                }
                "h" -> parseParagraphOrHeading(child, isHeadingEl = true, inTable = false, explicitList = null)?.let {
                    if (it.second != null) return it.second
                    it.first?.let { para -> rawBlocks += OfficeRawBlock.Para(para) }
                }
                "p" -> parseParagraphOrHeading(child, isHeadingEl = false, inTable = false, explicitList = null)?.let {
                    if (it.second != null) return it.second
                    it.first?.let { para -> rawBlocks += OfficeRawBlock.Para(para) }
                }
                "list" -> walkListElement(child, level = 0, inheritedStyleName = null, listKey = "odtList:${++listCounter}")
                    ?.let { return it }
                "table" -> parseTableElement(child)?.let { (tbl, err) ->
                    if (err != null) return err
                    if (tbl != null) rawBlocks += tbl
                }
                "frame" -> {
                    val framePieces = ArrayList<InlinePiece>()
                    val frameMetas = ArrayList<SizedRunMeta>()
                    handleFrame(child, activeLink = null, baseTextProps = styles.defaultText, pieces = framePieces, metas = frameMetas)
                        ?.let { return it }
                    if (framePieces.isNotEmpty()) {
                        rawBlocks += OfficeRawBlock.Para(
                            OfficeRawPara(
                                explicitHeadingLevel = null,
                                isCodeStyle = false,
                                isQuoteStyle = false,
                                isAppleQuote = false,
                                explicitList = null,
                                leftIndentTwips = null,
                                inTable = false,
                                hasBorderOrHr = false,
                                checkboxCheckedHint = null,
                                runsMeta = frameMetas,
                                pieces = framePieces,
                                alignment = TableAlignment.None,
                            )
                        )
                    }
                }
                "g", "custom-shape", "plugin" -> losses.add(ImportLoss.Drawings)
            }
        }
        return null
    }

    private fun walkListElement(
        listEl: XmlElement,
        level: Int,
        inheritedStyleName: String?,
        listKey: String,
    ): ImportRefusal? {
        val styleName = attrByLocal(listEl, "style-name") ?: inheritedStyleName
        val clampedLevel = level.coerceIn(0, 8)
        for (itemEl in listEl.elements()) {
            val isHeader = itemEl.localName == "list-header"
            if (itemEl.localName != "list-item" && !isHeader) continue
            val levelSpec = if (isHeader) {
                OdtListLevelSpec(ItemKind.Bullet, 1)
            } else {
                styles.listLevel(styleName, clampedLevel)
            }
            val startOverride = attrByLocal(itemEl, "start-value")?.toIntOrNull()?.coerceAtLeast(1)

            val itemPieces = ArrayList<InlinePiece>()
            val itemMetas = ArrayList<SizedRunMeta>()
            var itemHasContent = false
            var emittedItemPara = false

            fun flushItemPieces() {
                if (itemPieces.isEmpty()) return
                val listSpec = OfficeListSpec(
                    listKey = listKey,
                    level = clampedLevel,
                    kind = levelSpec.kind,
                    startNumber = startOverride ?: levelSpec.start,
                )
                rawBlocks += OfficeRawBlock.Para(
                    OfficeRawPara(
                        explicitHeadingLevel = null,
                        isCodeStyle = false,
                        isQuoteStyle = false,
                        isAppleQuote = false,
                        explicitList = listSpec,
                        leftIndentTwips = null,
                        inTable = false,
                        hasBorderOrHr = false,
                        checkboxCheckedHint = null,
                        runsMeta = itemMetas.toList(),
                        pieces = itemPieces.toList(),
                        alignment = TableAlignment.None,
                    )
                )
                itemPieces.clear()
                itemMetas.clear()
                emittedItemPara = true
            }

            for (child in itemEl.elements()) {
                when (child.localName) {
                    "p", "h" -> {
                        val (para, err) = parseParagraphOrHeading(
                            child,
                            isHeadingEl = false,
                            inTable = false,
                            explicitList = OfficeListSpec(
                                listKey = listKey,
                                level = clampedLevel,
                                kind = levelSpec.kind,
                                startNumber = startOverride ?: levelSpec.start,
                            ),
                        ) ?: continue
                        if (err != null) return err
                        if (para != null && para.pieces.isNotEmpty()) {
                            if (itemHasContent && itemPieces.isNotEmpty()) {
                                itemPieces += InlinePiece.Break
                            }
                            itemPieces += para.pieces
                            itemMetas += para.runsMeta
                            itemHasContent = true
                        }
                    }
                    "list" -> {
                        flushItemPieces()
                        walkListElement(child, level = level + 1, inheritedStyleName = styleName, listKey = listKey)
                            ?.let { return it }
                    }
                }
            }
            if (!emittedItemPara || itemPieces.isNotEmpty()) {
                flushItemPieces()
            }
        }
        return null
    }

    private fun parseParagraphOrHeading(
        el: XmlElement,
        isHeadingEl: Boolean,
        inTable: Boolean,
        explicitList: OfficeListSpec?,
    ): Pair<OfficeRawPara?, ImportRefusal?>? {
        val styleName = attrByLocal(el, "style-name")
        val resolved = styles.style(styleName)
        val paraProps = resolved?.para ?: styles.defaultPara
        val textBase = resolved?.text ?: styles.defaultText

        if (paraProps.pageBreak) {
            losses.add(ImportLoss.PageLayout)
        }

        val styleNames = resolved?.names.orEmpty() + listOfNotNull(styleName)
        val explicitHeadingLevel = if (isHeadingEl) {
            attrByLocal(el, "outline-level")?.toIntOrNull()?.coerceIn(1, 6) ?: 1
        } else {
            styleNames.firstNotNullOfOrNull { headingLevelFromStyleName(it) }
        }
        val isCodeStyle = !isHeadingEl && styleNames.any { isCodeStyleName(it) }
        val isQuoteStyle = !isHeadingEl && styleNames.any { isQuoteStyleName(it) }

        val pieces = ArrayList<InlinePiece>()
        val metas = ArrayList<SizedRunMeta>()

        fun emitText(raw: String, effectiveProps: OdtTextProps, activeLink: String?) {
            if (raw.isEmpty()) return
            val (family, isMono) = styles.resolveFont(effectiveProps)
            val colour = if (activeLink != null) {
                null
            } else {
                effectiveProps.colourRgb?.let { resolveOfficeRunColour(it, losses) }
            }
            pieces += InlinePiece.Text(
                text = raw,
                style = TextStyle(
                    bold = effectiveProps.bold == true,
                    italic = effectiveProps.italic == true,
                    underline = effectiveProps.underline == true,
                    strike = effectiveProps.strike == true,
                    highlight = effectiveProps.highlight == true,
                    colour = colour,
                    code = isMono,
                    link = activeLink,
                ),
            )
            metas += SizedRunMeta(
                text = raw,
                bold = effectiveProps.bold == true,
                code = isMono,
                fontFamily = family,
                fontSizePt = effectiveProps.fontSizePt,
            )
        }

        fun walkInlineChildren(node: XmlElement, parentProps: OdtTextProps, activeLink: String?): ImportRefusal? {
            if (parentProps.hidden == true) return null
            for (childNode in node.children) {
                when (childNode) {
                    is XmlText -> emitText(childNode.text, parentProps, activeLink)
                    is XmlElement -> when (childNode.localName) {
                        "span" -> {
                            val spanStyle = styles.style(attrByLocal(childNode, "style-name"))?.text ?: OdtTextProps()
                            val merged = spanStyle.mergeOver(parentProps)
                            if (merged.hidden == true) continue
                            walkInlineChildren(childNode, merged, activeLink)?.let { return it }
                        }
                        "a" -> {
                            val href = attrByLocal(childNode, "href")
                            val linkStyle = styles.style(attrByLocal(childNode, "style-name"))?.text ?: OdtTextProps()
                            val merged = linkStyle.mergeOver(parentProps)
                            if (merged.hidden == true) continue
                            walkInlineChildren(childNode, merged, href ?: activeLink)?.let { return it }
                        }
                        "s" -> {
                            val count = (attrByLocal(childNode, "c")?.toIntOrNull() ?: 1).coerceIn(1, ODT_MAX_SPACE_RUN)
                            emitText(" ".repeat(count), parentProps, activeLink)
                        }
                        "tab" -> emitText("\t", parentProps, activeLink)
                        "line-break" -> pieces += InlinePiece.Break
                        "soft-page-break", "bookmark", "bookmark-start", "bookmark-end",
                        "reference-mark", "reference-mark-start", "reference-mark-end",
                        "change", "change-start", "change-end", "annotation-end" -> Unit
                        "note" -> losses.add(ImportLoss.Footnotes)
                        "annotation" -> losses.add(ImportLoss.Comments)
                        "frame" -> handleFrame(childNode, activeLink, parentProps, pieces, metas)?.let { return it }
                        "g", "custom-shape", "plugin" -> losses.add(ImportLoss.Drawings)
                        else -> walkInlineChildren(childNode, parentProps, activeLink)?.let { return it }
                    }
                }
            }
            return null
        }

        if (textBase.hidden != true) {
            walkInlineChildren(el, textBase, activeLink = null)?.let { return null to it }
        }

        val isAppleQuote = !isHeadingEl && !inTable &&
            isAppleBlockquoteIndents(paraProps.leftIndentTwips, paraProps.rightIndentTwips)

        val rawPara = OfficeRawPara(
            explicitHeadingLevel = explicitHeadingLevel,
            isCodeStyle = isCodeStyle,
            isQuoteStyle = isQuoteStyle,
            isAppleQuote = isAppleQuote,
            explicitList = explicitList,
            leftIndentTwips = paraProps.leftIndentTwips,
            inTable = inTable,
            hasBorderOrHr = paraProps.borderTopOrBottom == true,
            checkboxCheckedHint = null,
            runsMeta = metas,
            pieces = pieces,
            alignment = paraProps.alignment ?: TableAlignment.None,
        )
        return rawPara to null
    }

    private fun handleFrame(
        frame: XmlElement,
        activeLink: String?,
        baseTextProps: OdtTextProps,
        pieces: MutableList<InlinePiece>,
        metas: MutableList<SizedRunMeta>,
    ): ImportRefusal? {
        val alt = frame.firstElement("title")?.textContent()?.trim()?.takeIf { it.isNotEmpty() }
            ?: frame.firstElement("desc")?.textContent()?.trim()?.takeIf { it.isNotEmpty() }
            ?: ""

        if (frame.firstElement("text-box") != null) {
            losses.add(ImportLoss.TextBoxes)
            return null
        }

        val obj = frame.firstElement("object") ?: frame.firstElement("object-ole")
        if (obj != null) {
            if (obj.elementsNamed("math", recursive = true).isNotEmpty()) {
                losses.add(ImportLoss.Formulas)
            } else {
                losses.add(ImportLoss.Drawings)
            }
            return null
        }

        val img = frame.firstElement("image")
        if (img != null) {
            val binaryData = img.firstElement("binary-data")
            if (binaryData != null) {
                val decoded = decodeBase64OrNull(binaryData.textContent())
                if (decoded == null) {
                    losses.add(ImportLoss.PicturesNotKept)
                    return null
                }
                val idx = pictures.add(decoded, alt.takeIf { it.isNotEmpty() }, losses) ?: return null
                pieces += InlinePiece.Picture(idx, alt)
                return null
            }

            val href = attrByLocal(img, "href")?.trim()
            if (href.isNullOrEmpty()) {
                losses.add(ImportLoss.PicturesNotKept)
                return null
            }
            if (href.startsWith("http://", ignoreCase = true) || href.startsWith("https://", ignoreCase = true)) {
                losses.add(ImportLoss.RemotePictures)
                val label = alt.ifEmpty { href }
                pieces += InlinePiece.Text(label, TextStyle(link = href))
                metas += SizedRunMeta(
                    text = label,
                    bold = false,
                    code = false,
                    fontFamily = baseTextProps.fontName,
                    fontSizePt = baseTextProps.fontSizePt,
                )
                return null
            }

            if (pictures.pictures.size >= MAX_IMPORTED_PICTURES) {
                losses.add(ImportLoss.CutShort)
                return null
            }
            val resolvedPath = resolveRelativeZipPath("", href)
            val entry = resolvedPath?.let { entries[it] }
            if (entry == null) {
                losses.add(ImportLoss.PicturesNotKept)
                return null
            }
            val bytes = cachedPictures[resolvedPath] ?: run {
                if (!budget.tryReservePicture(entry)) return ImportRefusal.TooBig
                val loaded = try {
                    entry.bytes()
                } catch (e: ZipProblem) {
                    if (e.kind == ZipProblemKind.TooBig) return ImportRefusal.TooBig
                    null
                }
                cachedPictures[resolvedPath] = loaded
                loaded
            }
            if (bytes == null) {
                losses.add(ImportLoss.PicturesNotKept)
                return null
            }
            val nameHint = resolvedPath.substringAfterLast('/')
            val idx = pictures.add(bytes, nameHint, losses) ?: return null
            pieces += InlinePiece.Picture(idx, alt)
            return null
        }

        losses.add(ImportLoss.Drawings)
        return null
    }

    private fun parseTableElement(tbl: XmlElement): Pair<OfficeRawBlock.Table?, ImportRefusal?>? {
        val declaredWidth = computeDeclaredColumnWidth(tbl)
        val rows = ArrayList<List<OfficeRawCell>>()
        var pendingEmptyRows = 0

        fun collectRowElements(container: XmlElement, out: MutableList<XmlElement>) {
            for (child in container.elements()) {
                when (child.localName) {
                    "table-row" -> out += child
                    "table-header-rows", "table-rows", "table-row-group" -> collectRowElements(child, out)
                }
            }
        }

        val rowElements = ArrayList<XmlElement>()
        collectRowElements(tbl, rowElements)
        for (rowEl in rowElements) {
            if (rows.size >= ODT_MAX_ROW_REPEATS) break
            val rowRepeat = (attrByLocal(rowEl, "number-rows-repeated")?.toIntOrNull() ?: 1)
                .coerceIn(1, ODT_MAX_ROW_REPEATS)
            val (cells, err) = parseTableRow(rowEl, declaredWidth)
            if (err != null) return null to err
            if (cells.isEmpty()) continue

            val isRowEmpty = cells.all { !it.hasNonEmptyContent }
            if (isRowEmpty && rowRepeat > 1) {
                pendingEmptyRows = (pendingEmptyRows + rowRepeat).coerceAtMost(ODT_MAX_ROW_REPEATS)
                continue
            }

            if (pendingEmptyRows > 0) {
                val emptyRow = List(cells.size.coerceAtLeast(1)) {
                    OfficeRawCell(emptyList(), TableAlignment.None, hasNonEmptyContent = false)
                }
                val toAdd = pendingEmptyRows.coerceAtMost(ODT_MAX_ROW_REPEATS - rows.size)
                repeat(toAdd) { rows += emptyRow }
                pendingEmptyRows = 0
            }

            val toAdd = rowRepeat.coerceAtMost(ODT_MAX_ROW_REPEATS - rows.size)
            repeat(toAdd) { rows += cells }
        }

        if (rows.isEmpty()) return null
        return OfficeRawBlock.Table(rows) to null
    }

    private fun computeDeclaredColumnWidth(tbl: XmlElement): Int {
        var total = 0
        var hasColDecls = false

        fun walkCols(container: XmlElement) {
            for (child in container.elements()) {
                when (child.localName) {
                    "table-column" -> {
                        hasColDecls = true
                        val rep = (attrByLocal(child, "number-columns-repeated")?.toIntOrNull() ?: 1)
                            .coerceIn(1, ODT_MAX_COLUMN_WIDTH)
                        total = (total + rep).coerceAtMost(ODT_MAX_COLUMN_WIDTH)
                    }
                    "table-columns", "table-header-columns" -> walkCols(child)
                }
            }
        }

        walkCols(tbl)
        return if (hasColDecls && total > 0) total else ODT_MAX_COLUMN_WIDTH
    }

    private fun parseTableRow(rowEl: XmlElement, widthCap: Int): Pair<List<OfficeRawCell>, ImportRefusal?> {
        val cells = ArrayList<OfficeRawCell>()
        var pendingEmpty = 0

        fun flushPendingEmpty(limitToAdd: Int) {
            val count = limitToAdd.coerceAtMost((widthCap - cells.size).coerceAtLeast(0))
            repeat(count) {
                cells += OfficeRawCell(emptyList(), TableAlignment.None, hasNonEmptyContent = false)
            }
            pendingEmpty = 0
        }

        for (child in rowEl.elements()) {
            val isCovered = child.localName == "covered-table-cell"
            if (child.localName != "table-cell" && !isCovered) continue
            if (cells.size >= widthCap) break

            val colRepeat = (attrByLocal(child, "number-columns-repeated")?.toIntOrNull() ?: 1)
                .coerceIn(1, widthCap)
            if (isCovered) {
                if (colRepeat > 1) {
                    pendingEmpty = (pendingEmpty + colRepeat).coerceAtMost(widthCap)
                } else {
                    if (pendingEmpty > 0) flushPendingEmpty(pendingEmpty)
                    if (cells.size < widthCap) {
                        cells += OfficeRawCell(emptyList(), TableAlignment.None, hasNonEmptyContent = false)
                    }
                }
                continue
            }

            val colSpan = attrByLocal(child, "number-columns-spanned")?.toIntOrNull() ?: 1
            val rowSpan = attrByLocal(child, "number-rows-spanned")?.toIntOrNull() ?: 1
            if (colSpan > 1 || rowSpan > 1) {
                losses.add(ImportLoss.MergedCells)
            }

            val cellParas = ArrayList<OfficeRawPara>()
            collectCellContent(child, cellParas)?.let { return emptyList<OfficeRawCell>() to it }
            val hasContent = cellParas.any { !isParagraphTextEmptyAndBlank(it.pieces) }
            val cellAlign = cellParas.firstOrNull { !isParagraphTextEmptyAndBlank(it.pieces) }?.alignment
                ?: cellParas.firstOrNull()?.alignment
                ?: TableAlignment.None
            val cellObj = OfficeRawCell(cellParas, cellAlign, hasContent)

            if (!hasContent && colRepeat > 1) {
                pendingEmpty = (pendingEmpty + colRepeat).coerceAtMost(widthCap)
            } else {
                if (pendingEmpty > 0) flushPendingEmpty(pendingEmpty)
                val toAdd = colRepeat.coerceAtMost((widthCap - cells.size).coerceAtLeast(0))
                repeat(toAdd) { cells += cellObj }
            }
        }
        return cells to null
    }

    private fun collectCellContent(container: XmlElement, outParas: MutableList<OfficeRawPara>): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "p", "h" -> parseParagraphOrHeading(
                    child,
                    isHeadingEl = false,
                    inTable = true,
                    explicitList = null,
                )?.let { (para, err) ->
                    if (err != null) return err
                    if (para != null) outParas += para
                }
                "section" -> collectCellContent(child, outParas)?.let { return it }
                "table" -> {
                    losses.add(ImportLoss.NestedTables)
                    flattenNestedTable(child, outParas)?.let { return it }
                }
            }
        }
        return null
    }

    private fun flattenNestedTable(tbl: XmlElement, outParas: MutableList<OfficeRawPara>): ImportRefusal? {
        for (child in tbl.elements()) {
            when (child.localName) {
                "table-row" -> {
                    for (cell in child.elements()) {
                        if (cell.localName == "table-cell") {
                            collectNestedCellContentNoCount(cell, outParas)?.let { return it }
                        }
                    }
                }
                "table-header-rows", "table-rows", "table-row-group" -> {
                    flattenNestedTable(child, outParas)?.let { return it }
                }
            }
        }
        return null
    }

    private fun collectNestedCellContentNoCount(
        container: XmlElement,
        outParas: MutableList<OfficeRawPara>,
    ): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "p", "h" -> parseParagraphOrHeading(child, isHeadingEl = false, inTable = true, explicitList = null)
                    ?.let { (para, err) ->
                        if (err != null) return err
                        if (para != null) outParas += para
                    }
                "table" -> flattenNestedTable(child, outParas)?.let { return it }
            }
        }
        return null
    }
}

private fun decodeBase64OrNull(raw: String): ByteArray? {
    val clean = buildString(raw.length) {
        for (ch in raw) if (!ch.isWhitespace()) append(ch)
    }
    if (clean.isEmpty() || clean.length % 4 != 0) return null
    val out = ArrayList<Byte>((clean.length / 4) * 3)
    var i = 0
    while (i < clean.length) {
        val c0 = base64Value(clean[i++])
        val c1 = base64Value(clean[i++])
        val c2Char = clean[i++]
        val c3Char = clean[i++]
        val c2 = if (c2Char == '=') -2 else base64Value(c2Char)
        val c3 = if (c3Char == '=') -2 else base64Value(c3Char)
        if (c0 < 0 || c1 < 0 || c2 == -1 || c3 == -1) return null

        out += ((c0 shl 2) or (c1 ushr 4)).toByte()
        if (c2 >= 0) {
            out += (((c1 and 0xF) shl 4) or (c2 ushr 2)).toByte()
            if (c3 >= 0) {
                out += (((c2 and 0x3) shl 6) or c3).toByte()
            } else if (i < clean.length) {
                return null
            }
        } else {
            if (c3 != -2 || i < clean.length) return null
        }
    }
    return out.toByteArray()
}

private fun base64Value(ch: Char): Int = when (ch) {
    in 'A'..'Z' -> ch - 'A'
    in 'a'..'z' -> ch - 'a' + 26
    in '0'..'9' -> ch - '0' + 52
    '+' -> 62
    '/' -> 63
    else -> -1
}
