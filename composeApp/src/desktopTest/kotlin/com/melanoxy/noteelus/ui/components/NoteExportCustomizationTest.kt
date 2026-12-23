@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.noteExport.NoteExportDialogCard
import com.melanoxy.noteelus.ui.screens.composition.ExportTheme
import com.melanoxy.noteelus.ui.screens.composition.JpgPaddingPreset
import com.melanoxy.noteelus.ui.screens.composition.JpgWidthPreset
import com.melanoxy.noteelus.ui.screens.composition.NOTE_PDF_WIDTH
import com.melanoxy.noteelus.ui.screens.composition.NoteExportFormat
import com.melanoxy.noteelus.ui.screens.composition.NoteExportOptions
import com.melanoxy.noteelus.ui.screens.composition.NoteExportPreferences
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.composition.PDF_BAND_HEIGHT
import com.melanoxy.noteelus.ui.screens.composition.PDF_PAGE_HEIGHT
import com.melanoxy.noteelus.ui.screens.composition.PDF_PAGE_WIDTH
import com.melanoxy.noteelus.ui.screens.composition.PDF_SCALE
import com.melanoxy.noteelus.ui.screens.composition.PDF_SIDE_MARGIN
import com.melanoxy.noteelus.ui.screens.composition.PDF_TOP_MARGIN
import com.melanoxy.noteelus.ui.screens.composition.PT_PER_MM
import com.melanoxy.noteelus.ui.screens.composition.PageRangeResult
import com.melanoxy.noteelus.ui.screens.composition.PdfMarginPreset
import com.melanoxy.noteelus.ui.screens.composition.PdfOrientation
import com.melanoxy.noteelus.ui.screens.composition.PdfPagination
import com.melanoxy.noteelus.ui.screens.composition.PdfPaperSize
import com.melanoxy.noteelus.ui.screens.composition.PdfSizeUnit
import com.melanoxy.noteelus.ui.screens.composition.bandsFor
import com.melanoxy.noteelus.ui.screens.composition.parsePageRange
import com.melanoxy.noteelus.ui.screens.composition.toPdfPageSpec
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteExportCustomizationTest {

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

    private suspend fun openExportPreview(action: ActionBarAction): NoteExportDialogState {
        app.fileSaver.files.clear()
        app.noteeManager.snackbars.clear()
        app.ui { app.sharedComponentViewModel.onActionClick(action) }
        app.waitUntil("the export preview is ready") {
            val s = app.sharedComponentViewModel.exportPreviewStateFlow.value
            s != null && !s.isRendering && s.raster != null
        }
        return app.sharedComponentViewModel.exportPreviewStateFlow.value!!
    }

    private suspend fun confirmAndSave(): RecordingFileSaver.SavedFile {
        app.ui { app.sharedComponentViewModel.confirmNoteExport() }
        app.waitUntil("a file is given to the save dialog") { app.fileSaver.files.isNotEmpty() }
        app.waitUntil("the export dialog closes") { app.sharedComponentViewModel.exportPreviewStateFlow.value == null }
        return app.fileSaver.files.single()
    }

    private suspend fun updateOptionsAndWait(transform: (NoteExportOptions) -> NoteExportOptions): NoteExportDialogState {
        app.ui { app.sharedComponentViewModel.updateNoteExportOptions(transform) }
        app.waitUntil("updated export preview is ready") {
            val s = app.sharedComponentViewModel.exportPreviewStateFlow.value
            s != null && !s.isRendering && s.raster != null
        }
        return app.sharedComponentViewModel.exportPreviewStateFlow.value!!
    }

    private fun pagesTextOf(pdf: ByteArray): List<String>? {
        val swift = File("/usr/bin/swift")
        if (!swift.canExecute()) return null
        val folder = java.nio.file.Files.createTempDirectory("export-custom-pdf").toFile()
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

    @Test
    fun parsePageRangeHandlesAllFormsAndRejectsInvalidInput() {
        assertEquals(PageRangeResult.Valid(listOf(1, 2, 3, 4, 5)), parsePageRange("", 5))
        assertEquals(PageRangeResult.Valid(listOf(1, 2, 3, 4, 5)), parsePageRange("   ", 5))
        assertEquals(PageRangeResult.Valid(listOf(1, 2, 3, 5)), parsePageRange("5, 1-3, 2", 5))
        assertEquals(PageRangeResult.Valid(listOf(1, 2, 4, 5)), parsePageRange("-2; 4-", 5))
        assertEquals(PageRangeResult.Valid(emptyList()), parsePageRange("1-2", 0))

        assertEquals(PageRangeResult.Invalid, parsePageRange("0", 5))
        assertEquals(PageRangeResult.Invalid, parsePageRange("6", 5))
        assertEquals(PageRangeResult.Invalid, parsePageRange("4-2", 5))
        assertEquals(PageRangeResult.Invalid, parsePageRange("1,,3", 5))
        assertEquals(PageRangeResult.Invalid, parsePageRange("1-2-3", 5))
        assertEquals(PageRangeResult.Invalid, parsePageRange("abc", 5))
        assertEquals(PageRangeResult.Invalid, parsePageRange("-", 5))
    }

    @Test
    fun defaultPdfSpecMatchesOriginalA4LayoutAndCustomSizesComputeAccurately() {
        val light = lightNoteeColors()
        val defaultSpec = NoteExportOptions(format = NoteExportFormat.Pdf).toPdfPageSpec(light, "Titre")
        assertEquals(PDF_PAGE_WIDTH, defaultSpec.pageWidthPt)
        assertEquals(PDF_PAGE_HEIGHT, defaultSpec.pageHeightPt)
        assertEquals(PDF_SIDE_MARGIN, defaultSpec.sideMarginPt)
        assertEquals(PDF_TOP_MARGIN, defaultSpec.topMarginPt)
        assertEquals(NOTE_PDF_WIDTH, defaultSpec.contentWidthDp)
        assertEquals(PDF_SCALE, defaultSpec.scalePtPerDp, 0.0001f)
        assertEquals(PDF_BAND_HEIGHT, defaultSpec.bandHeightDp)
        assertEquals(0xFFFFFFFF.toInt(), defaultSpec.backgroundColorArgb)
        assertFalse(defaultSpec.isDark)

        val landscapeLetter = NoteExportOptions(
            format = NoteExportFormat.Pdf,
            paperSize = PdfPaperSize.Letter,
            orientation = PdfOrientation.Landscape,
            margins = PdfMarginPreset.Wide,
            textScale = 1.25f,
            theme = ExportTheme.Dark,
        ).toPdfPageSpec(darkNoteeColors(DarkBackground.Graphite), "Titre")
        assertEquals(792f, landscapeLetter.pageWidthPt)
        assertEquals(612f, landscapeLetter.pageHeightPt)
        assertEquals(52f, landscapeLetter.sideMarginPt)
        assertTrue(landscapeLetter.contentWidthDp > 700, "wider printable landscape at 1.25x still fits cleanly: ${landscapeLetter.contentWidthDp}")
        assertTrue(landscapeLetter.isDark)
        assertTrue((landscapeLetter.backgroundColorArgb ushr 16 and 0xFF) < 0x40)
    }

    @Test
    fun pdfCustomizationSupportsLandscapeLetterSinglePageRangeAndHeaders(): Unit = runBlocking {
        val manyLines = (1..100).joinToString("\n\n") { "Ligne $it de la note, écrite pour tester les pages" }
        openNote("Mon Rapport", manyLines)

        val initial = openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)
        assertTrue(initial.totalPdfPages >= 3, "expected at least 3 A4 pages, got ${initial.totalPdfPages}")

        // Landscape Letter + header title + page numbers + custom page range "1, 3"
        val updated = updateOptionsAndWait {
            it.copy(
                paperSize = PdfPaperSize.Letter,
                orientation = PdfOrientation.Landscape,
                showHeaderTitle = true,
                showPageNumbers = true,
                pageRangeText = "1, 3",
            )
        }
        assertEquals(2, updated.resolvedPdfPages.size)
        val filteredPdf = confirmAndSave().bytes
        val filteredText = String(filteredPdf, Charsets.ISO_8859_1)
        assertEquals(2, Regex("/Count (\\d+)").find(filteredText)!!.groupValues[1].toInt())
        assertEquals(2, Regex("/MediaBox \\[0 0 792 612] ").findAll(filteredText).count())

        pagesTextOf(filteredPdf)?.let { pages ->
            assertEquals(2, pages.size)
            assertTrue("Mon Rapport" in pages[0], "header title missing on page 1: ${pages[0]}")
            assertTrue("1 / ${updated.totalPdfPages}" in pages[0], "page number missing on page 1: ${pages[0]}")
            assertTrue("3 / ${updated.totalPdfPages}" in pages[1], "page number missing on page 3: ${pages[1]}")
        }

        // Single-page PDF mode produces exactly 1 tall page
        openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)
        updateOptionsAndWait {
            it.copy(
                paperSize = PdfPaperSize.A4,
                orientation = PdfOrientation.Portrait,
                pagination = PdfPagination.SinglePage,
                pageRangeText = "",
                showHeaderTitle = false,
                showPageNumbers = false,
            )
        }
        val singlePdf = confirmAndSave().bytes
        val singleText = String(singlePdf, Charsets.ISO_8859_1)
        assertEquals(1, Regex("/Count (\\d+)").find(singleText)!!.groupValues[1].toInt())
    }

    @Test
    fun jpgCustomizationSupportsWidthsQualityAndDarkTheme(): Unit = runBlocking {
        openNote("Image Test", "# Titre\n\nDu texte pour tester la taille et le thème sombre.")

        val compact = openExportPreview(ActionBarAction.ExportCurrentNoteAsImage)
        assertEquals(800, compact.raster!!.width)

        val wideState = updateOptionsAndWait {
            it.copy(
                jpgWidth = JpgWidthPreset.Wide,
                jpgPadding = JpgPaddingPreset.None,
                theme = ExportTheme.Dark,
                jpgQuality = 100,
            )
        }
        assertEquals(1600, wideState.raster!!.width)
        val highQualityBytes = confirmAndSave().bytes
        val highQualityImg = ImageIO.read(ByteArrayInputStream(highQualityBytes))
        assertEquals(1600, highQualityImg.width)
        val cornerRgb = highQualityImg.getRGB(4, 4)
        assertTrue((cornerRgb shr 16 and 0xFF) < 60, "dark theme JPG corner should be dark, got ${Integer.toHexString(cornerRgb)}")

        openExportPreview(ActionBarAction.ExportCurrentNoteAsImage)
        updateOptionsAndWait { it.copy(jpgQuality = 60) }
        val lowQualityBytes = confirmAndSave().bytes
        assertTrue(lowQualityBytes.size < highQualityBytes.size, "quality 60 (${lowQualityBytes.size}) should be smaller than 100 (${highQualityBytes.size})")
    }

    @Test
    fun darkPdfPaintsDarkBackgroundAndExpandsCollapsedSectionsWhenRequested(): Unit = runBlocking {
        val text = "# Section Test\n\n:::details[Détails cachés]\nContenu secret déplié\n:::\n\nFin de note"
        openNote("Sections", text)

        // Default: collapsed section content is not visible
        openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)
        val collapsedPdf = confirmAndSave().bytes
        pagesTextOf(collapsedPdf)?.let { pages ->
            val joined = pages.joinToString("\n")
            assertFalse("Contenu secret déplié" in joined, "collapsed details should stay hidden by default: $joined")
        }

        // Dark theme + expandCollapsedSections = true
        openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)
        updateOptionsAndWait {
            it.copy(
                theme = ExportTheme.Dark,
                expandCollapsedSections = true,
            )
        }
        val expandedDarkPdf = confirmAndSave().bytes
        val raw = String(expandedDarkPdf, Charsets.ISO_8859_1)
        val streams = Regex("/FlateDecode /Length (\\d+) >>\nstream\n").findAll(raw).map { match ->
            val inflater = java.util.zip.Inflater()
            inflater.setInput(expandedDarkPdf, match.range.last + 1, match.groupValues[1].toInt())
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(1 shl 14)
            while (!inflater.finished()) out.write(buffer, 0, inflater.inflate(buffer))
            inflater.end()
            out.toString(Charsets.ISO_8859_1)
        }.toList()
        assertTrue(streams.any { "0 0 595 842 re f" in it }, "expected dark page background rect in inflated stream: $streams")
        pagesTextOf(expandedDarkPdf)?.let { pages ->
            val joined = pages.joinToString("\n")
            assertTrue("Contenu secret déplié" in joined, "expanded details should appear in export: $joined")
        }
    }

    @Test
    fun customPdfAndJpgDimensionsExportAccurately(): Unit = runBlocking {
        openNote("Perso", "# Format personnalisé\n\nContenu exporté en format personnalisé.")

        openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)
        updateOptionsAndWait {
            it.copy(
                paperSize = PdfPaperSize.Custom,
                customPdfWidthMm = 150f,
                customPdfHeightMm = 200f,
                customPdfUnit = PdfSizeUnit.Mm,
            )
        }
        val customPdfBytes = confirmAndSave().bytes
        val customPdfText = String(customPdfBytes, Charsets.ISO_8859_1)
        val mediaBox = Regex("/MediaBox \\[0 0 ([\\d.]+) ([\\d.]+)] ").find(customPdfText)
        assertNotNull(mediaBox, "expected MediaBox in $customPdfText")
        assertEquals(150f * PT_PER_MM, mediaBox.groupValues[1].toFloat(), 0.5f)
        assertEquals(200f * PT_PER_MM, mediaBox.groupValues[2].toFloat(), 0.5f)

        openExportPreview(ActionBarAction.ExportCurrentNoteAsImage)
        val customJpgState = updateOptionsAndWait {
            it.copy(
                jpgWidth = JpgWidthPreset.Custom,
                customJpgWidthPx = 1080,
            )
        }
        assertEquals(1080, customJpgState.raster!!.width)
        val customJpgBytes = confirmAndSave().bytes
        val customJpgImg = ImageIO.read(ByteArrayInputStream(customJpgBytes))
        assertEquals(1080, customJpgImg.width)
    }

    @Test
    fun preferencesPersistAcrossSessionsWhilePageRangeResets() {
        val store = InMemoryDeviceSettings()
        val prefs = NoteExportPreferences(store)
        val saved = NoteExportOptions(
            format = NoteExportFormat.Pdf,
            theme = ExportTheme.Dark,
            textScale = 1.15f,
            expandCollapsedSections = true,
            paperSize = PdfPaperSize.Custom,
            customPdfWidthMm = 150f,
            customPdfHeightMm = 210f,
            customPdfUnit = PdfSizeUnit.Inches,
            orientation = PdfOrientation.Landscape,
            margins = PdfMarginPreset.Narrow,
            pagination = PdfPagination.SinglePage,
            pageRangeText = "1-2",
            showHeaderTitle = true,
            showPageNumbers = true,
            jpgWidth = JpgWidthPreset.Custom,
            customJpgWidthPx = 1080,
            jpgPadding = JpgPaddingPreset.Wide,
            jpgQuality = 75,
        )
        prefs.save(saved)
        val reloaded = prefs.load(NoteExportFormat.Jpg)
        assertEquals(NoteExportFormat.Jpg, reloaded.format)
        assertEquals(ExportTheme.Dark, reloaded.theme)
        assertEquals(1.15f, reloaded.textScale, 0.001f)
        assertTrue(reloaded.expandCollapsedSections)
        assertEquals(PdfPaperSize.Custom, reloaded.paperSize)
        assertEquals(150f, reloaded.customPdfWidthMm, 0.01f)
        assertEquals(210f, reloaded.customPdfHeightMm, 0.01f)
        assertEquals(PdfSizeUnit.Inches, reloaded.customPdfUnit)
        assertEquals(PdfOrientation.Landscape, reloaded.orientation)
        assertEquals(PdfMarginPreset.Narrow, reloaded.margins)
        assertEquals(PdfPagination.SinglePage, reloaded.pagination)
        assertEquals("", reloaded.pageRangeText)
        assertTrue(reloaded.showHeaderTitle)
        assertTrue(reloaded.showPageNumbers)
        assertEquals(JpgWidthPreset.Custom, reloaded.jpgWidth)
        assertEquals(1080, reloaded.customJpgWidthPx)
        assertEquals(JpgPaddingPreset.Wide, reloaded.jpgPadding)
        assertEquals(75, reloaded.jpgQuality)
    }

    @Test
    fun renderLightAndDarkExportDialogPreviews(): Unit = runBlocking {
        val sampleText = (1..26).joinToString("\n\n") { "Paragraphe $it : aperçu de la mise en page lors de l’export Noteelus." }
        openNote("Carnet de voyage", "# Carnet de voyage\n\n$sampleText")
        openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)
        val pdfLight = updateOptionsAndWait {
            it.copy(
                format = NoteExportFormat.Pdf,
                theme = ExportTheme.Light,
                paperSize = PdfPaperSize.Custom,
                customPdfWidthMm = 160f,
                customPdfHeightMm = 220f,
                customPdfUnit = PdfSizeUnit.Mm,
                showHeaderTitle = true,
                showPageNumbers = true,
            )
        }
        val pdfDark = updateOptionsAndWait {
            it.copy(
                format = NoteExportFormat.Pdf,
                theme = ExportTheme.Dark,
                paperSize = PdfPaperSize.Custom,
                customPdfWidthMm = 160f,
                customPdfHeightMm = 220f,
                customPdfUnit = PdfSizeUnit.Mm,
                showHeaderTitle = true,
                showPageNumbers = true,
            )
        }
        val jpgLight = updateOptionsAndWait {
            it.copy(
                format = NoteExportFormat.Jpg,
                theme = ExportTheme.Light,
                jpgWidth = JpgWidthPreset.Custom,
                customJpgWidthPx = 1080,
            )
        }
        val jpgDark = updateOptionsAndWait {
            it.copy(
                format = NoteExportFormat.Jpg,
                theme = ExportTheme.Dark,
                jpgWidth = JpgWidthPreset.Custom,
                customJpgWidthPx = 1080,
            )
        }

        val outDir = File("build/export-dialog-previews").apply { mkdirs() }
        renderPreviewPng(File(outDir, "export-dialog-pdf-light.png"), ThemeMode.Light, pdfLight)
        renderPreviewPng(File(outDir, "export-dialog-pdf-dark.png"), ThemeMode.Dark, pdfDark)
        renderPreviewPng(File(outDir, "export-dialog-jpg-light.png"), ThemeMode.Light, jpgLight)
        renderPreviewPng(File(outDir, "export-dialog-jpg-dark.png"), ThemeMode.Dark, jpgDark)
        assertNotNull(pdfLight.raster)
        assertTrue(File(outDir, "export-dialog-pdf-light.png").length() > 10_000)
        assertTrue(File(outDir, "export-dialog-pdf-dark.png").length() > 10_000)
        assertTrue(File(outDir, "export-dialog-jpg-light.png").length() > 10_000)
        assertTrue(File(outDir, "export-dialog-jpg-dark.png").length() > 10_000)
    }

    private fun renderPreviewPng(file: File, themeMode: ThemeMode, state: NoteExportDialogState) {
        val composeScene = ImageComposeScene(
            width = 2080,
            height = 1600,
            density = Density(2f),
        ) {
            NoteeTheme(
                themeMode = themeMode,
                darkBackground = DarkBackground.Graphite,
                accent = AccentColor.Coral,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Notee.colors.windowBg)
                        .background(Color.Black.copy(alpha = if (themeMode == ThemeMode.Dark) 0.45f else 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    NoteExportDialogCard(
                        state = state,
                        isWide = true,
                        dialogWidth = 960.dp,
                        dialogHeight = 740.dp,
                        onUpdateOptions = {},
                        onResetOptions = {},
                        onRetryPreview = {},
                        onConfirm = {},
                        onDismiss = {},
                    )
                }
            }
        }
        try {
            val image = composeScene.render(0L)
            val data = image.encodeToData(EncodedImageFormat.PNG)!!
            file.writeBytes(data.bytes)
        } finally {
            composeScene.close()
        }
    }

    // Télécharger stops the preview that is being drawn: one that fails must not leave the dialog
    // on a preview nothing draws any more
    @Test
    fun aFailedExportDuringTheRenderingDoesNotLeaveThePreviewRendering() = runBlocking {
        openNote("Note", "Bonjour")
        openExportPreview(ActionBarAction.ExportCurrentNoteAsPdf)

        app.ui {
            app.noteSnapshotter.hosts.value = 0 // no screen draws the note: the export fails
            app.sharedComponentViewModel.updateNoteExportOptions { it.copy(textScale = it.textScale + 0.1f) }
            app.sharedComponentViewModel.confirmNoteExport()
        }
        app.waitUntil("the export fails") { app.noteeManager.snackbars.isNotEmpty() }

        app.waitUntil("the preview is no longer rendering") {
            app.sharedComponentViewModel.exportPreviewStateFlow.value?.let { !it.isRendering && !it.isExporting } == true
        }
        app.ui { app.noteSnapshotter.hosts.value = 1 }
    }
}
