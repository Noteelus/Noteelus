package com.melanoxy.noteelus.perf

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room3.Room
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.repository.noteRepository.AUTOSAVE_DEBOUNCE_MILLIS
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.buildDeepSearchCorpus
import com.melanoxy.noteelus.data.services.AutoBackup
import com.melanoxy.noteelus.data.services.DesktopMediaEditorEngine
import com.melanoxy.noteelus.data.services.FakePdfDocumentRenderer
import com.melanoxy.noteelus.data.services.FakeSoundPlayer
import com.melanoxy.noteelus.data.services.FakeVideoPlayer
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.PdfDocumentRenderer
import com.melanoxy.noteelus.data.services.RecordingFileOpener
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.WhiteboardStorageService
import com.melanoxy.noteelus.di.buildNoteeDatabase
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotter
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.screens.editor.InMemoryBackupFolder
import com.melanoxy.noteelus.ui.screens.editor.RecordingEmailComposer
import com.melanoxy.noteelus.ui.screens.editor.RecordingFileSaver
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteSharer
import com.melanoxy.noteelus.ui.screens.editor.RecordingNoteeManager
import com.melanoxy.noteelus.ui.screens.editor.ScriptedFilePicker
import com.melanoxy.noteelus.ui.theme.AppearanceState
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Deterministic synthetic app-scale benchmarks:
 * 250 notes across 2 Spaces / 8 Containers / 24 Folders totaling ~1.5 MB (including 6 heavy
 * ~35 KB Arran-profile notes), backed by a real file-backed SQLite Room `NoteeDatabase`.
 */
class AppScaleBenchmarkTest {

    @Test
    fun b5_autosaveTreeChurn() = runBlocking {
        ScaleBenchHarness().use { harness ->
            val seeded = harness.seedScaleLibrary()
            assertEquals(250, seeded.totalNotes)
            assertTrue(seeded.totalBytes in 1_400_000..1_700_000, "Expected ~1.5 MB, got ${seeded.totalBytes}")

            val heavyNoteId = seeded.heavyNoteIds.first()
            harness.noteRepository.noteEditorSession.openNote(heavyNoteId)
            withTimeout(10_000) {
                while (harness.noteRepository.noteEditorSession.editorStateFlow.value.noteId != heavyNoteId) delay(10)
            }

            // Collect Explorer tree & tab sibling flows as the real UI screens do
            val treeEmissions = AtomicInteger()
            val tabEmissions = AtomicInteger()
            val emittedContentBytes = AtomicLong()

            val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            try {
                val treeJob = collectorScope.launch {
                    harness.sharedComponentViewModel.actionBarUiState.spacesTreeStateFlow
                        .drop(1) // skip initial empty/seed
                        .collect { tree ->
                            if (tree.spaces.isNotEmpty()) {
                                treeEmissions.incrementAndGet()
                                val bytes = tree.spaces.sumOf { branch ->
                                    branch.tree.allNotes().sumOf { it.content.length.toLong() }
                                }
                                emittedContentBytes.addAndGet(bytes)
                            }
                        }
                }
                val tabJob = collectorScope.launch {
                    harness.editorViewModel.editorUiState.noteeTabUiState.tabListStateFlow
                        .drop(1)
                        .collect { tabs ->
                            if (tabs.isNotEmpty()) tabEmissions.incrementAndGet()
                        }
                }

                // Wait for initial flows to settle
                withTimeout(10_000) {
                    while (harness.sharedComponentViewModel.actionBarUiState.spacesTreeStateFlow.value.spaces.isEmpty() ||
                        harness.editorViewModel.editorUiState.noteeTabUiState.tabListStateFlow.value.isEmpty()
                    ) {
                        delay(10)
                    }
                }
                delay(200)

                // Measure direct getSpacesTreeFlow().first() latency on the 250-note DB
                repeat(2) { harness.noteRepository.getSpacesTreeFlow().first() }
                val treeQuerySamples = DoubleArray(10)
                for (i in 0 until 10) {
                    val t0 = System.nanoTime()
                    val tree = harness.noteRepository.getSpacesTreeFlow().first()
                    val t1 = System.nanoTime()
                    assertEquals(250, tree.spaces.sumOf { it.tree.allNotes().size })
                    treeQuerySamples[i] = (t1 - t0) / 1_000_000.0
                }

                // Reset counters after initial settle, then perform 10 simulated autosaves
                treeEmissions.set(0)
                tabEmissions.set(0)
                emittedContentBytes.set(0L)

                val baseContent = seeded.heavyNoteContent
                val writeSamples = DoubleArray(10)
                for (i in 0 until 10) {
                    val updated = baseContent + "\nAutosave marker $i"
                    val t0 = System.nanoTime()
                    harness.database.noteDao().updateContentNote(
                        noteId = heavyNoteId,
                        content = updated,
                        updatedInstant = 1_700_000_000_000L + i,
                    )
                    val t1 = System.nanoTime()
                    writeSamples[i] = (t1 - t0) / 1_000_000.0
                    delay(120) // allow Room invalidation & flow propagation to complete
                }
                delay(150)

                printMetric("B5_get_spaces_tree_first", treeQuerySamples)
                printMetric("B5_autosave_db_write", writeSamples)
                println("BENCHMARK_METRIC name=B5_autosave_tree_emissions count=${treeEmissions.get()}")
                println("BENCHMARK_METRIC name=B5_autosave_tab_emissions count=${tabEmissions.get()}")
                println("BENCHMARK_METRIC name=B5_autosave_emitted_content_bytes count=${emittedContentBytes.get()}")

                treeJob.cancel()
                tabJob.cancel()
            } finally {
                collectorScope.cancel()
            }
        }
    }

    @Test
    fun b6_idleSearchDeepSearchCorpusOverhead() = runBlocking {
        ScaleBenchHarness().use { harness ->
            val seeded = harness.seedScaleLibrary()
            val spacesTree = harness.noteRepository.getSpacesTreeFlow().first()
            assertEquals(250, spacesTree.spaces.sumOf { it.tree.allNotes().size })

            // 1. Standalone buildDeepSearchCorpus latency
            repeat(3) { buildDeepSearchCorpus(spacesTree) }
            val buildSamples = DoubleArray(10)
            var lastCorpus = DeepSearchCorpus()
            for (i in 0 until 10) {
                val t0 = System.nanoTime()
                lastCorpus = buildDeepSearchCorpus(spacesTree)
                val t1 = System.nanoTime()
                buildSamples[i] = (t1 - t0) / 1_000_000.0
            }
            assertEquals(250, lastCorpus.documents.size)

            // 2. Idle-search DeepSearchCorpus rebuild churn during typing + autosave
            val heavyNoteId = seeded.heavyNoteIds.first()
            val session = harness.noteRepository.noteEditorSession
            session.openNote(heavyNoteId)
            withTimeout(10_000) {
                while (session.editorStateFlow.value.noteId != heavyNoteId) delay(10)
            }

            val rebuildCount = AtomicInteger()
            val lastDocCount = AtomicInteger()
            var lastCorpusIdentity: DeepSearchCorpus? = null
            val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            try {
                val corpusJob = collectorScope.launch {
                    harness.sharedComponentViewModel.actionBarUiState.deepSearchCorpusStateFlow.collect { corpus ->
                        if (corpus.documents.isNotEmpty() && corpus !== lastCorpusIdentity) {
                            lastCorpusIdentity = corpus
                            rebuildCount.incrementAndGet()
                            lastDocCount.set(corpus.documents.size)
                        }
                    }
                }
                // Also keep spacesTreeStateFlow active just like Explorer / TopBar
                val treeJob = collectorScope.launch {
                    harness.sharedComponentViewModel.actionBarUiState.spacesTreeStateFlow.collect {}
                }

                delay(350) // allow initial emission to settle
                rebuildCount.set(0)

                val bufferId = session.editorStateFlow.value.bufferId
                // Simulate 8 keystrokes (200ms apart so 150ms search debounce fires on each)
                for (k in 0 until 8) {
                    val cur = session.editorStateFlow.value.textFieldValue.text
                    val next = "$cur$k"
                    SwingUtilities.invokeAndWait {
                        session.editFromEditorField(bufferId, cur, TextFieldValue(next, TextRange(next.length)))
                    }
                    delay(200)
                }
                // Simulate 2 DB autosaves
                for (a in 0 until 2) {
                    harness.database.noteDao().updateContentNote(
                        noteId = heavyNoteId,
                        content = seeded.heavyNoteContent + "\nAutosave $a",
                        updatedInstant = 1_700_000_100_000L + a,
                    )
                    delay(200)
                }
                delay(200)

                // 3. Active search query latency
                repeat(3) { DeepSearchEngine.search(lastCorpus, "Chronique", DeepSearchScope.ALL_SPACES) }
                val searchSamples = DoubleArray(10)
                for (i in 0 until 10) {
                    val t0 = System.nanoTime()
                    val res = DeepSearchEngine.search(lastCorpus, "Chronique", DeepSearchScope.ALL_SPACES)
                    val t1 = System.nanoTime()
                    assertTrue(res.totalOccurrences > 0)
                    searchSamples[i] = (t1 - t0) / 1_000_000.0
                }

                printMetric("B6_build_corpus", buildSamples)
                println("BENCHMARK_METRIC name=B6_idle_corpus_rebuilds count=${rebuildCount.get()}")
                println("BENCHMARK_METRIC name=B6_idle_corpus_docs count=${lastDocCount.get()}")
                printMetric("B6_search_query", searchSamples)

                corpusJob.cancel()
                treeJob.cancel()
            } finally {
                collectorScope.cancel()
            }
        }
    }
}

private data class SeededLibrary(
    val totalNotes: Int,
    val totalBytes: Int,
    val heavyNoteIds: List<Long>,
    val heavyNoteContent: String,
)

private class ScaleBenchHarness : AutoCloseable {
    private val tempDir: File = Files.createTempDirectory("noteelus-scale-bench").toFile()
    private val dbPath: String = File(tempDir, NOTEE_DATABASE_NAME).path
    val database: NoteeDatabase = Room.databaseBuilder<NoteeDatabase>(name = dbPath).buildNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val screens = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val fileStorageManager = InMemoryFileStorageManager()
    val appearanceState = AppearanceState()
    val noteRepository: NoteRepository = NoteRepositoryImp(
        folderDao = database.folderDao(),
        noteDao = database.noteDao(),
        explorerOrderDao = database.explorerOrderDao(),
        trashDao = database.trashDao(),
        containerDao = database.containerDao(),
        applicationScope = applicationScope,
        autosaveDebounceMillis = AUTOSAVE_DEBOUNCE_MILLIS,
        appearanceState = appearanceState,
        fileStorageManager = fileStorageManager,
        spaceDao = database.spaceDao(),
    )
    val userPreferencesRepository: UserPreferencesRepository = UserPreferencesRepositoryImp(database.userPreferencesDao())
    val noteeManager = RecordingNoteeManager()
    val fileSaver = RecordingFileSaver()
    val filePicker = ScriptedFilePicker()
    val noteSharer = RecordingNoteSharer()
    val emailComposer = RecordingEmailComposer()
    val fileOpener = RecordingFileOpener()
    val soundPlayer = FakeSoundPlayer()
    val videoPlayer = FakeVideoPlayer()
    val pdfRenderer = FakePdfDocumentRenderer()
    val mediaEditorEngine: MediaEditorEngine = DesktopMediaEditorEngine()
    val noteSnapshotter = NoteSnapshotter()
    val documentFileRepository: DocumentFileRepository = DocumentFileRepositoryImp(database.documentFileDao())
    val noteFiles = NoteFiles(fileStorageManager, database, documentFileRepository, null) { noteRepository.noteEditorSession }
    val versionHistory = NoteVersionHistoryStore(fileStorageManager)
    val whiteboardStorageService = WhiteboardStorageService(fileStorageManager, noteFiles, null, versionHistory)
    val backupFolder = InMemoryBackupFolder()
    val autoBackup = AutoBackup(userPreferencesRepository, noteRepository, backupFolder) { "Untitled" }

    private val viewModelStore = ViewModelStore()
    val editorViewModel: EditorViewModel
    val sharedComponentViewModel: SharedComponentViewModel

    init {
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
                single<com.melanoxy.noteelus.data.services.EmailComposer> { emailComposer }
                single<FileOpener> { fileOpener }
                single<SoundPlayer> { soundPlayer }
                single<VideoPlayer> { videoPlayer }
                single<PdfDocumentRenderer> { pdfRenderer }
                single<MediaEditorEngine> { mediaEditorEngine }
                single { noteSnapshotter }
                single<UserPreferencesRepository> { userPreferencesRepository }
                single { autoBackup }
                viewModel { editorViewModel }
                viewModel { sharedComponentViewModel }
            })
        }
        val viewModels = ViewModelProvider.create(viewModelStore, viewModelFactory {
            initializer { EditorViewModel() }
            initializer { SharedComponentViewModel() }
        })
        editorViewModel = viewModels[EditorViewModel::class]
        sharedComponentViewModel = viewModels[SharedComponentViewModel::class]
    }

    suspend fun seedScaleLibrary(): SeededLibrary {
        val personal = noteRepository.ensureDefaultSpace("Personal")
        val workId = noteRepository.createSpace("Work", AccentColor.Blue)

        val heavyContent = SyntheticArranNote.generate(SyntheticArranNote.defaultImageNames())
        val mediumBody = buildMediumNoteBody()

        val folderIds = mutableListOf<Long>()
        val spaceIds = listOf(personal.id, workId)
        val colors = ContainerColor.entries

        for ((sIdx, spaceId) in spaceIds.withIndex()) {
            noteRepository.selectSpace(spaceId, reopenLastNote = false)
            for (c in 0 until 4) {
                val containerId = noteRepository.createContainer(
                    name = "Container_${sIdx}_$c",
                    color = colors[(sIdx * 4 + c) % colors.size],
                )
                for (f in 0 until 3) {
                    val folderId = noteRepository.createFolder(
                        FolderEntity(name = "Folder_${sIdx}_${c}_$f", containerId = containerId)
                    )
                    folderIds += folderId
                }
            }
        }
        assertEquals(24, folderIds.size)

        noteRepository.selectSpace(personal.id, reopenLastNote = false)

        val heavyIds = mutableListOf<Long>()
        var totalBytes = 0
        for (i in 0 until 250) {
            val folderId = folderIds[i % folderIds.size]
            val isHeavy = i < 6
            val content = if (isHeavy) heavyContent else "$mediumBody\nIndex: $i"
            val id = noteRepository.createNote(
                place = NotePlace.Folder(folderId),
                title = if (isHeavy) "Heavy Catalogue $i" else "Note $i",
                content = content,
                uuid = "00000000-0000-4000-9000-%012d".format(i),
                isFavorite = (i % 15 == 0),
            )
            totalBytes += content.length
            if (isHeavy) heavyIds += id
        }

        return SeededLibrary(
            totalNotes = 250,
            totalBytes = totalBytes,
            heavyNoteIds = heavyIds,
            heavyNoteContent = heavyContent,
        )
    }

    private fun buildMediumNoteBody(): String = buildString(5_400) {
        appendLine("# Synthetic Project Note")
        appendLine()
        appendLine("Overview paragraph with **bold**, *italic*, and :blue[accented status] plus [reference](https://example.com/ref).")
        appendLine()
        repeat(45) { idx ->
            appendLine("- [ ] Task $idx: verify module boundary, attachment checksum, and timeline entry #$idx for sprint review.")
        }
        appendLine()
        appendLine("Table: summary")
        appendLine("| Item | Qty | Cost |")
        appendLine("|---|---:|---:|")
        repeat(12) { r ->
            appendLine("| Deliverable $r | ${r + 1} | ${(r + 1) * 10} |")
        }
    }

    override fun close() {
        screens.cancel()
        viewModelStore.clear()
        applicationScope.cancel()
        stopKoin()
        database.close()
        tempDir.deleteRecursively()
    }
}
