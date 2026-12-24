package com.melanoxy.noteelus.ui.screens.composition

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontSlant
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontWidth
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.PathVerb
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The skew Skia gives a font it draws in italic when it has no italic of its own
private const val FAKE_ITALIC_SKEW = -0.25f
// A glyph drawn in colour, as an emoji, is a picture of this many pixels for each pixel of the note
private const val COLOR_GLYPH_RESOLUTION = 3f
private const val PICTURE_JPEG_QUALITY = 90
// The tables a font of colour glyphs has, whose glyphs have no outline to draw
private val COLOR_TABLES = setOf("COLR", "sbix", "CBDT", "SVG ")
// The SVG names a glyph by the character the font maps to it, the lowest of them when several
// share it: Inter draws ’ and ” with the glyphs of two rare letters, which the PDF puts back
private val SHARED_GLYPHS = mapOf("\u02BC" to "\u2019", "\u02EE" to "\u201D", "\u0269" to "\u03B9")
// A run that starts this far, in ems, past where the run before it on its line left the pen,
// starts a new word: the SVG drops the space that began it
private const val WORD_GAP = 0.15f

// A PDF of a note from the two SVG Skia wrote of it, with its text as text and with its text as
// outlines: the same elements in the same order, but for each run of text, a <text> in one and a
// <path> in the other.
// Everything but the text is drawn as the SVG says: paths, rectangles, clips, pictures. A run of
// text is real text in a Type3 font made of the outlines of its glyphs, when those glyphs, placed
// where the SVG places its characters, make the outline the other SVG holds: then the PDF draws
// what the pane drew, and its text can be selected, copied and searched. Else the outline is drawn
// as it is, and the same characters lie under it unseen, as a scanned page's text does: a run whose
// font the PDF cannot find, or whose glyphs are not one per character. A run of colour glyphs,
// which have no outline, is drawn as a picture with its text under it.
// Positions are in pixels of the note, y downwards, as in the SVG; each page draws its band of
// the note so many points per pixel, within the margins of NoteSnapshot
internal class SvgPdf(private val bundled: List<Typeface>) {

    private val marks = mutableListOf<Mark>()
    private val clipPaths = HashMap<String, Clip>()
    private val pictures = HashMap<String, Picture>()
    private val tints = HashMap<String, Int>()
    private val gradients = HashMap<String, Int>()
    private val faces = HashMap<Pair<Int, Boolean>, Face>()
    private val typefaces = HashMap<String, List<Typeface>>()
    private val objects = PdfObjects()

    fun pdfOf(withText: ByteArray, withOutlines: ByteArray, width: Float, pageEnds: List<Float>, pointsPerPixel: Float): ByteArray {
        var top = 0f
        val pages = pageEnds.mapIndexed { index, end ->
            PageSlice(index + 1, pageEnds.size, top, end, PDF_PAGE_WIDTH, PDF_PAGE_HEIGHT).also { top = end }
        }
        walk(rootOf(withText), rootOf(withOutlines), Affine.IDENTITY, emptyList(), 1f)
        return write(width, pages, pointsPerPixel, PdfPageSpec())
    }

    fun pdfOf(
        withText: ByteArray,
        withOutlines: ByteArray,
        width: Float,
        pages: List<ResolvedPdfPage>,
        perDp: Float,
        pointsPerPixel: Float,
        spec: PdfPageSpec,
    ): ByteArray {
        val slices = pages.map { page ->
            PageSlice(
                pageNumber = page.pageNumber,
                totalPages = page.totalPages,
                top = page.topDp * perDp,
                end = page.endDp * perDp,
                pageWidthPt = page.pageWidthPt,
                pageHeightPt = page.pageHeightPt,
            )
        }
        walk(rootOf(withText), rootOf(withOutlines), Affine.IDENTITY, emptyList(), 1f)
        return write(width, slices, pointsPerPixel, spec)
    }

    private class PageSlice(
        val pageNumber: Int,
        val totalPages: Int,
        val top: Float,
        val end: Float,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
    )

    // ---- Reading the SVG ----

    // The children of the two documents side by side: an element of one is the same element of
    // the other, but a <text> is a <path>
    private fun walk(text: Element, outlines: Element, at: Affine, clips: List<Clip>, alpha: Float) {
        val texts = text.children()
        val paths = outlines.children()
        check(texts.size == paths.size) { "The two SVG differ" }
        for (index in texts.indices) {
            val t = texts[index]
            val p = paths[index]
            if (t.tagName == "text") {
                check(p.tagName == "path") { "The two SVG differ at a run of text" }
                words(t, p, at.then(transformOf(t)), clipsOf(t, at, clips), alpha * opacityOf(t))
                continue
            }
            check(t.tagName == p.tagName) { "The two SVG differ: ${t.tagName} and ${p.tagName}" }
            element(t, p, at, clips, alpha)
        }
    }

    private fun element(t: Element, e: Element, parent: Affine, parentClips: List<Clip>, parentAlpha: Float) {
        val at = parent.then(transformOf(e))
        val clips = clipsOf(e, parent, parentClips)
        val alpha = parentAlpha * opacityOf(e)
        when (e.tagName) {
            "g", "a", "svg" -> walk(t, e, at, clips, alpha)
            "defs" -> walk(t, e, at, clips, alpha)
            "clipPath" -> clipPaths[e.getAttribute("id")] = Clip(e.children().mapNotNull { shapeOf(it)?.let { shape -> shape to at.then(transformOf(it)) } })
            "filter" -> e.children().firstOrNull { it.tagName == "feFlood" }?.let {
                tints[e.getAttribute("id")] = colorOf(it.getAttribute("flood-color"), it.number("flood-opacity", 1f))
            }
            "linearGradient", "radialGradient" -> e.children().firstOrNull { it.tagName == "stop" }?.let {
                gradients[e.getAttribute("id")] = colorOf(it.getAttribute("stop-color"), it.number("stop-opacity", 1f))
            }
            "image" -> pictureOf(e)?.let { picture ->
                if (e.parentNode.let { it is Element && it.tagName == "defs" }) pictures[e.getAttribute("id")] = picture
                else marks += Drawn(picture, at.then(Affine.translation(e.number("x", 0f), e.number("y", 0f))), null, clips)
            }
            "use" -> pictures[e.getAttribute("xlink:href").removePrefix("#")]?.let { picture ->
                val tint = Regex("url\\(#(.*)\\)").find(e.getAttribute("filter"))?.groupValues?.get(1)?.let { tints[it] }
                marks += Drawn(picture, at.then(Affine.translation(e.number("x", 0f), e.number("y", 0f))), tint, clips)
            }
            else -> shapeOf(e)?.let { paint(it, e, at, clips, alpha) }
        }
    }

    // The fill and the stroke of a shape, as its attributes give them
    private fun paint(shape: Path, e: Element, at: Affine, clips: List<Clip>, alpha: Float) {
        val fill = e.getAttribute("fill")
        if (fill != "none") {
            val color = paintColorOf(fill, e.number("fill-opacity", 1f) * alpha)
            val evenOdd = e.getAttribute("fill-rule") == "evenodd" || shape.fillMode == PathFillMode.EVEN_ODD
            marks += Filled(shape, at, color, evenOdd, clips)
        }
        val stroke = e.getAttribute("stroke")
        if (stroke.isNotEmpty() && stroke != "none") {
            marks += Stroked(
                shape, at, paintColorOf(stroke, e.number("stroke-opacity", 1f) * alpha), e.number("stroke-width", 1f),
                cap = when (e.getAttribute("stroke-linecap")) { "round" -> 1; "square" -> 2; else -> 0 },
                join = when (e.getAttribute("stroke-linejoin")) { "round" -> 1; "bevel" -> 2; else -> 0 },
                miter = e.number("stroke-miterlimit", 4f),
                dashes = e.getAttribute("stroke-dasharray").takeIf { it.isNotEmpty() && it != "none" }?.let(::numbersOf),
                clips = clips,
            )
        }
    }

    // A run of text, its characters at their places, and the outline of its glyphs
    private fun words(t: Element, p: Element, at: Affine, clips: List<Clip>, alpha: Float) {
        val characters = t.textContent.codePoints().toArray().map { String(Character.toChars(it)).let { c -> SHARED_GLYPHS[c] ?: c } }
        val xs = numbersOf(t.getAttribute("x"))
        val ys = numbersOf(t.getAttribute("y"))
        val count = min(characters.size, xs.size)
        if (count == 0 || ys.isEmpty()) {
            // A run of spaces alone, between two styles: the SVG keeps neither them nor their place
            if (t.textContent.isBlank() && p.getAttribute("d").isBlank()) spaceAfterTheWordsBefore(at)
            return
        }
        val places = List(count) { Point(xs[it], ys.getOrElse(it) { ys.last() }) }
        val shown = characters.take(count)
        val size = t.number("font-size", 16f)
        val color = paintColorOf(t.getAttribute("fill"), t.number("fill-opacity", 1f) * alpha)
        val outline = p.getAttribute("d").let { if (it.isBlank()) null else Path.makeFromSVGString(it) }
        val candidates = typefacesOf(t)
        spaceBeforeTheseWords(at, places.first(), size)

        // A font of colour glyphs: their picture, and the text unseen under it
        candidates.firstOrNull()?.takeIf { typeface -> typeface.tableTags.any { it in COLOR_TABLES } }?.let { typeface ->
            colorGlyphsOf(typeface, size, shown, places)?.let { (picture, origin) ->
                marks += Drawn(picture, at.then(Affine.translation(origin.x, origin.y)), null, clips)
            }
            marks += Words(face(typeface, visible = false), shown, places, size, 0f, at, color, clips)
            return
        }
        // The first font, upright or slanted as Skia slants it, whose glyphs make the outline
        if (outline != null) for (typeface in candidates) for (skew in listOf(0f, FAKE_ITALIC_SKEW)) {
            if (drawsTheOutline(typeface, size, skew, shown, places, outline)) {
                marks += Words(face(typeface, visible = true), shown, places, size, skew, at, color, clips)
                return
            }
        }
        if (outline != null) marks += Filled(outline, at, color, outline.fillMode == PathFillMode.EVEN_ODD, clips)
        marks += Words(face(candidates.firstOrNull() ?: bundled[1], visible = false), shown, places, size, 0f, at, color, clips)
    }

    // Whether the glyphs of these characters, each at its place, make that outline: as many
    // contours, within the same bounds. Another weight, a slant or a missing glyph moves them.
    // Their segments are not counted: the SVG closes a contour with a line the glyph leaves out
    private fun drawsTheOutline(typeface: Typeface, size: Float, skew: Float, characters: List<String>, places: List<Point>, outline: Path): Boolean {
        val font = Font(typeface, size).apply { skewX = skew }
        val glyphs = typeface.getUTF32Glyphs(characters.map { it.codePointAt(0) }.toIntArray())
        if (glyphs.any { it.toInt() == 0 }) return false
        var contours = 0
        var bounds: Rect? = null
        glyphs.forEachIndexed { index, glyph ->
            val path = font.getPath(glyph) ?: return@forEachIndexed
            if (path.isEmpty) return@forEachIndexed
            contours += contoursOf(path)
            val b = path.bounds.offset(places[index].x, places[index].y)
            bounds = bounds?.let { Rect(min(it.left, b.left), min(it.top, b.top), max(it.right, b.right), max(it.bottom, b.bottom)) } ?: b
        }
        val expected = outline.bounds
        val found = bounds ?: return outline.isEmpty
        val tolerance = 0.05f
        return contours == contoursOf(outline) &&
            abs(found.left - expected.left) < tolerance && abs(found.top - expected.top) < tolerance &&
            abs(found.right - expected.right) < tolerance && abs(found.bottom - expected.bottom) < tolerance
    }

    private fun contoursOf(path: Path) = path.verbs.count { it == PathVerb.MOVE }

    // A space at the end of the run of text before, in the same paragraph, where its last glyph
    // leaves the pen: without it, a reader would copy the two words as one
    private fun spaceAfterTheWordsBefore(at: Affine) {
        val index = marks.indexOfLast { it is Words }
        val before = marks.getOrNull(index) as? Words ?: return
        if (before.at.e != at.e || before.at.f != at.f || before.characters.last().isBlank()) return
        val last = before.places.last()
        val pen = Point(last.x + Font(before.face.typeface, before.size).measureTextWidth(before.characters.last()), last.y)
        marks[index] = Words(
            before.face, before.characters + " ", before.places + pen, before.size, before.skew,
            before.at, before.color, before.clips,
        )
    }

    // A space at the end of the run of text before, when this run starts a word apart from it on
    // its line
    private fun spaceBeforeTheseWords(at: Affine, first: Point, size: Float) {
        val before = marks.lastOrNull { it is Words } as? Words ?: return
        if (before.at.e != at.e || before.at.f != at.f || before.places.last().y != first.y) return
        val last = before.places.last()
        val pen = last.x + Font(before.face.typeface, before.size).measureTextWidth(before.characters.last())
        if (first.x - pen > WORD_GAP * size) spaceAfterTheWordsBefore(at)
    }

    // The fonts a run of text may be in, the likeliest first: those the app ships whose family is
    // the one the SVG names, the nearest in weight first, then the system's of that family
    private fun typefacesOf(t: Element): List<Typeface> {
        val families = t.getAttribute("font-family").split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val weight = t.number("font-weight", 400f).roundToInt()
        val italic = t.getAttribute("font-style") == "italic"
        return typefaces.getOrPut("$families/$weight/$italic") {
            val ofTheFamily = families.flatMap { family ->
                bundled.filter { typeface -> typeface.familyNames.any { it.name.equals(family, ignoreCase = true) } }
                    .sortedBy { abs(it.fontStyle.weight - weight) + if (it.isItalic != italic) 1_000 else 0 }
            }
            val style = FontStyle(weight, FontWidth.NORMAL, if (italic) FontSlant.ITALIC else FontSlant.UPRIGHT)
            val ofTheSystem = families.mapNotNull { family ->
                FontMgr.default.matchFamilyStyle(family, style)?.takeIf { typeface ->
                    typeface.familyName.equals(family, ignoreCase = true) || typeface.familyNames.any { it.name.equals(family, ignoreCase = true) }
                }
            }
            (ofTheFamily + ofTheSystem).distinctBy { it.uniqueId }
        }
    }

    // The colour glyphs of a run as one picture, and where its top left corner lies
    private fun colorGlyphsOf(typeface: Typeface, size: Float, characters: List<String>, places: List<Point>): Pair<Picture, Point>? {
        val font = Font(typeface, size)
        val metrics = font.metrics
        val left = places.first().x
        val right = places.last().x + font.measureTextWidth(characters.last())
        val top = places.minOf { it.y } + metrics.ascent
        val bottom = places.maxOf { it.y } + metrics.descent
        val width = ceil((right - left) * COLOR_GLYPH_RESOLUTION).toInt()
        val height = ceil((bottom - top) * COLOR_GLYPH_RESOLUTION).toInt()
        if (width <= 0 || height <= 0) return null
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.use {
            val canvas = surface.canvas
            canvas.scale(COLOR_GLYPH_RESOLUTION, COLOR_GLYPH_RESOLUTION)
            canvas.translate(-left, -top)
            Paint().use { paint -> characters.forEachIndexed { index, it -> canvas.drawString(it, places[index].x, places[index].y, font, paint) } }
            val image = surface.makeImageSnapshot()
            return Picture(rgbaOf(image), width, height, (right - left), (bottom - top)) to Point(left, top)
        }
    }

    private fun pictureOf(e: Element): Picture? {
        val href = e.getAttribute("xlink:href")
        if (!href.startsWith("data:image/")) return null
        val image = Image.makeFromEncoded(Base64.getDecoder().decode(href.substringAfter("base64,")))
        val picture = Picture(rgbaOf(image), image.width, image.height, e.number("width", image.width.toFloat()), e.number("height", image.height.toFloat()))
        image.close()
        return picture
    }

    private fun rgbaOf(image: Image): ByteArray {
        val info = ImageInfo(image.width, image.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        Bitmap().use { bitmap ->
            bitmap.allocPixels(info)
            check(image.readPixels(bitmap, 0, 0)) { "Skia could not read a picture" }
            return checkNotNull(bitmap.readPixels(info, info.minRowBytes, 0, 0)) { "Skia could not read a picture" }
        }
    }

    // The clips of an element: its parent's, then its own
    private fun clipsOf(e: Element, at: Affine, clips: List<Clip>): List<Clip> {
        val id = Regex("url\\(#(.*)\\)").find(e.getAttribute("clip-path"))?.groupValues?.get(1) ?: return clips
        val clip = clipPaths[id] ?: return clips
        return clips + clip
    }

    private fun shapeOf(e: Element): Path? = when (e.tagName) {
        "path" -> e.getAttribute("d").takeIf { it.isNotBlank() }?.let { Path.makeFromSVGString(it) }
        "rect" -> {
            val rect = Rect.makeXYWH(e.number("x", 0f), e.number("y", 0f), e.number("width", 0f), e.number("height", 0f))
            val rx = e.number("rx", e.number("ry", 0f))
            val ry = e.number("ry", rx)
            if (rx > 0f || ry > 0f) Path.RRect(rect, rx, ry, PathDirection.CLOCKWISE) else Path.Rect(rect, PathFillMode.WINDING, PathDirection.CLOCKWISE, 0)
        }
        "ellipse", "circle" -> {
            val cx = e.number("cx", 0f)
            val cy = e.number("cy", 0f)
            val rx = e.number("rx", e.number("r", 0f))
            val ry = e.number("ry", e.number("r", 0f))
            Path.Oval(Rect(cx - rx, cy - ry, cx + rx, cy + ry), PathDirection.CLOCKWISE, 0)
        }
        "line" -> Path.Line(Point(e.number("x1", 0f), e.number("y1", 0f)), Point(e.number("x2", 0f), e.number("y2", 0f)))
        else -> null
    }

    private fun face(typeface: Typeface, visible: Boolean) = faces.getOrPut(typeface.uniqueId to visible) { Face(typeface, visible, faces.size) }

    // ---- Writing the PDF ----

    private fun write(width: Float, pages: List<PageSlice>, pointsPerPixel: Float, spec: PdfPageSpec): ByteArray {
        val catalog = objects.reserve()
        val pageTree = objects.reserve()
        val resources = objects.reserve()
        val pageNumbers = mutableListOf<Int>()
        val content = PageContent(this)
        pages.forEach { slice ->
            val page = objects.reserve()
            val stream = objects.reserve()
            pageNumbers += page
            objects.put(page, "<< /Type /Page /Parent $pageTree 0 R /MediaBox [0 0 ${n(slice.pageWidthPt)} ${n(slice.pageHeightPt)}] " +
                    "/Resources $resources 0 R /Contents $stream 0 R >>")
            objects.putStream(stream, "", content.of(slice, width, pointsPerPixel, spec).toByteArray(Charsets.ISO_8859_1))
        }
        objects.put(resources, content.resources())
        objects.put(pageTree, "<< /Type /Pages /Kids [${pageNumbers.joinToString(" ") { "$it 0 R" }}] /Count ${pageNumbers.size} >>")
        objects.put(catalog, "<< /Type /Catalog /Pages $pageTree 0 R >>")
        return objects.bytes(catalog)
    }

    // What each page draws, and the fonts, pictures and transparencies all pages share
    private class PageContent(private val pdf: SvgPdf) {
        private val pictureNames = HashMap<Pair<Picture, Int?>, String>()
        private val alphaNames = HashMap<Int, String>()
        private val pictureObjects = mutableListOf<Pair<String, Int>>()

        fun of(slice: PageSlice, width: Float, scale: Float, spec: PdfPageSpec): String {
            val out = StringBuilder()
            if (spec.backgroundColorArgb != 0xFFFFFFFF.toInt()) {
                out.append("q\n${rgb(spec.backgroundColorArgb)} rg\n0 0 ${n(slice.pageWidthPt)} ${n(slice.pageHeightPt)} re f\nQ\n")
            }
            // y downwards in points from the top-left of the page
            out.append("q\n")
            out.append("1 0 0 -1 0 ${n(slice.pageHeightPt)} cm\n")
            if (!spec.headerTitle.isNullOrBlank()) {
                pdf.marginText(
                    text = spec.headerTitle,
                    x = spec.sideMarginPt,
                    baselineY = spec.topMarginPt * 0.62f,
                    size = 8.5f,
                    color = spec.headerFooterColorArgb,
                    maxWidth = (slice.pageWidthPt - 2f * spec.sideMarginPt).coerceAtLeast(40f),
                    centered = false,
                    out = out,
                )
            }
            out.append("q\n")
            out.append("${n(scale)} 0 0 ${n(scale)} ${n(spec.sideMarginPt)} ${n(spec.topMarginPt - slice.top * scale)} cm\n")
            out.append("0 ${n(slice.top)} ${n(width)} ${n(slice.end - slice.top)} re W n\n")
            var open = emptyList<Clip>()
            for (mark in pdf.marks) {
                if (!mark.isOn(slice.top, slice.end)) continue
                val kept = open.zip(mark.clips).takeWhile { (a, b) -> a === b }.size
                repeat(open.size - kept) { out.append("Q\n") }
                mark.clips.drop(kept).forEach { clip ->
                    out.append("q\n")
                    clip.shapes.forEach { (shape, at) -> pathOf(shape, at, out) }
                    out.append("W n\n")
                }
                open = mark.clips
                draw(mark, out)
            }
            repeat(open.size) { out.append("Q\n") }
            out.append("Q\n")
            if (spec.showPageNumbers) {
                pdf.marginText(
                    text = "${slice.pageNumber} / ${slice.totalPages}",
                    x = slice.pageWidthPt / 2f,
                    baselineY = slice.pageHeightPt - spec.bottomMarginPt * 0.42f,
                    size = 8.5f,
                    color = spec.headerFooterColorArgb,
                    maxWidth = (slice.pageWidthPt - 2f * spec.sideMarginPt).coerceAtLeast(40f),
                    centered = true,
                    out = out,
                )
            }
            out.append("Q\n")
            return out.toString()
        }

        private fun draw(mark: Mark, out: StringBuilder) {
            when (mark) {
                is Filled -> {
                    out.append("q\n").append(alpha(mark.color)).append(rgb(mark.color)).append(" rg\n")
                    pathOf(mark.shape, mark.at, out)
                    out.append(if (mark.evenOdd) "f*\nQ\n" else "f\nQ\n")
                }
                is Stroked -> {
                    out.append("q\n").append(alpha(mark.color)).append(rgb(mark.color)).append(" RG\n")
                    out.append("${n(mark.width * mark.at.scale)} w ${mark.cap} J ${mark.join} j ${n(mark.miter)} M\n")
                    mark.dashes?.let { dashes -> out.append("[${dashes.joinToString(" ") { n(it * mark.at.scale) }}] 0 d\n") }
                    pathOf(mark.shape, mark.at, out)
                    out.append("S\nQ\n")
                }
                is Drawn -> {
                    val name = pictureNames.getOrPut(mark.picture to mark.tint) {
                        "I${pictureNames.size}".also { pictureObjects += it to pdf.pictureObject(mark.picture, mark.tint) }
                    }
                    // The picture's rows downwards from its top, as the note's y
                    val at = mark.at.then(Affine(mark.picture.drawnWidth, 0f, 0f, -mark.picture.drawnHeight, 0f, mark.picture.drawnHeight))
                    out.append("q\n${at.pdf()} cm\n/$name Do\nQ\n")
                }
                is Words -> pdf.textOf(mark, out, alpha(mark.color))
            }
        }

        private fun alpha(color: Int): String {
            val a = color ushr 24
            if (a == 255) return ""
            return "/${alphaNames.getOrPut(a) { "A${alphaNames.size}" }} gs\n"
        }

        fun resources(): String {
            val fonts = pdf.faces.values.flatMap { it.subsets }.joinToString(" ") { "/${it.name} ${pdf.fontObject(it)} 0 R" }
            val pictures = pictureObjects.joinToString(" ") { (name, number) -> "/$name $number 0 R" }
            val alphas = alphaNames.entries.joinToString(" ") { (a, name) -> "/$name << /ca ${n(a / 255f)} /CA ${n(a / 255f)} >>" }
            return "<< /Font << $fonts >> /XObject << $pictures >> /ExtGState << $alphas >> >>"
        }
    }

    // Draws a header or footer line in bundled Inter Regular, truncated with an ellipsis if wider than maxWidth
    private fun marginText(
        text: String,
        x: Float,
        baselineY: Float,
        size: Float,
        color: Int,
        maxWidth: Float,
        centered: Boolean,
        out: StringBuilder,
    ) {
        val typeface = bundled.getOrNull(1) ?: bundled.firstOrNull() ?: return
        val font = Font(typeface, size)
        var chars = text.codePoints().toArray().map { String(Character.toChars(it)) }
        if (chars.isEmpty()) return
        fun advancesOf(list: List<String>): FloatArray {
            val glyphs = typeface.getUTF32Glyphs(list.map { it.codePointAt(0) }.toIntArray())
            return font.getWidths(glyphs)
        }
        var advances = advancesOf(chars)
        var totalWidth = advances.sum()
        if (totalWidth > maxWidth && chars.size > 1) {
            val ellipsisWidth = advancesOf(listOf("…")).sum()
            var kept = chars.size - 1
            var sum = advances.take(kept).sum()
            while (kept > 1 && sum + ellipsisWidth > maxWidth) {
                kept--
                sum -= advances[kept]
            }
            chars = chars.take(kept) + "…"
            advances = advancesOf(chars)
            totalWidth = advances.sum()
        }
        var cursorX = if (centered) x - totalWidth / 2f else x
        val places = advances.map { advance ->
            Point(cursorX, baselineY).also { cursorX += advance }
        }
        val words = Words(
            face = face(typeface, visible = true),
            characters = chars,
            places = places,
            size = size,
            skew = 0f,
            at = Affine.IDENTITY,
            color = color or (0xFF shl 24),
            clips = emptyList(),
        )
        textOf(words, out, "")
    }

    // A run of text in its Type3 fonts: one TJ for each part in one font and on one baseline, each
    // glyph moved to the place the SVG gives it
    private fun textOf(words: Words, out: StringBuilder, alpha: String) {
        val font = Font(words.face.typeface, 1_000f)
        val glyphs = words.face.typeface.getUTF32Glyphs(words.characters.map { it.codePointAt(0) }.toIntArray())
        val advances = font.getWidths(glyphs)
        val slots = words.characters.indices.map { words.face.slot(glyphs[it], words.characters[it], advances[it]) }
        out.append("q\n${words.at.pdf()} cm\n").append(alpha).append("BT\n")
        if (!words.face.visible) out.append("3 Tr\n")
        out.append(rgb(words.color)).append(" rg\n")
        var index = 0
        while (index < slots.size) {
            val (subset, _) = slots[index]
            val y = words.places[index].y
            var last = index
            while (last + 1 < slots.size && slots[last + 1].first === subset && words.places[last + 1].y == y) last++
            val size = words.size
            out.append("/${subset.name} 1 Tf ${n(size)} 0 ${n(-words.skew * size)} ${n(-size)} ${n(words.places[index].x)} ${n(y)} Tm\n[")
            for (i in index..last) {
                if (i > index) {
                    // The glyph before moved the pen by its advance; the SVG places this one there
                    val moved = advances[i - 1] * size / 1_000f
                    val shift = (words.places[i].x - words.places[i - 1].x - moved) * 1_000f / size
                    if (abs(shift) > 0.5f) out.append(n(-shift)).append(' ')
                }
                out.append('<').append("%02X".format(slots[i].second)).append('>')
            }
            out.append("] TJ\n")
            index = last + 1
        }
        out.append("ET\nQ\n")
    }

    private fun pictureObject(picture: Picture, tint: Int?): Int {
        val number = objects.reserve()
        val pixels = picture.width * picture.height
        val rgb = ByteArray(pixels * 3)
        val alpha = ByteArray(pixels)
        for (i in 0 until pixels) {
            rgb[3 * i] = (if (tint != null) tint shr 16 else picture.rgba[4 * i].toInt()).toByte()
            rgb[3 * i + 1] = (if (tint != null) tint shr 8 else picture.rgba[4 * i + 1].toInt()).toByte()
            rgb[3 * i + 2] = (if (tint != null) tint else picture.rgba[4 * i + 2].toInt()).toByte()
            val a = picture.rgba[4 * i + 3].toInt() and 0xFF
            alpha[i] = (if (tint != null) a * (tint ushr 24) / 255 else a).toByte()
        }
        val size = "/Width ${picture.width} /Height ${picture.height} /BitsPerComponent 8"
        // An opaque picture, as a photo, is a JPEG, which a reader decodes itself: a tenth of its size
        if (tint == null && alpha.all { it == (-1).toByte() }) {
            val argb = IntArray(pixels) { i ->
                (0xFF shl 24) or ((rgb[3 * i].toInt() and 0xFF) shl 16) or ((rgb[3 * i + 1].toInt() and 0xFF) shl 8) or (rgb[3 * i + 2].toInt() and 0xFF)
            }
            val jpeg = jpegOf(argb, picture.width, picture.height, PICTURE_JPEG_QUALITY)
            objects.putStream(number, "/Type /XObject /Subtype /Image $size /ColorSpace /DeviceRGB", jpeg, filter = "/DCTDecode")
            return number
        }
        val mask = if (alpha.all { it == (-1).toByte() }) "" else {
            val maskNumber = objects.reserve()
            objects.putStream(maskNumber, "/Type /XObject /Subtype /Image $size /ColorSpace /DeviceGray", alpha)
            "/SMask $maskNumber 0 R"
        }
        objects.putStream(number, "/Type /XObject /Subtype /Image $size /ColorSpace /DeviceRGB $mask", rgb)
        return number
    }

    // A Type3 font of at most 256 glyphs: each glyph its outline, in thousandths of the font size
    // and y upwards, and the characters it stands for, which readers copy
    private fun fontObject(subset: Subset): Int {
        val number = objects.reserve()
        val unicode = objects.reserve()
        val font = Font(subset.face.typeface, 1_000f)
        var box: Rect? = null
        val procs = subset.slots.mapIndexed { code, slot ->
            val path = if (subset.face.visible) font.getPath(slot.glyph) else null
            val proc = StringBuilder()
            val b = path?.takeIf { !it.isEmpty }?.bounds
            if (b == null) proc.append("${n(slot.advance)} 0 0 0 0 0 d1\n") else {
                box = box?.let { Rect(min(it.left, b.left), min(it.top, b.top), max(it.right, b.right), max(it.bottom, b.bottom)) } ?: b
                proc.append("${n(slot.advance)} 0 ${n(b.left)} ${n(-b.bottom)} ${n(b.right)} ${n(-b.top)} d1\n")
                pathOf(path, Affine(1f, 0f, 0f, -1f, 0f, 0f), proc)
                proc.append(if (path.fillMode == PathFillMode.EVEN_ODD) "f*\n" else "f\n")
            }
            val procNumber = objects.reserve()
            objects.putStream(procNumber, "", proc.toString().toByteArray(Charsets.ISO_8859_1))
            "/g$code $procNumber 0 R"
        }
        val cmap = StringBuilder("/CIDInit /ProcSet findresource begin 12 dict begin begincmap\n" +
                "/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n" +
                "/CMapName /Adobe-Identity-UCS def /CMapType 2 def\n1 begincodespacerange <00> <FF> endcodespacerange\n")
        subset.slots.chunked(100).forEachIndexed { chunk, slots ->
            cmap.append("${slots.size} beginbfchar\n")
            slots.forEachIndexed { i, slot ->
                val hex = slot.characters.toByteArray(Charsets.UTF_16BE).joinToString("") { "%02X".format(it) }
                cmap.append("<%02X> <%s>\n".format(chunk * 100 + i, hex))
            }
            cmap.append("endbfchar\n")
        }
        cmap.append("endcmap CMapName currentdict /CMap defineresource pop end end\n")
        objects.putStream(unicode, "", cmap.toString().toByteArray(Charsets.ISO_8859_1))
        val b = box ?: Rect(0f, 0f, 0f, 0f)
        val bbox = "[${n(b.left)} ${n(-b.bottom)} ${n(b.right)} ${n(-b.top)}]"
        val metrics = font.metrics
        val last = subset.slots.size - 1
        objects.put(number, "<< /Type /Font /Subtype /Type3 /Name /${subset.name} /FontBBox $bbox /FontMatrix [0.001 0 0 0.001 0 0] " +
                "/CharProcs << ${procs.joinToString(" ")} >> " +
                "/Encoding << /Type /Encoding /Differences [0 ${(0..last).joinToString(" ") { "/g$it" }}] >> " +
                "/FirstChar 0 /LastChar $last /Widths [${subset.slots.joinToString(" ") { n(it.advance) }}] /Resources << >> " +
                "/ToUnicode $unicode 0 R /FontDescriptor << /Type /FontDescriptor /FontName /${subset.name} /Flags 4 " +
                "/FontBBox $bbox /ItalicAngle 0 /Ascent ${n(-metrics.ascent)} /Descent ${n(-metrics.descent)} " +
                "/CapHeight ${n(-metrics.ascent)} /StemV 80 >> >>")
        return number
    }

    // ---- What is drawn ----

    // A clip: the shapes whose union it is, each with where it is drawn
    private class Clip(val shapes: List<Pair<Path, Affine>>)

    private sealed class Mark(val clips: List<Clip>) {
        abstract fun isOn(top: Float, end: Float): Boolean
    }

    // A shape is on the pages it crosses
    private sealed class Shaped(val shape: Path, val at: Affine, clips: List<Clip>) : Mark(clips) {
        override fun isOn(top: Float, end: Float): Boolean {
            val (minY, maxY) = at.yRangeOf(shape.bounds)
            return minY < end && maxY > top
        }
    }

    private class Filled(shape: Path, at: Affine, val color: Int, val evenOdd: Boolean, clips: List<Clip>) : Shaped(shape, at, clips)

    private class Stroked(
        shape: Path, at: Affine, val color: Int, val width: Float, val cap: Int, val join: Int, val miter: Float,
        val dashes: List<Float>?, clips: List<Clip>,
    ) : Shaped(shape, at, clips)

    // A picture of so many pixels, drawn so wide and so high from where it is placed
    private class Picture(val rgba: ByteArray, val width: Int, val height: Int, val drawnWidth: Float, val drawnHeight: Float)

    private class Drawn(val picture: Picture, val at: Affine, val tint: Int?, clips: List<Clip>) : Mark(clips) {
        override fun isOn(top: Float, end: Float): Boolean {
            val (minY, maxY) = at.yRangeOf(Rect(0f, 0f, picture.drawnWidth, picture.drawnHeight))
            return minY < end && maxY > top
        }
    }

    // A run of text is on the page its baseline is on, and on no other: what a reader copies of a
    // page is never the text of the page before
    private class Words(
        val face: Face, val characters: List<String>, val places: List<Point>, val size: Float, val skew: Float,
        val at: Affine, val color: Int, clips: List<Clip>,
    ) : Mark(clips) {
        override fun isOn(top: Float, end: Float): Boolean {
            val y = at.apply(places.first()).y
            return y >= top && y < end
        }
    }

    // The Type3 fonts of one typeface: a glyph standing for some characters has a code in one.
    // The glyphs of an unseen face draw nothing, as some readers draw a Type3 glyph whatever the
    // text rendering mode says
    private class Face(val typeface: Typeface, val visible: Boolean, val index: Int) {
        val subsets = mutableListOf<Subset>()
        private val codes = HashMap<Pair<Short, String>, Pair<Subset, Int>>()

        fun slot(glyph: Short, characters: String, advance: Float): Pair<Subset, Int> = codes.getOrPut(glyph to characters) {
            val subset = subsets.lastOrNull()?.takeIf { it.slots.size < 256 } ?: Subset("F${index}x${subsets.size}", this).also { subsets += it }
            subset.slots += Slot(glyph, characters, advance)
            subset to subset.slots.size - 1
        }
    }

    private class Subset(val name: String, val face: Face) {
        val slots = mutableListOf<Slot>()
    }

    private class Slot(val glyph: Short, val characters: String, val advance: Float)

    // ---- Attributes ----

    private fun paintColorOf(value: String, opacity: Float): Int {
        val gradient = Regex("url\\(#(.*)\\)").find(value)?.groupValues?.get(1)
        if (gradient != null) {
            val color = gradients[gradient] ?: 0xFF000000.toInt()
            return withAlpha(color, (color ushr 24) / 255f * opacity)
        }
        return colorOf(value, opacity)
    }

    companion object {
        private fun rootOf(svg: ByteArray): Element {
            val factory = DocumentBuilderFactory.newInstance().apply {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
            return factory.newDocumentBuilder().parse(ByteArrayInputStream(svg)).documentElement
        }

        private fun Element.children(): List<Element> {
            val nodes = childNodes
            return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
        }

        private fun Element.number(name: String, default: Float): Float =
            getAttribute(name).trim().takeIf { it.isNotEmpty() }?.toFloatOrNull() ?: default

        private fun opacityOf(e: Element) = e.number("opacity", 1f)

        private fun numbersOf(value: String): List<Float> = value.split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }

        // transform="translate(x y) matrix(a b c d e f) scale(x y)", as Skia writes it
        private fun transformOf(e: Element): Affine {
            var at = Affine.IDENTITY
            Regex("(\\w+)\\(([^)]*)\\)").findAll(e.getAttribute("transform")).forEach { match ->
                val v = numbersOf(match.groupValues[2])
                at = at.then(when (match.groupValues[1]) {
                    "translate" -> Affine.translation(v.getOrElse(0) { 0f }, v.getOrElse(1) { 0f })
                    "scale" -> Affine(v.getOrElse(0) { 1f }, 0f, 0f, v.getOrElse(1) { v.getOrElse(0) { 1f } }, 0f, 0f)
                    "matrix" -> if (v.size == 6) Affine(v[0], v[1], v[2], v[3], v[4], v[5]) else Affine.IDENTITY
                    else -> error("A transform the PDF does not draw: ${match.value}")
                })
            }
            return at
        }

        // An ARGB colour of #RGB, #RRGGBB or black
        private fun colorOf(value: String, opacity: Float): Int {
            val hex = value.trim().removePrefix("#")
            val rgb = when {
                !value.trim().startsWith("#") -> if (value.trim() == "white") 0xFFFFFF else 0
                hex.length == 3 -> hex.map { "$it$it" }.joinToString("").toInt(16)
                hex.length == 6 -> hex.toInt(16)
                else -> 0
            }
            return withAlpha(rgb, opacity)
        }

        private fun withAlpha(rgb: Int, opacity: Float) = ((opacity.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or (rgb and 0xFFFFFF)

        private fun rgb(color: Int) = "${n((color shr 16 and 0xFF) / 255f)} ${n((color shr 8 and 0xFF) / 255f)} ${n((color and 0xFF) / 255f)}"

        // The outline of a path in PDF operators, each point placed by the affine map: a quadratic
        // or a conic curve as the cubic one that draws it
        private fun pathOf(path: Path, at: Affine, out: StringBuilder) {
            fun p(point: Point?) = at.apply(point!!).let { "${n(it.x)} ${n(it.y)}" }
            for (segment in path) {
                if (segment == null) continue
                when (segment.verb) {
                    PathVerb.MOVE -> out.append(p(segment.p0)).append(" m\n")
                    PathVerb.LINE -> out.append(p(segment.p1)).append(" l\n")
                    PathVerb.QUAD, PathVerb.CONIC -> {
                        val w = if (segment.verb == PathVerb.QUAD) 1f else segment.conicWeight
                        val k = 4f * w / (3f * (1f + w))
                        val p0 = segment.p0!!
                        val p1 = segment.p1!!
                        val p2 = segment.p2!!
                        val c1 = Point(p0.x + (p1.x - p0.x) * k, p0.y + (p1.y - p0.y) * k)
                        val c2 = Point(p2.x + (p1.x - p2.x) * k, p2.y + (p1.y - p2.y) * k)
                        out.append(p(c1)).append(' ').append(p(c2)).append(' ').append(p(p2)).append(" c\n")
                    }
                    PathVerb.CUBIC -> out.append(p(segment.p1)).append(' ').append(p(segment.p2)).append(' ').append(p(segment.p3)).append(" c\n")
                    PathVerb.CLOSE -> out.append("h\n")
                    else -> Unit
                }
            }
        }
    }
}

// An affine map of the plane, as PDF writes it: x' = a x + c y + e, y' = b x + d y + f
private class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float) {

    // This map after that one: that one first, then this one
    fun then(inner: Affine) = Affine(
        a * inner.a + c * inner.b, b * inner.a + d * inner.b,
        a * inner.c + c * inner.d, b * inner.c + d * inner.d,
        a * inner.e + c * inner.f + e, b * inner.e + d * inner.f + f,
    )

    fun apply(point: Point) = Point(a * point.x + c * point.y + e, b * point.x + d * point.y + f)

    // How much the map scales a length, as a stroke's width
    val scale: Float get() = sqrt(abs(a * d - b * c))

    fun yRangeOf(rect: Rect): Pair<Float, Float> {
        val ys = listOf(Point(rect.left, rect.top), Point(rect.right, rect.top), Point(rect.left, rect.bottom), Point(rect.right, rect.bottom))
            .map { apply(it).y }
        return ys.min() to ys.max()
    }

    fun pdf() = "${n(a)} ${n(b)} ${n(c)} ${n(d)} ${n(e)} ${n(f)}"

    companion object {
        val IDENTITY = Affine(1f, 0f, 0f, 1f, 0f, 0f)
        fun translation(x: Float, y: Float) = Affine(1f, 0f, 0f, 1f, x, y)
    }
}

// A number as PDF writes it: a dot, at most three decimals, whatever the language of the computer
private fun n(value: Float): String {
    val thousandths = (value * 1_000.0).let { if (it.isFinite()) Math.round(it) else 0L }
    val sign = if (thousandths < 0) "-" else ""
    val whole = abs(thousandths) / 1_000
    val part = abs(thousandths) % 1_000
    return if (part == 0L) "$sign$whole" else "$sign$whole.${part.toString().padStart(3, '0').trimEnd('0')}"
}

// The numbered objects of a PDF, written in any order and joined with their table at the end.
// Streams are compressed
private class PdfObjects {
    private val bodies = mutableListOf<ByteArray?>()

    fun reserve(): Int {
        bodies += null
        return bodies.size
    }

    fun put(number: Int, dictionary: String) {
        bodies[number - 1] = "$number 0 obj\n$dictionary\nendobj\n".toByteArray(Charsets.ISO_8859_1)
    }

    // A stream compressed here, or already compressed by that filter
    fun putStream(number: Int, dictionary: String, data: ByteArray, filter: String? = null) {
        val deflated = if (filter == null) deflate(data) else data
        val head = "$number 0 obj\n<< $dictionary /Filter ${filter ?: "/FlateDecode"} /Length ${deflated.size} >>\nstream\n"
        bodies[number - 1] = head.toByteArray(Charsets.ISO_8859_1) + deflated + "\nendstream\nendobj\n".toByteArray(Charsets.ISO_8859_1)
    }

    fun bytes(root: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n%".toByteArray(Charsets.ISO_8859_1))
        out.write(byteArrayOf(0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
        val offsets = bodies.map { body ->
            out.size().also { out.write(checkNotNull(body) { "An object of the PDF was never written" }) }
        }
        val xref = out.size()
        val table = StringBuilder("xref\n0 ${bodies.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { table.append(it.toString().padStart(10, '0')).append(" 00000 n \n") }
        table.append("trailer\n<< /Size ${bodies.size + 1} /Root $root 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.write(table.toString().toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(data)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(1 shl 16)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }
}
