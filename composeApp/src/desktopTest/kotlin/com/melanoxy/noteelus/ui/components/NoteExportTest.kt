package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.composition.NOTE_PDF_WIDTH
import com.melanoxy.noteelus.ui.screens.composition.NOTE_SNAPSHOT_WIDTH
import com.melanoxy.noteelus.ui.screens.composition.PDF_BAND_HEIGHT
import com.melanoxy.noteelus.ui.screens.composition.PDF_PAGE_HEIGHT
import com.melanoxy.noteelus.ui.screens.composition.PDF_SCALE
import com.melanoxy.noteelus.ui.screens.composition.PDF_SIDE_MARGIN
import com.melanoxy.noteelus.ui.screens.composition.PDF_TOP_MARGIN
import com.melanoxy.noteelus.ui.screens.composition.NoteRaster
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotter
import com.melanoxy.noteelus.ui.screens.composition.PdfPageSpec
import com.melanoxy.noteelus.ui.screens.composition.jpegOfNote
import com.melanoxy.noteelus.ui.screens.composition.pageEndsOf
import com.melanoxy.noteelus.ui.screens.composition.pdfOfNote
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.Inflater
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.math.abs

// How far, on average, a page of a PDF may differ from the pane, out of 255: it is about 1.9, and
// a page whose glyphs lose their kerning or their slant is about 3.6
private const val PANE_LIKENESS = 2.75

// Exporter en image and en PDF, from the click to the bytes the save dialog is given: the rendered
// pane of the whole note, drawn out of sight by the host the screen composes
class NoteExportTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scene = TestScene {
        NoteSnapshotHost(
            snapshotter = app.noteSnapshotter,
            itemsOf = app.compositionViewModel::lightItemsOf,
            exportItemsOf = app.compositionViewModel::exportItemsOf,
        )
    }
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun inFrench() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun restore() {
        scene.close()
        app.close()
        Locale.setDefault(realLocale)
    }

    private suspend fun openNote(title: String, text: String) {
        val (folder, notes) = app.folder("Dossier", title to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
    }

    private suspend fun export(action: ActionBarAction): RecordingFileSaver.SavedFile {
        app.fileSaver.files.clear()
        app.noteeManager.snackbars.clear()
        app.ui { app.sharedComponentViewModel.onActionClick(action) }
        app.waitUntil("the export preview opens") { app.sharedComponentViewModel.exportPreviewStateFlow.value != null }
        app.ui { app.sharedComponentViewModel.confirmNoteExport() }
        app.waitUntil("a file is given to the save dialog") { app.fileSaver.files.isNotEmpty() }
        app.waitUntil("the snackbar says the note is saved") {
            app.noteeManager.snackbars.map { it.toTextString() } == listOf("Note enregistrée")
        }
        return app.fileSaver.files.single()
    }

    private fun imageOf(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))

    // The lowest row of pixels with something drawn on it, far from the pane's near white
    private fun lowestInk(image: BufferedImage): Int = (image.height - 1 downTo 0).first { y ->
        (0 until image.width).any { x -> (image.getRGB(x, y) and 0xFF) < 160 }
    }

    private val manyLines = (1..60).joinToString("\n\n") { "Ligne $it de la note, écrite pour la remplir" }

    @Test
    fun theImageIsTheWholeNoteAtItsWidthDownToItsLastLine() = runBlocking {
        openNote("Idées: été/hiver", "$manyLines\n\nLa dernière ligne")

        val file = export(ActionBarAction.ExportCurrentNoteAsImage)

        assertEquals("Idées- été-hiver", file.baseName)
        assertEquals("jpg", file.extension)
        val image = imageOf(file.bytes)
        assertEquals(NOTE_SNAPSHOT_WIDTH, image.width)
        // Far more than the 600 pixels of the screen: the whole note, not what the pane shows
        assertTrue(image.height > 3_000, "the image is ${image.height} high")
        // The last line is drawn just above the pane's margin of 32 pixels at the bottom
        val margin = image.height - 1 - lowestInk(image)
        assertTrue(margin in 32..60, "the last ink is $margin pixels above the bottom")
        // And on the pane's light white, all around
        assertTrue((image.getRGB(4, 4) and 0xFFFFFF).let { (it shr 16) > 240 && (it and 0xFF) > 240 })

        // A line more makes the image higher
        app.type("$manyLines\n\nLa dernière ligne\n\nUne de plus")
        val longer = imageOf(export(ActionBarAction.ExportCurrentNoteAsImage).bytes)
        assertTrue(longer.height > image.height + 20, "${longer.height} after ${image.height}")
    }

    // An image or a PDF of a note is printed on white, whatever the theme of the app: its links,
    // its code and its code block too, whose colours the pane gives them as it reads the note
    @Test
    fun theDarkThemeStillExportsInLight() = runBlocking {
        openNote("Sombre", "Un texte avec un [lien](https://example.com) et du `code`\n\n```kotlin\nval x = \"été\" // oui\n```")
        val inLight = export(ActionBarAction.ExportCurrentNoteAsImage).bytes

        app.appearanceState.publish(darkNoteeColors(DarkBackground.Graphite))
        app.settle() // the pane reads the note again in the dark
        val inDark = export(ActionBarAction.ExportCurrentNoteAsImage).bytes

        assertContentEquals(inLight, inDark)
        assertTrue((imageOf(inDark).getRGB(4, 4) and 0xFF) > 240, "the background is white")
    }

    @Test
    fun aLongNoteMakesAWellFormedPdfOfSeveralA4PagesOfText() = runBlocking {
        val code = "```kotlin\n" + (1..30).joinToString("\n") { "val ligne$it = \"été\" // a -> b == c" } + "\n```"
        openNote("Été/2026", "$manyLines\n\n$code\n\nLa dernière ligne")

        val file = export(ActionBarAction.ExportCurrentNoteAsPdf)

        assertEquals("Été-2026", file.baseName)
        assertEquals("pdf", file.extension)
        val pdf = file.bytes
        val text = String(pdf, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4\n"), "the header")
        assertTrue(text.endsWith("%%EOF\n"), "the end")

        // The table of the objects: startxref points at it, and each line at its object
        val xref = Regex("startxref\n(\\d+)\n%%EOF\n$").find(text)!!.groupValues[1].toInt()
        assertTrue(text.startsWith("xref\n", xref), "startxref points at the table")
        val size = Regex("/Size (\\d+)").find(text)!!.groupValues[1].toInt()
        val lines = text.substring(xref).lines().drop(3).take(size - 1)
        lines.forEachIndexed { index, line ->
            assertEquals(20, line.length + 1, "each line of the table is 20 bytes")
            assertTrue(text.startsWith("${index + 1} 0 obj\n", line.take(10).toInt()), "object ${index + 1}")
        }

        // A4 pages of text in fonts the file holds, and no picture of the note
        val count = Regex("/Count (\\d+)").find(text)!!.groupValues[1].toInt()
        assertTrue(count >= 3, "$count pages")
        assertEquals(count, Regex("/MediaBox \\[0 0 595 842] ").findAll(text).count())
        assertTrue("/Subtype /Type3" in text, "the fonts are in the file")
        assertTrue("/Subtype /Image" !in text, "a picture in a note of text")

        val pages = pagesOf(pdf) ?: return@runBlocking
        assertEquals(count, pages.size)
        // Each line on one page, whole, and the lines in their order from the first page to the last
        val all = pages.joinToString("\n")
        (1..60).forEach { line ->
            assertEquals(1, pages.count { "Ligne $line de la note, écrite pour la remplir" in it.lines() }, "line $line: $pages")
        }
        (1..30).forEach { line ->
            assertEquals(1, pages.count { "val ligne$line = \"été\" // a -> b == c" in it.lines() }, "code line $line: $pages")
        }
        val order = (1..60).map { all.indexOf("Ligne $it de la note") } + (1..30).map { all.indexOf("val ligne$it =") } +
                all.indexOf("La dernière ligne")
        assertEquals(order.sorted(), order, "the lines in their order")

        openedByTheMac(pdf)
    }

    // The PDF of pictures, which iOS, Android and a note the desktop cannot draw as text write: A4
    // pages, each with its band of the note's picture across its width; together the whole note
    @Test
    fun aPdfOfPicturesIsWellFormedA4PagesOfTheWholeNote() = runBlocking {
        openNote("Images", manyLines)
        val raster = app.noteSnapshotter.snapshot(app.noteRepository.noteEditorSession.editorStateFlow.value)

        val pdf = pdfOfNote(raster, PdfPageSpec(sideMarginPt = 0f, topMarginPt = 0f, bottomMarginPt = 0f))

        val text = String(pdf, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4\n") && text.endsWith("%%EOF\n"))
        val count = Regex("/Count (\\d+)").find(text)!!.groupValues[1].toInt()
        assertTrue(count >= 3, "$count pages")
        assertEquals(count, Regex("/MediaBox \\[0 0 595 842] ").findAll(text).count())
        val images = Regex("/Width (\\d+) /Height (\\d+) .*?/Length (\\d+) >>\nstream\n").findAll(text).toList()
        assertEquals(count, images.size)
        images.forEach { image ->
            val (width, height, length) = image.destructured
            assertEquals(NOTE_SNAPSHOT_WIDTH, width.toInt())
            val start = image.range.last + 1
            val decoded = imageOf(pdf.copyOfRange(start, start + length.toInt()))
            assertEquals(width.toInt() to height.toInt(), decoded.width to decoded.height)
        }
        assertEquals(raster.height, images.sumOf { it.groupValues[2].toInt() })
        val drawings = Regex("595 0 0 ([\\d.]+) 0 ([\\d.]+) cm").findAll(text).toList()
        assertEquals(count, drawings.size)
        drawings.zip(images).forEach { (drawing, image) ->
            val (height, bottom) = drawing.destructured
            assertEquals(image.groupValues[2].toDouble() * 595 / NOTE_SNAPSHOT_WIDTH, height.toDouble(), 0.01)
            assertEquals(842.0, height.toDouble() + bottom.toDouble(), 0.02)
        }
        openedByTheMac(pdf)
    }

    // The PDF holds the text of the note, as a reader copies it: accents, symbols and emoji, the
    // words of each line in order, each table row on a line of its own
    @Test
    fun thePdfHoldsTheTextOfTheNote(): Unit = runBlocking {
        val table = "| Article | Prix |\n|---|---:|\n| Pâtes | 1,20 |\n| Crème brûlée | 3,50 |"
        val symbols = "Un *mot* penché, l’été d’un “ami” à 10:42 (2026), A-B, 3×4."
        openNote("Texte", "# L'été\n\nUn cœur, une œuvre à 12 € 😀 et *encore* **plus**.\n\n$symbols\n\n$table\n\n> Une citation, à l'œil")

        val pdf = export(ActionBarAction.ExportCurrentNoteAsPdf).bytes

        val pages = pagesOf(pdf) ?: return@runBlocking
        assertEquals(1, pages.size)
        val lines = pages.single().lines().map { it.trim() }
        listOf(
            "L'été", "Un cœur, une œuvre à 12 € 😀 et encore plus.",
            // Spaces the SVG drops, a glyph two characters share, glyphs Inter swaps by context
            "Un mot penché, l’été d’un “ami” à 10:42 (2026), A-B, 3×4.", "Article Prix", "Pâtes 1,20", "Crème brûlée 3,50",
            "Une citation, à l'œil",
        ).fold(-1) { previous, expected ->
            val at = lines.indexOf(expected)
            assertTrue(at > previous, "« $expected » after line $previous in $lines")
            at
        }
    }

    // A graph exports with the title and the colours its fence gives it: its title is text of the PDF,
    // and its bars are violet and teal in the image
    @Test
    fun theExportsDrawTheTitleAndTheColoursOfAGraph(): Unit = runBlocking {
        openNote("Graphique", "```graph-bar Dépenses du mois {height=180 colors=violet,teal}\nx: [\"a\", \"b\"]\ny: [2, 3]\ny: [1, 4]\n```")

        val image = imageOf(export(ActionBarAction.ExportCurrentNoteAsImage).bytes)
        fun pixelsNear(color: Int) = (0 until image.height).sumOf { y ->
            (0 until image.width).count { x ->
                val pixel = image.getRGB(x, y)
                listOf(16, 8, 0).all { shift -> abs((pixel shr shift and 0xFF) - (color shr shift and 0xFF)) < 24 }
            }
        }
        assertTrue(pixelsNear(0xa594f0) > 500, "violet bars")
        assertTrue(pixelsNear(0x39A0AD) > 500, "teal bars")
        // The colours graphs have when their fence names none are not drawn
        assertTrue(pixelsNear(0xff876f) < 50, "no orange bars")

        val pages = pagesOf(export(ActionBarAction.ExportCurrentNoteAsPdf).bytes) ?: return@runBlocking
        assertTrue(pages.single().lines().any { it.trim() == "Dépenses du mois" }, "the title in ${pages.single()}")
    }

    // A cell's colour (4.11) is drawn by both exports, as the pane draws it: a soft red under the text
    @Test
    fun theExportsDrawTheColoursOfTheCells(): Unit = runBlocking {
        openNote("Couleurs", "| Article | Prix |\n|---|---|\n| Pâtes {bg=red} | 1,20 {bg=red} |\n| Crème | 3,50 |")
        // A pixel of the soft red: far more red than green or blue, but not the full red of a text
        fun softReds(pixel: (Int, Int) -> Int, width: Int, height: Int) = (0 until height).sumOf { y ->
            (0 until width).count { x ->
                val p = pixel(x, y)
                val (r, g, b) = Triple(p shr 16 and 0xFF, p shr 8 and 0xFF, p and 0xFF)
                r > 220 && r - g in 20..60 && r - b in 20..60
            }
        }
        val image = imageOf(export(ActionBarAction.ExportCurrentNoteAsImage).bytes)
        assertTrue(softReds(image::getRGB, image.width, image.height) > 1_000, "the two red cells in the image")

        val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
        val raster = capture.raster
        val page = pageOneOf(checkNotNull(capture.pdf), raster.width, pageEndsOf(raster, PDF_BAND_HEIGHT).first()) ?: return@runBlocking
        assertTrue(softReds(page::getRGB, page.width, page.height) > 1_000, "the two red cells in the PDF")
    }

    // Each page draws its band of the note as the pane does: text in its fonts, italic slanted,
    // each glyph where the pane puts it. Every run is real text, none an outline over unseen text
    @Test
    fun aPdfPageLooksLikeThePane(): Unit = runBlocking {
        val paragraph = (1..6).joinToString(" ") { "Une *phrase* en **gras** et en italique, avec des mots assez longs $it." }
        val table = "| Article | Prix (€) |\n|---|---:|\n| *Pâtes* | 1,20 |\n| Crème brûlée | 3,50 |"
        openNote("Pane", "# Un titre\n\n$paragraph\n\n$table\n\n```kotlin\nval x = a -> b // 10:42\n```\n\n> Une citation")
        val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
        val pdf = checkNotNull(capture.pdf)
        val raster = capture.raster
        assertTrue(streamsOf(pdf).none { "3 Tr" in it }, "a run of text drawn as an outline")

        val page = pageOneOf(pdf, raster.width, pageEndsOf(raster, PDF_BAND_HEIGHT).first()) ?: return@runBlocking
        // The mean difference of each channel, out of 255: the two are drawn by two renderers,
        // whose edges differ a little; a glyph a pixel off, or upright, differs far more
        var sum = 0L
        for (y in 0 until page.height) for (x in 0 until page.width) {
            val a = raster.pixels[y * raster.width + x]
            val b = page.getRGB(x, y)
            sum += (0..16 step 8).sumOf { abs((a shr it and 0xFF) - (b shr it and 0xFF)) }
        }
        val mean = sum.toDouble() / (3L * page.width * page.height)
        assertTrue(mean < PANE_LIKENESS, "page 1 differs from the pane by $mean")
    }

    // The first page of a PDF as PDFKit draws it, its band of the note at one pixel per dp, or null
    // where there is no swift
    private fun pageOneOf(pdf: ByteArray, width: Int, height: Int): BufferedImage? {
        val swift = File("/usr/bin/swift")
        if (!swift.canExecute()) return null
        val folder = Files.createTempDirectory("note-pdf-page").toFile()
        try {
            val file = File(folder, "note.pdf").apply { writeBytes(pdf) }
            val png = File(folder, "page.png")
            val script = File(folder, "page.swift").apply {
                writeText(
                    """
                    import PDFKit
                    import AppKit
                    let a = CommandLine.arguments
                    let page = PDFDocument(url: URL(fileURLWithPath: a[1]))!.page(at: 0)!
                    let (w, h, scale) = (Int(a[3])!, Int(a[4])!, CGFloat(Double(a[5])!))
                    let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: w, pixelsHigh: h, bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
                    let cg = NSGraphicsContext(bitmapImageRep: rep)!.cgContext
                    cg.setFillColor(NSColor.white.cgColor)
                    cg.fill(CGRect(x: 0, y: 0, width: w, height: h))
                    cg.scaleBy(x: 1 / scale, y: 1 / scale)
                    cg.translateBy(x: -CGFloat(Double(a[6])!), y: -(CGFloat(Double(a[7])!) - CGFloat(h) * scale))
                    page.draw(with: .mediaBox, to: cg)
                    try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: a[2]))
                    """.trimIndent()
                )
            }
            val process = ProcessBuilder(
                swift.path, script.path, file.path, png.path, "$width", "$height", "$PDF_SCALE", "$PDF_SIDE_MARGIN",
                "${PDF_PAGE_HEIGHT - PDF_TOP_MARGIN}",
            ).redirectErrorStream(true).start()
            val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
            assertTrue(process.waitFor(120, TimeUnit.SECONDS), "PDFKit never drew the PDF")
            assertTrue(png.length() > 0, output)
            return imageOf(png.readBytes())
        } finally {
            folder.deleteRecursively()
        }
    }

    // The streams of a PDF, inflated
    private fun streamsOf(pdf: ByteArray): List<String> {
        val text = String(pdf, Charsets.ISO_8859_1)
        return Regex("/FlateDecode /Length (\\d+) >>\nstream\n").findAll(text).map { stream ->
            val inflater = Inflater()
            inflater.setInput(pdf, stream.range.last + 1, stream.groupValues[1].toInt())
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(1 shl 16)
            while (!inflater.finished()) out.write(buffer, 0, inflater.inflate(buffer))
            inflater.end()
            out.toString(Charsets.ISO_8859_1)
        }.toList()
    }

    // The text of each page of a PDF, as the PDFKit of the Mac reads it, or null where there is none
    private fun pagesOf(pdf: ByteArray): List<String>? {
        val swift = File("/usr/bin/swift")
        if (!swift.canExecute()) return null
        val folder = Files.createTempDirectory("note-pdf-text").toFile()
        try {
            val file = File(folder, "note.pdf").apply { writeBytes(pdf) }
            val script = File(folder, "text.swift").apply {
                writeText(
                    """
                    import PDFKit
                    let document = PDFDocument(url: URL(fileURLWithPath: CommandLine.arguments[1]))!
                    for index in 0..<document.pageCount { print("\u{0C}" + (document.page(at: index)?.string ?? "")) }
                    """.trimIndent()
                )
            }
            val process = ProcessBuilder(swift.path, script.path, file.path).start()
            val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
            process.errorStream.readBytes()
            assertTrue(process.waitFor(120, TimeUnit.SECONDS), "PDFKit never read the PDF")
            return output.split('\u000C').drop(1).map { it.trimEnd('\n') }
        } finally {
            folder.deleteRecursively()
        }
    }

    // Quick Look draws the first page of a PDF it can read: no picture, no PDF
    private fun openedByTheMac(pdf: ByteArray) {
        val qlmanage = File("/usr/bin/qlmanage")
        if (!qlmanage.canExecute()) return
        val folder = Files.createTempDirectory("note-pdf").toFile()
        try {
            val file = File(folder, "note.pdf").apply { writeBytes(pdf) }
            val process = ProcessBuilder(qlmanage.path, "-t", "-s", "400", "-o", folder.path, file.path)
                .redirectErrorStream(true).start()
            process.inputStream.readBytes()
            process.waitFor(60, TimeUnit.SECONDS)
            val thumbnail = File(folder, "note.pdf.png")
            assertTrue(thumbnail.length() > 0, "Quick Look drew no page of the PDF")
            assertTrue(imageOf(thumbnail.readBytes()).height > 0)
        } finally {
            folder.deleteRecursively()
        }
    }

    // A screen that never draws the note, as the app in the background, fails the export after a
    // while: it is not a cancellation, which would end it without a word
    @Test
    fun aScreenThatNeverDrawsTheNoteFailsTheExport() = runBlocking {
        val snapshotter = NoteSnapshotter(timeoutMillis = 300)
        TestScene { NoteSnapshotHost(snapshotter, itemsOf = { awaitCancellation() }) }.use {
            app.settle()
            val failure = assertFailsWith<IllegalStateException> {
                snapshotter.snapshot(app.noteRepository.noteEditorSession.editorStateFlow.value)
            }
            assertEquals("The screen never drew the note", failure.message)
        }
    }

    // The colours of the note reach the JPEG as they are: red stays red, blue stays blue
    @Test
    fun theJpegKeepsTheColoursOfTheNote() {
        val red = 0xFFE03020.toInt()
        val blue = 0xFF2050E0.toInt()
        val raster = NoteRaster(64, 64, IntArray(64 * 64) { if (it % 64 < 32) red else blue }, emptyList())

        val image = imageOf(jpegOfNote(raster))

        fun near(expected: Int, actual: Int) = (0..2).all { shift ->
            kotlin.math.abs((expected shr (8 * shift) and 0xFF) - (actual shr (8 * shift) and 0xFF)) < 24
        }
        assertTrue(near(red, image.getRGB(8, 32)), Integer.toHexString(image.getRGB(8, 32)))
        assertTrue(near(blue, image.getRGB(56, 32)), Integer.toHexString(image.getRGB(56, 32)))
    }

    @Test
    fun aNoteWithNothingInItExportsNothing() = runBlocking {
        openNote("Vide", "  \n\n ")

        listOf(ActionBarAction.ExportCurrentNoteAsImage, ActionBarAction.ExportCurrentNoteAsPdf).forEach { action ->
            app.noteeManager.snackbars.clear()
            app.ui { app.sharedComponentViewModel.onActionClick(action) }
            app.waitUntil("the snackbar says the note is empty") {
                app.noteeManager.snackbars.map { it.toTextString() } == listOf("Cette note est vide")
            }
        }
        assertTrue(app.fileSaver.files.isEmpty())
    }

    // The pages of a note of text, of a long code block, of a long quote and of a long table end
    // between two lines and between two rows
    @Test
    fun aPageEndsBetweenTwoLinesAndBetweenTwoTableRows() = runBlocking {
        val code = "```kotlin\n" + (1..60).joinToString("\n") { "val ligne$it = \"été $it\" // commentaire" } + "\n```"
        val quote = (1..40).joinToString("\n") { "> Citation $it, qui continue un peu" }
        val table = "| Nom | Valeur |\n|---|---|\n" + (1..80).joinToString("\n") { "| Ligne $it | ${it * 3} |" }
        openNote("Tableau", "$manyLines\n\n$code\n\n$quote\n\n$table")
        val raster = app.noteSnapshotter.snapshot(app.noteRepository.noteEditorSession.editorStateFlow.value)

        assertEquals(81, raster.tableRows.size, "the rows of the table, its header too")
        val ends = pageEndsOf(raster, 1_132)
        assertTrue(ends.size >= 10, "$ends")
        ends.dropLast(1).forEach { end ->
            assertTrue(raster.tableRows.none { end > it.first && end < it.last }, "the page that ends at $end cuts a table row")
            // Glyphs are dark at their core: none is cut through, on either side of the end
            assertTrue(!raster.isInked(end - 1) || !raster.isInked(end), "the page that ends at $end cuts a line")
        }
        assertTrue(ends.any { end -> raster.tableRows.any { end == it.last } }, "a page ends between two table rows: $ends")
        // Some page ends inside the code block or the quote, whose rows are never all background
        assertTrue(ends.dropLast(1).any { !raster.isBlankRow(it) && raster.tableRows.none { row -> it == row.last || it == row.first } },
            "a page ends inside a block: $ends")
    }

    // The note of a PDF, 700 dp wide and read at one pixel per dp, ends its pages as the picture does
    @Test
    fun aPdfPageEndsBetweenTwoLinesAndBetweenTwoTableRows() = runBlocking {
        val code = "```kotlin\n" + (1..60).joinToString("\n") { "val ligne$it = \"été $it\" // commentaire" } + "\n```"
        val table = "| Nom | Valeur |\n|---|---|\n" + (1..80).joinToString("\n") { "| Ligne $it | ${it * 3} |" }
        openNote("Tableau", "$manyLines\n\n$code\n\n$table")
        val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
        val raster = capture.raster

        assertEquals(NOTE_PDF_WIDTH, raster.width)
        assertEquals(81, raster.tableRows.size, "the rows of the table, its header too")
        val ends = pageEndsOf(raster, PDF_BAND_HEIGHT)
        assertTrue(ends.size >= 4, "$ends")
        ends.dropLast(1).forEach { end ->
            assertTrue(raster.tableRows.none { end > it.first && end < it.last }, "the page that ends at $end cuts a table row")
            assertTrue(!raster.isInked(end - 1) || !raster.isInked(end), "the page that ends at $end cuts a line")
        }
        assertTrue(ends.any { end -> raster.tableRows.any { end == it.last } }, "a page ends between two table rows: $ends")
        assertEquals(ends.size, Regex("/Type /Page ").findAll(String(capture.pdf!!, Charsets.ISO_8859_1)).count())
    }

    private fun NoteRaster.isBlankRow(y: Int) = (0 until width).all { pixels[y * width + it] == pixels[0] }

    // A row with the dark core of a glyph on it: the light borders and backgrounds of blocks are not
    private fun NoteRaster.isInked(y: Int) = (0 until width).any { x ->
        val pixel = pixels[y * width + x]
        maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF) < 120
    }

    // Where nothing allows a page break near enough, the page ends full; else at the lowest one
    @Test
    fun aPageEndsAtTheLowestBreakAFifthOfAPageAboveItsBottomAtMost() {
        // Each row unlike the one above, a light grey moving along it, but the quiet ones, the same as
        // the row above them. The rows of a stem are crossed by the same black pixel, as the straight
        // strokes of « l » or « d » cross the top of a line of text
        fun raster(
            height: Int, quietRows: Set<Int> = emptySet(), tableRows: List<IntRange> = emptyList(), stemRows: Set<Int> = emptySet()
        ): NoteRaster {
            val pixels = IntArray(10 * height) { -1 }
            for (y in 1 until height) {
                when (y) {
                    in quietRows -> pixels.copyInto(pixels, y * 10, (y - 1) * 10, y * 10)
                    in stemRows -> pixels[y * 10 + 3] = 0xFF313131.toInt()
                    else -> pixels[y * 10 + y % 7] = 0xFFB0B0B0.toInt()
                }
            }
            return NoteRaster(10, height, pixels, tableRows)
        }

        // Quiet rows at 50, 85 and 96: the page ends at the lowest
        assertEquals(listOf(96, 150), pageEndsOf(raster(150, quietRows = setOf(50, 85, 96)), 100))
        // A table whose rows end at 70 and 85, and its next row through the bottom of the page
        assertEquals(listOf(85, 160), pageEndsOf(raster(160, tableRows = listOf(60..70, 70..85, 85..120)), 100))
        // A quiet row inside a table row is not taken: the borders of a cell are quiet too
        assertEquals(listOf(85, 160), pageEndsOf(raster(160, quietRows = setOf(95), tableRows = listOf(70..85, 85..120)), 100))
        // Nothing within a fifth of a page: it ends full
        assertEquals(listOf(100, 200, 250), pageEndsOf(raster(250, quietRows = setOf(70), tableRows = listOf(150..170)), 100))
        // The rows of a stem are the same, but the page ends higher, between two lines
        assertEquals(listOf(85, 150), pageEndsOf(raster(150, quietRows = setOf(85), stemRows = (92..97).toSet()), 100))
        // A note that holds on one page
        assertEquals(listOf(100), pageEndsOf(raster(100), 100))
    }

    // The image and the PDF draw a picture as the pane does: at half the note's width, in its
    // middle, turned a quarter and cropped to the top half of the turned picture, blue then red. It
    // is waited for while it decodes, and the PDF still holds its text as text
    @Test
    fun theExportsDrawAPictureTurnedCroppedSizedAndAlignedAsThePane(): Unit = runBlocking {
        val folder = Files.createTempDirectory("export-pictures").toFile()
        try {
            app.fileStorageManager.folder = folder.path
            val quarters = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            for (y in 0 until 200) for (x in 0 until 400) {
                quarters.setRGB(x, y, if (y < 100) (if (x < 200) RED else GREEN) else (if (x < 200) BLUE else YELLOW))
            }
            ImageIO.write(quarters, "png", File(folder, "q.png"))
            app.fileStorageManager.files["${folder.path}/q.png"] = File(folder, "q.png").readBytes()
            openNote("Photo", "Une photo\n\n![p](q.png){w=50% align=center crop=0,0,100,50 rot=90}\n\nAprès")

            // The note's content is 800 pixels less its padding of 32 on each side: 736, the picture 368
            val image = imageOf(export(ActionBarAction.ExportCurrentNoteAsImage).bytes)
            val blue = checkNotNull(boxOf(image, BLUE)) { "no blue in the image" }
            val red = checkNotNull(boxOf(image, RED)) { "no red in the image" }
            assertNear(listOf(216, 400), listOf(blue[0], blue[2]), "blue across")
            assertNear(listOf(400, 584), listOf(red[0], red[2]), "red across")
            assertNear(listOf(blue[1], blue[1] + 368), listOf(red[1], red[3]), "a square, blue and red side by side")
            assertTrue(boxOf(image, GREEN) == null && boxOf(image, YELLOW) == null, "the crop")

            val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
            val pdf = checkNotNull(capture.pdf) { "the PDF fell back to pictures of its pages" }
            val text = String(pdf, Charsets.ISO_8859_1)
            assertTrue("/Subtype /Type3" in text && "/Subtype /Image" in text, "text as text, and the picture")
            val raster = capture.raster
            val page = pageOneOf(pdf, raster.width, pageEndsOf(raster, PDF_BAND_HEIGHT).first()) ?: return@runBlocking
            val inPane = BufferedImage(raster.width, page.height, BufferedImage.TYPE_INT_RGB).apply {
                for (y in 0 until page.height) for (x in 0 until raster.width) setRGB(x, y, raster.pixels[y * raster.width + x])
            }
            listOf(BLUE, RED).forEach { colour ->
                val pane = checkNotNull(boxOf(inPane, colour)) { "the pane's picture" }
                val drawn = checkNotNull(boxOf(page, colour)) { "the PDF page does not draw the picture" }
                assertNear(pane, drawn, "where the PDF draws the picture")
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    // A large photo takes longer to decode than the frames the export gives the note: the export
    // waits for it instead of drawing the place it holds
    @Test
    fun theExportWaitsForALargePictureToDecode(): Unit = runBlocking {
        val folder = Files.createTempDirectory("export-large").toFile()
        try {
            app.fileStorageManager.folder = folder.path
            val big = BufferedImage(4000, 2000, BufferedImage.TYPE_INT_RGB)
            for (y in 0 until 2000) for (x in 0 until 4000) big.setRGB(x, y, if (x < 2000) RED else GREEN)
            ImageIO.write(big, "png", File(folder, "big.png"))
            app.fileStorageManager.files["${folder.path}/big.png"] = File(folder, "big.png").readBytes()
            openNote("Grande", "Une grande photo\n\n![p](big.png){w=50%}")

            val image = imageOf(export(ActionBarAction.ExportCurrentNoteAsImage).bytes)
            val red = checkNotNull(boxOf(image, RED)) { "the picture is not drawn" }
            val green = checkNotNull(boxOf(image, GREEN)) { "the picture is not drawn" }
            // Half of the 736 pixels of the note's content: 184 of each colour, 184 high
            assertNear(listOf(32, 216, 400), listOf(red[0], red[2], green[2]), "across")
            assertNear(listOf(184), listOf(red[3] - red[1]), "high")
        } finally {
            folder.deleteRecursively()
        }
    }

    // left, top, right and bottom of the pixels of that colour, or null when there are none
    private fun boxOf(image: BufferedImage, colour: Int): List<Int>? {
        var box: IntArray? = null
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val pixel = image.getRGB(x, y)
            if ((0..16 step 8).all { abs((pixel shr it and 0xFF) - (colour shr it and 0xFF)) < 48 }) {
                box = box?.apply { this[0] = minOf(this[0], x); this[1] = minOf(this[1], y); this[2] = maxOf(this[2], x + 1); this[3] = maxOf(this[3], y + 1) }
                    ?: intArrayOf(x, y, x + 1, y + 1)
            }
        }
        return box?.toList()
    }

    private fun assertNear(expected: List<Int>, actual: List<Int>, what: String) =
        assertTrue(expected.zip(actual).all { (a, b) -> abs(a - b) <= 4 }, "$what: $actual, $expected expected")

    private companion object {
        const val RED = 0xFF0000
        const val GREEN = 0x00FF00
        const val BLUE = 0x0000FF
        const val YELLOW = 0xFFFF00
    }
}
