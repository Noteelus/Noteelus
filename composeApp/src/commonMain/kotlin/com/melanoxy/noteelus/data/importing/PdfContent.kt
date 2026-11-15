package com.melanoxy.noteelus.data.importing

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

internal class PdfMatrix(
    val a: Double = 1.0,
    val b: Double = 0.0,
    val c: Double = 0.0,
    val d: Double = 1.0,
    val e: Double = 0.0,
    val f: Double = 0.0,
) {
    /** Multiplies `this * other` in PDF row-vector convention `[x y 1] * M`. */
    operator fun times(other: PdfMatrix): PdfMatrix = PdfMatrix(
        a = a * other.a + b * other.c,
        b = a * other.b + b * other.d,
        c = c * other.a + d * other.c,
        d = c * other.b + d * other.d,
        e = e * other.a + f * other.c + other.e,
        f = e * other.b + f * other.d + other.f,
    )

    fun transformX(x: Double, y: Double): Double = a * x + c * y + e
    fun transformY(x: Double, y: Double): Double = b * x + d * y + f
}

private class PdfGraphicsState(
    var ctm: PdfMatrix = PdfMatrix(),
    var font: PdfFont? = null,
    var fontSize: Double = 0.0,
    var charSpacing: Double = 0.0,
    var wordSpacing: Double = 0.0,
    var horizScale: Double = 100.0,
    var leading: Double = 0.0,
    var renderMode: Int = 0,
    var textRise: Double = 0.0,
    var tm: PdfMatrix = PdfMatrix(),
    var tlm: PdfMatrix = PdfMatrix(),
) {
    fun copy(): PdfGraphicsState = PdfGraphicsState(
        ctm = ctm,
        font = font,
        fontSize = fontSize,
        charSpacing = charSpacing,
        wordSpacing = wordSpacing,
        horizScale = horizScale,
        leading = leading,
        renderMode = renderMode,
        textRise = textRise,
        tm = tm,
        tlm = tlm,
    )

    fun textRenderingMatrix(): PdfMatrix {
        val h = horizScale / 100.0
        val tsm = PdfMatrix(fontSize * h, 0.0, 0.0, fontSize, 0.0, textRise)
        return (tsm * tm) * ctm
    }
}

internal fun interpretPdfPage(structure: PdfDocumentStructure, index: Int): PdfPageContent {
    val node = structure.pages.getOrNull(index) ?: return emptyPdfPageContent(index, 0.0, 0.0)
    val pageToUpright = computePageToUprightMatrix(node)

    val interpreter = PdfPageInterpreter(structure, node, pageToUpright)
    interpreter.extractAnnotations()

    val contentStreams = collectPageContentStreams(structure, node.pageDict, interpreter)
    if (contentStreams != null) {
        interpreter.executeStream(
            streamBytes = contentStreams,
            resources = node.resources,
            formDepth = 0,
            activeForms = HashSet(),
        )
    }
    structure.work.spend(interpreter.pageWork.spent)

    return PdfPageContent(
        index = index,
        width = node.width,
        height = node.height,
        pieces = interpreter.pieces,
        images = interpreter.images,
        links = interpreter.links,
        textNotRead = interpreter.textNotRead,
        rotatedNotRead = interpreter.rotatedNotRead,
        imagesNotKept = interpreter.imagesNotKept,
        formFields = interpreter.formFields,
        annotations = interpreter.annotations,
        linksNotKept = interpreter.linksNotKept,
        contentUnreadable = interpreter.contentUnreadable,
        cutShort = interpreter.cutShort,
    )
}

private fun computePageToUprightMatrix(node: PdfPageNode): PdfMatrix {
    val cx = node.cropLeft
    val cy = node.cropBottom
    val w = node.cropWidth
    val h = node.cropHeight
    return when (node.rotation) {
        90 -> PdfMatrix(0.0, -1.0, 1.0, 0.0, -cy, w + cx)
        180 -> PdfMatrix(-1.0, 0.0, 0.0, -1.0, w + cx, h + cy)
        270 -> PdfMatrix(0.0, 1.0, -1.0, 0.0, h + cy, -cx)
        else -> PdfMatrix(1.0, 0.0, 0.0, 1.0, -cx, -cy)
    }
}

private fun collectPageContentStreams(
    structure: PdfDocumentStructure,
    pageDict: PdfObj.Dict,
    interpreter: PdfPageInterpreter,
): ByteArray? {
    val contentsObj = structure.resolve(pageDict.entries["Contents"]) ?: return null
    val streamList = when (contentsObj) {
        is PdfObj.Stream -> listOf(contentsObj)
        is PdfObj.Array -> contentsObj.items.mapNotNull { item ->
            val stm = structure.resolveStream(item)
            if (stm == null) interpreter.contentUnreadable++
            stm
        }
        else -> {
            interpreter.contentUnreadable++
            return null
        }
    }
    if (streamList.isEmpty()) return null
    if (streamList.size == 1) {
        val decoded = structure.decodeStream(streamList[0])
        if (decoded == null) interpreter.contentUnreadable++
        return decoded
    }

    val combined = PdfByteArrayBuilder(4096)
    val pageTextCap = maxOf(65_536L, structure.room / 4L)
    var anyDecoded = false
    for (stm in streamList) {
        val part = structure.decodeStream(stm)
        if (part == null) {
            interpreter.contentUnreadable++
            continue
        }
        if (combined.size.toLong() + part.size.toLong() + 1L > pageTextCap) {
            interpreter.cutShort = true
            break
        }
        if (anyDecoded) combined.append(' '.code)
        combined.appendBytes(part)
        anyDecoded = true
    }
    return if (anyDecoded) combined.toByteArray() else null
}

private class PdfPageInterpreter(
    private val structure: PdfDocumentStructure,
    private val node: PdfPageNode,
    private val pageToUpright: PdfMatrix,
) {
    val pageWork = PdfWork(minOf(maxOf(structure.work.remaining() / 2L, 50_000L), MAX_PAGE_WORK))
    private val maxTextBytes = maxOf(65_536L, structure.room / 8L)
    private var emittedTextBytes = 0L

    private val gsStack = ArrayList<PdfGraphicsState>(16)
    private var gs = PdfGraphicsState(ctm = pageToUpright)
    private var inTextObject = false
    private var formInvocations = 0
    private var imageOrdinal = 0

    val pieces = ArrayList<PdfTextPiece>()
    val images = ArrayList<PdfImagePiece>()
    val links = ArrayList<PdfLinkArea>()
    var textNotRead = 0
    var rotatedNotRead = 0
    var imagesNotKept = 0
    var formFields = 0
    var annotations = 0
    var linksNotKept = 0
    var contentUnreadable = 0
    var cutShort = false
    private var hardTextLimitHit = false

    fun extractAnnotations() {
        val annotsArr = structure.resolve(node.pageDict.entries["Annots"]) as? PdfObj.Array ?: return
        var count = 0
        for (item in annotsArr.items) {
            if (count >= MAX_PAGE_ANNOTS) {
                cutShort = true
                break
            }
            count++
            val dict = structure.resolveDict(item) ?: continue
            val subtype = (structure.resolve(dict.entries["Subtype"]) as? PdfObj.Name)?.value ?: ""
            when (subtype) {
                "Link" -> extractLinkAnnot(dict)
                "Widget" -> formFields++
                else -> annotations++
            }
        }
    }

    private fun extractLinkAnnot(dict: PdfObj.Dict) {
        val rect = parseRectInUpright(structure.resolve(dict.entries["Rect"]))
        val action = structure.resolveDict(dict.entries["A"])
        val actionType = (structure.resolve(action?.entries?.get("S")) as? PdfObj.Name)?.value
        val uriObj = if (actionType == "URI") structure.resolve(action?.entries?.get("URI")) as? PdfObj.Str else null
        val uri = uriObj?.bytes?.let { decodeUriBytes(it) }?.takeIf { it.isNotBlank() }
        if (rect != null && uri != null) {
            links.add(PdfLinkArea(rect[0], rect[1], rect[2], rect[3], uri))
        } else {
            linksNotKept++
        }
    }

    private fun decodeUriBytes(bytes: ByteArray): String = try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (_: Exception) {
        decodePdfTextString(bytes)
    }

    private fun parseRectInUpright(obj: PdfObj?): DoubleArray? {
        val arr = obj as? PdfObj.Array ?: return null
        if (arr.items.size < 4) return null
        val nums = DoubleArray(4)
        for (i in 0..3) {
            nums[i] = pdfNumberValue(structure.resolve(arr.items[i])) ?: return null
        }
        val xs = doubleArrayOf(nums[0], nums[2], nums[0], nums[2])
        val ys = doubleArrayOf(nums[1], nums[1], nums[3], nums[3])
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (i in 0..3) {
            val tx = pageToUpright.transformX(xs[i], ys[i])
            val ty = pageToUpright.transformY(xs[i], ys[i])
            if (tx < minX) minX = tx
            if (ty < minY) minY = ty
            if (tx > maxX) maxX = tx
            if (ty > maxY) maxY = ty
        }
        if (!minX.isFinite() || maxX <= minX || maxY <= minY) return null
        return doubleArrayOf(minX, minY, maxX, maxY)
    }

    fun executeStream(
        streamBytes: ByteArray,
        resources: PdfObj.Dict?,
        formDepth: Int,
        activeForms: MutableSet<Int>,
    ) {
        val tok = PdfTokenizer(streamBytes, work = pageWork)
        val operands = ArrayDeque<PdfObj>(16)

        // Keep reading after skipped forms or capped images/annotations; stop only on work or text hard caps.
        while (!pageWork.exhausted && !hardTextLimitHit) {
            tok.skipWhitespaceAndComments()
            if (tok.pos >= tok.end) break

            val savedPos = tok.pos
            val obj = tok.parseObject(allowRefs = false, stopOnContentOperator = true)
            if (obj != null) {
                if (operands.size >= MAX_OPERANDS) operands.removeFirst()
                operands.addLast(obj)
                continue
            }

            if (tok.pos == savedPos) {
                val t = tok.nextToken()
                if (t == PdfToken.Eof) break
                val op = (t as? PdfToken.Keyword)?.name ?: continue
                if (op == "BI") {
                    handleInlineImage(tok)
                    operands.clear()
                    continue
                }
                dispatchOperator(op, operands, resources, formDepth, activeForms)
                operands.clear()
            } else {
                // Skipped invalid delimiter token; keep loop bounded cleanly.
                continue
            }
        }
        if (pageWork.exhausted) cutShort = true
    }

    private fun handleInlineImage(tok: PdfTokenizer) {
        val inlineMap = LinkedHashMap<String, PdfObj>()
        var foundId = false
        while (!pageWork.exhausted) {
            tok.skipWhitespaceAndComments()
            val posBefore = tok.pos
            val t = tok.nextToken()
            if (t == PdfToken.Eof) break
            if (t is PdfToken.Keyword && t.name == "ID") {
                foundId = true
                break
            }
            if (t !is PdfToken.Name) {
                // Unexpected token before ID.
                continue
            }
            val valObj = tok.parseObject(allowRefs = false, stopOnContentOperator = true)
            if (valObj != null) {
                inlineMap[t.value] = valObj
            } else {
                tok.pos = posBefore
                break
            }
        }
        if (!foundId) return

        // Skip single whitespace delimiter after ID keyword.
        if (tok.pos < tok.end && isPdfWhitespace(tok.bytes[tok.pos].toInt() and 0xFF)) {
            tok.pos++
        }
        val dataStart = tok.pos
        val w = pdfNumberValue(inlineMap["W"] ?: inlineMap["Width"])?.toInt() ?: 0
        val h = pdfNumberValue(inlineMap["H"] ?: inlineMap["Height"])?.toInt() ?: 0

        // Search forward for EI preceded by whitespace and followed by whitespace/delimiter/EOF.
        val bytes = tok.bytes
        val end = tok.end
        var eiPos = -1
        var i = dataStart
        while (i + 1 < end && !pageWork.exhausted) {
            if ((i and 0xFF) == 0 && !pageWork.spend(1L)) break
            if (bytes[i] == 'E'.code.toByte() && bytes[i + 1] == 'I'.code.toByte()) {
                val prevOk = i == dataStart || isPdfWhitespace(bytes[i - 1].toInt() and 0xFF)
                val after = i + 2
                val nextOk = after == end || isPdfWhitespace(bytes[after].toInt() and 0xFF) ||
                    isPdfDelimiter(bytes[after].toInt() and 0xFF)
                if (prevOk && nextOk) {
                    eiPos = after
                    break
                }
            }
            i++
        }
        tok.pos = if (eiPos >= 0) eiPos else end

        if (w < 8 || h < 8) return
        if (images.size >= MAX_PAGE_IMAGES) {
            cutShort = true
            return
        }
        imageOrdinal++
        imagesNotKept++
        val box = currentUnitSquareInCtm()
        images.add(PdfImagePiece(box[0], box[1], box[2], box[3], jpeg = null, pixelsWide = w, pixelsHigh = h))
    }

    private fun dispatchOperator(
        op: String,
        operands: List<PdfObj>,
        resources: PdfObj.Dict?,
        formDepth: Int,
        activeForms: MutableSet<Int>,
    ) {
        when (op) {
            "q" -> {
                if (gsStack.size < MAX_GS_DEPTH) {
                    gsStack.add(gs.copy())
                }
            }
            "Q" -> {
                if (gsStack.isNotEmpty()) {
                    gs = gsStack.removeAt(gsStack.lastIndex)
                }
            }
            "cm" -> {
                val m = readMatrixOperands(operands) ?: return
                gs.ctm = m * gs.ctm
            }
            "BT" -> {
                inTextObject = true
                gs.tm = PdfMatrix()
                gs.tlm = PdfMatrix()
            }
            "ET" -> {
                inTextObject = false
            }
            "Tc" -> {
                operands.lastOrNull()?.let { pdfNumberValue(it) }?.let { gs.charSpacing = it }
            }
            "Tw" -> {
                operands.lastOrNull()?.let { pdfNumberValue(it) }?.let { gs.wordSpacing = it }
            }
            "Tz" -> {
                operands.lastOrNull()?.let { pdfNumberValue(it) }?.let { gs.horizScale = it }
            }
            "TL" -> {
                operands.lastOrNull()?.let { pdfNumberValue(it) }?.let { gs.leading = it }
            }
            "Tr" -> {
                (operands.lastOrNull() as? PdfObj.IntNum)?.value?.toInt()?.let { gs.renderMode = it }
            }
            "Ts" -> {
                operands.lastOrNull()?.let { pdfNumberValue(it) }?.let { gs.textRise = it }
            }
            "Tf" -> {
                if (operands.size >= 2) {
                    val fontName = (operands[operands.size - 2] as? PdfObj.Name)?.value
                    val sz = pdfNumberValue(operands.last())
                    if (fontName != null && sz != null) {
                        gs.fontSize = sz
                        gs.font = resolveResourceFont(resources, fontName)
                    }
                }
            }
            "Td" -> {
                if (operands.size >= 2) {
                    val tx = pdfNumberValue(operands[operands.size - 2]) ?: return
                    val ty = pdfNumberValue(operands.last()) ?: return
                    val shifted = PdfMatrix(1.0, 0.0, 0.0, 1.0, tx, ty) * gs.tlm
                    gs.tlm = shifted
                    gs.tm = shifted
                }
            }
            "TD" -> {
                if (operands.size >= 2) {
                    val tx = pdfNumberValue(operands[operands.size - 2]) ?: return
                    val ty = pdfNumberValue(operands.last()) ?: return
                    gs.leading = -ty
                    val shifted = PdfMatrix(1.0, 0.0, 0.0, 1.0, tx, ty) * gs.tlm
                    gs.tlm = shifted
                    gs.tm = shifted
                }
            }
            "Tm" -> {
                val m = readMatrixOperands(operands) ?: return
                gs.tm = m
                gs.tlm = m
            }
            "T*" -> {
                val shifted = PdfMatrix(1.0, 0.0, 0.0, 1.0, 0.0, -gs.leading) * gs.tlm
                gs.tlm = shifted
                gs.tm = shifted
            }
            "Tj" -> {
                val str = operands.lastOrNull() as? PdfObj.Str ?: return
                showSingleString(str.bytes)
            }
            "'" -> {
                val str = operands.lastOrNull() as? PdfObj.Str ?: return
                val shifted = PdfMatrix(1.0, 0.0, 0.0, 1.0, 0.0, -gs.leading) * gs.tlm
                gs.tlm = shifted
                gs.tm = shifted
                showSingleString(str.bytes)
            }
            "\"" -> {
                if (operands.size >= 3) {
                    val tw = pdfNumberValue(operands[operands.size - 3]) ?: return
                    val tc = pdfNumberValue(operands[operands.size - 2]) ?: return
                    val str = operands.last() as? PdfObj.Str ?: return
                    gs.wordSpacing = tw
                    gs.charSpacing = tc
                    val shifted = PdfMatrix(1.0, 0.0, 0.0, 1.0, 0.0, -gs.leading) * gs.tlm
                    gs.tlm = shifted
                    gs.tm = shifted
                    showSingleString(str.bytes)
                }
            }
            "TJ" -> {
                val arr = operands.lastOrNull() as? PdfObj.Array ?: return
                showTjArray(arr)
            }
            "Do" -> {
                val xobjName = (operands.lastOrNull() as? PdfObj.Name)?.value ?: return
                invokeXObject(xobjName, resources, formDepth, activeForms)
            }
        }
    }

    private fun readMatrixOperands(operands: List<PdfObj>): PdfMatrix? {
        if (operands.size < 6) return null
        val base = operands.size - 6
        val a = pdfNumberValue(operands[base]) ?: return null
        val b = pdfNumberValue(operands[base + 1]) ?: return null
        val c = pdfNumberValue(operands[base + 2]) ?: return null
        val d = pdfNumberValue(operands[base + 3]) ?: return null
        val e = pdfNumberValue(operands[base + 4]) ?: return null
        val f = pdfNumberValue(operands[base + 5]) ?: return null
        return PdfMatrix(a, b, c, d, e, f)
    }

    private fun showSingleString(strBytes: ByteArray) {
        if (pieces.size >= MAX_PAGE_PIECES || emittedTextBytes >= maxTextBytes) {
            cutShort = true
            hardTextLimitHit = true
            return
        }
        val font = gs.font
        if (font == null) {
            if (strBytes.isNotEmpty()) textNotRead++
            return
        }
        val startTrm = gs.textRenderingMatrix()
        val run = font.decodeString(strBytes)
        advanceTextMatrixByRun(run)
        if (strBytes.isEmpty()) return

        val endTrm = gs.textRenderingMatrix()
        val metrics = evaluateTrmGeometry(startTrm) ?: return
        if (!metrics.upright) {
            if (run.text != null && !run.text.isBlank()) rotatedNotRead++
            return
        }
        val decoded = run.text
        if (decoded == null) {
            if (run.totalCodes > 0) textNotRead++
            return
        }
        if (decoded.isBlank()) return
        emitPiece(
            text = decoded,
            x = startTrm.e,
            baseline = startTrm.f,
            endX = endTrm.e,
            fontSize = metrics.fontSize,
            font = font,
            shearItalic = metrics.shearedItalic,
        )
    }

    private fun showTjArray(arr: PdfObj.Array) {
        val font = gs.font
        if (font == null) {
            if (arr.items.any { it is PdfObj.Str && it.bytes.isNotEmpty() }) textNotRead++
            return
        }

        val sb = StringBuilder()
        var hasContent = false
        var startX = 0.0
        var startBaseline = 0.0
        var endX = 0.0
        var effectiveFontSize = 0.0
        var shearedItalic = false
        var upright = true
        var readableCount = 0
        var totalCount = 0

        fun flushRun() {
            if (!hasContent) return
            hasContent = false
            val text = if (totalCount > 0 && readableCount * 2 >= totalCount) {
                decomposeLigatures(sb.toString())
            } else {
                null
            }
            sb.clear()
            if (!upright) {
                if (text != null && !text.isBlank()) rotatedNotRead++
                return
            }
            if (text == null) {
                if (totalCount > 0) textNotRead++
                return
            }
            if (text.isBlank()) return
            emitPiece(text, startX, startBaseline, endX, effectiveFontSize, font, shearedItalic)
        }

        for (item in arr.items) {
            if (pieces.size >= MAX_PAGE_PIECES || emittedTextBytes >= maxTextBytes) {
                cutShort = true
                hardTextLimitHit = true
                break
            }
            when (item) {
                is PdfObj.Str -> {
                    val curStartTrm = gs.textRenderingMatrix()
                    val run = font.decodeString(item.bytes)
                    advanceTextMatrixByRun(run)
                    val curEndTrm = gs.textRenderingMatrix()

                    if (!hasContent) {
                        val metrics = evaluateTrmGeometry(curStartTrm) ?: continue
                        hasContent = true
                        startX = curStartTrm.e
                        startBaseline = curStartTrm.f
                        endX = curEndTrm.e
                        effectiveFontSize = metrics.fontSize
                        shearedItalic = metrics.shearedItalic
                        upright = metrics.upright
                        readableCount = 0
                        totalCount = 0
                    } else {
                        endX = curEndTrm.e
                    }

                    totalCount += run.totalCodes
                    readableCount += run.readableCodes
                    if (run.text != null) {
                        sb.append(run.text)
                    }
                }
                is PdfObj.IntNum, is PdfObj.RealNum -> {
                    val num = pdfNumberValue(item) ?: continue
                    advanceTextMatrixByAdjust(num)
                    if (!hasContent) continue
                    val afterTrm = gs.textRenderingMatrix()
                    if (num <= -1500.0 || num >= 500.0) {
                        flushRun()
                    } else {
                        if (num <= -250.0 && sb.isNotEmpty() && sb[sb.lastIndex] != ' ') {
                            sb.append(' ')
                        }
                        endX = afterTrm.e
                    }
                }
                else -> Unit
            }
        }
        flushRun()
    }

    private fun emitPiece(
        text: String,
        x: Double,
        baseline: Double,
        endX: Double,
        fontSize: Double,
        font: PdfFont,
        shearItalic: Boolean,
    ) {
        if (pieces.size >= MAX_PAGE_PIECES || emittedTextBytes + text.length > maxTextBytes) {
            cutShort = true
            hardTextLimitHit = true
            return
        }
        emittedTextBytes += text.length.toLong()
        pieces.add(
            PdfTextPiece(
                text = text,
                x = x,
                baseline = baseline,
                endX = endX,
                fontSize = fontSize,
                bold = font.bold,
                italic = font.italic || shearItalic,
                monospace = font.monospace,
                fontId = font.id,
                invisible = gs.renderMode == 3,
            )
        )
    }

    private fun advanceTextMatrixByRun(run: PdfDecodedRun) {
        val th = gs.horizScale / 100.0
        val tx = (run.advanceEm * gs.fontSize + run.totalCodes * gs.charSpacing + run.singleByteSpaceCount * gs.wordSpacing) * th
        gs.tm = PdfMatrix(1.0, 0.0, 0.0, 1.0, tx, 0.0) * gs.tm
    }

    private fun advanceTextMatrixByAdjust(tjThousandths: Double) {
        val th = gs.horizScale / 100.0
        val tx = (-tjThousandths / 1000.0) * gs.fontSize * th
        gs.tm = PdfMatrix(1.0, 0.0, 0.0, 1.0, tx, 0.0) * gs.tm
    }

    private class TrmMetrics(
        val fontSize: Double,
        val upright: Boolean,
        val shearedItalic: Boolean,
    )

    private fun evaluateTrmGeometry(trm: PdfMatrix): TrmMetrics? {
        val det = trm.a * trm.d - trm.b * trm.c
        val absDet = abs(det)
        val baseLen = hypot(trm.a, trm.b)
        if (!absDet.isFinite() || !baseLen.isFinite() || baseLen <= 1e-6 || absDet <= 1e-6) return null
        val fontSize = absDet / baseLen
        if (!fontSize.isFinite() || fontSize <= 0.1) return null
        val angle = abs(atan2(trm.b, trm.a))
        val upright = trm.a > 0.0 && angle <= TEN_DEGREES_RAD
        val shear = abs(trm.a * trm.c + trm.b * trm.d) / absDet
        return TrmMetrics(fontSize = fontSize, upright = upright, shearedItalic = shear >= 0.10)
    }

    private fun resolveResourceFont(resources: PdfObj.Dict?, fontName: String): PdfFont? {
        val localRes = resources ?: node.resources
        val fontTable = structure.resolveDict(localRes?.entries?.get("Font"))
            ?: structure.resolveDict(node.resources?.entries?.get("Font"))
            ?: return null
        val fontEntry = fontTable.entries[fontName]
            ?: (structure.resolveDict(node.resources?.entries?.get("Font"))?.entries?.get(fontName))
            ?: return null
        return structure.resolveFont(fontEntry)
    }

    private fun invokeXObject(
        name: String,
        resources: PdfObj.Dict?,
        formDepth: Int,
        activeForms: MutableSet<Int>,
    ) {
        val xobjTable = structure.resolveDict((resources ?: node.resources)?.entries?.get("XObject"))
            ?: structure.resolveDict(node.resources?.entries?.get("XObject"))
            ?: return
        val refOrObj = xobjTable.entries[name]
            ?: structure.resolveDict(node.resources?.entries?.get("XObject"))?.entries?.get(name)
            ?: return
        val objNum = (refOrObj as? PdfObj.Ref)?.objNum
        val stream = structure.resolveStream(refOrObj) ?: return
        val subtype = (structure.resolve(stream.dict.entries["Subtype"]) as? PdfObj.Name)?.value ?: return

        when (subtype) {
            "Form" -> {
                if (formDepth >= MAX_FORM_DEPTH || formInvocations >= MAX_FORM_INVOCATIONS) {
                    cutShort = true
                    return
                }
                if (objNum != null && !activeForms.add(objNum)) {
                    cutShort = true
                    return
                }
                formInvocations++
                val savedGs = gs.copy()
                try {
                    val matArr = structure.resolve(stream.dict.entries["Matrix"]) as? PdfObj.Array
                    val formMatrix = parseArrayMatrix(matArr)
                    if (formMatrix != null) {
                        gs.ctm = formMatrix * gs.ctm
                    }
                    val formRes = structure.resolveDict(stream.dict.entries["Resources"]) ?: resources ?: node.resources
                    val decoded = structure.decodeStream(stream)
                    if (decoded == null) {
                        contentUnreadable++
                    } else {
                        executeStream(decoded, formRes, formDepth + 1, activeForms)
                    }
                } finally {
                    gs = savedGs
                    if (objNum != null) activeForms.remove(objNum)
                }
            }
            "Image" -> handleImageXObject(stream)
        }
    }

    private fun parseArrayMatrix(arr: PdfObj.Array?): PdfMatrix? {
        if (arr == null || arr.items.size < 6) return null
        val v = DoubleArray(6)
        for (i in 0..5) {
            v[i] = pdfNumberValue(structure.resolve(arr.items[i])) ?: return null
        }
        return PdfMatrix(v[0], v[1], v[2], v[3], v[4], v[5])
    }

    private fun handleImageXObject(stream: PdfObj.Stream) {
        val w = (structure.resolve(stream.dict.entries["Width"]) as? PdfObj.IntNum)?.value?.toInt() ?: return
        val h = (structure.resolve(stream.dict.entries["Height"]) as? PdfObj.IntNum)?.value?.toInt() ?: return
        if (w < 8 || h < 8) return
        if (images.size >= MAX_PAGE_IMAGES) {
            cutShort = true
            return
        }

        val ordinal = imageOrdinal++
        val box = currentUnitSquareInCtm()
        val key = node.index to ordinal

        val jpegBytes = if (structure.keptJpegs.containsKey(key)) {
            val cached = structure.keptJpegs[key]
            if (cached == null) imagesNotKept++
            cached
        } else {
            val candidate = extractKeepableJpegBytes(stream)
            val jpegCap = (structure.room / 4L).coerceAtLeast(0L)
            val keptCount = structure.keptJpegCount
            val keep = candidate != null &&
                keptCount < MAX_IMPORTED_PICTURES &&
                structure.keptJpegTotalBytes + candidate.size.toLong() <= jpegCap
            if (keep) {
                structure.keptJpegs[key] = candidate
                structure.keptJpegTotalBytes += candidate.size.toLong()
                structure.keptJpegCount++
                candidate
            } else {
                structure.keptJpegs[key] = null
                imagesNotKept++
                null
            }
        }

        images.add(
            PdfImagePiece(
                x = box[0],
                y = box[1],
                width = box[2],
                height = box[3],
                jpeg = jpegBytes,
                pixelsWide = w,
                pixelsHigh = h,
            )
        )
    }

    private fun extractKeepableJpegBytes(stream: PdfObj.Stream): ByteArray? {
        val mask = (structure.resolve(stream.dict.entries["ImageMask"]) as? PdfObj.Bool)?.value ?: false
        if (mask) return null
        val sMask = structure.resolve(stream.dict.entries["SMask"])
        if (sMask != null && sMask != PdfObj.Null && (sMask as? PdfObj.Name)?.value != "None") return null
        if (stream.dict.entries["Mask"] != null && stream.dict.entries["Mask"] != PdfObj.Null) return null

        val filter = structure.resolve(stream.dict.entries["Filter"])
        val isDctOnly = when (filter) {
            is PdfObj.Name -> filter.value == "DCTDecode" || filter.value == "DCT"
            is PdfObj.Array -> {
                filter.items.size == 1 && (structure.resolve(filter.items[0]) as? PdfObj.Name)?.let {
                    it.value == "DCTDecode" || it.value == "DCT"
                } == true
            }
            else -> false
        }
        if (!isDctOnly) return null

        if (!isKeepableColorSpace(structure.resolve(stream.dict.entries["ColorSpace"]))) return null

        val raw = structure.rawStreamSlice(stream) ?: return null
        if (raw.size < 3 || raw[0] != 0xFF.toByte() || raw[1] != 0xD8.toByte() || raw[2] != 0xFF.toByte()) {
            return null
        }
        return raw
    }

    private fun isKeepableColorSpace(csObj: PdfObj?): Boolean = when (csObj) {
        null -> true
        is PdfObj.Name -> csObj.value == "DeviceRGB" || csObj.value == "DeviceGray" ||
            csObj.value == "CalRGB" || csObj.value == "CalGray"
        is PdfObj.Array -> {
            val head = (structure.resolve(csObj.items.firstOrNull()) as? PdfObj.Name)?.value
            when (head) {
                "DeviceRGB", "DeviceGray", "CalRGB", "CalGray" -> true
                "ICCBased" -> {
                    val icc = structure.resolveStream(csObj.items.getOrNull(1))
                    val n = (structure.resolve(icc?.dict?.entries?.get("N")) as? PdfObj.IntNum)?.value?.toInt()
                    n == 1 || n == 3
                }
                else -> false
            }
        }
        else -> false
    }

    private fun currentUnitSquareInCtm(): DoubleArray {
        val xs = doubleArrayOf(0.0, 1.0, 0.0, 1.0)
        val ys = doubleArrayOf(0.0, 0.0, 1.0, 1.0)
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (i in 0..3) {
            val tx = gs.ctm.transformX(xs[i], ys[i])
            val ty = gs.ctm.transformY(xs[i], ys[i])
            if (tx < minX) minX = tx
            if (ty < minY) minY = ty
            if (tx > maxX) maxX = tx
            if (ty > maxY) maxY = ty
        }
        if (!minX.isFinite() || maxX < minX || maxY < minY) return doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        return doubleArrayOf(minX, minY, maxX - minX, maxY - minY)
    }
}

private const val TEN_DEGREES_RAD = 10.0 * PI / 180.0
private const val MAX_PAGE_WORK = 3_000_000L
private const val MAX_GS_DEPTH = 256
private const val MAX_OPERANDS = 64
private const val MAX_PAGE_PIECES = 400_000
private const val MAX_PAGE_IMAGES = 2_000
private const val MAX_PAGE_ANNOTS = 2_000
private const val MAX_FORM_DEPTH = 10
private const val MAX_FORM_INVOCATIONS = 4_000
