package com.melanoxy.noteelus.selftest

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.NoteeEvent
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.Koin
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.SwingUtilities

internal const val SELF_TEST_FOLDER = "Self-test"

// The app as the window runs it, from initKoin and its whole graph, in the data folder the
// self-test gave it. Only the two system dialogs are replaced, since no window may open: the save
// dialog writes into the self-test's folder, and the open dialog hands the file the self-test gives it
internal class SelfTestApp(val folder: File, val dataFolder: File, private val crashes: List<Throwable>) : AutoCloseable {

    val fileSaver = FolderFileSaver(File(folder, "saved"))
    val filePicker = GivenFilePicker()

    val koin: Koin
    // Made when a check first needs them, as the screens make them: what cannot be made fails the
    // checks that need it, and not the others
    val noteRepository: NoteRepository by lazy { koin.get() }
    val session get() = noteRepository.noteEditorSession
    val noteeManager: NoteeManager

    // The ViewModels of the main screen, made from the graph's own definitions
    private val viewModelStore = ViewModelStore()
    private val viewModels = ViewModelProvider.create(viewModelStore, viewModelFactory {
        initializer { KoinPlatform.getKoin().get<SharedComponentViewModel>() }
        initializer { KoinPlatform.getKoin().get<CompositionViewModel>() }
    })
    val compositionViewModel: CompositionViewModel by lazy {
        viewModels[CompositionViewModel::class].also { viewModel ->
            screens.launch { viewModel.compositionUiState.compositionItemListStateFlow.collect {} }
        }
    }
    private var sharedComponentViewModels = 0

    // The actions of the bars, a new one for each check: a save dialog still waiting in one check
    // must not make the click of the next do nothing, as it does in the app
    fun newSharedComponentViewModel(): SharedComponentViewModel = viewModels["actions ${sharedComponentViewModels++}", SharedComponentViewModel::class]

    // What the screens would collect while they are shown, and the messages the app gives
    private val screens = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val snackbars = CopyOnWriteArrayList<String>()

    init {
        initKoin()
        koin = KoinPlatform.getKoin()
        loadKoinModules(module {
            single<FileSaver> { fileSaver }
            single<FilePicker> { filePicker }
        })
        noteeManager = koin.get()
        // The checks draw the whole window, explorer and pane: Avancé, since a new installation
        // opens on the rendered pane alone
        kotlinx.coroutines.runBlocking {
            koin.get<com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository>()
                .setLayout(
                    com.melanoxy.noteelus.data.local.domain.model.LayoutMode.Advanced,
                    com.melanoxy.noteelus.data.local.domain.model.DesktopLayout(),
                )
        }
        screens.launch {
            noteeManager.eventFlow.collect { event ->
                if (event is NoteeEvent.DisplaySnackBar) snackbars += event.messageNativeText.toTextString()
            }
        }
    }

    override fun close() {
        screens.cancel()
        viewModelStore.clear()
        // Whatever the shrunk build cannot make, the app still closes
        runCatching { koin.getOrNull<CoroutineScope>()?.cancel() }
        runCatching { koin.getOrNull<NoteeDatabase>()?.close() }
        stopKoin()
    }

    // ---- WHAT THE CHECKS SHARE ----

    private var selfTestFolderId: Long? = null

    // The folder the checks write their notes in, shown in the explorer
    suspend fun folderId(): Long = selfTestFolderId ?: noteRepository.createFolder(FolderEntity(name = SELF_TEST_FOLDER)).also { selfTestFolderId = it }

    // The note of every Notee 1 construct. The check of the editor writes it; when it could not, it
    // is imported here so that the checks after it still have it
    var referenceNoteId: Long? = null

    suspend fun referenceNote(): Long = referenceNoteId ?: newNote("Notee 1", resourceBytes("final-reference-note.md").decodeToString()).also { referenceNoteId = it }

    // A note of the self-test's folder, as Importer makes one; it is the open note afterwards
    suspend fun newNote(title: String, text: String): Long {
        check(noteRepository.importNotes(folderId(), listOf(title to text))) { "the folder of the self-test is gone" }
        return checkNotNull(session.editorStateFlow.value.noteId) { "the note made did not open" }
    }

    suspend fun open(noteId: Long) {
        session.openNote(noteId)
        waitUntil("note $noteId is open") { session.editorStateFlow.value.noteId == noteId }
    }

    suspend fun databaseBytes(noteId: Long): ByteArray =
        checkNotNull(noteRepository.getNoteById(noteId).first()) { "note $noteId is not in the database" }.content.encodeToByteArray()

    // The items of the rendered pane once they are those of the open note and match
    suspend fun paneItems(what: String, matches: (List<CompositionItem>) -> Boolean): List<CompositionItem> {
        val items = compositionViewModel.compositionUiState.compositionItemListStateFlow
        val bufferId = session.editorStateFlow.value.bufferId
        fun ofTheOpenNote() = items.value.takeIf { list -> list.isNotEmpty() && list.all { it.key.startsWith("$bufferId:") } }
        waitUntil(what, { items.value.map(::shortly) }) { ofTheOpenNote()?.let(matches) == true }
        return ofTheOpenNote()!!
    }

    // A part of the pane in a few words, for a failure to say what the pane held
    private fun shortly(item: CompositionItem): String = when (item) {
        is CompositionItem.Text -> "Text « ${item.text.text.take(60)} »"
        is CompositionItem.Api -> "Api ${item.uiState.name} " + when (val status = item.uiState.status) {
            is NoteeApiStatus.Failed -> "failed: ${status.text.key} ${status.args}"
            else -> status.toString()
        }
        is CompositionItem.Error -> "Error ${item.reason.key} « ${item.raw.take(40)} »"
        else -> item::class.simpleName.orEmpty()
    }

    // A click: a task of its own on the main thread, as an event handler
    fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)

    // The file the save dialog is given after this click
    suspend fun savedAfter(click: () -> Unit): File {
        fileSaver.files.clear()
        snackbars.clear()
        ui(click)
        waitUntil("a file is given to the save dialog") { fileSaver.files.isNotEmpty() }
        return fileSaver.files.single()
    }

    // Waits for a condition of the app, 10 s at most. What the app said or threw meanwhile goes
    // into the failure: a timeout alone would not say why
    suspend fun waitUntil(what: String, shown: (() -> List<String>)? = null, condition: suspend () -> Boolean) {
        val crashesBefore = crashes.size
        val met = withTimeoutOrNull(10_000) {
            while (!condition()) delay(20)
            true
        }
        if (met != true) {
            val said = if (snackbars.isEmpty()) "" else ", the app said « ${snackbars.joinToString(" / ")} »"
            val seen = shown?.let { ", the screen shows « ${it().joinToString(" | ").take(600)} »" } ?: ""
            throw IllegalStateException("timed out waiting until $what$said$seen", crashes.drop(crashesBefore).lastOrNull())
        }
    }
}

// Stands for the save dialog: the file goes into the self-test's folder under the name it is given
internal class FolderFileSaver(private val folder: File) : FileSaver {
    val files = CopyOnWriteArrayList<File>()

    override suspend fun saveFile(bytes: ByteArray, baseName: String, extension: String): Boolean {
        folder.mkdirs()
        val file = File(folder, "$baseName.$extension")
        file.writeBytes(bytes)
        files += file
        return true
    }
}

// Stands for the open dialog: it gives back the files it was handed, and keeps what it was asked
internal class GivenFilePicker : FilePicker {
    @Volatile
    var files: List<File> = emptyList()
    val requests = CopyOnWriteArrayList<List<String>>()

    override suspend fun pickFiles(extensions: List<String>): List<PlatformFile> {
        requests += extensions
        return files.map(::PlatformFile)
    }

    override suspend fun pickFolder(): String? = null
}

internal fun resourceBytes(name: String): ByteArray =
    checkNotNull(SelfTestApp::class.java.getResourceAsStream("/selftest/$name")) { "selftest/$name is not in the app" }.use { it.readBytes() }
