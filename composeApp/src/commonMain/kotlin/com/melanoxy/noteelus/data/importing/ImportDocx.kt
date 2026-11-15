package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.data.services.ZipProblem
import com.melanoxy.noteelus.data.services.ZipProblemKind

private const val MAX_DOCX_STYLE_DEPTH = 16
private const val CONTENT_TYPES_PATH = "[Content_Types].xml"
private const val ROOT_RELS_PATH = "_rels/.rels"
private const val DEFAULT_DOCUMENT_PATH = "word/document.xml"
private const val DEFAULT_CORE_PATH = "docProps/core.xml"

internal fun readDocx(
    archive: ZipArchive,
    room: Long,
    zipByteSize: Long = 0L,
): ImportOutcome {
    if (room <= 0L) return ImportRefused(ImportRefusal.TooBig)

    val entries = buildNormalizedEntryMap(archive)
    val budget = OfficeZipBudget(room = room, zipByteSize = zipByteSize)
    val nodeBudget = xmlNodeBudget(room)

    val contentTypesEntry = entries[CONTENT_TYPES_PATH] ?: return ImportRefused(ImportRefusal.Unreadable)
    val contentTypesDoc = when (val res = readRequiredXmlPart(contentTypesEntry, budget, nodeBudget)) {
        is XmlPartResult.Ok -> res.doc
        is XmlPartResult.Refuse -> return ImportRefused(res.why)
    }
    if (!isWordPackageContentTypes(contentTypesDoc.root)) {
        return ImportRefused(ImportRefusal.Unreadable)
    }

    val rootRels = entries[ROOT_RELS_PATH]?.let { relsEntry ->
        when (val res = readOptionalXmlPart(relsEntry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> res.doc.root.let(::parseRelationships)
            OptionalXmlResult.Skipped -> emptyList()
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }.orEmpty()

    val documentPath = rootRels
        .firstOrNull { !it.external && isRelationshipType(it.type, "officeDocument") }
        ?.let { resolveRelativeZipPath("", it.target) }
        ?: DEFAULT_DOCUMENT_PATH
    val documentEntry = entries[documentPath] ?: entries[DEFAULT_DOCUMENT_PATH]
        ?: return ImportRefused(ImportRefusal.Unreadable)
    val effectiveDocPath = if (entries[documentPath] != null) documentPath else DEFAULT_DOCUMENT_PATH
    val docDir = effectiveDocPath.substringBeforeLast('/', "")
    val docFileName = effectiveDocPath.substringAfterLast('/')
    val docRelsPath = if (docDir.isEmpty()) "_rels/$docFileName.rels" else "$docDir/_rels/$docFileName.rels"
    val stylesPath = if (docDir.isEmpty()) "styles.xml" else "$docDir/styles.xml"
    val numberingPath = if (docDir.isEmpty()) "numbering.xml" else "$docDir/numbering.xml"
    val corePath = rootRels
        .firstOrNull { !it.external && isRelationshipType(it.type, "core-properties") }
        ?.let { resolveRelativeZipPath("", it.target) }
        ?: DEFAULT_CORE_PATH

    // Charge mandatory/metadata XML parts upfront against declared sizes before inflating.
    val documentDoc = when (val res = readRequiredXmlPart(documentEntry, budget, nodeBudget)) {
        is XmlPartResult.Ok -> res.doc
        is XmlPartResult.Refuse -> return ImportRefused(res.why)
    }

    val stylesDoc = entries[stylesPath]?.let { entry ->
        when (val res = readOptionalXmlPart(entry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> res.doc
            OptionalXmlResult.Skipped -> null
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }
    val numberingDoc = entries[numberingPath]?.let { entry ->
        when (val res = readOptionalXmlPart(entry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> res.doc
            OptionalXmlResult.Skipped -> null
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }
    val docRelsList = entries[docRelsPath]?.let { entry ->
        when (val res = readOptionalXmlPart(entry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> parseRelationships(res.doc.root)
            OptionalXmlResult.Skipped -> emptyList()
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }.orEmpty()
    val docRels = docRelsList.associateBy { it.id }

    val coreTitle = entries[corePath]?.let { entry ->
        when (val res = readOptionalXmlPart(entry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> extractCoreTitle(res.doc.root)
            OptionalXmlResult.Skipped -> null
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        }
    }

    val body = documentDoc.root.firstElement("body")
        ?: return ImportRefused(ImportRefusal.Empty)

    val styles = parseDocxStyles(stylesDoc?.root)
    val numbering = parseDocxNumbering(numberingDoc?.root)
    val losses = LossCounter()
    val pictures = PictureCollector()
    val parser = DocxBodyParser(
        entries = entries,
        budget = budget,
        docDir = docDir,
        docRels = docRels,
        styles = styles,
        numbering = numbering,
        losses = losses,
        pictures = pictures,
    )

    val parseOutcome = parser.parseBody(body)
    if (parseOutcome != null) return ImportRefused(parseOutcome)

    // Check referenced header/footer parts for visible w:t text after budget check.
    val checkedHeaderFooterPaths = HashSet<String>()
    for (rId in parser.referencedHeaderFooterRIds) {
        val rel = docRels[rId] ?: continue
        if (rel.external) continue
        val resolvedPath = resolveRelativeZipPath(docDir, rel.target) ?: continue
        if (!checkedHeaderFooterPaths.add(resolvedPath)) continue
        val hfEntry = entries[resolvedPath] ?: continue
        val hfDoc = when (val res = readOptionalXmlPart(hfEntry, budget, nodeBudget)) {
            is OptionalXmlResult.Ok -> res.doc
            OptionalXmlResult.Skipped -> null
            OptionalXmlResult.TooBig -> return ImportRefused(ImportRefusal.TooBig)
        } ?: continue
        if (hasAnyVisibleWordText(hfDoc.root)) {
            losses.add(ImportLoss.HeadersAndFooters)
        }
    }

    val blocks = assembleOfficeBlocks(
        rawBlocks = parser.rawBlocks,
        defaultFontFamily = styles.defaultRun.fontFamily,
        defaultFontSizePt = styles.defaultRun.fontSizePt ?: 11f,
        allowLiteralLists = true,
        allowCheckboxGlyphs = true,
        losses = losses,
    )
    if (blocks.isEmpty()) return ImportRefused(ImportRefusal.Empty)

    val title = coreTitle ?: firstHeadingText(blocks)
    return ImportedNote(
        ImportedDocument(
            title = title,
            pictures = pictures.pictures,
            readerLosses = losses.snapshot(),
            blocks = blocks,
        )
    )
}

private data class DocxRel(
    val id: String,
    val type: String,
    val target: String,
    val external: Boolean,
)

private fun isWordPackageContentTypes(root: XmlElement): Boolean {
    var hasWord = false
    var hasDisallowed = false
    for (child in root.elements()) {
        val contentType = child.attr("ContentType")?.lowercase() ?: continue
        when {
            "wordprocessingml.document" in contentType ||
                "wordprocessingml.template" in contentType ||
                "macroenabled.main" in contentType -> hasWord = true
            "spreadsheetml" in contentType ||
                "presentationml" in contentType -> hasDisallowed = true
        }
    }
    return hasWord && !hasDisallowed
}

private fun isRelationshipType(type: String, suffixName: String): Boolean =
    type.endsWith("/$suffixName", ignoreCase = true) || type.equals(suffixName, ignoreCase = true)

private fun parseRelationships(root: XmlElement): List<DocxRel> =
    root.elementsNamed("Relationship").mapNotNull { el ->
        val id = el.attr("Id") ?: return@mapNotNull null
        val target = el.attr("Target") ?: return@mapNotNull null
        val type = el.attr("Type").orEmpty()
        val external = el.attr("TargetMode").equals("External", ignoreCase = true)
        DocxRel(id = id, type = type, target = target, external = external)
    }

private fun extractCoreTitle(root: XmlElement): String? {
    val titleEl = root.firstElement("title") ?: return null
    return titleEl.textContent().trim().takeIf { it.isNotEmpty() }
}

private fun hasAnyVisibleWordText(root: XmlElement): Boolean {
    for (tEl in root.elementsNamed("t", recursive = true)) {
        if (tEl.textContent().isNotBlank()) return true
    }
    return false
}

private data class DocxRunProps(
    val rStyleId: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strike: Boolean? = null,
    val highlight: Boolean? = null,
    val colourRgb: Int? = null,
    val colourAuto: Boolean = false,
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val vanish: Boolean? = null,
) {
    fun mergeOver(base: DocxRunProps): DocxRunProps = DocxRunProps(
        rStyleId = rStyleId ?: base.rStyleId,
        bold = bold ?: base.bold,
        italic = italic ?: base.italic,
        underline = underline ?: base.underline,
        strike = strike ?: base.strike,
        highlight = highlight ?: base.highlight,
        colourRgb = if (colourAuto) null else (colourRgb ?: base.colourRgb),
        colourAuto = if (colourAuto) true else if (colourRgb != null) false else base.colourAuto,
        fontFamily = fontFamily ?: base.fontFamily,
        fontSizePt = fontSizePt ?: base.fontSizePt,
        vanish = vanish ?: base.vanish,
    )
}

private data class DocxParaProps(
    val pStyleId: String? = null,
    val numId: String? = null,
    val ilvl: Int? = null,
    val leftIndentTwips: Int? = null,
    val rightIndentTwips: Int? = null,
    val alignment: TableAlignment? = null,
    val outlineLevel: Int? = null,
    val hasBorderTopOrBottom: Boolean? = null,
    val pageBreakBefore: Boolean = false,
) {
    fun mergeOver(base: DocxParaProps): DocxParaProps = DocxParaProps(
        pStyleId = pStyleId ?: base.pStyleId,
        numId = numId ?: base.numId,
        ilvl = ilvl ?: base.ilvl,
        leftIndentTwips = leftIndentTwips ?: base.leftIndentTwips,
        rightIndentTwips = rightIndentTwips ?: base.rightIndentTwips,
        alignment = alignment ?: base.alignment,
        outlineLevel = outlineLevel ?: base.outlineLevel,
        hasBorderTopOrBottom = hasBorderTopOrBottom ?: base.hasBorderTopOrBottom,
        pageBreakBefore = pageBreakBefore || base.pageBreakBefore,
    )
}

private data class DocxStyleDef(
    val id: String,
    val type: String,
    val name: String?,
    val basedOn: String?,
    val para: DocxParaProps,
    val run: DocxRunProps,
)

private data class ResolvedDocxStyle(
    val id: String,
    val names: List<String>,
    val para: DocxParaProps,
    val run: DocxRunProps,
)

private class DocxStyles(
    val defaultPara: DocxParaProps,
    val defaultRun: DocxRunProps,
    private val resolved: Map<String, ResolvedDocxStyle>,
) {
    operator fun get(styleId: String?): ResolvedDocxStyle? = styleId?.let { resolved[it] }
}

private fun parseDocxStyles(root: XmlElement?): DocxStyles {
    if (root == null) return DocxStyles(DocxParaProps(), DocxRunProps(), emptyMap())

    var defaultPara = DocxParaProps()
    var defaultRun = DocxRunProps()
    val defaults = root.firstElement("docDefaults")
    if (defaults != null) {
        defaults.firstElement("rPrDefault")?.firstElement("rPr")?.let {
            defaultRun = parseDocxRunProps(it)
        }
        defaults.firstElement("pPrDefault")?.firstElement("pPr")?.let {
            defaultPara = parseDocxParaProps(it)
        }
    }

    val rawStyles = LinkedHashMap<String, DocxStyleDef>()
    for (el in root.elementsNamed("style")) {
        val styleId = el.attr("w:styleId") ?: el.attr("styleId") ?: continue
        val type = (el.attr("w:type") ?: el.attr("type")).orEmpty().lowercase()
        val name = el.firstElement("name")?.let { attrVal(it, "val") }
        val basedOn = el.firstElement("basedOn")?.let { attrVal(it, "val") }
        val para = el.firstElement("pPr")?.let(::parseDocxParaProps) ?: DocxParaProps()
        val run = el.firstElement("rPr")?.let(::parseDocxRunProps) ?: DocxRunProps()
        rawStyles[styleId] = DocxStyleDef(styleId, type, name, basedOn, para, run)
    }

    val resolved = HashMap<String, ResolvedDocxStyle>(rawStyles.size)
    for (id in rawStyles.keys) {
        val chain = ArrayList<DocxStyleDef>()
        val visited = HashSet<String>()
        var currentId: String? = id
        var steps = 0
        while (currentId != null && steps < MAX_DOCX_STYLE_DEPTH && visited.add(currentId)) {
            val def = rawStyles[currentId] ?: break
            chain += def
            currentId = def.basedOn
            steps++
        }
        var accPara = defaultPara
        var accRun = defaultRun
        val names = ArrayList<String>(chain.size * 2)
        for (def in chain) {
            names += def.id
            if (def.name != null) names += def.name
        }
        for (idx in chain.lastIndex downTo 0) {
            val def = chain[idx]
            accPara = def.para.mergeOver(accPara)
            accRun = def.run.mergeOver(accRun)
        }
        resolved[id] = ResolvedDocxStyle(id = id, names = names, para = accPara, run = accRun)
    }

    return DocxStyles(defaultPara, defaultRun, resolved)
}

private fun parseDocxRunProps(rPr: XmlElement): DocxRunProps {
    var rStyleId: String? = null
    var bold: Boolean? = null
    var italic: Boolean? = null
    var underline: Boolean? = null
    var strike: Boolean? = null
    var highlight: Boolean? = null
    var colourRgb: Int? = null
    var colourAuto = false
    var fontFamily: String? = null
    var fontSizePt: Float? = null
    var vanish: Boolean? = null

    for (child in rPr.elements()) {
        when (child.localName) {
            "rStyle" -> rStyleId = attrVal(child, "val")
            "b" -> bold = parseDocxToggle(child)
            "i" -> italic = parseDocxToggle(child)
            "u" -> {
                val v = attrVal(child, "val")?.lowercase()
                underline = v != "none" && v != "0" && v != "false" && v != "off"
            }
            "strike", "dstrike" -> strike = parseDocxToggle(child)
            "highlight" -> {
                val v = attrVal(child, "val")?.lowercase()
                highlight = v != null && v != "none"
            }
            "shd" -> {
                val fill = attrVal(child, "fill")?.lowercase()
                if (fill != null && fill != "auto" && fill != "ffffff") {
                    highlight = true
                }
            }
            "color" -> {
                val v = attrVal(child, "val")?.trim()
                if (v.equals("auto", ignoreCase = true)) {
                    colourAuto = true
                    colourRgb = null
                } else {
                    val rgb = parseHexRgb24(v)
                    if (rgb != null) {
                        colourAuto = false
                        colourRgb = rgb
                    }
                }
            }
            "rFonts" -> {
                fontFamily = attrVal(child, "ascii") ?: attrVal(child, "hAnsi") ?: attrVal(child, "cs")
            }
            "sz" -> {
                fontSizePt = attrVal(child, "val")?.toFloatOrNull()?.takeIf { it > 0f }?.div(2f)
            }
            "vanish" -> vanish = parseDocxToggle(child)
        }
    }

    return DocxRunProps(
        rStyleId = rStyleId,
        bold = bold,
        italic = italic,
        underline = underline,
        strike = strike,
        highlight = highlight,
        colourRgb = colourRgb,
        colourAuto = colourAuto,
        fontFamily = fontFamily,
        fontSizePt = fontSizePt,
        vanish = vanish,
    )
}

private fun parseDocxToggle(el: XmlElement): Boolean {
    val v = attrVal(el, "val")?.lowercase() ?: return true
    return v != "0" && v != "false" && v != "off"
}

private fun parseDocxParaProps(pPr: XmlElement): DocxParaProps {
    var pStyleId: String? = null
    var numId: String? = null
    var ilvl: Int? = null
    var leftIndentTwips: Int? = null
    var rightIndentTwips: Int? = null
    var alignment: TableAlignment? = null
    var outlineLevel: Int? = null
    var hasBorderTopOrBottom: Boolean? = null
    var pageBreakBefore = false

    for (child in pPr.elements()) {
        when (child.localName) {
            "pStyle" -> pStyleId = attrVal(child, "val")
            "numPr" -> {
                child.firstElement("numId")?.let { numId = attrVal(it, "val") }
                child.firstElement("ilvl")?.let { ilvl = attrVal(it, "val")?.toIntOrNull() }
            }
            "ind" -> {
                val left = attrVal(child, "left") ?: attrVal(child, "start")
                val right = attrVal(child, "right") ?: attrVal(child, "end")
                left?.toIntOrNull()?.let { leftIndentTwips = it }
                right?.toIntOrNull()?.let { rightIndentTwips = it }
            }
            "jc" -> {
                alignment = when (attrVal(child, "val")?.lowercase()) {
                    "center" -> TableAlignment.Center
                    "right", "end" -> TableAlignment.Right
                    else -> TableAlignment.None
                }
            }
            "outlineLvl" -> {
                val n = attrVal(child, "val")?.toIntOrNull()
                if (n != null && n in 0..5) {
                    outlineLevel = n + 1
                }
            }
            "pBdr" -> {
                val top = child.firstElement("top")?.let { isBorderActive(it) } == true
                val bottom = child.firstElement("bottom")?.let { isBorderActive(it) } == true
                if (top || bottom) hasBorderTopOrBottom = true
            }
            "pageBreakBefore" -> {
                if (parseDocxToggle(child)) pageBreakBefore = true
            }
        }
    }

    return DocxParaProps(
        pStyleId = pStyleId,
        numId = numId,
        ilvl = ilvl,
        leftIndentTwips = leftIndentTwips,
        rightIndentTwips = rightIndentTwips,
        alignment = alignment,
        outlineLevel = outlineLevel,
        hasBorderTopOrBottom = hasBorderTopOrBottom,
        pageBreakBefore = pageBreakBefore,
    )
}

private fun isBorderActive(borderEl: XmlElement): Boolean {
    val v = attrVal(borderEl, "val")?.lowercase() ?: return false
    return v != "none" && v != "nil"
}

private data class DocxNumLevelSpec(
    val kind: ItemKind,
    val start: Int,
)

private class DocxNumbering(
    private val abstractLevels: Map<String, Map<Int, DocxNumLevelSpec>>,
    private val numToAbstract: Map<String, String>,
    private val overrides: Map<String, Map<Int, DocxNumLevelSpec>>,
) {
    fun resolve(numId: String, ilvl: Int): DocxNumLevelSpec {
        overrides[numId]?.get(ilvl)?.let { return it }
        val absId = numToAbstract[numId]
        val base = absId?.let { abstractLevels[it]?.get(ilvl) }
        val startOverride = overrides[numId]?.get(ilvl)?.start
        if (base != null) {
            return if (startOverride != null) base.copy(start = startOverride) else base
        }
        return DocxNumLevelSpec(kind = ItemKind.Bullet, start = 1)
    }
}

private fun parseDocxNumbering(root: XmlElement?): DocxNumbering {
    if (root == null) return DocxNumbering(emptyMap(), emptyMap(), emptyMap())

    val abstractLevels = HashMap<String, Map<Int, DocxNumLevelSpec>>()
    for (abs in root.elementsNamed("abstractNum")) {
        val absId = abs.attr("w:abstractNumId") ?: abs.attr("abstractNumId") ?: continue
        val lvls = HashMap<Int, DocxNumLevelSpec>()
        for (lvl in abs.elementsNamed("lvl")) {
            val ilvl = (lvl.attr("w:ilvl") ?: lvl.attr("ilvl"))?.toIntOrNull() ?: continue
            lvls[ilvl] = parseNumLevel(lvl)
        }
        abstractLevels[absId] = lvls
    }

    val numToAbstract = HashMap<String, String>()
    val overrides = HashMap<String, MutableMap<Int, DocxNumLevelSpec>>()
    for (num in root.elementsNamed("num")) {
        val numId = num.attr("w:numId") ?: num.attr("numId") ?: continue
        val absId = num.firstElement("abstractNumId")?.let { attrVal(it, "val") }
        if (absId != null) numToAbstract[numId] = absId

        for (ovr in num.elementsNamed("lvlOverride")) {
            val ilvl = (ovr.attr("w:ilvl") ?: ovr.attr("ilvl"))?.toIntOrNull() ?: continue
            val map = overrides.getOrPut(numId) { HashMap() }
            val startOvr = ovr.firstElement("startOverride")?.let { attrVal(it, "val")?.toIntOrNull() }
            val nestedLvl = ovr.firstElement("lvl")?.let(::parseNumLevel)
            if (nestedLvl != null) {
                map[ilvl] = if (startOvr != null) nestedLvl.copy(start = startOvr) else nestedLvl
            } else if (startOvr != null) {
                val base = absId?.let { abstractLevels[it]?.get(ilvl) }
                map[ilvl] = DocxNumLevelSpec(kind = base?.kind ?: ItemKind.Numbered, start = startOvr)
            }
        }
    }

    return DocxNumbering(abstractLevels, numToAbstract, overrides)
}

private fun parseNumLevel(lvl: XmlElement): DocxNumLevelSpec {
    val numFmt = lvl.firstElement("numFmt")?.let { attrVal(it, "val")?.lowercase() }.orEmpty()
    val kind = if (numFmt == "bullet" || numFmt == "none" || numFmt.isEmpty()) {
        ItemKind.Bullet
    } else {
        ItemKind.Numbered
    }
    val start = lvl.firstElement("start")?.let { attrVal(it, "val")?.toIntOrNull() } ?: 1
    return DocxNumLevelSpec(kind = kind, start = start.coerceAtLeast(1))
}

private data class DocxFieldFrame(
    val instrBuf: StringBuilder = StringBuilder(),
    var seenSeparate: Boolean = false,
    var resultStartPieceIdx: Int = 0,
    var resultStartMetaIdx: Int = 0,
    var resolvedHyperlink: String? = null,
)

private class DocxBodyParser(
    private val entries: Map<String, ZipArchive.Entry>,
    private val budget: OfficeZipBudget,
    private val docDir: String,
    private val docRels: Map<String, DocxRel>,
    private val styles: DocxStyles,
    private val numbering: DocxNumbering,
    private val losses: LossCounter,
    private val pictures: PictureCollector,
) {
    val rawBlocks = ArrayList<OfficeRawBlock>()
    val referencedHeaderFooterRIds = ArrayList<String>()
    private val cachedPictureBytes = HashMap<String, ByteArray?>()

    fun parseBody(body: XmlElement): ImportRefusal? {
        return parseContainerChildren(body)
    }

    private fun parseContainerChildren(container: XmlElement): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "p" -> parseParagraphElement(child, inTable = false, outParas = null, outBlocks = rawBlocks)
                    ?.let { return it }
                "tbl" -> parseTableElement(child)?.let { (tbl, err) ->
                    if (err != null) return err
                    if (tbl != null) rawBlocks += tbl
                }
                "sdt" -> child.firstElement("sdtContent")?.let { sc ->
                    parseContainerChildren(sc)?.let { return it }
                }
                "AlternateContent" -> selectAlternateContentBranch(child)?.let { branch ->
                    parseContainerChildren(branch)?.let { return it }
                }
                "customXml", "smartTag", "ins", "moveTo" -> {
                    if (child.localName == "ins" || child.localName == "moveTo") {
                        losses.add(ImportLoss.TrackedChanges)
                    }
                    parseContainerChildren(child)?.let { return it }
                }
                "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)
                "sectPr" -> handleSectPr(child)
            }
        }
        return null
    }

    private fun parseParagraphElement(
        p: XmlElement,
        inTable: Boolean,
        outParas: MutableList<OfficeRawPara>?,
        outBlocks: MutableList<OfficeRawBlock>?,
    ): ImportRefusal? {
        val directPPr = p.firstElement("pPr")?.let(::parseDocxParaProps) ?: DocxParaProps()
        p.firstElement("pPr")?.firstElement("sectPr")?.let(::handleSectPr)

        val resolvedStyle = styles[directPPr.pStyleId]
        val mergedPara = directPPr.mergeOver(resolvedStyle?.para ?: styles.defaultPara)
        if (mergedPara.pageBreakBefore) {
            losses.add(ImportLoss.PageLayout)
        }

        val pStyleRunBase = (resolvedStyle?.run ?: styles.defaultRun)

        val styleNames = resolvedStyle?.names.orEmpty()
        var explicitHeadingLevel = styleNames.firstNotNullOfOrNull { headingLevelFromStyleName(it) }
        if (explicitHeadingLevel == null) {
            explicitHeadingLevel = mergedPara.outlineLevel
        }
        val isCodeStyle = styleNames.any { isCodeStyleName(it) }
        val isQuoteStyle = styleNames.any { isQuoteStyleName(it) }
        val isAppleQuote = isAppleBlockquoteIndents(mergedPara.leftIndentTwips, mergedPara.rightIndentTwips)
        val rawNumId = mergedPara.numId?.takeIf { it != "0" }
        val ilvl = (mergedPara.ilvl ?: 0).coerceIn(0, 8)
        val explicitList = rawNumId?.let { id ->
            val spec = numbering.resolve(id, ilvl)
            OfficeListSpec(
                listKey = "num:$id",
                level = ilvl,
                kind = spec.kind,
                startNumber = spec.start,
            )
        }
        val align = mergedPara.alignment ?: TableAlignment.None
        val hasBorder = mergedPara.hasBorderTopOrBottom == true

        var pieces = ArrayList<InlinePiece>()
        var metas = ArrayList<SizedRunMeta>()
        val fieldStack = ArrayList<DocxFieldFrame>()
        var sdtCheckboxChecked: Boolean? = null
        var hasHr = false
        var hasContent = false

        fun flushSegment(applyLeadingCheckbox: Boolean) {
            if (pieces.isEmpty()) {
                if (hasBorder || hasHr) {
                    if (outBlocks != null) outBlocks += OfficeRawBlock.Rule
                }
                hasHr = false
                return
            }
            val rawPara = OfficeRawPara(
                explicitHeadingLevel = explicitHeadingLevel,
                isCodeStyle = isCodeStyle,
                isQuoteStyle = isQuoteStyle,
                isAppleQuote = isAppleQuote,
                explicitList = explicitList,
                leftIndentTwips = mergedPara.leftIndentTwips,
                inTable = inTable,
                hasBorderOrHr = hasBorder || hasHr,
                checkboxCheckedHint = if (applyLeadingCheckbox) sdtCheckboxChecked else null,
                runsMeta = metas,
                pieces = pieces,
                alignment = align,
            )
            if (outParas != null) outParas += rawPara
            if (outBlocks != null) outBlocks += OfficeRawBlock.Para(rawPara)
            pieces = ArrayList()
            metas = ArrayList()
            hasHr = false
        }

        fun walkInlineNodes(container: XmlElement, activeLink: String?, isFirstTokenPosition: Boolean): ImportRefusal? {
            var leadingCheckEligible = isFirstTokenPosition
            for (child in container.elements()) {
                when (child.localName) {
                    "pPr", "bookmarkStart", "bookmarkEnd", "proofErr", "lastRenderedPageBreak",
                    "commentRangeStart", "commentRangeEnd", "permStart", "permEnd",
                    "pPrChange", "rPrChange", "sectPrChange", "tblPrChange", "trPrChange", "tcPrChange" -> Unit

                    "sdt" -> {
                        val cb = child.firstElement("sdtPr")?.let(::extractCheckboxState)
                        if (cb != null && leadingCheckEligible && pieces.none {
                                it is InlinePiece.Picture || (it is InlinePiece.Text && it.text.any { ch -> !ch.isWhitespace() })
                            }
                        ) {
                            sdtCheckboxChecked = cb
                        }
                        child.firstElement("sdtContent")?.let { sc ->
                            walkInlineNodes(sc, activeLink, leadingCheckEligible)?.let { return it }
                        }
                        leadingCheckEligible = false
                    }

                    "AlternateContent" -> {
                        selectAlternateContentBranch(child)?.let { branch ->
                            walkInlineNodes(branch, activeLink, leadingCheckEligible)?.let { return it }
                        }
                        leadingCheckEligible = false
                    }

                    "smartTag", "customXml" -> {
                        walkInlineNodes(child, activeLink, leadingCheckEligible)?.let { return it }
                        leadingCheckEligible = false
                    }

                    "ins", "moveTo" -> {
                        losses.add(ImportLoss.TrackedChanges)
                        walkInlineNodes(child, activeLink, leadingCheckEligible)?.let { return it }
                        leadingCheckEligible = false
                    }

                    "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)

                    "footnoteReference", "endnoteReference" -> losses.add(ImportLoss.Footnotes)
                    "commentReference" -> losses.add(ImportLoss.Comments)

                    "oMathPara" -> losses.add(ImportLoss.Formulas)
                    "oMath" -> losses.add(ImportLoss.Formulas)

                    "hyperlink" -> {
                        val rId = attrByLocal(child, "id")
                        val anchor = attrByLocal(child, "anchor")
                        val url = when {
                            rId != null -> {
                                val rel = docRels[rId]
                                if (rel != null && rel.external) rel.target else null
                            }
                            anchor != null -> null
                            else -> null
                        }
                        walkInlineNodes(child, url ?: activeLink, leadingCheckEligible)?.let { return it }
                        leadingCheckEligible = false
                    }

                    "fldSimple" -> {
                        val instr = attrByLocal(child, "instr").orEmpty()
                        val fieldUrl = extractHyperlinkFromInstr(instr)
                        walkInlineNodes(child, fieldUrl ?: activeLink, leadingCheckEligible)?.let { return it }
                        leadingCheckEligible = false
                    }

                    "r" -> {
                        val directRPr = child.firstElement("rPr")?.let(::parseDocxRunProps) ?: DocxRunProps()
                        val rStyleRun = directRPr.rStyleId?.let { styles[it]?.run }
                        val mergedRun = directRPr.mergeOver(rStyleRun?.mergeOver(pStyleRunBase) ?: pStyleRunBase)
                        if (mergedRun.vanish == true) continue

                        val isCodeSpan = mergedRun.fontFamily?.let(::isMonospaceFamily) == true
                        val effectiveLink = activeLink ?: fieldStack.lastOrNull { it.resolvedHyperlink != null }?.resolvedHyperlink
                        val colour = if (effectiveLink != null) {
                            null
                        } else {
                            mergedRun.colourRgb?.let { resolveOfficeRunColour(it, losses) }
                        }
                        val textStyle = TextStyle(
                            bold = mergedRun.bold == true,
                            italic = mergedRun.italic == true,
                            underline = mergedRun.underline == true,
                            strike = mergedRun.strike == true,
                            highlight = mergedRun.highlight == true,
                            colour = colour,
                            code = isCodeSpan,
                            link = effectiveLink,
                        )

                        fun walkRunChildren(runContainer: XmlElement): ImportRefusal? {
                            for (rc in runContainer.elements()) {
                                when (rc.localName) {
                                    "rPr" -> Unit
                                    "AlternateContent" -> selectAlternateContentBranch(rc)?.let { branch ->
                                        walkRunChildren(branch)?.let { return it }
                                    }
                                    "ins", "moveTo" -> {
                                        losses.add(ImportLoss.TrackedChanges)
                                        walkRunChildren(rc)?.let { return it }
                                    }
                                    "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)
                                    "fldChar" -> {
                                        when (attrByLocal(rc, "fldCharType")?.lowercase()) {
                                            "begin" -> fieldStack += DocxFieldFrame(
                                                resultStartPieceIdx = pieces.size,
                                                resultStartMetaIdx = metas.size,
                                            )
                                            "separate" -> {
                                                fieldStack.lastOrNull()?.let { frame ->
                                                    frame.seenSeparate = true
                                                    frame.resultStartPieceIdx = pieces.size
                                                    frame.resultStartMetaIdx = metas.size
                                                    frame.resolvedHyperlink = extractHyperlinkFromInstr(frame.instrBuf.toString())
                                                }
                                            }
                                            "end" -> {
                                                if (fieldStack.isNotEmpty()) {
                                                    val frame = fieldStack.removeAt(fieldStack.lastIndex)
                                                    val url = frame.resolvedHyperlink
                                                    if (url != null) {
                                                        for (i in frame.resultStartPieceIdx until pieces.size) {
                                                            val piece = pieces[i]
                                                            if (piece is InlinePiece.Text && piece.style.link == null) {
                                                                pieces[i] = piece.copy(style = piece.style.copy(link = url))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    "instrText" -> {
                                        fieldStack.lastOrNull()?.let { frame ->
                                            if (!frame.seenSeparate) frame.instrBuf.append(rc.textContent())
                                        }
                                    }
                                    "delInstrText" -> Unit
                                    "t", "tab", "noBreakHyphen", "sym", "br", "cr", "softHyphen" -> {
                                        val suppressedByFieldInstr = fieldStack.any { !it.seenSeparate }
                                        if (suppressedByFieldInstr) continue

                                        when (rc.localName) {
                                            "softHyphen" -> Unit
                                            "t" -> appendRunText(rc.textContent(), textStyle, mergedRun, isCodeSpan, pieces, metas)
                                            "tab" -> appendRunText("\t", textStyle, mergedRun, isCodeSpan, pieces, metas)
                                            "noBreakHyphen" -> appendRunText("-", textStyle, mergedRun, isCodeSpan, pieces, metas)
                                            "sym" -> decodeDocxSym(rc)?.let { symText ->
                                                appendRunText(symText, textStyle, mergedRun, isCodeSpan, pieces, metas)
                                            }
                                            "cr" -> pieces += InlinePiece.Break
                                            "br" -> {
                                                val brType = attrByLocal(rc, "type")?.lowercase()
                                                if (brType == "page" || brType == "column") {
                                                    losses.add(ImportLoss.PageLayout)
                                                    if (pieces.isNotEmpty()) {
                                                        hasContent = true
                                                        flushSegment(applyLeadingCheckbox = true)
                                                    }
                                                } else {
                                                    pieces += InlinePiece.Break
                                                }
                                            }
                                        }
                                    }
                                    "drawing" -> {
                                        val suppressedByFieldInstr = fieldStack.any { !it.seenSeparate }
                                        if (suppressedByFieldInstr) continue
                                        handleDrawing(rc, pieces)?.let { return it }
                                    }
                                    "pict" -> {
                                        val suppressedByFieldInstr = fieldStack.any { !it.seenSeparate }
                                        if (suppressedByFieldInstr) continue
                                        val (hr, err) = handlePict(rc, pieces)
                                        if (err != null) return err
                                        if (hr) hasHr = true
                                    }
                                    "object" -> {
                                        val suppressedByFieldInstr = fieldStack.any { !it.seenSeparate }
                                        if (!suppressedByFieldInstr) losses.add(ImportLoss.Drawings)
                                    }
                                    "footnoteReference", "endnoteReference" -> losses.add(ImportLoss.Footnotes)
                                    "commentReference" -> losses.add(ImportLoss.Comments)
                                    "ruby" -> rc.firstElement("rubyBase")?.let { rb ->
                                        walkInlineNodes(rb, activeLink, false)?.let { return it }
                                    }
                                }
                            }
                            return null
                        }
                        walkRunChildren(child)?.let { return it }
                    }
                }
            }
            return null
        }

        walkInlineNodes(p, activeLink = null, isFirstTokenPosition = true)?.let { return it }
        flushSegment(applyLeadingCheckbox = !hasContent)
        return null
    }

    private fun appendRunText(
        raw: String,
        style: TextStyle,
        runProps: DocxRunProps,
        isCodeSpan: Boolean,
        pieces: MutableList<InlinePiece>,
        metas: MutableList<SizedRunMeta>,
    ) {
        if (raw.isEmpty()) return
        pieces += InlinePiece.Text(raw, style)
        metas += SizedRunMeta(
            text = raw,
            bold = runProps.bold == true,
            code = isCodeSpan,
            fontFamily = runProps.fontFamily,
            fontSizePt = runProps.fontSizePt,
        )
    }

    private fun handleDrawing(drawing: XmlElement, pieces: MutableList<InlinePiece>): ImportRefusal? {
        if (drawing.elementsNamed("txbxContent", recursive = true).isNotEmpty()) {
            losses.add(ImportLoss.TextBoxes)
            return null
        }
        val blips = drawing.elementsNamed("blip", recursive = true)
        if (blips.isNotEmpty()) {
            val docPr = drawing.firstElementDescendant("docPr")
            val alt = docPr?.let { dp ->
                attrByLocal(dp, "descr")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: attrByLocal(dp, "title")?.trim()?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            for (blip in blips) {
                val embedId = attrByLocal(blip, "embed")
                val linkId = attrByLocal(blip, "link")
                if (embedId != null) {
                    val (picPiece, err) = loadPictureByRelId(embedId, alt)
                    if (err != null) return err
                    if (picPiece != null) pieces += picPiece
                } else if (linkId != null) {
                    losses.add(ImportLoss.PicturesNotKept)
                } else {
                    losses.add(ImportLoss.PicturesNotKept)
                }
            }
            return null
        }
        losses.add(ImportLoss.Drawings)
        return null
    }

    private fun handlePict(pict: XmlElement, pieces: MutableList<InlinePiece>): Pair<Boolean, ImportRefusal?> {
        if (pict.elementsNamed("txbxContent", recursive = true).isNotEmpty()) {
            losses.add(ImportLoss.TextBoxes)
            return false to null
        }
        var foundHr = false
        for (rect in pict.elementsNamed("rect", recursive = true)) {
            if (attrByLocal(rect, "hr")?.equals("t", ignoreCase = true) == true) {
                foundHr = true
            }
        }
        val images = pict.elementsNamed("imagedata", recursive = true)
        for (img in images) {
            val rId = attrByLocal(img, "id") ?: attrByLocal(img, "relid")
            val alt = attrByLocal(img, "title")?.trim().orEmpty()
            if (rId != null) {
                val (picPiece, err) = loadPictureByRelId(rId, alt)
                if (err != null) return foundHr to err
                if (picPiece != null) pieces += picPiece
            } else {
                losses.add(ImportLoss.PicturesNotKept)
            }
        }
        return foundHr to null
    }

    private fun loadPictureByRelId(rId: String, alt: String): Pair<InlinePiece.Picture?, ImportRefusal?> {
        val rel = docRels[rId]
        if (rel == null || rel.external) {
            losses.add(ImportLoss.PicturesNotKept)
            return null to null
        }
        if (pictures.pictures.size >= MAX_IMPORTED_PICTURES) {
            losses.add(ImportLoss.CutShort)
            return null to null
        }
        val resolvedPath = resolveRelativeZipPath(docDir, rel.target)
        val entry = resolvedPath?.let { entries[it] }
        if (entry == null) {
            losses.add(ImportLoss.PicturesNotKept)
            return null to null
        }
        val bytes = cachedPictureBytes[resolvedPath] ?: run {
            if (!budget.tryReservePicture(entry)) return null to ImportRefusal.TooBig
            val loaded = try {
                entry.bytes()
            } catch (e: ZipProblem) {
                if (e.kind == ZipProblemKind.TooBig) return null to ImportRefusal.TooBig
                null
            }
            cachedPictureBytes[resolvedPath] = loaded
            loaded
        }
        if (bytes == null) {
            losses.add(ImportLoss.PicturesNotKept)
            return null to null
        }
        val nameHint = resolvedPath.substringAfterLast('/')
        val idx = pictures.add(bytes, nameHint, losses) ?: return null to null
        return InlinePiece.Picture(idx, alt) to null
    }

    private fun parseTableElement(tbl: XmlElement): Pair<OfficeRawBlock.Table?, ImportRefusal?>? {
        val rows = ArrayList<List<OfficeRawCell>>()
        parseTableRows(tbl, rows)?.let { return null to it }
        if (rows.isEmpty()) return null
        return OfficeRawBlock.Table(rows) to null
    }

    private fun parseTableRows(container: XmlElement, rows: MutableList<List<OfficeRawCell>>): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "tr" -> {
                    val rowCells = ArrayList<OfficeRawCell>()
                    parseTableRowCells(child, rowCells)?.let { return it }
                    if (rowCells.isNotEmpty()) rows += rowCells
                }
                "sdt" -> child.firstElement("sdtContent")?.let { sc ->
                    parseTableRows(sc, rows)?.let { return it }
                }
                "AlternateContent" -> selectAlternateContentBranch(child)?.let { branch ->
                    parseTableRows(branch, rows)?.let { return it }
                }
                "ins", "moveTo" -> {
                    losses.add(ImportLoss.TrackedChanges)
                    parseTableRows(child, rows)?.let { return it }
                }
                "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)
            }
        }
        return null
    }

    private fun parseTableRowCells(tr: XmlElement, rowCells: MutableList<OfficeRawCell>): ImportRefusal? {
        for (child in tr.elements()) {
            when (child.localName) {
                "tc" -> {
                    val tcPr = child.firstElement("tcPr")
                    val gridSpan = tcPr?.firstElement("gridSpan")
                        ?.let { attrVal(it, "val")?.toIntOrNull() }
                        ?.coerceIn(1, 1000)
                        ?: 1
                    val vMergeEl = tcPr?.firstElement("vMerge")
                    val isVMergeContinuation = vMergeEl != null &&
                        !attrVal(vMergeEl, "val").equals("restart", ignoreCase = true)

                    if (isVMergeContinuation) {
                        losses.add(ImportLoss.MergedCells)
                        // Still traverse cell to account for any nested tracked changes or structures cleanly, drop content.
                        rowCells += OfficeRawCell(emptyList(), TableAlignment.None, hasNonEmptyContent = false)
                    } else {
                        val cellParas = ArrayList<OfficeRawPara>()
                        collectCellContent(child, cellParas)?.let { return it }
                        val cellAlign = cellParas.firstOrNull { !isParagraphTextEmptyAndBlank(it.pieces) }?.alignment
                            ?: cellParas.firstOrNull()?.alignment
                            ?: TableAlignment.None
                        val hasContent = cellParas.any { !isParagraphTextEmptyAndBlank(it.pieces) }
                        rowCells += OfficeRawCell(cellParas, cellAlign, hasContent)
                    }

                    if (gridSpan > 1) {
                        losses.add(ImportLoss.MergedCells)
                        repeat(gridSpan - 1) {
                            rowCells += OfficeRawCell(emptyList(), TableAlignment.None, hasNonEmptyContent = false)
                        }
                    }
                }
                "sdt" -> child.firstElement("sdtContent")?.let { sc ->
                    parseTableRowCells(sc, rowCells)?.let { return it }
                }
                "AlternateContent" -> selectAlternateContentBranch(child)?.let { branch ->
                    parseTableRowCells(branch, rowCells)?.let { return it }
                }
                "ins", "moveTo" -> {
                    losses.add(ImportLoss.TrackedChanges)
                    parseTableRowCells(child, rowCells)?.let { return it }
                }
                "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)
            }
        }
        return null
    }

    private fun collectCellContent(container: XmlElement, outParas: MutableList<OfficeRawPara>): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "p" -> parseParagraphElement(child, inTable = true, outParas = outParas, outBlocks = null)
                    ?.let { return it }
                "tbl" -> {
                    losses.add(ImportLoss.NestedTables)
                    flattenNestedTableInto(child, outParas)?.let { return it }
                }
                "sdt" -> child.firstElement("sdtContent")?.let { sc ->
                    collectCellContent(sc, outParas)?.let { return it }
                }
                "AlternateContent" -> selectAlternateContentBranch(child)?.let { branch ->
                    collectCellContent(branch, outParas)?.let { return it }
                }
                "customXml", "smartTag", "ins", "moveTo" -> {
                    if (child.localName == "ins" || child.localName == "moveTo") {
                        losses.add(ImportLoss.TrackedChanges)
                    }
                    collectCellContent(child, outParas)?.let { return it }
                }
                "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)
            }
        }
        return null
    }

    private fun flattenNestedTableInto(tbl: XmlElement, outParas: MutableList<OfficeRawPara>): ImportRefusal? {
        for (tr in tbl.elementsNamed("tr")) {
            for (tc in tr.elementsNamed("tc")) {
                collectCellContentRecursiveNoCount(tc, outParas)?.let { return it }
            }
        }
        return null
    }

    private fun collectCellContentRecursiveNoCount(container: XmlElement, outParas: MutableList<OfficeRawPara>): ImportRefusal? {
        for (child in container.elements()) {
            when (child.localName) {
                "p" -> parseParagraphElement(child, inTable = true, outParas = outParas, outBlocks = null)
                    ?.let { return it }
                "tbl" -> flattenNestedTableInto(child, outParas)?.let { return it }
                "sdt" -> child.firstElement("sdtContent")?.let { sc ->
                    collectCellContentRecursiveNoCount(sc, outParas)?.let { return it }
                }
                "AlternateContent" -> selectAlternateContentBranch(child)?.let { branch ->
                    collectCellContentRecursiveNoCount(branch, outParas)?.let { return it }
                }
                "customXml", "smartTag", "ins", "moveTo" -> {
                    if (child.localName == "ins" || child.localName == "moveTo") {
                        losses.add(ImportLoss.TrackedChanges)
                    }
                    collectCellContentRecursiveNoCount(child, outParas)?.let { return it }
                }
                "del", "moveFrom" -> losses.add(ImportLoss.TrackedChanges)
            }
        }
        return null
    }

    private fun handleSectPr(sectPr: XmlElement) {
        val cols = sectPr.firstElement("cols")
        val colNum = cols?.let { attrByLocal(it, "num")?.toIntOrNull() } ?: 1
        if (colNum > 1) {
            losses.add(ImportLoss.PageLayout)
        }
        for (child in sectPr.elements()) {
            if (child.localName == "headerReference" || child.localName == "footerReference") {
                attrByLocal(child, "id")?.let { referencedHeaderFooterRIds += it }
            }
        }
    }

    private fun extractCheckboxState(sdtPr: XmlElement): Boolean? {
        val cb = sdtPr.firstElement("checkbox") ?: return null
        val checkedVal = cb.firstElement("checked")?.let { attrVal(it, "val")?.lowercase() }
        return checkedVal == "1" || checkedVal == "true"
    }

    private fun selectAlternateContentBranch(altContent: XmlElement): XmlElement? =
        altContent.firstElement("Choice") ?: altContent.firstElement("Fallback")

    private fun decodeDocxSym(symEl: XmlElement): String? {
        val hex = attrVal(symEl, "char")?.trim() ?: return null
        val cp = hex.toIntOrNull(16) ?: return null
        if (cp in 0xF000..0xF8FF || cp !in 0x20..0x10FFFF || cp in 0xD800..0xDFFF) return null
        return codePointToString(cp)
    }
}

private fun XmlElement.firstElementDescendant(localName: String): XmlElement? =
    elementsNamed(localName, recursive = true).firstOrNull()

private fun attrVal(el: XmlElement, localAttr: String): String? =
    el.attr("w:$localAttr") ?: el.attr(localAttr) ?: attrByLocal(el, localAttr)
