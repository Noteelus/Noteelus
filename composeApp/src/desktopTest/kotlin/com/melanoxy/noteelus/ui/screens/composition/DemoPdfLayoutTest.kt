package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.demo.DemoContent
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The layout every platform's PDF shares, on three demo notes: where the pages of the note end, the
// band of the note each page draws and where it lands on the A4 page. Android places its pages by
// the same bands; its drawing is checked on the emulator. The PDFs are written to build/demo-pdfs
// to be compared with Android's
class DemoPdfLayoutTest {

    private val folder = Files.createTempDirectory("demo-pdf-files").toFile()
    private val app = EditorTestApp().apply { fileStorageManager.folder = folder.path }
    private val scene = TestScene { NoteSnapshotHost(app.noteSnapshotter, app.compositionViewModel::lightItemsOf) }
    private val out = File("build/demo-pdfs").apply { mkdirs() }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
        folder.deleteRecursively()
    }

    @Test
    fun threeDemoNotesArePlacedOnA4PagesThatCutNeitherALineNorATableRow() = runBlocking {
        app.apiFetcher.answers["api.open-meteo.com"] =
            """{"current":{"time":"2026-11-11T21:00","interval":900,"temperature_2m":16.4,"wind_speed_10m":12.6}}"""
        DemoContent.create(app.noteRepository, app.fileStorageManager)
        // The picture library reads the files from the disk
        app.fileStorageManager.files.forEach { (path, bytes) -> File(path).apply { parentFile.mkdirs() }.writeBytes(bytes) }
        val notes = app.noteRepository.getNotesTreeFlow().first().allNotes

        listOf(
            Triple("Syntaxe en un coup d'œil", "syntaxe", listOf("Titres", "Gras, italique, barré", "Une case cochée", "Tableau", "Graphiques", "Marqueur de version")),
            Triple("Budget du mois", "budget", listOf("Budget de novembre", "Loyer", "Transports", "Où va l'argent")),
            Triple("Lisbonne : le programme", "lisbonne", listOf("Lisbonne, du 12 au 15 mars 2027", "Le programme", "Alfama")),
        ).forEach { (title, name, words) ->
            val note = notes.single { it.title == title }
            app.noteRepository.noteEditorSession.openNote(note.id)
            app.waitUntil("$title is open") { app.openNoteId == note.id }
            val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
            val raster = capture.raster
            val pdf = checkNotNull(capture.pdf) { "$title: no PDF of text" }
            File(out, "$name-desktop.pdf").writeBytes(pdf)

            assertEquals(NOTE_PDF_WIDTH, raster.width)
            val ends = pageEndsOf(raster, PDF_BAND_HEIGHT)
            val bands = pdfPageBandsOf(ends)
            println("$title: ${bands.size} pages, ending at $ends of ${raster.height} dp")

            // The bands follow each other down the whole note, each as high as a page holds, a
            // fifth less at most where a page ends early to keep a line or a row whole
            assertEquals(0, bands.first().top)
            assertEquals(raster.height, bands.last().end)
            bands.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.top, "$title: the bands follow each other") }
            bands.forEach { band ->
                assertTrue(band.end - band.top <= PDF_BAND_HEIGHT, "$title: a band higher than a page")
                assertTrue(band === bands.last() || band.end - band.top >= PDF_BAND_HEIGHT * 4 / 5, "$title: a page ends too early")
                // At the top of the page within its margins, across its width
                assertEquals(PDF_TOP_MARGIN, band.yOnPage(band.top.toFloat()))
                // Its end lower down the page by its height in points
                assertEquals(PDF_TOP_MARGIN + (band.end - band.top) * PDF_SCALE, band.yOnPage(band.end.toFloat()), 0.01f)
                assertTrue(band.yOnPage(band.end.toFloat()) <= PDF_PAGE_HEIGHT - PDF_TOP_MARGIN + 0.01f, "$title: below the margin")
                assertEquals(PDF_SIDE_MARGIN, band.xOnPage(0f))
                assertEquals(PDF_PAGE_WIDTH - PDF_SIDE_MARGIN, band.xOnPage(NOTE_PDF_WIDTH.toFloat()), 0.01f)
            }
            ends.dropLast(1).forEach { end ->
                assertTrue(raster.tableRows.none { end > it.first && end < it.last }, "$title: the page ending at $end cuts a table row")
            }

            // One PDF page per band, of text a reader finds
            assertEquals(bands.size, Regex("/Type /Page ").findAll(String(pdf, Charsets.ISO_8859_1)).count(), title)
            val text = textOf(pdf) ?: return@forEach
            words.forEach { assertTrue(it in text, "$title: « $it » is not in the PDF's text") }
        }
    }

    // The text of a PDF as the PDFKit of the Mac reads it, or null where there is none
    private fun textOf(pdf: ByteArray): String? {
        val swift = File("/usr/bin/swift")
        if (!swift.canExecute()) return null
        val folder = Files.createTempDirectory("demo-pdf-text").toFile()
        try {
            val file = File(folder, "note.pdf").apply { writeBytes(pdf) }
            val script = File(folder, "text.swift").apply {
                writeText(
                    """
                    import PDFKit
                    let document = PDFDocument(url: URL(fileURLWithPath: CommandLine.arguments[1]))!
                    for index in 0..<document.pageCount { print(document.page(at: index)?.string ?? "") }
                    """.trimIndent()
                )
            }
            val process = ProcessBuilder(swift.path, script.path, file.path).start()
            val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
            process.errorStream.readBytes()
            assertTrue(process.waitFor(120, TimeUnit.SECONDS), "PDFKit never read the PDF")
            return output
        } finally {
            folder.deleteRecursively()
        }
    }
}
