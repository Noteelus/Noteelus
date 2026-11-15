package com.melanoxy.noteelus.data.importing

internal class PdfPageNode(
    val index: Int,
    val pageDict: PdfObj.Dict,
    val resources: PdfObj.Dict?,
    val width: Double,
    val height: Double,
    val rotation: Int,
    val cropLeft: Double = 0.0,
    val cropBottom: Double = 0.0,
    val cropWidth: Double = width,
    val cropHeight: Double = height,
)

private class CachedObjStm(
    val entries: Map<Int, PdfObj>,
)

internal class PdfDocumentStructure(
    private val bytes: ByteArray,
    val room: Long,
    val work: PdfWork,
    val refusal: PdfRefusal? = null,
    val title: String? = null,
    val pages: List<PdfPageNode> = emptyList(),
    val pagesBeyondLimit: Int = 0,
    private val headerOffset: Int = 0,
    private val initialXref: MutableMap<Int, PdfXrefEntry> = LinkedHashMap(),
    private var alreadyRebuilt: Boolean = false,
) {
    private val totalDecodedCap: Long = (room / 4L).coerceAtLeast(0L)
    var decodedBytesUsed: Long = 0L
        private set

    private val objCache = LinkedHashMap<Int, PdfObj>()
    private val objStmCache = LinkedHashMap<Int, CachedObjStm>()
    private val resolvingIds = HashSet<Int>()

    // Tracks kept JPEGs across pages by (pageIndex, imageOrdinalOnPage) so repeated readPage() is idempotent.
    internal val keptJpegs = LinkedHashMap<Pair<Int, Int>, ByteArray?>()
    internal var keptJpegTotalBytes: Long = 0L
    internal var keptJpegCount: Int = 0

    private val fontCacheByObjNum = LinkedHashMap<Int, PdfFont>()
    private val fontCacheByDict = LinkedHashMap<PdfObj.Dict, PdfFont>()
    private var nextFontId = 1

    fun resolveFont(fontEntry: PdfObj?): PdfFont? {
        val objNum = (fontEntry as? PdfObj.Ref)?.objNum
        if (objNum != null) {
            fontCacheByObjNum[objNum]?.let { return it }
        }
        val dict = resolveDict(fontEntry) ?: return null
        fontCacheByDict[dict]?.let { cached ->
            if (objNum != null) fontCacheByObjNum[objNum] = cached
            return cached
        }
        val built = buildPdfFont(
            fontId = nextFontId++,
            fontDict = dict,
            resolveObj = { resolve(it) },
            decodeStream = { decodeStream(it) },
        )
        if (objNum != null) fontCacheByObjNum[objNum] = built
        fontCacheByDict[dict] = built
        return built
    }

    fun rawStreamSlice(stream: PdfObj.Stream): ByteArray? {
        val off = stream.dataOffset
        val len = stream.dataLength
        if (off < 0 || len < 0 || off.toLong() + len.toLong() > bytes.size.toLong()) return null
        return bytes.copyOfRange(off, off + len)
    }

    fun nextStreamMaxOutput(): Long {
        val remainingDecoded = (totalDecodedCap - decodedBytesUsed).coerceAtLeast(0L)
        val perStreamCap = maxOf(minOf(room / 16L, 64L shl 20), 1L shl 20)
        return minOf(perStreamCap, remainingDecoded)
    }

    fun recordDecodedBytes(count: Long) {
        decodedBytesUsed += count.coerceAtLeast(0L)
    }

    fun resolve(obj: PdfObj?): PdfObj? {
        var cur = obj
        var hops = 0
        val seenRefs = HashSet<Int>(4)
        while (cur is PdfObj.Ref) {
            if (!seenRefs.add(cur.objNum) || hops++ >= 8) return null
            cur = resolveIndirect(cur.objNum)
        }
        return cur
    }

    fun resolveDict(obj: PdfObj?): PdfObj.Dict? = when (val resolved = resolve(obj)) {
        is PdfObj.Dict -> resolved
        is PdfObj.Stream -> resolved.dict
        else -> null
    }

    fun resolveStream(obj: PdfObj?): PdfObj.Stream? = resolve(obj) as? PdfObj.Stream

    fun decodeStream(stream: PdfObj.Stream): ByteArray? {
        val maxOut = nextStreamMaxOutput()
        if (maxOut <= 0L) return null
        val decoded = decodePdfStream(
            raw = bytes,
            offset = stream.dataOffset,
            length = stream.dataLength,
            dict = stream.dict,
            maxOutput = maxOut,
            work = work,
            resolveObj = { resolve(it) },
        ) ?: return null
        recordDecodedBytes(decoded.size.toLong())
        return decoded
    }

    private fun resolveIndirect(objNum: Int): PdfObj? {
        if (work.exhausted) return null
        objCache[objNum]?.let { return it }
        if (!resolvingIds.add(objNum)) return null
        return try {
            val result = lookupAndParseIndirect(objNum)
            if (result != null && objCache.size < MAX_OBJ_CACHE_SIZE) {
                objCache[objNum] = result
            }
            result
        } finally {
            resolvingIds.remove(objNum)
        }
    }

    private fun lookupAndParseIndirect(objNum: Int): PdfObj? {
        val entry = initialXref[objNum]
        return when (entry) {
            is PdfXrefEntry.Free -> null
            is PdfXrefEntry.Uncompressed -> {
                val parsed = parseIndirectAt(entry.offset, expectedObjNum = objNum)
                if (parsed == null && !alreadyRebuilt) {
                    rebuildXref()
                    val retry = initialXref[objNum] as? PdfXrefEntry.Uncompressed ?: return null
                    parseIndirectAt(retry.offset, expectedObjNum = objNum)
                } else {
                    parsed
                }
            }
            is PdfXrefEntry.Compressed -> resolveFromObjStm(entry.objStmNum, objNum)
            null -> {
                if (!alreadyRebuilt) {
                    rebuildXref()
                    val retry = initialXref[objNum] as? PdfXrefEntry.Uncompressed ?: return null
                    parseIndirectAt(retry.offset, expectedObjNum = objNum)
                } else {
                    null
                }
            }
        }
    }

    private fun parseIndirectAt(offset: Long, expectedObjNum: Int): PdfObj? {
        if (offset < 0L || offset >= bytes.size.toLong()) return null
        val tok = PdfTokenizer(bytes, start = offset.toInt(), work = work)
        val idTok = tok.nextToken() as? PdfToken.IntNum ?: return null
        if (idTok.value.toInt() != expectedObjNum) return null
        val genTok = tok.nextToken() as? PdfToken.IntNum ?: return null
        if (genTok.value < 0L) return null
        val objKw = tok.nextToken() as? PdfToken.Keyword ?: return null
        if (objKw.name != "obj") return null
        return tok.parseObject(
            allowRefs = true,
            resolveLength = { lenRef -> resolve(lenRef) },
        )
    }

    private fun resolveFromObjStm(objStmNum: Int, targetObjNum: Int): PdfObj? {
        objStmCache[objStmNum]?.let { cached ->
            // Touch entry for simple FIFO/LRU eviction.
            objStmCache.remove(objStmNum)
            objStmCache[objStmNum] = cached
            return cached.entries[targetObjNum]
        }

        val stmEntry = initialXref[objStmNum] as? PdfXrefEntry.Uncompressed ?: return null
        val stmObj = parseIndirectAt(stmEntry.offset, expectedObjNum = objStmNum) as? PdfObj.Stream ?: return null
        val typeName = (resolve(stmObj.dict.entries["Type"]) as? PdfObj.Name)?.value
        if (typeName != "ObjStm") return null
        val n = (resolve(stmObj.dict.entries["N"]) as? PdfObj.IntNum)?.value?.toInt() ?: return null
        val first = (resolve(stmObj.dict.entries["First"]) as? PdfObj.IntNum)?.value?.toInt() ?: return null
        if (n <= 0 || n > MAX_OBJSTM_OBJECTS || first < 0) return null

        val raw = decodeStream(stmObj) ?: return null
        if (first > raw.size) return null

        val headerTok = PdfTokenizer(raw, start = 0, end = first, work = work)
        val pairs = ArrayList<Pair<Int, Int>>(minOf(n, raw.size / 4 + 1))
        for (i in 0 until n) {
            if (work.exhausted) break
            val idTok = headerTok.nextToken() as? PdfToken.IntNum ?: break
            val offTok = headerTok.nextToken() as? PdfToken.IntNum ?: break
            val relOff = offTok.value.toInt()
            if (relOff in 0..(raw.size - first)) {
                pairs.add(idTok.value.toInt() to (first + relOff))
            }
        }

        val extracted = LinkedHashMap<Int, PdfObj>(pairs.size)
        for (i in pairs.indices) {
            if (work.exhausted) break
            val (id, absStart) = pairs[i]
            val absEnd = if (i + 1 < pairs.size && pairs[i + 1].second > absStart) pairs[i + 1].second else raw.size
            val obj = PdfTokenizer(raw, start = absStart, end = absEnd.coerceAtMost(raw.size), work = work)
                .parseObject(allowRefs = true)
            if (obj != null) {
                extracted[id] = obj
            }
        }

        val cached = CachedObjStm(extracted)
        if (objStmCache.size >= MAX_OBJSTM_CACHE_SIZE) {
            val eldest = objStmCache.keys.firstOrNull()
            if (eldest != null) objStmCache.remove(eldest)
        }
        objStmCache[objStmNum] = cached
        return extracted[targetObjNum]
    }

    private fun rebuildXref() {
        if (alreadyRebuilt) return
        alreadyRebuilt = true
        objCache.clear()
        scanAllObjectsIntoXref(bytes, headerOffset, work, initialXref)
    }
}

internal fun parsePdfStructure(bytes: ByteArray, room: Long): PdfDocumentStructure {
    if (room <= 0L || bytes.size.toLong() > room / 3L) {
        return PdfDocumentStructure(bytes, room, PdfWork(0L), refusal = PdfRefusal.TooBig)
    }
    val headerOffset = findPdfHeaderOffset(bytes)
    if (headerOffset < 0) {
        return PdfDocumentStructure(bytes, room, PdfWork(0L), refusal = PdfRefusal.NotPdf)
    }

    val workLimit = minOf(200_000_000L, 400L * bytes.size.toLong() + 2_000_000L)
    val work = PdfWork(workLimit)
    val totalDecodedCap = (room / 4L).coerceAtLeast(0L)
    var decodedUsed = 0L

    fun allowedDecodeBytes(): Long {
        val rem = (totalDecodedCap - decodedUsed).coerceAtLeast(0L)
        val perStream = maxOf(minOf(room / 16L, 64L shl 20), 1L shl 20)
        return minOf(perStream, rem)
    }

    val xrefEntries = LinkedHashMap<Int, PdfXrefEntry>()
    var rootRef: PdfObj? = null
    var infoRef: PdfObj? = null
    var encrypted = false

    fun checkEncrypt(trailerDict: PdfObj.Dict) {
        val enc = trailerDict.entries["Encrypt"]
        if (enc != null && enc != PdfObj.Null) {
            encrypted = true
        }
    }

    // Check raw trailing bytes for /Encrypt even before decoding any xref/objstm streams.
    val rawStartXref = findLastStartXref(bytes, work)
    var baseShift = 0L
    var resolvedStartXref: Long? = null
    if (rawStartXref != null) {
        val candidateAbs = rawStartXref
        val candidateRel = rawStartXref + headerOffset.toLong()
        when {
            looksLikeXrefAt(bytes, candidateAbs) -> {
                baseShift = 0L
                resolvedStartXref = candidateAbs
            }
            headerOffset > 0 && looksLikeXrefAt(bytes, candidateRel) -> {
                baseShift = headerOffset.toLong()
                resolvedStartXref = candidateRel
            }
        }
    }

    if (resolvedStartXref != null) {
        val visitedSections = HashSet<Long>()
        var nextSec: Long? = resolvedStartXref
        var sections = 0
        while (nextSec != null && sections++ < MAX_XREF_SECTIONS && !work.exhausted && !encrypted) {
            val secOff = if (nextSec in 0L until bytes.size.toLong()) nextSec else break
            if (!visitedSections.add(secOff)) break

            if (startsWithWordAt(bytes, secOff.toInt(), XREF_BYTES)) {
                val classicResult = parseClassicXrefSection(bytes, secOff.toInt(), baseShift, work)
                val trailer = classicResult.trailer
                if (trailer != null) {
                    checkEncrypt(trailer)
                    if (encrypted) break
                    if (rootRef == null) rootRef = trailer.entries["Root"]
                    if (infoRef == null) infoRef = trailer.entries["Info"]

                    // In hybrid PDFs, read /XRefStm BEFORE classic entries of the same section so compressed objects win over 'f' slots.
                    val stmVal = (trailer.entries["XRefStm"] as? PdfObj.IntNum)?.value
                    if (stmVal != null) {
                        val stmOff = stmVal + baseShift
                        if (stmOff in 0L until bytes.size.toLong() && stmOff != secOff) {
                            parseXRefStreamAt(
                                bytes = bytes,
                                offset = stmOff.toInt(),
                                baseShift = baseShift,
                                xrefEntries = xrefEntries,
                                maxOutputProvider = { allowedDecodeBytes() },
                                onDecoded = { decodedUsed += it },
                                onEncrypt = { encrypted = true },
                                work = work,
                            )
                            if (encrypted) break
                        }
                    }
                    nextSec = (trailer.entries["Prev"] as? PdfObj.IntNum)?.value?.let { it + baseShift }
                } else {
                    nextSec = null
                }
                for ((id, entry) in classicResult.entries) {
                    if (id !in xrefEntries) xrefEntries[id] = entry
                }
            } else {
                val stmRes = parseXRefStreamAt(
                    bytes = bytes,
                    offset = secOff.toInt(),
                    baseShift = baseShift,
                    xrefEntries = xrefEntries,
                    maxOutputProvider = { allowedDecodeBytes() },
                    onDecoded = { decodedUsed += it },
                    onEncrypt = { encrypted = true },
                    work = work,
                )
                if (encrypted) break
                val dict = stmRes?.dict
                if (dict != null) {
                    if (rootRef == null) rootRef = dict.entries["Root"]
                    if (infoRef == null) infoRef = dict.entries["Info"]
                    nextSec = (dict.entries["Prev"] as? PdfObj.IntNum)?.value?.let { it + baseShift }
                } else {
                    nextSec = null
                }
            }
        }
    }

    if (encrypted) {
        return PdfDocumentStructure(bytes, room, work, refusal = PdfRefusal.Encrypted)
    }

    var rebuilt = false
    if (xrefEntries.isEmpty() || rootRef == null) {
        rebuilt = true
        val scan = scanAllObjectsIntoXref(bytes, headerOffset, work, xrefEntries)
        if (scan.encrypted) {
            return PdfDocumentStructure(bytes, room, work, refusal = PdfRefusal.Encrypted)
        }
        if (rootRef == null) rootRef = scan.rootRef
        if (infoRef == null) infoRef = scan.infoRef
    }

    val structure = PdfDocumentStructure(
        bytes = bytes,
        room = room,
        work = work,
        headerOffset = headerOffset,
        initialXref = xrefEntries,
        alreadyRebuilt = rebuilt,
    )

    val catalogObj = structure.resolveDict(rootRef)
    val finalCatalog = if (catalogObj == null && !rebuilt) {
        rebuilt = true
        val scan = scanAllObjectsIntoXref(bytes, headerOffset, work, xrefEntries)
        if (scan.encrypted) return PdfDocumentStructure(bytes, room, work, refusal = PdfRefusal.Encrypted)
        if (rootRef == null) rootRef = scan.rootRef
        if (infoRef == null) infoRef = scan.infoRef
        PdfDocumentStructure(
            bytes = bytes,
            room = room,
            work = work,
            headerOffset = headerOffset,
            initialXref = xrefEntries,
            alreadyRebuilt = true,
        ).let { rebuiltStruct ->
            val pagesResult = collectPdfPages(rebuiltStruct, rebuiltStruct.resolveDict(rootRef), work)
            if (pagesResult.pages.isEmpty()) {
                return PdfDocumentStructure(bytes, room, work, refusal = PdfRefusal.Unreadable)
            }
            val title = extractPdfTitle(rebuiltStruct, infoRef)
            return PdfDocumentStructure(
                bytes = bytes,
                room = room,
                work = work,
                refusal = null,
                title = title,
                pages = pagesResult.pages,
                pagesBeyondLimit = pagesResult.pagesBeyondLimit,
                headerOffset = headerOffset,
                initialXref = xrefEntries,
                alreadyRebuilt = true,
            )
        }
    } else {
        catalogObj
    }

    val pagesResult = collectPdfPages(structure, finalCatalog, work)
    if (pagesResult.pages.isEmpty()) {
        return PdfDocumentStructure(bytes, room, work, refusal = PdfRefusal.Unreadable)
    }
    val title = extractPdfTitle(structure, infoRef)
    return PdfDocumentStructure(
        bytes = bytes,
        room = room,
        work = work,
        refusal = null,
        title = title,
        pages = pagesResult.pages,
        pagesBeyondLimit = pagesResult.pagesBeyondLimit,
        headerOffset = headerOffset,
        initialXref = xrefEntries,
        alreadyRebuilt = rebuilt,
    )
}

private fun extractPdfTitle(structure: PdfDocumentStructure, infoRef: PdfObj?): String? {
    val infoDict = structure.resolveDict(infoRef) ?: return null
    val titleObj = structure.resolve(infoDict.entries["Title"]) as? PdfObj.Str ?: return null
    val decoded = decodePdfTextString(titleObj.bytes)
    return decoded.takeIf { it.isNotBlank() }
}

private class CollectedPages(
    val pages: List<PdfPageNode>,
    val pagesBeyondLimit: Int,
)

private fun collectPdfPages(
    structure: PdfDocumentStructure,
    catalog: PdfObj.Dict?,
    work: PdfWork,
): CollectedPages {
    val pagesRootObj = catalog?.entries?.get("Pages") ?: return CollectedPages(emptyList(), 0)
    val pages = ArrayList<PdfPageNode>()
    var pagesBeyondLimit = 0
    val visitedRefs = HashSet<Int>()
    var visitedNodes = 0

    data class Frame(
        val obj: PdfObj,
        val depth: Int,
        val mediaBox: DoubleArray?,
        val cropBox: DoubleArray?,
        val rotate: Int?,
        val resources: PdfObj.Dict?,
    )

    val stack = ArrayDeque<Frame>()
    stack.addLast(Frame(pagesRootObj, 0, null, null, null, null))

    while (stack.isNotEmpty() && visitedNodes < MAX_PAGE_TREE_NODES && !work.exhausted) {
        val frame = stack.removeLast()
        visitedNodes++
        if (frame.depth > MAX_PAGE_TREE_DEPTH) continue

        if (frame.obj is PdfObj.Ref && !visitedRefs.add(frame.obj.objNum)) {
            continue
        }
        val dict = structure.resolveDict(frame.obj) ?: continue

        val mediaBox = parsePdfBox(structure.resolve(dict.entries["MediaBox"])) ?: frame.mediaBox
        val cropBox = parsePdfBox(structure.resolve(dict.entries["CropBox"])) ?: frame.cropBox
        val rotate = parsePdfRotation(structure.resolve(dict.entries["Rotate"])) ?: frame.rotate
        val resources = structure.resolveDict(dict.entries["Resources"]) ?: frame.resources

        val typeName = (structure.resolve(dict.entries["Type"]) as? PdfObj.Name)?.value
        val kids = structure.resolve(dict.entries["Kids"]) as? PdfObj.Array

        if (typeName == "Pages" || (typeName != "Page" && kids != null)) {
            if (kids != null) {
                for (i in kids.items.lastIndex downTo 0) {
                    val kid = kids.items[i]
                    if (kid is PdfObj.Ref || kid is PdfObj.Dict) {
                        stack.addLast(Frame(kid, frame.depth + 1, mediaBox, cropBox, rotate, resources))
                    }
                }
            }
        } else if (typeName == "Page" || (typeName == null && kids == null && frame.depth > 0)) {
            if (pages.size < MAX_PDF_PAGES) {
                val baseMedia = mediaBox ?: doubleArrayOf(0.0, 0.0, 612.0, 792.0)
                val finalCrop = intersectBoxes(cropBox, baseMedia)
                val rawW = (finalCrop[2] - finalCrop[0]).coerceAtLeast(1.0)
                val rawH = (finalCrop[3] - finalCrop[1]).coerceAtLeast(1.0)
                val rot = rotate ?: 0
                val uprightW = if (rot == 90 || rot == 270) rawH else rawW
                val uprightH = if (rot == 90 || rot == 270) rawW else rawH
                pages.add(
                    PdfPageNode(
                        index = pages.size,
                        pageDict = dict,
                        resources = resources,
                        width = uprightW,
                        height = uprightH,
                        rotation = rot,
                        cropLeft = finalCrop[0],
                        cropBottom = finalCrop[1],
                        cropWidth = rawW,
                        cropHeight = rawH,
                    )
                )
            } else {
                pagesBeyondLimit++
            }
        }
    }

    return CollectedPages(pages, pagesBeyondLimit)
}

private fun parsePdfBox(obj: PdfObj?): DoubleArray? {
    val arr = obj as? PdfObj.Array ?: return null
    if (arr.items.size < 4) return null
    val vals = DoubleArray(4)
    for (i in 0..3) {
        vals[i] = when (val item = arr.items[i]) {
            is PdfObj.IntNum -> item.value.toDouble()
            is PdfObj.RealNum -> item.value
            else -> return null
        }
        if (!vals[i].isFinite()) return null
    }
    val x0 = minOf(vals[0], vals[2])
    val y0 = minOf(vals[1], vals[3])
    val x1 = maxOf(vals[0], vals[2])
    val y1 = maxOf(vals[1], vals[3])
    if (x1 <= x0 || y1 <= y0) return null
    return doubleArrayOf(x0, y0, x1, y1)
}

private fun intersectBoxes(crop: DoubleArray?, media: DoubleArray): DoubleArray {
    if (crop == null) return media
    val x0 = maxOf(crop[0], media[0])
    val y0 = maxOf(crop[1], media[1])
    val x1 = minOf(crop[2], media[2])
    val y1 = minOf(crop[3], media[3])
    return if (x1 > x0 && y1 > y0) doubleArrayOf(x0, y0, x1, y1) else media
}

private fun parsePdfRotation(obj: PdfObj?): Int? {
    val v = (obj as? PdfObj.IntNum)?.value ?: return null
    val norm = (((v % 360L) + 360L) % 360L).toInt()
    return when (norm) {
        0, 90, 180, 270 -> norm
        else -> null
    }
}

private const val MAX_OBJ_CACHE_SIZE = 20_000
private const val MAX_OBJSTM_CACHE_SIZE = 8
private const val MAX_OBJSTM_OBJECTS = 20_000
private const val MAX_PAGE_TREE_DEPTH = 64
private const val MAX_PAGE_TREE_NODES = 100_000
private const val MAX_XREF_SECTIONS = 128
