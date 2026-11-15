package com.melanoxy.noteelus.data.importing

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PdfPreparedPage(
    val pageIndex: Int,
    val width: Double,
    val height: Double,
    val rawPieceCount: Int,
    val allPiecesInvisible: Boolean,
    val lines: List<PdfLine>,
    val keptImages: List<PdfImagePiece>,
    val nonKeptImageBoxes: List<Pair<Double, Double>>,
    val textNotReadFlag: Boolean,
    val imagesNotKeptRaw: Int,
    val annotationsCount: Int,
    val linksNotKeptRaw: Int,
    val unsupportedOrInitiallyUnmatchedLinks: Int,
    val supportedLinkIds: Set<Int>,
    val cutShortFlag: Boolean,
)

private val TITLE_BAD_SUFFIXES = listOf(
    ".pdf", ".doc", ".docx", ".odt", ".rtf", ".txt", ".pages", ".tex", ".indd",
)
private val TITLE_BAD_PREFIXES = listOf(
    "microsoft word - ", "untitled", "sans titre",
)
private val BULLET_MARKER_CHARS = setOf(
    '•', '◦', '▪', '▫', '‣', '⁃', '∙', '●', '○', '■', '□', '➢', '►', '¤', '·', '–', '—', '-', '*',
)

internal fun preparePdfPage(page: PdfPageContent): PdfPreparedPage {
    val lines = extractPageLines(page)
    val linkSummary = summarizePageLinks(page, lines)
    val keptImages = page.images.filter { it.jpeg != null }
    val nonKeptBoxes = page.images.filter { it.jpeg == null }.map { it.width to it.height }
    return PdfPreparedPage(
        pageIndex = page.index,
        width = page.width,
        height = page.height,
        rawPieceCount = page.pieces.size,
        allPiecesInvisible = page.pieces.isNotEmpty() && page.pieces.all { it.invisible },
        lines = lines,
        keptImages = keptImages,
        nonKeptImageBoxes = nonKeptBoxes,
        textNotReadFlag = page.textNotRead > 0 || page.rotatedNotRead > 0 || page.contentUnreadable > 0,
        imagesNotKeptRaw = page.imagesNotKept,
        annotationsCount = page.annotations + page.formFields,
        linksNotKeptRaw = page.linksNotKept,
        unsupportedOrInitiallyUnmatchedLinks = linkSummary.unsupportedOrUnmatchedCount,
        supportedLinkIds = linkSummary.supportedIds,
        cutShortFlag = page.cutShort,
    )
}

internal fun buildBlocksFromPages(
    pages: List<PdfPageContent>,
    title: String? = null,
): ImportedDocument {
    val prepared = pages.map { preparePdfPage(it) }
    val allLines = prepared.map { it.lines }
    val bodySize = dominantBodySize(allLines)
    val monoFraction = computeMonospaceCharFraction(allLines)
    return assemblePdfDocument(
        pages = prepared,
        bodySize = bodySize,
        monospaceCharFraction = monoFraction,
        pagesBeyondLimit = 0,
        titleFromInfo = title,
    )
}

internal fun computeMonospaceCharFraction(linesByPage: List<List<PdfLine>>): Double {
    var totalChars = 0
    var monoChars = 0
    for (lines in linesByPage) {
        for (line in lines) {
            for (span in line.spans) {
                if (span.isGapSpace) continue
                val count = span.text.count { !it.isWhitespace() }
                totalChars += count
                if (span.monospace) monoChars += count
            }
        }
    }
    return if (totalChars == 0) 0.0 else monoChars.toDouble() / totalChars.toDouble()
}

internal fun assemblePdfDocument(
    pages: List<PdfPreparedPage>,
    bodySize: Double,
    monospaceCharFraction: Double,
    pagesBeyondLimit: Int,
    titleFromInfo: String?,
): ImportedDocument {
    val effBodySize = bodySize.coerceAtLeast(1.0)
    val runningHeads = stripRunningHeads(pages.map { it.height to it.lines })
    val cleanLinesByPage = runningHeads.pagesLines

    val globalFlags = detectGlobalStyleFlags(cleanLinesByPage)
    val isMonoBody = monospaceCharFraction > 0.60
    val docPitch = computeDocumentBodyPitch(cleanLinesByPage, effBodySize)

    val pageSlicesList = ArrayList<List<PdfColumnSlice>>(pages.size)
    var docSingleColWidth = 0.0
    for (pIdx in pages.indices) {
        val slices = orderPageColumns(cleanLinesByPage[pIdx], effBodySize)
        pageSlicesList.add(slices)
        val bandCounts = HashMap<Int, Int>(slices.size)
        for (s in slices) {
            bandCounts[s.bandId] = (bandCounts[s.bandId] ?: 0) + 1
        }
        for (s in slices) {
            if (bandCounts[s.bandId] == 1) {
                docSingleColWidth = maxOf(docSingleColWidth, s.maxX - s.minX)
            }
        }
    }

    val pageDraftStreams = ArrayList<MutableList<PageDraftElement>>(pages.size)
    val droppedScanImagesPerPage = IntArray(pages.size)
    for (pIdx in pages.indices) {
        val page = pages[pIdx]
        val slices = pageSlicesList[pIdx]
        val keptAfterOcr = ArrayList<PdfImagePiece>(page.keptImages.size)
        for (img in page.keptImages) {
            if (isDecorationBox(img.width, img.height, effBodySize)) continue
            if (page.allPiecesInvisible &&
                page.width > 0.0 &&
                page.height > 0.0 &&
                img.width >= 0.80 * page.width &&
                img.height >= 0.80 * page.height
            ) {
                droppedScanImagesPerPage[pIdx]++
                continue
            }
            keptAfterOcr.add(img)
        }

        val elements = buildPlacedPageElements(
            pageIndex = page.pageIndex,
            pageWidth = page.width,
            docSingleColWidth = docSingleColWidth,
            slices = slices,
            images = keptAfterOcr,
            bodySize = effBodySize,
            docPitch = docPitch,
            isMonoBody = isMonoBody,
        )
        pageDraftStreams.add(elements.toMutableList())
    }

    val mergedStream = mergeAcrossPageBreaks(
        pageDraftStreams = pageDraftStreams,
        bodySize = effBodySize,
    )

    val losses = LossCounter()
    losses.add(ImportLoss.HeadersAndFooters, runningHeads.headersAndFootersCount)

    for (pIdx in pages.indices) {
        val p = pages[pIdx]
        val decorNonKept = p.nonKeptImageBoxes.count { (w, h) -> isDecorationBox(w, h, effBodySize) }
        val picsNotKept = (p.imagesNotKeptRaw - decorNonKept).coerceAtLeast(0) + droppedScanImagesPerPage[pIdx]
        losses.add(ImportLoss.PicturesNotKept, picsNotKept)
        if (p.textNotReadFlag) {
            losses.add(ImportLoss.TextNotRead, 1)
        } else if (cleanLinesByPage[pIdx].isEmpty()) {
            losses.add(ImportLoss.PagesWithoutText, 1)
        }
        losses.add(ImportLoss.Annotations, p.annotationsCount)
    }
    if (pagesBeyondLimit > 0 || pages.any { it.cutShortFlag }) {
        losses.add(ImportLoss.CutShort, 1)
    }

    val pictures = PictureCollector()
    val emittedLinksByPage: MutableMap<Int, MutableSet<Int>> = HashMap()
    var tablesFlattened = 0
    val headingRanks = collectHeadingRankMap(mergedStream)

    val styleCtx = InlineConversionContext(
        stripGlobalBold = globalFlags.stripBold,
        stripGlobalItalic = globalFlags.stripItalic,
        isMonoBody = isMonoBody,
        emittedLinksByPage = emittedLinksByPage,
    )

    val blocks = ArrayList<ImportBlock>(mergedStream.size)
    for (elem in mergedStream) {
        when (elem) {
            is DraftBlock.Picture -> {
                val bytes = elem.image.jpeg ?: continue
                val picIdx = pictures.add(bytes, suggestedName = null, losses = losses) ?: continue
                blocks.add(ImportBlock.Paragraph(listOf(InlinePiece.Picture(picIdx))))
            }
            is DraftBlock.Table -> {
                tablesFlattened++
                val pieces = ArrayList<InlinePiece>()
                for (r in elem.rows.indices) {
                    if (r > 0) pieces.add(InlinePiece.Break)
                    pieces.addAll(linesToInlines(listOf(elem.rows[r].line), elem.rows[r].pageIndex, styleCtx))
                }
                if (pieces.isNotEmpty()) blocks.add(ImportBlock.Paragraph(pieces))
            }
            is DraftBlock.Heading -> {
                val rankIdx = headingRanks[(elem.fontSize * 2.0).roundToInt()] ?: 2
                val level = (rankIdx + 1).coerceIn(1, 3)
                val inlines = linesGroupToInlines(elem.lines, styleCtx, isMonoBody)
                if (inlines.isNotEmpty()) blocks.add(ImportBlock.Heading(level, inlines))
            }
            is DraftBlock.Quote -> {
                val renderedParas = elem.paragraphs.mapNotNull { paraLines ->
                    linesGroupToInlines(paraLines, styleCtx, isMonoBody).takeIf { it.isNotEmpty() }
                }
                if (renderedParas.isNotEmpty()) blocks.add(ImportBlock.Quote(renderedParas))
            }
            is DraftBlock.Code -> {
                val codeText = renderCodeLines(elem.lines)
                if (codeText.isNotEmpty()) blocks.add(ImportBlock.Code(codeText))
            }
            is DraftBlock.ListGroup -> {
                val items = buildNormalizedListItems(elem.items, styleCtx, effBodySize, isMonoBody)
                if (items.isNotEmpty()) blocks.add(ImportBlock.ItemList(items))
            }
            is DraftBlock.Paragraph -> {
                val inlines = linesGroupToInlines(elem.lines, styleCtx, isMonoBody)
                if (inlines.isNotEmpty()) blocks.add(ImportBlock.Paragraph(inlines))
            }
        }
    }

    losses.add(ImportLoss.TablesFlattened, tablesFlattened)

    for (p in pages) {
        val emitted = emittedLinksByPage[p.pageIndex].orEmpty()
        val droppedSupported = p.supportedLinkIds.count { it !in emitted }
        losses.add(
            ImportLoss.LinksNotKept,
            p.linksNotKeptRaw + p.unsupportedOrInitiallyUnmatchedLinks + droppedSupported,
        )
    }

    val title = resolvePdfTitle(titleFromInfo, blocks)
    return ImportedDocument(
        title = title,
        pictures = pictures.pictures,
        readerLosses = losses.snapshot(),
        blocks = blocks,
    )
}

private data class GlobalStyleFlags(
    val stripBold: Boolean,
    val stripItalic: Boolean,
)

private fun detectGlobalStyleFlags(linesByPage: List<List<PdfLine>>): GlobalStyleFlags {
    var total = 0
    var bold = 0
    var italic = 0
    for (lines in linesByPage) {
        for (line in lines) {
            for (span in line.spans) {
                if (span.isGapSpace) continue
                val n = span.text.count { !it.isWhitespace() }
                total += n
                if (span.bold) bold += n
                if (span.italic) italic += n
            }
        }
    }
    return GlobalStyleFlags(
        stripBold = total > 0 && bold == total,
        stripItalic = total > 0 && italic == total,
    )
}

private fun isDecorationBox(width: Double, height: Double, bodySize: Double): Boolean {
    val limit = 1.5 * bodySize
    return width <= limit && height <= limit
}

private fun computeDocumentBodyPitch(linesByPage: List<List<PdfLine>>, bodySize: Double): Double? {
    val pitches = ArrayList<Double>()
    for (lines in linesByPage) {
        for (i in 1 until lines.size) {
            val prev = lines[i - 1]
            val cur = lines[i]
            val dy = prev.baseline - cur.baseline
            if (dy > 0.0 && dy < 3.0 * bodySize &&
                abs(prev.fontSize - bodySize) <= 1.5 &&
                abs(cur.fontSize - bodySize) <= 1.5
            ) {
                pitches.add(dy)
            }
        }
    }
    if (pitches.size < 2) return null
    pitches.sort()
    return pitches[pitches.size / 2]
}

private fun computeSlicePitch(lines: List<PdfLine>, bodySize: Double, docPitch: Double?): Double? {
    val bodyPairs = ArrayList<Double>()
    val anyPairs = ArrayList<Double>()
    for (i in 1 until lines.size) {
        val dy = lines[i - 1].baseline - lines[i].baseline
        if (dy <= 0.0 || dy >= 2.5 * maxOf(lines[i - 1].fontSize, lines[i].fontSize)) continue
        anyPairs.add(dy)
        if (abs(lines[i - 1].fontSize - bodySize) <= 1.5 && abs(lines[i].fontSize - bodySize) <= 1.5) {
            bodyPairs.add(dy)
        }
    }
    val chosen = when {
        bodyPairs.size >= 2 -> bodyPairs
        anyPairs.size >= 2 -> anyPairs
        else -> return docPitch
    }
    chosen.sort()
    return chosen[chosen.size / 2]
}

private data class PageLineRef(
    val line: PdfLine,
    val pageIndex: Int,
)

private data class ParsedListMarker(
    val kind: ItemKind,
    val number: Int?,
    val markerX: Double,
    val contentLine: PdfLine,
)

private data class DraftListEntry(
    val kind: ItemKind,
    val number: Int?,
    val markerX: Double,
    val lines: List<PageLineRef>,
)

private sealed interface DraftBlock {
    val lowestBaseline: Double
    val highestBaseline: Double

    data class Heading(
        val fontSize: Double,
        val lines: List<PageLineRef>,
    ) : DraftBlock {
        override val highestBaseline: Double get() = lines.first().line.baseline
        override val lowestBaseline: Double get() = lines.last().line.baseline
    }

    data class Quote(
        val paragraphs: MutableList<List<PageLineRef>>,
    ) : DraftBlock {
        override val highestBaseline: Double get() = paragraphs.first().first().line.baseline
        override val lowestBaseline: Double get() = paragraphs.last().last().line.baseline
    }

    data class Paragraph(
        val lines: MutableList<PageLineRef>,
        val colMinX: Double,
        val colRefWidth: Double,
    ) : DraftBlock {
        override val highestBaseline: Double get() = lines.first().line.baseline
        override val lowestBaseline: Double get() = lines.last().line.baseline
    }

    data class Code(
        val lines: List<PageLineRef>,
    ) : DraftBlock {
        override val highestBaseline: Double get() = lines.first().line.baseline
        override val lowestBaseline: Double get() = lines.last().line.baseline
    }

    data class Table(
        val rows: List<PageLineRef>,
    ) : DraftBlock {
        override val highestBaseline: Double get() = rows.first().line.baseline
        override val lowestBaseline: Double get() = rows.last().line.baseline
    }

    data class ListGroup(
        val items: MutableList<DraftListEntry>,
    ) : DraftBlock {
        override val highestBaseline: Double get() = items.first().lines.first().line.baseline
        override val lowestBaseline: Double get() = items.last().lines.last().line.baseline
    }

    data class Picture(
        val image: PdfImagePiece,
    ) : DraftBlock {
        override val highestBaseline: Double get() = image.y + image.height
        override val lowestBaseline: Double get() = image.y
    }
}

private typealias PageDraftElement = DraftBlock

private fun buildPlacedPageElements(
    pageIndex: Int,
    pageWidth: Double,
    docSingleColWidth: Double,
    slices: List<PdfColumnSlice>,
    images: List<PdfImagePiece>,
    bodySize: Double,
    docPitch: Double?,
    isMonoBody: Boolean,
): List<DraftBlock> {
    if (slices.isEmpty()) {
        return images.map { DraftBlock.Picture(it) }
    }

    val bandCounts = HashMap<Int, Int>(slices.size)
    for (slice in slices) {
        bandCounts[slice.bandId] = (bandCounts[slice.bandId] ?: 0) + 1
    }
    val sliceBlockLists = ArrayList<MutableList<DraftBlock>>(slices.size)
    for (slice in slices) {
        val isSingleNarrowCol = slices.size == 1 || bandCounts[slice.bandId] == 1
        val built = buildSliceDraftBlocks(
            pageIndex = pageIndex,
            slice = slice,
            pageWidth = pageWidth,
            docSingleColWidth = docSingleColWidth,
            isSingleColumnInBand = isSingleNarrowCol,
            bodySize = bodySize,
            docPitch = docPitch,
            isMonoBody = isMonoBody,
        )
        sliceBlockLists.add(built.toMutableList())
    }

    if (images.isEmpty()) {
        return sliceBlockLists.flatten()
    }

    // Group placed images per slice without changing reading order of slices.
    val (bandMetas, bandsDisjointDecreasing) = if (slices.size > 1) {
        buildPlacedBandMetas(slices)
    } else {
        emptyList<PlacedBandMeta>() to true
    }
    val prefixMinBySlice = arrayOfNulls<DoubleArray>(slices.size)
    val beforeSlice = Array<MutableList<PdfImagePiece>>(slices.size) { ArrayList() }
    val afterBlockInSlice = Array<MutableMap<Int, MutableList<PdfImagePiece>>>(slices.size) { HashMap() }

    for (img in images) {
        val imageTop = img.y + img.height
        val targetSliceIdx = pickTargetSliceForImage(
            img = img,
            slices = slices,
            sliceBlockLists = sliceBlockLists,
            bandMetas = bandMetas,
            bandsDisjointDecreasing = bandsDisjointDecreasing,
        )
        val blocks = sliceBlockLists[targetSliceIdx]
        val afterIdx = findAfterBlockIndex(blocks, prefixMinBySlice, targetSliceIdx, imageTop)
        if (afterIdx < 0) {
            beforeSlice[targetSliceIdx].add(img)
        } else {
            afterBlockInSlice[targetSliceIdx].getOrPut(afterIdx) { ArrayList() }.add(img)
        }
    }

    val out = ArrayList<DraftBlock>()
    for (sIdx in slices.indices) {
        for (img in beforeSlice[sIdx]) out.add(DraftBlock.Picture(img))
        val blocks = sliceBlockLists[sIdx]
        for (bIdx in blocks.indices) {
            out.add(blocks[bIdx])
            val tailImgs = afterBlockInSlice[sIdx][bIdx]
            if (tailImgs != null) {
                for (img in tailImgs) out.add(DraftBlock.Picture(img))
            }
        }
    }
    return out
}

private class PlacedBandMeta(
    val minY: Double,
    val maxY: Double,
    val candidateIndices: IntArray,
)

private fun buildPlacedBandMetas(slices: List<PdfColumnSlice>): Pair<List<PlacedBandMeta>, Boolean> {
    val indicesByBand = HashMap<Int, ArrayList<Int>>()
    val orderedBandIds = ArrayList<Int>()
    for (sIdx in slices.indices) {
        val bId = slices[sIdx].bandId
        var list = indicesByBand[bId]
        if (list == null) {
            list = ArrayList(3)
            indicesByBand[bId] = list
            orderedBandIds.add(bId)
        }
        list.add(sIdx)
    }
    val metas = ArrayList<PlacedBandMeta>(orderedBandIds.size)
    var disjointDecreasing = true
    var prevMinY = Double.POSITIVE_INFINITY
    for (bIdx in orderedBandIds.indices) {
        val indicesList = indicesByBand[orderedBandIds[bIdx]]!!
        var maxY = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        for (sIdx in indicesList) {
            val s = slices[sIdx]
            if (s.lines.isEmpty()) continue
            val firstBase = s.lines.first().baseline
            val lastBase = s.lines.last().baseline
            if (firstBase > maxY) maxY = firstBase
            if (lastBase < minY) minY = lastBase
        }
        if (maxY < minY || (bIdx > 0 && !(prevMinY > maxY))) {
            disjointDecreasing = false
        }
        prevMinY = minY
        metas.add(
            PlacedBandMeta(
                minY = minY,
                maxY = maxY,
                candidateIndices = indicesList.toIntArray(),
            )
        )
    }
    return metas to disjointDecreasing
}

private fun bandDistance(meta: PlacedBandMeta, imageTop: Double): Double = when {
    imageTop > meta.maxY -> imageTop - meta.maxY
    imageTop < meta.minY -> meta.minY - imageTop
    else -> 0.0
}

private fun findAfterBlockIndex(
    blocks: List<DraftBlock>,
    prefixMinBySlice: Array<DoubleArray?>,
    sliceIdx: Int,
    imageTop: Double,
): Int {
    if (blocks.isEmpty()) return -1
    val prefixMin = prefixMinBySlice[sliceIdx] ?: run {
        DoubleArray(blocks.size).also { arr ->
            var curMin = Double.POSITIVE_INFINITY
            for (bIdx in blocks.indices) {
                val v = blocks[bIdx].lowestBaseline
                curMin = when {
                    bIdx == 0 -> v
                    curMin.isNaN() || v.isNaN() -> Double.NaN
                    v < curMin -> v
                    else -> curMin
                }
                arr[bIdx] = curMin
            }
            prefixMinBySlice[sliceIdx] = arr
        }
    }
    // prefixMin is monotonically non-increasing, matching the first block below imageTop.
    var lo = 0
    var hi = prefixMin.size - 1
    var afterIdx = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (prefixMin[mid] >= imageTop) {
            afterIdx = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return afterIdx
}

private fun pickTargetSliceForImage(
    img: PdfImagePiece,
    slices: List<PdfColumnSlice>,
    sliceBlockLists: List<List<DraftBlock>>,
    bandMetas: List<PlacedBandMeta>,
    bandsDisjointDecreasing: Boolean,
): Int {
    if (slices.size == 1 || bandMetas.isEmpty()) return 0
    val imageTop = img.y + img.height
    val imgCenterX = img.x + img.width / 2.0

    val chosenBandMeta = if (bandMetas.size == 1) {
        bandMetas[0]
    } else if (bandsDisjointDecreasing) {
        var lo = 0
        var hi = bandMetas.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (bandMetas[mid].minY <= imageTop) {
                hi = mid
            } else {
                lo = mid + 1
            }
        }
        when {
            lo == 0 -> bandMetas[0]
            lo >= bandMetas.size -> bandMetas.last()
            bandDistance(bandMetas[lo], imageTop) < bandDistance(bandMetas[lo - 1], imageTop) -> bandMetas[lo]
            else -> bandMetas[lo - 1]
        }
    } else {
        var bestBand = bandMetas[0]
        var bestScore = Double.MAX_VALUE
        for (meta in bandMetas) {
            val dist = bandDistance(meta, imageTop)
            if (dist < bestScore) {
                bestScore = dist
                bestBand = meta
            }
        }
        bestBand
    }

    val candidateIndices = chosenBandMeta.candidateIndices
    if (candidateIndices.size == 1) return candidateIndices[0]

    // Prefer a slice containing blocks whose horizontal interval covers the image center.
    var bestIdx = candidateIndices[0]
    var bestDistX = Double.MAX_VALUE
    for (idx in candidateIndices) {
        val s = slices[idx]
        if (sliceBlockLists[idx].isEmpty()) continue
        val dist = when {
            imgCenterX < s.minX -> s.minX - imgCenterX
            imgCenterX > s.maxX -> imgCenterX - s.maxX
            else -> 0.0
        }
        if (dist < bestDistX) {
            bestDistX = dist
            bestIdx = idx
        }
    }
    return bestIdx
}

private fun buildSliceDraftBlocks(
    pageIndex: Int,
    slice: PdfColumnSlice,
    pageWidth: Double,
    docSingleColWidth: Double,
    isSingleColumnInBand: Boolean,
    bodySize: Double,
    docPitch: Double?,
    isMonoBody: Boolean,
): List<DraftBlock> {
    val lines = slice.lines
    if (lines.isEmpty()) return emptyList()

    val slicePitch = computeSlicePitch(lines, bodySize, docPitch)
    val colMinX = slice.minX
    val rawWidth = (slice.maxX - colMinX).coerceAtLeast(1.0)
    val baseWidth = if (isSingleColumnInBand) maxOf(rawWidth, docSingleColWidth) else rawWidth
    val refWidth = if (isSingleColumnInBand && pageWidth > 0.0 && baseWidth < 0.25 * pageWidth) {
        maxOf(baseWidth, 0.60 * pageWidth)
    } else {
        baseWidth
    }

    val parsedMarkers = Array<ParsedListMarker?>(lines.size) { i ->
        val l = lines[i]
        if (l.fontSize >= 1.15 * bodySize) null else parseListMarker(l)
    }
    val tableGroupId = detectTableRuns(lines, parsedMarkers, bodySize, slicePitch)

    val draftBlocks = ArrayList<DraftBlock>()
    fun addDraft(block: DraftBlock) {
        val last = draftBlocks.lastOrNull()
        if (last is DraftBlock.Quote && block is DraftBlock.Quote) {
            last.paragraphs.addAll(block.paragraphs)
        } else {
            draftBlocks.add(block)
        }
    }

    var i = 0
    while (i < lines.size) {
        val tblId = tableGroupId[i]
        if (tblId >= 0) {
            val tableRows = ArrayList<PageLineRef>()
            while (i < lines.size && tableGroupId[i] == tblId) {
                tableRows.add(PageLineRef(lines[i], pageIndex))
                i++
            }
            addDraft(DraftBlock.Table(tableRows))
            continue
        }

        val marker = parsedMarkers[i]
        if (marker != null) {
            val items = ArrayList<DraftListEntry>()
            var lastLevel0Kind: ItemKind? = null
            val firstMarkerX = marker.markerX
            var curListBaseX = firstMarkerX

            while (i < lines.size && tableGroupId[i] < 0) {
                val m = parsedMarkers[i] ?: break
                curListBaseX = minOf(curListBaseX, m.markerX)
                val approxLevel0 = (m.markerX - curListBaseX) <= 0.8 * bodySize
                if (approxLevel0 && lastLevel0Kind != null && (m.kind != lastLevel0Kind)) {
                    break
                }
                if (approxLevel0 && lastLevel0Kind == null) {
                    lastLevel0Kind = m.kind
                }

                val itemLines = ArrayList<PageLineRef>()
                itemLines.add(PageLineRef(m.contentLine, pageIndex))
                var prevLineInItem = lines[i]
                i++
                while (i < lines.size && tableGroupId[i] < 0 && parsedMarkers[i] == null) {
                    val nextL = lines[i]
                    if (!canContinueListItem(prevLineInItem, nextL, m.markerX, m.contentLine.x, colMinX, refWidth, bodySize, slicePitch, isMonoBody)) {
                        break
                    }
                    itemLines.add(PageLineRef(nextL, pageIndex))
                    prevLineInItem = nextL
                    i++
                }
                items.add(DraftListEntry(m.kind, m.number, m.markerX, itemLines))
            }
            addDraft(DraftBlock.ListGroup(items))
            continue
        }

        if (!isMonoBody && isPureCodeLine(lines[i])) {
            val codeLines = ArrayList<PageLineRef>()
            codeLines.add(PageLineRef(lines[i], pageIndex))
            i++
            while (i < lines.size && tableGroupId[i] < 0 && parsedMarkers[i] == null && isPureCodeLine(lines[i])) {
                val prevL = codeLines.last().line
                val dy = prevL.baseline - lines[i].baseline
                val maxDy = maxLinePitch(prevL.fontSize, lines[i].fontSize, bodySize, slicePitch)
                if (dy > maxDy || dy < -0.5 * bodySize) break
                codeLines.add(PageLineRef(lines[i], pageIndex))
                i++
            }
            addDraft(DraftBlock.Code(codeLines))
            continue
        }

        val run = ArrayList<PageLineRef>()
        run.add(PageLineRef(lines[i], pageIndex))
        i++
        while (i < lines.size && tableGroupId[i] < 0 && parsedMarkers[i] == null && (isMonoBody || !isPureCodeLine(lines[i]))) {
            val prevL = run.last().line
            val curL = lines[i]
            if (shouldBreakRun(prevL, curL, colMinX, refWidth, bodySize, slicePitch)) break
            run.add(PageLineRef(curL, pageIndex))
            i++
        }

        val rawLines = run.map { it.line }
        val isAllItalic = rawLines.all { lineHasOnlyItalicContent(it) }
        val allIndentedQuote = isAllItalic && rawLines.all { it.x - colMinX >= 0.75 * bodySize }
        val isHeadingSize = rawLines.all { it.fontSize >= 1.15 * bodySize }

        when {
            allIndentedQuote -> addDraft(DraftBlock.Quote(mutableListOf(run)))
            isHeadingSize && run.size <= 2 -> addDraft(DraftBlock.Heading(rawLines[0].fontSize, run))
            else -> addDraft(DraftBlock.Paragraph(run, colMinX, refWidth))
        }
    }

    return draftBlocks
}

private fun detectTableRuns(
    lines: List<PdfLine>,
    parsedMarkers: Array<ParsedListMarker?>,
    bodySize: Double,
    slicePitch: Double?,
): IntArray {
    val ids = IntArray(lines.size) { -1 }
    var nextId = 0
    var i = 0
    val maxRowPitch = maxOf(3.0 * bodySize, 2.5 * (slicePitch ?: (1.2 * bodySize)))
    while (i < lines.size) {
        if (!isTableRowCandidate(lines[i], parsedMarkers[i], bodySize)) {
            i++
            continue
        }
        var end = i
        while (end + 1 < lines.size && isTableRowCandidate(lines[end + 1], parsedMarkers[end + 1], bodySize)) {
            val dy = lines[end].baseline - lines[end + 1].baseline
            if (dy <= 0.0 || dy > maxRowPitch) break
            if (!rowsShareCellStart(lines[end], lines[end + 1], bodySize)) break
            end++
        }
        if (end > i) {
            val id = nextId++
            for (k in i..end) ids[k] = id
            i = end + 1
        } else {
            i++
        }
    }
    return ids
}

private fun isTableRowCandidate(line: PdfLine, marker: ParsedListMarker?, bodySize: Double): Boolean =
    marker == null && line.wideGapCount >= 1 && line.fontSize < 1.5 * bodySize

private fun isNonDecreasing(values: List<Double>): Boolean {
    for (i in 1 until values.size) {
        if (values[i] < values[i - 1]) return false
    }
    return true
}

private fun rowsShareCellStart(a: PdfLine, b: PdfLine, bodySize: Double): Boolean {
    val aStarts = a.interiorCellStarts
    val bStarts = b.interiorCellStarts
    if (aStarts.isEmpty() || bStarts.isEmpty()) return false
    val aSorted = if (isNonDecreasing(aStarts)) aStarts else aStarts.sorted()
    val bSorted = if (isNonDecreasing(bStarts)) bStarts else bStarts.sorted()
    val tol = 1.0 * bodySize
    var i = 0
    var j = 0
    while (i < aSorted.size && j < bSorted.size) {
        val ax = aSorted[i]
        val bx = bSorted[j]
        if (abs(ax - bx) <= tol) return true
        if (ax < bx) i++ else j++
    }
    return false
}

private fun parseListMarker(line: PdfLine): ParsedListMarker? {
    val text = line.text
    if (text.isEmpty()) return null
    val first = text[0]

    var kind: ItemKind? = null
    var number: Int? = null
    var markerEnd = -1

    if (first in BULLET_MARKER_CHARS) {
        if (text.length >= 2 && text[1].isWhitespace()) {
            kind = ItemKind.Bullet
            markerEnd = 1
        }
    } else if (first in '0'..'9') {
        var idx = 0
        while (idx < text.length && text[idx] in '0'..'9' && idx < 3) idx++
        if (idx in 1..2 && idx + 1 < text.length && (text[idx] == '.' || text[idx] == ')') && text[idx + 1].isWhitespace()) {
            kind = ItemKind.Numbered
            number = text.substring(0, idx).toIntOrNull()
            markerEnd = idx + 1
        }
    } else if (first in 'a'..'z' && text.length >= 3 && text[1] == ')' && text[2].isWhitespace()) {
        kind = ItemKind.Numbered
        number = (first - 'a') + 1
        markerEnd = 2
    }

    if (kind == null || markerEnd <= 0) return null
    var contentStart = markerEnd
    while (contentStart < text.length && text[contentStart].isWhitespace()) contentStart++
    if (contentStart >= text.length) return null

    val strippedSpans = dropLeadingCharsFromSpans(line.spans, contentStart) ?: return null
    val contentLine = PdfLine(
        spans = strippedSpans,
        baseline = line.baseline,
        x = strippedSpans.first().x,
        endX = strippedSpans.last().endX,
        fontSize = line.fontSize,
        wideGapCount = 0,
        interiorCellStarts = emptyList(),
        hadLeadingSpace = false,
        hadTrailingSpace = line.hadTrailingSpace,
    )
    return ParsedListMarker(kind = kind, number = number, markerX = line.x, contentLine = contentLine)
}

private fun dropLeadingCharsFromSpans(spans: List<PdfLineSpan>, charsToDrop: Int): List<PdfLineSpan>? {
    var rem = charsToDrop
    val out = ArrayList<PdfLineSpan>(spans.size)
    for (span in spans) {
        if (rem <= 0) {
            out.add(span)
            continue
        }
        if (span.text.length <= rem) {
            rem -= span.text.length
        } else {
            val rest = span.text.substring(rem)
            rem = 0
            val frac = (span.text.length - rest.length).toDouble() / span.text.length.toDouble()
            val newX = span.x + frac * (span.endX - span.x)
            out.add(span.copy(text = rest, x = newX))
        }
    }
    val cleaned = out.dropWhile { it.isGapSpace || it.text.isBlank() }
    return if (cleaned.isEmpty()) null else cleaned
}

private fun maxLinePitch(prevSize: Double, curSize: Double, bodySize: Double, slicePitch: Double?): Double {
    val maxSize = maxOf(prevSize, curSize)
    if (slicePitch == null) return 1.5 * maxSize
    return if (maxSize > bodySize + 0.5) {
        maxOf(1.35 * slicePitch, 1.5 * maxSize)
    } else {
        1.35 * slicePitch
    }
}

private fun canContinueListItem(
    prev: PdfLine,
    cur: PdfLine,
    markerX: Double,
    textStartX: Double,
    colMinX: Double,
    refWidth: Double,
    bodySize: Double,
    slicePitch: Double?,
    isMonoBody: Boolean,
): Boolean {
    if (!isMonoBody && isPureCodeLine(cur)) return false
    if (cur.fontSize >= 1.15 * bodySize) return false
    if (sizesDifferTooMuch(prev.fontSize, cur.fontSize)) return false
    val dy = prev.baseline - cur.baseline
    val maxDy = maxLinePitch(prev.fontSize, cur.fontSize, bodySize, slicePitch)
    if (dy < -0.5 * bodySize || dy > maxDy) return false

    val prevReachesWrap = ((prev.endX - colMinX) / refWidth) >= 0.75 || endsWithHyphenContinuation(prev.text)
    if (!prevReachesWrap) return false

    if (textStartX - markerX >= 0.5 * bodySize && cur.x < textStartX - 0.5 * bodySize) return false
    return cur.x >= colMinX - 0.5 * bodySize || cur.x >= markerX - 0.5 * bodySize
}

private fun shouldBreakRun(
    prev: PdfLine,
    cur: PdfLine,
    colMinX: Double,
    refWidth: Double,
    bodySize: Double,
    slicePitch: Double?,
): Boolean {
    val prevHeading = prev.fontSize >= 1.15 * bodySize
    val curHeading = cur.fontSize >= 1.15 * bodySize
    if (prevHeading != curHeading) return true
    if (sizesDifferTooMuch(prev.fontSize, cur.fontSize)) return true

    val prevQuoteLike = lineHasOnlyItalicContent(prev) && (prev.x - colMinX >= 0.75 * bodySize)
    val curQuoteLike = lineHasOnlyItalicContent(cur) && (cur.x - colMinX >= 0.75 * bodySize)
    if (prevQuoteLike != curQuoteLike) return true

    val dy = prev.baseline - cur.baseline
    val maxDy = maxLinePitch(prev.fontSize, cur.fontSize, bodySize, slicePitch)
    if (dy > maxDy || dy < -0.5 * bodySize) return true

    // Indent > 1.0 * bodySize when prev was not indented starts a new paragraph.
    if (cur.x - colMinX > 1.0 * bodySize && prev.x - colMinX <= 1.0 * bodySize) return true

    if (!(prevHeading && curHeading)) {
        val prevReachesWrap = ((prev.endX - colMinX) / refWidth) >= 0.75
        if (!prevReachesWrap && !endsWithHyphenContinuation(prev.text)) return true
    }

    return false
}

private fun sizesDifferTooMuch(a: Double, b: Double): Boolean {
    val minS = minOf(a, b).coerceAtLeast(1.0)
    return abs(a - b) > 0.15 * minS
}

private fun endsWithHyphenContinuation(text: String): Boolean {
    if (text.isEmpty()) return false
    val last = text.last()
    if (last == '\u00AD') return true
    return (last == '-' || last == '\u2010') && text.length >= 2 && text[text.length - 2].isLetter()
}

private fun isPureCodeLine(line: PdfLine): Boolean {
    var hasContent = false
    for (s in line.spans) {
        if (!s.isGapSpace && s.text.isNotBlank()) {
            if (!s.monospace) return false
            hasContent = true
        }
    }
    return hasContent
}

private fun lineHasOnlyItalicContent(line: PdfLine): Boolean {
    var hasContent = false
    for (s in line.spans) {
        if (!s.isGapSpace && s.text.isNotBlank()) {
            if (!s.italic) return false
            hasContent = true
        }
    }
    return hasContent
}

private fun mergeAcrossPageBreaks(
    pageDraftStreams: List<List<PageDraftElement>>,
    bodySize: Double,
): List<DraftBlock> {
    val out = ArrayList<DraftBlock>()
    for (pageElems in pageDraftStreams) {
        if (pageElems.isEmpty()) continue
        var startIdx = 0
        if (out.isNotEmpty()) {
            val prevBlock = out.last()
            val nextBlock = pageElems[0]
            if (prevBlock is DraftBlock.Paragraph && nextBlock is DraftBlock.Paragraph) {
                if (canMergeParagraphsAcrossPage(prevBlock, nextBlock, bodySize)) {
                    prevBlock.lines.addAll(nextBlock.lines)
                    out[out.lastIndex] = prevBlock.copy(
                        colMinX = nextBlock.colMinX,
                        colRefWidth = nextBlock.colRefWidth,
                    )
                    startIdx = 1
                }
            } else if (prevBlock is DraftBlock.ListGroup && nextBlock is DraftBlock.ListGroup) {
                if (canMergeListsAcrossPage(prevBlock, nextBlock, bodySize)) {
                    prevBlock.items.addAll(nextBlock.items)
                    startIdx = 1
                }
            } else if (prevBlock is DraftBlock.Quote && nextBlock is DraftBlock.Quote) {
                prevBlock.paragraphs.addAll(nextBlock.paragraphs)
                startIdx = 1
            }
        }
        for (k in startIdx until pageElems.size) {
            out.add(pageElems[k])
        }
    }
    return out
}

private fun canMergeParagraphsAcrossPage(
    prev: DraftBlock.Paragraph,
    next: DraftBlock.Paragraph,
    bodySize: Double,
): Boolean {
    val prevLast = prev.lines.last().line
    val nextFirst = next.lines.first().line
    if ((prevLast.fontSize >= 1.15 * bodySize) != (nextFirst.fontSize >= 1.15 * bodySize)) return false
    if (sizesDifferTooMuch(prevLast.fontSize, nextFirst.fontSize)) return false
    // Do not continue onto an indented paragraph on the next page.
    if (nextFirst.x - next.colMinX >= 0.75 * bodySize) return false
    val reach = (prevLast.endX - prev.colMinX) / prev.colRefWidth
    return reach >= 0.90 || endsWithHyphenContinuation(prevLast.text)
}

private fun canMergeListsAcrossPage(
    prev: DraftBlock.ListGroup,
    next: DraftBlock.ListGroup,
    bodySize: Double,
): Boolean {
    if (prev.items.isEmpty() || next.items.isEmpty()) return false
    val prevMinX = prev.items.minOf { it.markerX }
    var lastLevel0Kind = prev.items.first().kind
    for (it in prev.items) {
        if ((it.markerX - prevMinX) <= 0.8 * bodySize) lastLevel0Kind = it.kind
    }
    val nextMinX = next.items.minOf { it.markerX }
    val firstNextKind = next.items.first().kind
    val nextStartsAtMin = (next.items.first().markerX - nextMinX) <= 0.8 * bodySize
    return !nextStartsAtMin || lastLevel0Kind == firstNextKind
}

private fun collectHeadingRankMap(blocks: List<DraftBlock>): Map<Int, Int> {
    val halfPointSizes = HashSet<Int>()
    for (b in blocks) {
        if (b is DraftBlock.Heading) {
            halfPointSizes.add((b.fontSize * 2.0).roundToInt())
        }
    }
    if (halfPointSizes.isEmpty()) return emptyMap()
    val sorted = halfPointSizes.sortedDescending()
    val rankMap = HashMap<Int, Int>(sorted.size * 2)
    for (idx in sorted.indices) {
        rankMap[sorted[idx]] = idx
    }
    return rankMap
}

private fun buildNormalizedListItems(
    entries: List<DraftListEntry>,
    ctx: InlineConversionContext,
    bodySize: Double,
    isMonoBody: Boolean,
): List<ListItem> {
    val sortedDistinctXs = ArrayList<Double>()
    for (x in entries.map { it.markerX }.sorted()) {
        if (sortedDistinctXs.isEmpty() || x - sortedDistinctXs.last() > 0.8 * bodySize) {
            sortedDistinctXs.add(x)
        }
    }
    // Levels cap at 3, so checking past index 2 cannot change the normalized level.
    val maxCheck = minOf(3, sortedDistinctXs.size)
    fun levelForX(x: Double): Int {
        for (idx in 0 until maxCheck) {
            if (x - sortedDistinctXs[idx] <= 0.8 * bodySize) return idx
        }
        return (sortedDistinctXs.lastIndex).coerceIn(0, 3)
    }

    return entries.mapNotNull { entry ->
        val inlines = linesGroupToInlines(entry.lines, ctx, isMonoBody)
        if (inlines.isEmpty()) null else {
            ListItem(
                level = levelForX(entry.markerX),
                kind = entry.kind,
                number = entry.number,
                checked = false,
                content = inlines,
            )
        }
    }
}

private data class InlineConversionContext(
    val stripGlobalBold: Boolean,
    val stripGlobalItalic: Boolean,
    val isMonoBody: Boolean,
    val emittedLinksByPage: MutableMap<Int, MutableSet<Int>>,
)

private data class LineJoinDecision(
    val dropLastCharFromPrev: Boolean,
    val insertSpace: Boolean,
)

private fun decideLineJoin(prev: PdfLine, cur: PdfLine, isMonoPair: Boolean): LineJoinDecision {
    val pText = prev.text
    val cText = cur.text
    if (pText.isNotEmpty()) {
        val last = pText.last()
        if (last == '\u00AD') {
            return LineJoinDecision(dropLastCharFromPrev = true, insertSpace = false)
        }
        if ((last == '-' || last == '\u2010') && pText.length >= 2 && pText[pText.length - 2].isLetter()) {
            if (cText.firstOrNull()?.isLowerCase() == true) {
                return LineJoinDecision(dropLastCharFromPrev = true, insertSpace = false)
            }
            return LineJoinDecision(dropLastCharFromPrev = false, insertSpace = true)
        }
    }
    if (isMonoPair && !prev.hadTrailingSpace && !cur.hadLeadingSpace) {
        return LineJoinDecision(dropLastCharFromPrev = false, insertSpace = false)
    }
    return LineJoinDecision(dropLastCharFromPrev = false, insertSpace = true)
}

private fun isLineAllMono(line: PdfLine): Boolean {
    var hasContent = false
    for (s in line.spans) {
        if (!s.isGapSpace && s.text.isNotBlank()) {
            if (!s.monospace) return false
            hasContent = true
        }
    }
    return hasContent
}

private fun linesGroupToInlines(
    refs: List<PageLineRef>,
    ctx: InlineConversionContext,
    isMonoBody: Boolean,
): List<InlinePiece> {
    if (refs.isEmpty()) return emptyList()
    val rawSpans = ArrayList<Pair<Int, PdfLineSpan>>()
    for (idx in refs.indices) {
        val curRef = refs[idx]
        var lineSpans = curRef.line.spans
        if (idx + 1 < refs.size) {
            val nextRef = refs[idx + 1]
            val monoPair = isMonoBody || (isLineAllMono(curRef.line) && isLineAllMono(nextRef.line))
            val join = decideLineJoin(curRef.line, nextRef.line, monoPair)
            if (join.dropLastCharFromPrev) {
                lineSpans = dropLastCharFromSpans(lineSpans)
            }
            for (s in lineSpans) rawSpans.add(curRef.pageIndex to s)
            if (join.insertSpace) {
                val prevLast = lineSpans.lastOrNull()
                val nextFirst = nextRef.line.spans.firstOrNull()
                val sharedLink = if (prevLast?.link != null && prevLast.link == nextFirst?.link) prevLast.link else null
                val sharedLinkId = if (prevLast != null && prevLast.linkId >= 0 && prevLast.linkId == nextFirst?.linkId) prevLast.linkId else -1
                val joinSpan = PdfLineSpan(
                    text = " ",
                    x = prevLast?.endX ?: 0.0,
                    endX = nextFirst?.x ?: 0.0,
                    fontSize = curRef.line.fontSize,
                    bold = (prevLast?.bold == true) && (nextFirst?.bold == true),
                    italic = (prevLast?.italic == true) && (nextFirst?.italic == true),
                    monospace = (prevLast?.monospace == true) && (nextFirst?.monospace == true),
                    link = sharedLink,
                    isGapSpace = true,
                    linkId = sharedLinkId,
                )
                rawSpans.add(curRef.pageIndex to joinSpan)
            }
        } else {
            for (s in lineSpans) rawSpans.add(curRef.pageIndex to s)
        }
    }
    return coalesceSpansToInlines(rawSpans, ctx)
}

private fun linesToInlines(
    lines: List<PdfLine>,
    pageIndex: Int,
    ctx: InlineConversionContext,
): List<InlinePiece> {
    val rawSpans = ArrayList<Pair<Int, PdfLineSpan>>()
    for (l in lines) {
        for (s in l.spans) rawSpans.add(pageIndex to s)
    }
    return coalesceSpansToInlines(rawSpans, ctx)
}

private fun dropLastCharFromSpans(spans: List<PdfLineSpan>): List<PdfLineSpan> {
    if (spans.isEmpty()) return spans
    val out = spans.toMutableList()
    for (idx in out.lastIndex downTo 0) {
        val t = out[idx].text
        if (t.isNotEmpty()) {
            if (t.length == 1) {
                out.removeAt(idx)
            } else {
                out[idx] = out[idx].copy(text = t.substring(0, t.length - 1))
            }
            break
        }
    }
    return out
}

private fun coalesceSpansToInlines(
    rawSpans: List<Pair<Int, PdfLineSpan>>,
    ctx: InlineConversionContext,
): List<InlinePiece> {
    if (rawSpans.isEmpty()) return emptyList()
    val merged = ArrayList<InlinePiece.Text>()
    var curText = StringBuilder()
    var curStyle: TextStyle? = null

    fun flush() {
        val st = curStyle ?: return
        val s = curText.toString()
        if (s.isNotEmpty()) merged.add(InlinePiece.Text(s, st))
        curText = StringBuilder()
    }

    for ((pageIdx, span) in rawSpans) {
        if (span.text.isEmpty()) continue
        if (span.link != null && span.linkId >= 0) {
            ctx.emittedLinksByPage.getOrPut(pageIdx) { HashSet() }.add(span.linkId)
        }
        val style = TextStyle(
            bold = span.bold && !ctx.stripGlobalBold,
            italic = span.italic && !ctx.stripGlobalItalic,
            code = span.monospace && !ctx.isMonoBody,
            link = span.link,
        )
        if (curStyle == null) {
            curStyle = style
            curText.append(span.text)
        } else if (curStyle == style) {
            curText.append(span.text)
        } else {
            flush()
            curStyle = style
            curText.append(span.text)
        }
    }
    flush()
    return merged
}

private fun renderCodeLines(refs: List<PageLineRef>): String {
    if (refs.isEmpty()) return ""
    val minX = refs.minOf { it.line.x }
    var approxCharW = 0.0
    var charCount = 0
    var spanWidthSum = 0.0
    for (ref in refs) {
        for (s in ref.line.spans) {
            if (!s.isGapSpace && s.text.isNotEmpty()) {
                charCount += s.text.length
                spanWidthSum += (s.endX - s.x).coerceAtLeast(0.0)
            }
        }
    }
    if (charCount > 0 && spanWidthSum > 0.0) {
        approxCharW = spanWidthSum / charCount.toDouble()
    }
    val sb = StringBuilder()
    for (idx in refs.indices) {
        if (idx > 0) sb.append('\n')
        val ref = refs[idx]
        val indentSpaces = if (approxCharW > 1.0 && ref.line.x - minX > 0.5 * approxCharW) {
            ((ref.line.x - minX) / approxCharW).roundToInt().coerceIn(0, 40)
        } else {
            0
        }
        repeat(indentSpaces) { sb.append(' ') }
        sb.append(ref.line.text)
    }
    return sb.toString()
}

private fun resolvePdfTitle(raw: String?, blocks: List<ImportBlock>): String? {
    val trimmed = raw?.trim().orEmpty()
    val lower = trimmed.lowercase()
    val acceptable = trimmed.isNotEmpty() &&
        trimmed.length <= 200 &&
        TITLE_BAD_SUFFIXES.none { lower.endsWith(it) } &&
        TITLE_BAD_PREFIXES.none { lower.startsWith(it) }
    return if (acceptable) trimmed else firstHeadingText(blocks)
}
