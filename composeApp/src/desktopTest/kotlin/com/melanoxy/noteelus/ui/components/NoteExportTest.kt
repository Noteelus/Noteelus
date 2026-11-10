package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.composition.NOTE_SNAPSHOT_WIDTH
import com.melanoxy.noteelus.ui.screens.composition.NoteRaster
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.composition.pageEndsOf
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Exporter en image and en PDF, from the click to the bytes the save dialog is given: the rendered
// pane of the whole note, drawn out of sight by the host the screen composes
class NoteExportTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scene = TestScene { NoteSnapshotHost(app.noteSnapshotter, app.compositionViewModel::lightItemsOf) }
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
    fun aLongNoteMakesAWellFormedPdfOfSeveralA4Pages() = runBlocking {
        openNote("Été/2026", manyLines)
        val jpeg = imageOf(export(ActionBarAction.ExportCurrentNoteAsImage).bytes)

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

        // Several pages, each with its picture across the width; together they are the whole note
        val count = Regex("/Count (\\d+)").find(text)!!.groupValues[1].toInt()
        assertTrue(count >= 3, "$count pages")
        assertEquals(count, Regex("/Type /Page ").findAll(text).count())
        val images = Regex("/Width (\\d+) /Height (\\d+) .*?/Length (\\d+) >>\nstream\n").findAll(text).toList()
        assertEquals(count, images.size)
        images.forEach { image ->
            val (width, height, length) = image.destructured
            assertEquals(NOTE_SNAPSHOT_WIDTH, width.toInt())
            assertTrue(height.toInt() <= 1_132, "a page holds 1132 rows at most, not $height")
            val start = image.range.last + 1
            assertEquals("\nendstream", text.substring(start + length.toInt(), start + length.toInt() + 10))
            val decoded = imageOf(pdf.copyOfRange(start, start + length.toInt()))
            assertEquals(width.toInt() to height.toInt(), decoded.width to decoded.height)
        }
        assertEquals(jpeg.height, images.sumOf { it.groupValues[2].toInt() })

        openedByTheMac(pdf)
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

    private fun NoteRaster.isBlankRow(y: Int) = (0 until width).all { pixels[y * width + it] == pixels[0] }

    // A row with the dark core of a glyph on it: the light borders and backgrounds of blocks are not
    private fun NoteRaster.isInked(y: Int) = (0 until width).any { x ->
        val pixel = pixels[y * width + x]
        maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF) < 120
    }

    // Where nothing allows a page break near enough, the page ends full; else at the lowest one
    @Test
    fun aPageEndsAtTheLowestBreakAFifthOfAPageAboveItsBottomAtMost() {
        // Each row unlike the one above, but the quiet ones, the same as the row above them
        fun raster(height: Int, quietRows: Set<Int> = emptySet(), tableRows: List<IntRange> = emptyList()): NoteRaster {
            val pixels = IntArray(10 * height) { -1 }
            for (y in 1 until height) {
                if (y in quietRows) pixels.copyInto(pixels, y * 10, (y - 1) * 10, y * 10)
                else pixels[y * 10 + y % 7] = 0xFF000000.toInt()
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
        // A note that holds on one page
        assertEquals(listOf(100), pageEndsOf(raster(100), 100))
    }
}
