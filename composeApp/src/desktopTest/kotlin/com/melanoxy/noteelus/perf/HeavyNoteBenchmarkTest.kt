@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus.perf

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.repository.noteRepository.AUTOSAVE_DEBOUNCE_MILLIS
import com.melanoxy.noteelus.data.repository.noteRepository.FakeFolderDao
import com.melanoxy.noteelus.data.repository.noteRepository.FakeNoteDao
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.services.FakeSoundPlayer
import com.melanoxy.noteelus.data.services.FakeVideoPlayer
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.RecordingFileOpener
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.WhiteboardStorageService
import com.melanoxy.noteelus.data.services.appDataDirectoryOverride
import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.noteeAlignedTableOf
import com.melanoxy.noteelus.notee.noteeEditorTablesOf
import com.melanoxy.noteelus.notee.noteeFormulasReadingColumn
import com.melanoxy.noteelus.notee.noteeFormulasReadingTable
import com.melanoxy.noteelus.notee.noteeValuesOf
import com.melanoxy.noteelus.notee.noteeWindowOf
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.ui.components.codeDetector.utils.highlightNotee
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteSharer
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteeManager
import com.melanoxy.noteelus.ui.screens.editor.ScriptedFilePicker
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.AppearanceState
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.codeThemeOf
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Deterministic synthetic benchmarks for heavy rich-table notes (~35 KB, 133 data rows + footer,
 * 8 columns, 133 embedded images backed by real stored files, ~800 `{bg=...}` cell attrs,
 * inline `:color[...]`, `${sum(...)}`, `**bold**`, links, and 133 checkboxes).
 *
 * Prints structured `BENCHMARK_METRIC name=... median_ms=... p95_ms=... count=...` lines for
 * before/after comparison across optimization milestones.
 */
class HeavyNoteBenchmarkTest {

    @Test
    fun b1_parseAndFormulaEval() {
        val imageNames = SyntheticArranNote.defaultImageNames()
        val note = SyntheticArranNote.generate(imageNames)
        assertTrue(note.length in 32_000..39_000, "Expected ~35 KB synthetic note, got ${note.length} chars")

        val initialBlocks = parseNoteeBlocks(note)
        val table = initialBlocks.filterIsInstance<NoteeBlock.Table>().single()
        assertEquals(8, table.columns.size)
        assertEquals(134, table.rows.size) // 133 data rows + 1 footer row
        val tableStart = table.start

        // Warmup
        repeat(5) {
            val blocks = parseNoteeBlocks(note)
            noteeValuesOf(blocks)
            noteeFormulasReadingColumn(note, tableStart, "lu")
        }

        val iterations = 20
        val parseSamples = DoubleArray(iterations)
        val valuesSamples = DoubleArray(iterations)
        val readersSamples = DoubleArray(iterations)
        val totalSamples = DoubleArray(iterations)

        for (i in 0 until iterations) {
            val t0 = System.nanoTime()
            val blocks = parseNoteeBlocks(note)
            val t1 = System.nanoTime()
            val values = noteeValuesOf(blocks)
            val t2 = System.nanoTime()
            val colReaders = noteeFormulasReadingColumn(note, tableStart, "lu")
            val tableReaders = noteeFormulasReadingTable(note, tableStart)
            val t3 = System.nanoTime()

            assertTrue(values.definedTwice.isEmpty())
            assertTrue(colReaders >= 3, "Expected summary + footer formulas reading t.lu, got $colReaders")
            assertTrue(tableReaders >= 3)

            parseSamples[i] = (t1 - t0) / 1_000_000.0
            valuesSamples[i] = (t2 - t1) / 1_000_000.0
            readersSamples[i] = (t3 - t2) / 1_000_000.0
            totalSamples[i] = (t3 - t0) / 1_000_000.0
        }

        printMetric("B1_parse", parseSamples)
        printMetric("B1_values", valuesSamples)
        printMetric("B1_readers", readersSamples)
        printMetric("B1_total", totalSamples)
    }

    @Test
    fun b2_compositionViewModelItemsAndTableUiState() = runBlocking {
        RealStorageBenchHarness().use { harness ->
            val imageNames = harness.seedImages(SyntheticArranNote.ROW_COUNT)
            val note = SyntheticArranNote.generate(imageNames)
            val noteId = harness.createAndOpenNote("Arran Bench", note)

            // Wait for initial build
            harness.awaitBuiltText(note)
            val initialTable = harness.renderedItems.filterIsInstance<CompositionItem.Table>().single()
            assertEquals(133, initialTable.uiState.allViewerFiles.size)
            assertEquals(134, initialTable.uiState.rows.size)

            // Warmup (3 iterations toggling row 0 checkbox via editor session)
            var currentNote = note
            repeat(3) { step ->
                currentNote = toggleRowZeroInNote(currentNote, checked = (step % 2 == 0))
                harness.setEditorText(currentNote)
                harness.awaitBuiltText(currentNote)
            }

            // Measured (15 iterations)
            val iterations = 15
            val samples = DoubleArray(iterations)
            for (i in 0 until iterations) {
                currentNote = toggleRowZeroInNote(currentNote, checked = ((i + 1) % 2 == 0))
                val t0 = System.nanoTime()
                harness.setEditorText(currentNote)
                harness.awaitBuiltText(currentNote)
                val t1 = System.nanoTime()
                samples[i] = (t1 - t0) / 1_000_000.0

                val builtTable = harness.renderedItems.filterIsInstance<CompositionItem.Table>().single()
                assertEquals(133, builtTable.uiState.allViewerFiles.size)
                assertTrue(noteId > 0)
            }

            printMetric("B2_composition_items", samples)
        }
    }

    @Test
    fun b3_headlessComposeFirstFrameAndCheckboxToggle() = runBlocking {
        val composedCount = AtomicInteger()
        val tracer = object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                composedCount.incrementAndGet()
            }
            override fun traceEventEnd() {}
        }

        RealStorageBenchHarness().use { harness ->
            val imageNames = harness.seedImages(SyntheticArranNote.ROW_COUNT)
            val note = SyntheticArranNote.generate(imageNames)
            harness.createAndOpenNote("Arran UI Bench", note)
            harness.awaitBuiltText(note)

            val uriHandler = object : UriHandler {
                override fun openUri(uri: String) {}
            }

            Composer.setTracer(tracer)
            try {
                composedCount.set(0)
                val firstFrameStart = System.nanoTime()
                TestScene(width = 900, height = 700, isDrawnByTheTestOnlyAtFirst = true) {
                    CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                        NoteeTheme {
                            CompositionScreen(compositionUiState = harness.compositionViewModel.compositionUiState)
                        }
                    }
                }.use { scene ->
                    scene.renderFrame()
                    val firstFrameMs = (System.nanoTime() - firstFrameStart) / 1_000_000.0
                    val firstFrameComposables = composedCount.get()

                    // Drain initial settle frames
                    drainFrames(scene, composedCount)

                    // Warmup 2 checkbox toggles
                    repeat(2) { step ->
                        val nextChecked = (step % 2 == 0)
                        val table = harness.renderedItems.filterIsInstance<CompositionItem.Table>().single()
                        val expectedText = toggleRowZeroInNote(harness.editorText, nextChecked)
                        harness.ui { table.uiState.onCheckboxToggle!!.invoke(0, 7, nextChecked) }
                        harness.awaitBuiltText(expectedText)
                        drainFrames(scene, composedCount)
                    }

                    // Measured 10 checkbox toggles
                    val iterations = 10
                    val e2eSamples = DoubleArray(iterations)
                    val uiRenderSamples = DoubleArray(iterations)
                    val recomposeCounts = IntArray(iterations)

                    for (i in 0 until iterations) {
                        val nextChecked = (i % 2 == 0)
                        val table = harness.renderedItems.filterIsInstance<CompositionItem.Table>().single()
                        val expectedText = toggleRowZeroInNote(harness.editorText, nextChecked)

                        composedCount.set(0)
                        val e2eStart = System.nanoTime()
                        harness.ui { table.uiState.onCheckboxToggle!!.invoke(0, 7, nextChecked) }
                        harness.awaitBuiltText(expectedText)
                        val renderMs = drainFrames(scene, composedCount)
                        val e2eMs = (System.nanoTime() - e2eStart) / 1_000_000.0

                        e2eSamples[i] = e2eMs
                        uiRenderSamples[i] = renderMs
                        recomposeCounts[i] = composedCount.get()
                    }

                    printMetric("B3_first_frame", doubleArrayOf(firstFrameMs))
                    println("BENCHMARK_METRIC name=B3_first_frame_composables count=$firstFrameComposables")
                    printMetric("B3_checkbox_toggle_e2e", e2eSamples)
                    printMetric("B3_checkbox_toggle_ui_render", uiRenderSamples)
                    printCountMetric("B3_checkbox_toggle_composables", recomposeCounts)
                }
            } finally {
                Composer.setTracer(object : CompositionTracer {
                    override fun isTraceInProgress() = false
                    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
                    override fun traceEventEnd() {}
                })
            }
        }
    }

    @Test
    fun b4_editorKeystrokePath() = runBlocking {
        val imageNames = SyntheticArranNote.defaultImageNames()
        val note = SyntheticArranNote.generate(imageNames)
        val colors = lightNoteeColors()
        val theme = codeThemeOf(colors)

        // Locate row 67 inside the table
        val row67Marker = "volume 67 "
        val row67Offset = note.indexOf(row67Marker)
        assertTrue(row67Offset > 0)
        val editOffset = row67Offset + row67Marker.length

        val editedNotes = Array(2) { idx ->
            if (idx == 0) note.substring(0, editOffset) + "x" + note.substring(editOffset)
            else note
        }

        // 1. highlightNotee
        repeat(5) { idx -> highlightNotee(editedNotes[idx % 2], colors, theme) }
        val iterations = 20
        val highlightSamples = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val target = editedNotes[i % 2]
            val t0 = System.nanoTime()
            val annotated = highlightNotee(target, colors, theme)
            val t1 = System.nanoTime()
            assertEquals(target.length, annotated.length)
            highlightSamples[i] = (t1 - t0) / 1_000_000.0
        }
        printMetric("B4_highlight_notee", highlightSamples)

        // 2. NoteEditorSession.editFromEditorField Main-thread latency
        val noteDao = FakeNoteDao()
        val folderDao = FakeFolderDao(noteDao)
        val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val folderId = folderDao.upsert(FolderEntity(name = "Bench"))
            val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Arran", content = note))
            val session = NoteEditorSession(
                noteDao = noteDao,
                folderDao = folderDao,
                scope = sessionScope,
                debounceMillis = AUTOSAVE_DEBOUNCE_MILLIS,
                highlight = { text -> highlightNotee(text, colors, theme) },
            )
            session.openNote(noteId)
            val bufferId = session.editorStateFlow.value.bufferId

            // Warmup 5 edits on Swing EDT (Main)
            repeat(5) { step ->
                val base = session.editorStateFlow.value.textFieldValue.text
                val next = if (step % 2 == 0) base.substring(0, editOffset) + "x" + base.substring(editOffset) else note
                val caret = if (step % 2 == 0) editOffset + 1 else editOffset
                SwingUtilities.invokeAndWait {
                    session.editFromEditorField(bufferId, base, TextFieldValue(next, TextRange(caret)))
                }
            }

            val editSamples = DoubleArray(iterations)
            for (i in 0 until iterations) {
                val base = session.editorStateFlow.value.textFieldValue.text
                val next = if (base.length == note.length) note.substring(0, editOffset) + "x" + note.substring(editOffset) else note
                val caret = if (next.length > note.length) editOffset + 1 else editOffset
                var elapsedMs = 0.0
                SwingUtilities.invokeAndWait {
                    val t0 = System.nanoTime()
                    session.editFromEditorField(bufferId, base, TextFieldValue(next, TextRange(caret)))
                    elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
                }
                assertEquals(next, session.editorStateFlow.value.textFieldValue.text)
                assertEquals(next.length, session.editorStateFlow.value.textFieldValue.annotatedString.length)
                editSamples[i] = elapsedMs
            }
            printMetric("B4_edit_from_editor_field_main", editSamples)
        } finally {
            sessionScope.cancel()
        }

        // 3. noteeEditorTablesOf + noteeAlignedTableOf + noteeWindowOf on 1-char edit inside row 67
        repeat(5) { idx ->
            val t = editedNotes[idx % 2]
            val ranges = noteeEditorTablesOf(t)
            val tableSlice = t.substring(ranges.single().start, ranges.single().end)
            val aligned = noteeAlignedTableOf(tableSlice)!!
            noteeWindowOf(tableSlice, aligned, widthOf = null, scroll = 0, columns = 80)
        }

        val editorTablesSamples = DoubleArray(iterations)
        val alignedSamples = DoubleArray(iterations)
        val windowSamples = DoubleArray(iterations)
        val tableTotalSamples = DoubleArray(iterations)

        for (i in 0 until iterations) {
            val t = editedNotes[i % 2]
            val t0 = System.nanoTime()
            val ranges = noteeEditorTablesOf(t)
            val t1 = System.nanoTime()
            val tableSlice = t.substring(ranges.single().start, ranges.single().end)
            val aligned = noteeAlignedTableOf(tableSlice)!!
            val t2 = System.nanoTime()
            val windowed = noteeWindowOf(tableSlice, aligned, widthOf = null, scroll = 0, columns = 80)
            val t3 = System.nanoTime()

            assertTrue(windowed.width > 0)
            editorTablesSamples[i] = (t1 - t0) / 1_000_000.0
            alignedSamples[i] = (t2 - t1) / 1_000_000.0
            windowSamples[i] = (t3 - t2) / 1_000_000.0
            tableTotalSamples[i] = (t3 - t0) / 1_000_000.0
        }

        printMetric("B4_editor_tables", editorTablesSamples)
        printMetric("B4_aligned_table", alignedSamples)
        printMetric("B4_window_of", windowSamples)
        printMetric("B4_editor_table_total", tableTotalSamples)
    }

    private suspend fun drainFrames(scene: TestScene, composedCount: AtomicInteger): Double {
        var totalRenderNanos = 0L
        var quiet = 0
        var frames = 0
        while (quiet < 2 && frames < 40) {
            val before = composedCount.get()
            scene.clockMillis += 16
            val t0 = System.nanoTime()
            scene.renderFrame()
            totalRenderNanos += System.nanoTime() - t0
            delay(2)
            if (composedCount.get() == before) quiet++ else quiet = 0
            frames++
        }
        return totalRenderNanos / 1_000_000.0
    }

    private fun toggleRowZeroInNote(note: String, checked: Boolean): String {
        val row0Prefix = "| ![Cover 0]"
        val rowStart = note.indexOf(row0Prefix)
        require(rowStart >= 0) { "Row 0 missing" }
        val rowEnd = note.indexOf('\n', rowStart).let { if (it < 0) note.length else it }
        val rowText = note.substring(rowStart, rowEnd)
        val updatedRow = if (checked) rowText.replace("[ ]", "[x]") else rowText.replace("[x]", "[ ]")
        return note.substring(0, rowStart) + updatedRow + note.substring(rowEnd)
    }
}

internal object SyntheticArranNote {
    const val ROW_COUNT = 133

    fun defaultImageNames(count: Int = ROW_COUNT): List<String> =
        List(count) { i -> "00000000-0000-4000-8000-%012d.jpg".format(Locale.US, i) }

    fun generate(imageNames: List<String>): String = buildString(36_000) {
        appendLine("# Catalogue Synthétique — Ordre de Lecture")
        appendLine()
        appendLine(
            "Suivi : :green[**\${sum(t.lu)} / \${count(t.lu)}**] lus " +
                "(:blue[\${round(sum(t.lu) * 100 / count(t.lu))} %]) — :red[Priorité] sur [Index](https://example.com/index)."
        )
        appendLine()
        appendLine("Table: t")
        appendLine("| Couverture | Cycle | Titre | Tome | Année | Auteur | Lien | Lu |")
        appendLine("|---|---|---|---|---:|:---|:---|:---:|")
        val bgs = arrayOf("blue", "green", "red")
        for (i in imageNames.indices) {
            val bg1 = bgs[i % 3]
            val bg2 = bgs[(i + 1) % 3]
            val bg3 = bgs[(i + 2) % 3]
            append("| ![Cover ")
            append(i)
            append("](")
            append(imageNames[i])
            append(") | Cycle ")
            append((i % 6) + 1)
            append(" {bg=")
            append(bg1)
            append("} | **Chronique synthétique du volume ")
            append(i)
            append(" - Chapitre ")
            append((i % 9) + 1)
            append(" et annotations de lecture** {bg=")
            append(bg2)
            append("} | Tome ")
            append((i % 12) + 1)
            append(" {bg=")
            append(bg3)
            append("} | ")
            append(2000 + (i % 26))
            append(" {bg=")
            append(bg1)
            append("} | Auteur ")
            append((i % 15) + 1)
            append(" {bg=")
            append(bg2)
            append("} | [Fiche #")
            append(i)
            append("](https://example.com/item/")
            append(i)
            append(") | [ ] {bg=")
            append(bg3)
            append("} |\n")
        }
        append("| **Total** | | | | | | | =sum(t.lu) |")
    }
}

private class RealStorageBenchHarness : AutoCloseable {
    private val tempDir: File = Files.createTempDirectory("noteelus-real-storage-bench").toFile()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val screens = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        appDataDirectoryOverride = tempDir
    }

    val fileStorageManager = FileStorageManagerImpl()
    val database = inMemoryNoteeDatabase()
    val noteDao = database.noteDao()
    val folderDao = database.folderDao()
    val appearanceState = AppearanceState()
    val noteRepository: NoteRepository = NoteRepositoryImp(
        folderDao = folderDao,
        noteDao = noteDao,
        explorerOrderDao = database.explorerOrderDao(),
        trashDao = database.trashDao(),
        containerDao = database.containerDao(),
        applicationScope = applicationScope,
        autosaveDebounceMillis = AUTOSAVE_DEBOUNCE_MILLIS,
        appearanceState = appearanceState,
        spaceDao = database.spaceDao(),
    )
    val userPreferencesRepository: UserPreferencesRepository = UserPreferencesRepositoryImp(database.userPreferencesDao())
    val noteeManager = RecordingNoteeManager()
    val fileSaver = RecordingFileSaver()
    val filePicker = ScriptedFilePicker()
    val noteSharer = RecordingNoteSharer()
    val fileOpener = RecordingFileOpener()
    val soundPlayer = FakeSoundPlayer()
    val videoPlayer = FakeVideoPlayer()
    val documentFileRepository: DocumentFileRepository = DocumentFileRepositoryImp(database.documentFileDao())
    val noteFiles = NoteFiles(fileStorageManager, database, documentFileRepository, null) { noteRepository.noteEditorSession }
    val versionHistory = NoteVersionHistoryStore(fileStorageManager)
    val whiteboardStorageService = WhiteboardStorageService(fileStorageManager, noteFiles, null, versionHistory)

    private val viewModelStore = ViewModelStore()
    val compositionViewModel: CompositionViewModel

    init {
        runBlocking { noteRepository.ensureDefaultSpace("Personal") }
        startKoin {
            modules(module {
                single<NoteRepository> { noteRepository }
                single { appearanceState }
                single<NoteeManager> { noteeManager }
                single<DocumentFileRepository> { documentFileRepository }
                single<FileStorageManager> { fileStorageManager }
                single { versionHistory }
                single { whiteboardStorageService }
                single { noteFiles }
                single<FileSaver> { fileSaver }
                single<FilePicker> { filePicker }
                single<NoteSharer> { noteSharer }
                single<FileOpener> { fileOpener }
                single<SoundPlayer> { soundPlayer }
                single<VideoPlayer> { videoPlayer }
                single<UserPreferencesRepository> { userPreferencesRepository }
                viewModel { compositionViewModel }
            })
        }
        val viewModels = ViewModelProvider.create(viewModelStore, viewModelFactory {
            initializer { CompositionViewModel() }
        })
        compositionViewModel = viewModels[CompositionViewModel::class]

        ui {
            screens.launch { compositionViewModel.compositionUiState.compositionItemListStateFlow.collect {} }
        }
    }

    val editorText: String
        get() = noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text

    val renderedItems: List<CompositionItem>
        get() = compositionViewModel.compositionUiState.compositionItemListStateFlow.value

    fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)

    suspend fun seedImages(count: Int): List<String> {
        val img = BufferedImage(68, 96, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 96) for (x in 0 until 68) {
            img.setRGB(x, y, if ((x + y) % 2 == 0) 0x3B82F6 else 0xF59E0B)
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "jpg", out)
        val bytes = out.toByteArray()

        val names = SyntheticArranNote.defaultImageNames(count)
        for (name in names) {
            fileStorageManager.saveFileNamed(name, bytes)
        }
        return names
    }

    suspend fun createAndOpenNote(title: String, content: String): Long {
        val folderId = folderDao.upsert(FolderEntity(name = "BenchFolder"))
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = title, content = content))
        noteRepository.noteEditorSession.openNote(noteId)
        return noteId
    }

    fun setEditorText(newText: String) {
        val session = noteRepository.noteEditorSession
        val bufferId = session.editorStateFlow.value.bufferId
        session.edit(bufferId) { TextFieldValue(newText, TextRange(0)) }
    }

    suspend fun awaitBuiltText(expectedText: String) {
        withTimeout(15_000) {
            compositionViewModel.compositionUiState.builtTextStateFlow
                .filter { it?.text == expectedText }
                .first()
        }
    }

    override fun close() {
        screens.cancel()
        viewModelStore.clear()
        applicationScope.cancel()
        stopKoin()
        database.close()
        appDataDirectoryOverride = null
        tempDir.deleteRecursively()
    }
}

internal fun printMetric(name: String, samplesMs: DoubleArray) {
    val sorted = samplesMs.sortedArray()
    val median = sorted[sorted.size / 2]
    val p95Index = (ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.lastIndex)
    val p95 = sorted[p95Index]
    println(
        String.format(
            Locale.US,
            "BENCHMARK_METRIC name=%s median_ms=%.3f p95_ms=%.3f count=%d",
            name,
            median,
            p95,
            sorted.size,
        )
    )
}

internal fun printCountMetric(name: String, counts: IntArray) {
    val sorted = counts.sortedArray()
    val median = sorted[sorted.size / 2]
    val p95Index = (ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.lastIndex)
    val p95 = sorted[p95Index]
    println("BENCHMARK_METRIC name=$name median_count=$median p95_count=$p95 count=${sorted.size}")
}
