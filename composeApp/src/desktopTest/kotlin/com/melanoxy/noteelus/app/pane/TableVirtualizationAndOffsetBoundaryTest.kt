package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.melanoxy.noteelus.core.designsystem.theme.LocalDrawsPdf
import com.melanoxy.noteelus.feature.editor.composition.CompositionViewModel
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.ItemMenuState
import com.melanoxy.noteelus.feature.pane.LocalPageBreaks
import com.melanoxy.noteelus.feature.pane.LocalPaneMenuScope
import com.melanoxy.noteelus.feature.pane.LocalPaneViewport
import com.melanoxy.noteelus.feature.pane.PaneMenuScope
import com.melanoxy.noteelus.feature.pane.PaneViewport
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.noteRepository.AUTOSAVE_DEBOUNCE_MILLIS
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.testing.core.FakeSoundPlayer
import com.melanoxy.noteelus.testing.core.FakeVideoPlayer
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.testing.core.RecordingFileOpener
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.perf.SyntheticArranNote
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTable
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableColumnUiState
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteSharer
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteeManager
import com.melanoxy.noteelus.ui.screens.editor.ScriptedFilePicker
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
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
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TableVirtualizationAndOffsetBoundaryTest {

    private val dummyUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private fun simpleTableNote(rowCount: Int): String = buildString {
        appendLine("Table: small")
        appendLine("| Key | Label | Done |")
        appendLine("|---|---|---|")
        for (r in 0 until rowCount) {
            appendLine("| ROW_KEY_$r | Row description $r line A | [ ] |")
        }
    }

    private fun hasTextInSemantics(scene: TestScene, needle: String): Boolean =
        scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { needle in it.text } == true
        } != null

    @Test
    fun tableVirtualizationBoundaryAt12Vs13Rows() = runBlocking {
        // 12 body rows: below threshold (VIRTUALIZE_ROW_THRESHOLD = 12), all rows compose upfront
        TableBoundaryHarness().use { harness ->
            val note12 = simpleTableNote(12)
            harness.createAndOpenNote("12 Rows", note12)
            harness.awaitBuiltText(note12)

            TestScene(width = 800, height = 180, isDrawnByTheTestOnlyAtFirst = true) {
                CompositionLocalProvider(LocalUriHandler provides dummyUriHandler) {
                    NoteeTheme {
                        CompositionScreen(compositionUiState = harness.compositionViewModel.compositionUiState)
                    }
                }
            }.use { scene ->
                repeat(4) { scene.clockMillis += 16; scene.renderFrame() }
                assertTrue(hasTextInSemantics(scene, "ROW_KEY_0"))
                assertTrue(
                    hasTextInSemantics(scene, "ROW_KEY_11"),
                    "12-row table must compose all 12 rows without virtualization",
                )
            }
        }

        // 13 body rows: above threshold (> 12), bottom row outside short viewport + overscan is virtualized
        TableBoundaryHarness().use { harness ->
            val note13 = simpleTableNote(13)
            harness.createAndOpenNote("13 Rows", note13)
            harness.awaitBuiltText(note13)

            TestScene(width = 800, height = 160, isDrawnByTheTestOnlyAtFirst = true) {
                CompositionLocalProvider(LocalUriHandler provides dummyUriHandler) {
                    NoteeTheme {
                        CompositionScreen(compositionUiState = harness.compositionViewModel.compositionUiState)
                    }
                }
            }.use { scene ->
                repeat(4) { scene.clockMillis += 16; scene.renderFrame() }
                assertTrue(hasTextInSemantics(scene, "ROW_KEY_0"))
                assertNull(
                    scene.boundsOf { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { "ROW_KEY_12" in it.text } == true
                    },
                    "13-row table in 160px viewport should virtualize ROW_KEY_12 until scrolled",
                )
            }
        }
    }

    @Test
    fun localDrawsPdfBypassesVirtualizationAndComposesAll135Rows() {
        val rowCount = 134 // 133 data + 1 footer; + 1 header = 135 total rows
        val uiState = NoteeTableUiState(
            caption = null,
            name = "t",
            columns = listOf(
                NoteeTableColumnUiState(AnnotatedString("Col0"), NoteeTableAlignment.Left),
                NoteeTableColumnUiState(AnnotatedString("Col1"), NoteeTableAlignment.Right),
            ),
            rows = List(rowCount) { r ->
                listOf(AnnotatedString("PDF_ROW_$r"), AnnotatedString("$r"))
            },
        )

        val reportedRowYs = HashSet<Int>()
        TestScene(width = 800, height = 300, isDrawnByTheTestOnlyAtFirst = true) {
            val lazyState = rememberLazyListState()
            val viewport = PaneViewport(lazyState)
            NoteeTheme {
                CompositionLocalProvider(
                    LocalPaneViewport provides viewport,
                    LocalDrawsPdf provides true,
                    LocalPageBreaks provides { coords ->
                        val pos = coords.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
                        reportedRowYs += pos.y.toInt()
                    },
                ) {
                    LazyColumn(state = lazyState) {
                        item(key = "tbl") {
                            NoteeTable(uiState = uiState)
                        }
                    }
                }
            }
        }.use { scene ->
            repeat(3) { scene.clockMillis += 16; scene.renderFrame() }
            assertEquals(1 + rowCount, reportedRowYs.size, "PDF mode must compose and report all 135 rows")
            assertTrue(hasTextInSemantics(scene, "PDF_ROW_0"))
            assertTrue(hasTextInSemantics(scene, "PDF_ROW_133"))
        }
    }

    @Test
    fun editsAboveHeavyTableShiftOffsetsAndScrollingToRow133TogglesCheckbox() = runBlocking {
        TableBoundaryHarness().use { harness ->
            val imageNames = harness.seedImages(SyntheticArranNote.ROW_COUNT)
            val initialNote = SyntheticArranNote.generate(imageNames)
            harness.createAndOpenNote("Arran Offset & Scroll", initialNote)
            harness.awaitBuiltText(initialNote)

            // Edit above the 133-row table, shifting all block & cell offsets by > 300 chars
            val insertion = buildString {
                repeat(6) { idx ->
                    appendLine("New introductory paragraph #$idx added above the table to shift offsets.")
                }
                appendLine()
            }
            val tableCaptionPos = initialNote.indexOf("Table: t")
            assertTrue(tableCaptionPos > 0)
            val shiftedNote = initialNote.substring(0, tableCaptionPos) + insertion + initialNote.substring(tableCaptionPos)
            harness.setEditorText(shiftedNote)
            harness.awaitBuiltText(shiftedNote)

            // Verify toolbar offsets were rebound after memo hit/update
            val tableItem = harness.renderedItems.filterIsInstance<CompositionItem.Table>().single()
            val expectedTableStart = shiftedNote.indexOf("Table: t")
            assertEquals(expectedTableStart, tableItem.uiState.toolbar!!.startOffset())
            val expectedRow132Marker = "| ![Cover 132]"
            val expectedRow132Start = shiftedNote.indexOf(expectedRow132Marker)
            assertTrue(tableItem.uiState.toolbar!!.cellStartOffset(132, 7) > expectedRow132Start)

            TestScene(width = 900, height = 500, isDrawnByTheTestOnlyAtFirst = true) {
                CompositionLocalProvider(LocalUriHandler provides dummyUriHandler) {
                    NoteeTheme {
                        CompositionScreen(compositionUiState = harness.compositionViewModel.compositionUiState)
                    }
                }
            }.use { scene ->
                repeat(4) { scene.clockMillis += 16; scene.renderFrame() }

                // Initially at top: row 132 should be virtualized out of the viewport
                assertNull(
                    scene.boundsOf { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { "volume 132" in it.text } == true
                    },
                )

                // Scroll down to the bottom of the 133-row table until row 132 is actually inside the visible viewport
                var row132Bounds = null as androidx.compose.ui.geometry.Rect?
                for (step in 0 until 30) {
                    row132Bounds = scene.boundsOf { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { "volume 132" in it.text } == true
                    }
                    if (row132Bounds != null && row132Bounds.height > 4f && row132Bounds.top >= 0f && row132Bounds.bottom <= 490f) break
                    scene.scrollBy({ SemanticsActions.ScrollBy in it.config }, 900f)
                    scene.clockMillis += 16
                    scene.renderFrame()
                    delay(20)
                    scene.clockMillis += 5_000
                    scene.renderFrame()
                }
                val visibleRow132 = assertNotNull(row132Bounds, "Row 132 must become visible after scrolling")
                assertTrue(visibleRow132.height > 4f, "Row 132 must not be clipped out of viewport: $visibleRow132")

                // Locate the interactive checkbox on row 132 by vertical alignment with row 132 text
                val checkboxes = scene.allBoundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox
                }.filter { it.width > 4f && it.height > 4f }
                val row132Checkbox = checkboxes.minByOrNull { rect ->
                    kotlin.math.abs(rect.center.y - visibleRow132.center.y)
                }
                assertNotNull(row132Checkbox, "Row 132 checkbox must be mounted in the viewport")
                assertTrue(
                    row132Checkbox.width > 4f && row132Checkbox.height > 4f && kotlin.math.abs(row132Checkbox.center.y - visibleRow132.center.y) < 80f,
                    "Checkbox bounds=$row132Checkbox vs row 132=$visibleRow132 (checkboxes=$checkboxes)",
                )

                scene.clickAt(row132Checkbox.center.x, row132Checkbox.center.y)
                repeat(4) {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    delay(20)
                }

                // Wait for the built text to reflect row 132 toggled to [x]
                withTimeout(5_000) {
                    harness.compositionViewModel.compositionUiState.builtTextStateFlow
                        .filter { built ->
                            val text = built?.text ?: return@filter false
                            val r132Start = text.indexOf("| ![Cover 132]")
                            val r132End = text.indexOf('\n', r132Start)
                            r132Start >= 0 && r132End > r132Start && "[x]" in text.substring(r132Start, r132End)
                        }
                        .first()
                }

                val updatedText = harness.editorText
                val r0Start = updatedText.indexOf("| ![Cover 0]")
                val r0End = updatedText.indexOf('\n', r0Start)
                assertTrue("[ ]" in updatedText.substring(r0Start, r0End), "Row 0 must stay unchecked")

                val r132Start = updatedText.indexOf("| ![Cover 132]")
                val r132End = updatedText.indexOf('\n', r132Start)
                assertTrue("[x]" in updatedText.substring(r132Start, r132End), "Row 132 must be checked")

                // Summary & footer formulas both reflect 1 checked row
                val updatedTable = harness.renderedItems.filterIsInstance<CompositionItem.Table>().single()
                assertEquals("1", updatedTable.uiState.rows[133][7].text)
            }
        }
    }

    @Test
    fun virtualizedTableTextCellsStretchToFullHeightOfTallImageRow() {
        val rowCount = 14 // > VIRTUALIZE_ROW_THRESHOLD (12) so SubcomposeLayout virtualization is active
        val imgFile = Files.createTempFile("noteelus-tall-row-", ".png").toFile().also { f ->
            val img = BufferedImage(68, 96, BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.color = java.awt.Color(40, 80, 120)
            g.fillRect(0, 0, 68, 96)
            g.dispose()
            ImageIO.write(img, "png", f)
            f.deleteOnExit()
        }
        val attached = com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile(
            alt = "Cover",
            name = imgFile.name,
            path = imgFile.absolutePath,
            hasIgnoredAttributes = false,
        )
        val uiState = NoteeTableUiState(
            caption = null,
            name = "tall",
            columns = listOf(
                NoteeTableColumnUiState(AnnotatedString("Num"), NoteeTableAlignment.Left),
                NoteeTableColumnUiState(AnnotatedString("Cover"), NoteeTableAlignment.Left),
                NoteeTableColumnUiState(AnnotatedString("Title"), NoteeTableAlignment.Left),
                NoteeTableColumnUiState(AnnotatedString("Vol"), NoteeTableAlignment.Left),
            ),
            rows = List(rowCount) { r ->
                if (r == 0) listOf(AnnotatedString("79"), AnnotatedString(""), AnnotatedString("Mages"), AnnotatedString("T08"))
                else listOf(AnnotatedString("$r"), AnnotatedString("row-$r"), AnnotatedString("Title $r"), AnnotatedString("T0$r"))
            },
            backgrounds = List(rowCount) { r ->
                if (r == 0) listOf(null, com.melanoxy.noteelus.core.notee.NoteeColor.Blue, com.melanoxy.noteelus.core.notee.NoteeColor.Blue, com.melanoxy.noteelus.core.notee.NoteeColor.Blue)
                else List(4) { null }
            },
            cellImages = List(rowCount) { r ->
                if (r == 0) listOf(null, com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableCellImage(attached, viewerIndex = 0), null, null)
                else List(4) { null }
            },
        )

        TestScene(width = 900, height = 500, isDrawnByTheTestOnlyAtFirst = true) {
            val lazyState = rememberLazyListState()
            val viewport = PaneViewport(lazyState)
            NoteeTheme {
                CompositionLocalProvider(LocalPaneViewport provides viewport) {
                    LazyColumn(state = lazyState) {
                        item(key = "tbl") {
                            CompositionLocalProvider(
                                LocalPaneMenuScope provides PaneMenuScope(remember { ItemMenuState() }, depth = 0),
                            ) {
                                NoteeTable(uiState = uiState)
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            repeat(4) { scene.clockMillis += 16; scene.renderFrame() }

            val titleBounds = assertNotNull(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { "Mages" in it.text } == true
                },
                "Row 0 title cell must be visible",
            )
            // Row 0 is vertically centered around titleBounds (~69..86) because of the 96dp cover image
            // (+ 8dp vertical padding = 104dp tall row, spanning ~25..130). Sample both well above and
            // well below the short "Mages" text to prove the blue cell tint fills the full row height.
            val sampleX = titleBounds.center.x.toInt()
            val topColor = scene.colorAt(sampleX, (titleBounds.top - 24f).toInt())
            val bottomColor = scene.colorAt(sampleX, (titleBounds.bottom + 24f).toInt())
            val diff = kotlin.math.abs(topColor.red - bottomColor.red) +
                kotlin.math.abs(topColor.green - bottomColor.green) +
                kotlin.math.abs(topColor.blue - bottomColor.blue)
            assertTrue(
                topColor.blue > topColor.red + 0.3f && diff < 0.04f,
                "Tinted text cell must fill full tall row height: top=$topColor bottom=$bottomColor (title=$titleBounds)",
            )
        }
    }
}

private class TableBoundaryHarness : AutoCloseable {
    private val tempDir: File = Files.createTempDirectory("noteelus-table-boundary").toFile()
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

        SwingUtilities.invokeAndWait {
            screens.launch { compositionViewModel.compositionUiState.compositionItemListStateFlow.collect {} }
        }
    }

    val editorText: String
        get() = noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text

    val renderedItems: List<CompositionItem>
        get() = compositionViewModel.compositionUiState.compositionItemListStateFlow.value

    suspend fun seedImages(count: Int): List<String> {
        val img = BufferedImage(68, 96, BufferedImage.TYPE_INT_RGB)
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
        val folderId = folderDao.upsert(FolderEntity(name = "BoundaryFolder"))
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
