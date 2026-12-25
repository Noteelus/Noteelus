package com.melanoxy.noteelus.app.editor

import com.melanoxy.noteelus.feature.editor.EditorViewModel
import com.melanoxy.noteelus.feature.pane.NoteSnapshotter
import com.melanoxy.noteelus.data.notes.services.BackupFolder
import com.melanoxy.noteelus.data.notes.services.AutoBackup
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.core.database.dao.FolderDao
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.noteRepository.AUTOSAVE_DEBOUNCE_MILLIS
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.testing.core.FakePdfDocumentRenderer
import com.melanoxy.noteelus.testing.core.FakeSoundPlayer
import com.melanoxy.noteelus.testing.core.FakeVideoPlayer
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.testing.core.RecordingFileOpener
import com.melanoxy.noteelus.data.notes.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.noteeSharedBlocksOf
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.notee.code.utils.SearchOptionType
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.explorer.FolderElement
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.editor.composition.CompositionViewModel
import com.melanoxy.noteelus.core.notee.NoteeApiFetch
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiRequest
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.platform.NoteeKeyInfo
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.SwingUtilities
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking

// Keeps what the screen is asked to show, for the tests to look at
class RecordingNoteeManager(
    private val noteeManager: NoteeManager = NoteeManagerImpl()
) : NoteeManager by noteeManager {

    val dialogs = CopyOnWriteArrayList<NoteeDialogBoxStateItem>()
    val snackbars = CopyOnWriteArrayList<NativeText>()
    val busySnackbars = CopyOnWriteArrayList<NativeText>()

    // App listens to the events once it is composed and started. The channel keeps none for it, so
    // one sent before is lost: a test that shows one waits for this first. It is set on the main
    // thread right before App waits for an event, so what a test does on it next comes after
    @Volatile
    var isListenedTo = false
        private set

    override val eventFlow = noteeManager.eventFlow
        .onStart { isListenedTo = true }
        .onCompletion { isListenedTo = false }

    override fun triggerNoteeDialogBox(noteeDialogBoxStateItem: NoteeDialogBoxStateItem) {
        dialogs += noteeDialogBoxStateItem
        noteeManager.triggerNoteeDialogBox(noteeDialogBoxStateItem)
    }

    override fun triggerNoteeSnackBar(messageNativeText: NativeText) {
        snackbars += messageNativeText
        noteeManager.triggerNoteeSnackBar(messageNativeText)
    }

    override fun setBusySnackBar(messageNativeText: NativeText?) {
        if (messageNativeText != null) busySnackbars += messageNativeText
        noteeManager.setBusySnackBar(messageNativeText)
    }

    override fun triggerNoteeSuccessSnackBar(messageNativeText: NativeText) {
        snackbars += messageNativeText
        noteeManager.triggerNoteeSuccessSnackBar(messageNativeText)
    }
}

// Stands for the save dialog: keeps each file it is given, and saves it unless told otherwise
class RecordingFileSaver : FileSaver {

    class SavedFile(val bytes: ByteArray, val baseName: String, val extension: String)

    val files = CopyOnWriteArrayList<SavedFile>()

    @Volatile
    var answer: suspend () -> Boolean = { true } // false is a cancelled dialog, a wait one still up

    override suspend fun saveFile(bytes: ByteArray, baseName: String, extension: String): Boolean {
        files += SavedFile(bytes, baseName, extension)
        return answer()
    }
}

// Stands for the open dialog: keeps the extensions it is asked for, and is closed without a
// choice unless a test gives it files
// The backups' folder in memory: what each write left, by file name
class InMemoryBackupFolder(override val isChosenByTheUser: Boolean = true) : BackupFolder {
    val files = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    val attempts = CopyOnWriteArrayList<String>() // every write asked for, even one refused
    val writes = CopyOnWriteArrayList<String>()

    override suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean {
        attempts += fileName
        if (isChosenByTheUser && folder == null) return false
        files[fileName] = bytes
        writes += fileName
        return true
    }

    override suspend fun list(folder: String?): List<String> = files.keys.toList()

    override suspend fun delete(fileName: String, folder: String?) {
        files.remove(fileName)
    }
}

class ScriptedFilePicker : FilePicker {

    val requests = CopyOnWriteArrayList<List<String>>()

    @Volatile
    var answer: suspend () -> List<PlatformFile> = { emptyList() } // a wait is a dialog still up

    override suspend fun pickFiles(extensions: List<String>): List<PlatformFile> {
        requests += extensions
        return answer()
    }

    @Volatile
    var folderAnswer: String? = null // the folder the dialog gives back, none by default

    override suspend fun pickFolder(): String? = folderAnswer
}

// Stands for the share sheet: keeps each text it is given. A test may pass the text on to the
// Mac's clipboard, the real one, which then says « Copié »
// An api the pane asks: never the network. It answers by host what a test gives it, nothing for any
// other host, and keeps every request it was sent
class RecordingApiFetcher : NoteeApiFetcher {
    val requests = CopyOnWriteArrayList<NoteeApiRequest>()
    val answers = ConcurrentHashMap<String, String>()
    // The hosts this fake device has no network for, and the ones that answer an HTTP error
    val offline: MutableSet<String> = ConcurrentHashMap.newKeySet()
    val errors = ConcurrentHashMap<String, Int>()

    override suspend fun get(request: NoteeApiRequest): NoteeApiFetch {
        requests += request
        if (request.host in offline) return NoteeApiFetch.NoNetwork
        errors[request.host]?.let { return NoteeApiFetch.HttpError(it) }
        return answers[request.host]?.let { NoteeApiFetch.Answer(it) } ?: NoteeApiFetch.NoAnswer
    }
}

// The keys of a device that keeps them in memory, by name in small letters
class InMemoryNoteeKeyStore : NoteeKeyStore {
    val entries = ConcurrentHashMap<String, NoteeKey>()
    // How many times a secret was read, and whether a save fails, as on a keyring that stays locked
    val secretsRead = java.util.concurrent.atomic.AtomicInteger()
    @Volatile var savesFail = false

    override fun keyOf(name: String): NoteeKey? = entries[name.lowercase()].also { if (it != null) secretsRead.incrementAndGet() }
    override fun keys(): List<NoteeKeyInfo> = entries.map { (name, key) -> NoteeKeyInfo(name, key.host) }.sortedBy { it.name }
    override fun save(name: String, key: NoteeKey): Boolean {
        if (savesFail) return false
        entries[name.lowercase()] = key
        return true
    }
    override fun delete(name: String) { entries.remove(name.lowercase()) }
}

class RecordingEmailComposer : com.melanoxy.noteelus.core.platform.EmailComposer {
    val composed = CopyOnWriteArrayList<com.melanoxy.noteelus.core.platform.EmailDraft>()

    @Volatile
    var nextResult: com.melanoxy.noteelus.core.platform.EmailComposeResult =
        com.melanoxy.noteelus.core.platform.EmailComposeResult.Opened

    override suspend fun compose(
        draft: com.melanoxy.noteelus.core.platform.EmailDraft
    ): com.melanoxy.noteelus.core.platform.EmailComposeResult {
        composed += draft
        return nextResult
    }
}

class RecordingNoteSharer : NoteSharer {

    class SharedText(val subject: String, val text: String)

    val shared = CopyOnWriteArrayList<SharedText>()

    @Volatile
    var passOnTo: NoteSharer? = null

    @Volatile
    var answer: () -> Unit = {} // a throw is a share sheet that cannot open

    override val copiesToClipboard get() = passOnTo?.copiesToClipboard ?: false

    override suspend fun shareText(subject: String, text: String) {
        shared += SharedText(subject, text)
        answer()
        passOnTo?.shareText(subject, text)
    }
}

// Stands for the system's print dialog: keeps each page it is given
class RecordingPrinter : com.melanoxy.noteelus.core.platform.RecoveryKeyPrinter {
    val pages = CopyOnWriteArrayList<List<String>>()
    override suspend fun print(jobName: String, lines: List<String>): Boolean {
        pages += lines
        return true
    }
}

// Drive as a build that is not set up has it: never a sync
object OffDriveSync : DriveSync {
    override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
    override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
    override fun start() {}
    override suspend fun syncNow() {}
    override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
}

// The real ViewModels, repository and Room behind them, on the real Swing main thread, with the
// screens collecting what they collect in the app. Everything runs in real time, because Room
// answers on Dispatchers.IO and virtual time cannot drive that.
class EditorTestApp(
    autosaveDebounceMillis: Long = AUTOSAVE_DEBOUNCE_MILLIS,
    // What the repository goes through to reach Room, for a test to step in between
    repositoryNoteDao: (NoteDao) -> NoteDao = { it },
    repositoryFolderDao: (FolderDao) -> FolderDao = { it },
    // How the rendered pane reads a note, for a test to slow it down: as the app does, in one
    // reading shared with the editor's hints
    notePaneParser: (String) -> List<NoteeBlock> = ::noteeSharedBlocksOf,
    // What the screens and the tests reach the preferences through, for a test to hold them back
    userPreferences: (UserPreferencesRepository) -> UserPreferencesRepository = { it },
    // Drive as the screens see it: off, unless a test gives its own
    private val driveSync: DriveSync = OffDriveSync,
    private val driveAuth: com.melanoxy.noteelus.core.drive.DriveAuth? = null,
    sharedDriveServiceFactory: ((com.melanoxy.noteelus.core.database.NoteeDatabase, NoteRepository, CoroutineScope) -> com.melanoxy.noteelus.data.drive.SharedDriveService)? = null,
    lanSpaceServiceFactory: ((com.melanoxy.noteelus.core.database.NoteeDatabase, NoteRepository, CoroutineScope) -> com.melanoxy.noteelus.data.lan.LanSpaceService)? = null,
    // The vault of encrypted containers as the app has it, with a cipher of a small count
    withVault: Boolean = false,
    systemUnlock: com.melanoxy.noteelus.data.notes.lock.SystemUnlock = com.melanoxy.noteelus.data.notes.lock.UnavailableSystemUnlock,
    biometricStore: com.melanoxy.noteelus.core.platform.NoteeKeyStore? = null,
    val fileStorageManager: InMemoryFileStorageManager = InMemoryFileStorageManager(),
    val mediaEditorEngine: com.melanoxy.noteelus.core.platform.MediaEditorEngine = com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine(),
    private val imageTextReader: com.melanoxy.noteelus.core.platform.ImageTextReader? = null,
    private val webClipRefresher: com.melanoxy.noteelus.core.platform.WebClipRefresher? = null,
    private val deviceSettings: com.melanoxy.noteelus.core.common.DeviceSettings? = null,
    defaultSpaceName: String? = "Personal",
) : AutoCloseable {

    val database = inMemoryNoteeDatabase()
    val noteDao = database.noteDao()
    val folderDao = database.folderDao()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sealedFolder = if (withVault) java.nio.file.Files.createTempDirectory("sealed").toFile() else null
    val vault: com.melanoxy.noteelus.data.notes.vault.ContainerVault? = sealedFolder?.let {
        com.melanoxy.noteelus.data.notes.vault.ContainerVault(
            com.melanoxy.noteelus.core.crypto.ContainerCipher(checkNotNull(com.melanoxy.noteelus.core.crypto.platformCipherSuite()), 1_000),
            database, applicationScope, com.melanoxy.noteelus.data.notes.vault.SealedFiles(it.path),
            systemUnlock = systemUnlock,
            biometricStore = biometricStore,
        )
    }
    val appearanceState = AppearanceState()
    val noteRepository: NoteRepository = NoteRepositoryImp(
        repositoryFolderDao(folderDao),
        repositoryNoteDao(noteDao),
        database.explorerOrderDao(),
        database.trashDao(),
        database.containerDao(),
        applicationScope,
        autosaveDebounceMillis,
        appearanceState,
        vault = vault,
        spaceDao = database.spaceDao(),
    )
    private val editorState get() = noteRepository.noteEditorSession.editorStateFlow.value
    val noteeManager = RecordingNoteeManager()
    val fileSaver = RecordingFileSaver() // never the real dialog, which would open on the screen
    val filePicker = ScriptedFilePicker() // the same for the open dialog
    val noteSharer = RecordingNoteSharer() // and for the share sheet
    val emailComposer = RecordingEmailComposer() // and for native email drafts
    val fileOpener = RecordingFileOpener() // and for the app that opens a file
    val soundPlayer = FakeSoundPlayer() // sounds that play silently
    val videoPlayer = FakeVideoPlayer() // and videos
    val pdfRenderer = FakePdfDocumentRenderer() // and PDFs
    val noteSnapshotter = NoteSnapshotter() // drawn by a NoteSnapshotHost a test composes
    private val documentFileRepository = DocumentFileRepositoryImp(database.documentFileDao())
    // The files of the notes as the app keeps them: once, and while a note names them
    val noteFiles = com.melanoxy.noteelus.data.notes.services.NoteFiles(
        fileStorageManager, database, documentFileRepository, vault, session = { noteRepository.noteEditorSession },
    )
    val userPreferencesRepository: UserPreferencesRepository = userPreferences(UserPreferencesRepositoryImp(database.userPreferencesDao()))
    val versionHistory = com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore(fileStorageManager)
    val whiteboardStorageService = com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService(
        fileStorageManager, noteFiles, vault, versionHistory,
    )
    val backupFolder = InMemoryBackupFolder()
    val autoBackup = AutoBackup(userPreferencesRepository, noteRepository, backupFolder) { "Untitled" }
    // The clipboard and the printer the recovery key's dialog reaches: never the real ones
    internal val clipboard = com.melanoxy.noteelus.testing.data.FakeClipboard()
    val printer = RecordingPrinter()
    val containerDialogs = vault?.let {
        com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs(
            it, applicationScope, noteeManager,
            driveSync = { driveSync }, autoBackup = { autoBackup },
            clipboard = clipboard, printer = printer, fileSaver = { fileSaver },
        )
    }

    val sharedDriveService: com.melanoxy.noteelus.data.drive.SharedDriveService? =
        sharedDriveServiceFactory?.invoke(database, noteRepository, applicationScope)
    val lanSpaceService: com.melanoxy.noteelus.data.lan.LanSpaceService? =
        lanSpaceServiceFactory?.invoke(database, noteRepository, applicationScope)

    init {
        // The tests draw the whole window, with its explorer and pane: Avancé. A new installation
        // opens on the rendered pane alone, which a test of that asks for
        kotlinx.coroutines.runBlocking {
            if (defaultSpaceName != null) noteRepository.ensureDefaultSpace(defaultSpaceName)
            database.userPreferencesDao().update { it.copy(layoutMode = LayoutMode.Advanced.stored) }
        }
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
                single<com.melanoxy.noteelus.core.platform.SystemClipboard> { clipboard }
                single<com.melanoxy.noteelus.core.platform.EmailComposer> { emailComposer }
                single<FileOpener> {
                    if (vault != null) com.melanoxy.noteelus.data.notes.vault.SealedFileOpener(fileOpener) { vault } else fileOpener
                }
                single<SoundPlayer> { soundPlayer }
                single<VideoPlayer> {
                    if (vault != null) com.melanoxy.noteelus.data.notes.vault.SealedVideoPlayer(videoPlayer) { vault } else videoPlayer
                }
                single<PdfDocumentRenderer> {
                    if (vault != null) SealedPdfDocumentRenderer(pdfRenderer) { vault } else pdfRenderer
                }
                single<com.melanoxy.noteelus.core.platform.ComicBookOpener> {
                    val inner = com.melanoxy.noteelus.core.platform.DefaultComicBookOpener(
                        pdfRenderer = { get() },
                    )
                    if (vault != null) com.melanoxy.noteelus.data.notes.services.SealedComicBookOpener(inner) { vault } else inner
                }
                single<com.melanoxy.noteelus.core.platform.MediaEditorEngine> { mediaEditorEngine }
                imageTextReader?.let { reader -> single<com.melanoxy.noteelus.core.platform.ImageTextReader> { reader } }
                webClipRefresher?.let { refresher -> single<com.melanoxy.noteelus.core.platform.WebClipRefresher> { refresher } }
                deviceSettings?.let { settings -> single<com.melanoxy.noteelus.core.common.DeviceSettings> { settings } }
                single { noteSnapshotter }
                single<UserPreferencesRepository> { userPreferencesRepository }
                single { autoBackup }
                single<DriveSync> { driveSync }
                driveAuth?.let { auth -> single<com.melanoxy.noteelus.core.drive.DriveAuth> { auth } }
                sharedDriveService?.let { service -> single { service } }
                lanSpaceService?.let { service -> single { service } }
                vault?.let { theVault -> single<com.melanoxy.noteelus.data.notes.vault.ContainerVault> { theVault } }
                containerDialogs?.let { dialogs -> single { dialogs } }
                viewModel { editorViewModel }
                viewModel { sharedComponentViewModel }
                viewModel { compositionViewModel }
            })
        }
    }

    // What the apis of the pane answer, and the keys of this device: none until a test gives some
    val apiFetcher = RecordingApiFetcher()
    val keyStore = InMemoryNoteeKeyStore()
    val keys get() = keyStore.entries

    private val viewModelStore = ViewModelStore()
    private val viewModels = ViewModelProvider.create(viewModelStore, viewModelFactory {
        initializer { EditorViewModel() }
        initializer { SharedComponentViewModel() }
        initializer { CompositionViewModel(notePaneParser, apiFetcher = apiFetcher, keys = keyStore) }
    })
    val editorViewModel = viewModels[EditorViewModel::class]
    val sharedComponentViewModel = viewModels[SharedComponentViewModel::class]
    val compositionViewModel = viewModels[CompositionViewModel::class]

    val tabs = editorViewModel.editorUiState.noteeTabUiState
    private val search = editorViewModel.editorUiState.searchBarEditorUiState
    private val searchCounterFlow = search.searchBarUiState.trailingHintStateFlow!!
    private val compositionItems = compositionViewModel.compositionUiState.compositionItemListStateFlow
    private val toolbarItems = editorViewModel.editorUiState.toolbarItemList
    private val editorHintFlow = editorViewModel.editorUiState.editorHintStateFlow

    private val screens = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        ui {
            screens.launch { tabs.tabListStateFlow.collect {} }
            screens.launch { compositionItems.collect {} }
            screens.launch { searchCounterFlow.collect {} }
            screens.launch { toolbarItems.collect {} }
            screens.launch { editorHintFlow.collect {} }
        }
    }

    fun clearViewModels() = viewModelStore.clear()

    override fun close() {
        screens.cancel()
        viewModelStore.clear()
        // A query still running when the database closes crashes the test JVM in SQLite
        runBlocking { withTimeoutOrNull(5_000) { applicationScope.coroutineContext[Job]?.cancelAndJoin() } }
        applicationScope.cancel()
        stopKoin()
        database.close()
        sealedFolder?.deleteRecursively()
    }

    // ---- WHAT THE TESTS SEE ----

    val editorText get() = editorState.textFieldValue.text
    // The text of the editor with its colours
    val editorAnnotatedText get() = editorState.textFieldValue.annotatedString
    val cursor get() = editorState.textFieldValue.selection.start
    val selection get() = editorState.textFieldValue.selection
    val searchCounter get() = searchCounterFlow.value
    val searchQuery get() = search.searchBarUiState.searchFieldValueStateFlow.value
    val replacement get() = search.replaceBarUiState.searchFieldValueStateFlow.value
    val openNoteId get() = editorState.noteId
    val bufferId get() = editorState.bufferId
    val selectedTab get() = tabs.tabListStateFlow.value.singleOrNull { it.selected }
    val selectedFolderId get() = editorState.folderId
    val renderedItems get() = compositionItems.value
    // What the editor says under the text about the lines of its cursor
    val editorHint get() = editorHintFlow.value
    // The rendered pane follows the editor a moment later: until then it still shows the field
    // of the note before, which is not the one open
    val openVariable get() = renderedItems.filterIsInstance<CompositionItem.Variable>()
        .firstOrNull { it.key.startsWith("${editorState.bufferId}:") }

    suspend fun databaseText(noteId: Long): String? = noteDao.getNoteById(noteId).first()?.content

    suspend fun liveNotes(): List<NoteEntity> {
        return folderDao.getAllFoldersFlow().first().flatMap { folder ->
            noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first()
        }
    }

    suspend fun liveFolders(): List<FolderEntity> = folderDao.getAllFoldersFlow().first()

    // Every row of the table, deleted ones too: the DAOs hide those
    suspend fun rowCount(table: String): Long {
        return database.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM $table") {
                it.step()
                it.getLong(0)
            }
        }
    }

    suspend fun joinedFiles() = documentFileRepository.getAllDocumentFilesFlow().first()

    suspend fun folder(
        name: String,
        vararg notes: Pair<String, String>,
        spaceId: Long? = null,
    ): Pair<FolderEntity, List<NoteEntity>> {
        val folderId = folderDao.upsert(FolderEntity(name = name, spaceId = spaceId))
        notes.forEach { (title, content) ->
            noteDao.upsert(NoteEntity(folderId = folderId, title = title, content = content))
        }
        val folder = folderDao.getFolderById(folderId).first()!!
        return folder to noteDao.getNotesAssociatedWithAFolderFlow(folderId).first()
    }

    suspend fun addNoteToFolder(folderId: Long, title: String, content: String) {
        noteDao.upsert(NoteEntity(folderId = folderId, title = title, content = content))
    }

    // ---- WHAT THE USER DOES ----

    // A click or a key: one plain task on the main thread, like an event handler
    fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)

    fun clickFolder(folder: FolderEntity) {
        sharedComponentViewModel.onActionClick(
            ActionBarAction.SelectExplorerItem(FolderElement(folder.id, folder.name, emptyList(), folder))
        )
    }

    fun clickNote(folder: FolderEntity, note: NoteEntity) {
        sharedComponentViewModel.onActionClick(
            ActionBarAction.SelectExplorerItem(NoteElement(note.id, note.title, folder, note))
        )
    }

    fun clickTab(index: Int) = tabs.onTabClick(index)

    fun clickTrash() = sharedComponentViewModel.onActionClick(ActionBarAction.DeleteExplorerSelectedItem)

    // As App does when the confirm button of the last dialog is clicked
    fun confirmDialog() {
        val dialog = noteeManager.dialogs.last()
        screens.launch { dialog.onConfirmation() }
    }

    fun clickTrashAndConfirm() {
        clickTrash()
        confirmDialog()
    }

    fun clickNewNote() = sharedComponentViewModel.onActionClick(ActionBarAction.CreateNewNote)

    fun search(text: String) = search.searchBarUiState.onSearchBarTextFieldValueChange(text)

    fun replaceBy(text: String) = search.replaceBarUiState.onSearchBarTextFieldValueChange(text)

    fun clickNextMatch() = search.onNavigateToNextOrPreviousFoundItemClicked(1)

    fun clickPreviousMatch() = search.onNavigateToNextOrPreviousFoundItemClicked(-1)

    fun toggleSearchOption(optionType: SearchOptionType) {
        search.searchBarUiState.leadingIconSearchOptionListStateFlow!!.value
            .first { it.optionType == optionType }
            .onCheckedChange()
    }

    fun joinFiles(vararg files: File) {
        editorViewModel.editorUiState.onSelectedNewFilesToJoin(files.map { PlatformFile(it) })
    }

    fun clickReplace() = search.onReplaceClicked()

    fun clickReplaceAll() = search.onReplaceAllClicked()

    // The text field as it was composed: a key event goes through what the field saw last,
    // even if the note has changed since. It keeps the bufferId itself, so it cannot see the one
    // EditorScreen sends: NoteTextFieldTest.aKeyMeetingTheFieldOfThePreviousNoteIsDropped does
    fun composedEditorField(): (String) -> Unit {
        val bufferId = editorState.bufferId
        return { text ->
            editorViewModel.onEditorTextFieldValueChange(bufferId, TextFieldValue(text, TextRange(text.length)))
        }
    }

    fun type(text: String) = ui { composedEditorField()(text) }

    // A click, a drag, a double-click or a long press in the editor: the field sends the same
    // text with another cursor or selection
    fun select(selection: TextRange) = ui {
        editorViewModel.onEditorTextFieldValueChange(editorState.bufferId, TextFieldValue(editorText, selection))
    }

    // ---- WAITING ----

    suspend fun waitUntil(
        what: String,
        timeoutMillis: Long = 3_000,
        condition: suspend () -> Boolean
    ) {
        val met = withTimeoutOrNull(timeoutMillis) {
            while (!condition()) delay(10)
            true
        }
        assertTrue(met == true, "Timed out waiting until $what")
    }

    suspend fun waitForEditorText(text: String, withThePane: Boolean = true) {
        waitUntil("the editor shows '$text', it shows '$editorText'") { editorText == text }
        // The pane follows the editor a moment later, on another thread. What a test takes from it
        // right after (an item, its callbacks) must be of this text: a place of the text before
        // writes nothing, by design. A second at most; a test that keeps the pane behind on
        // purpose asks for the editor alone
        if (!withThePane) return
        val pane = compositionViewModel.compositionUiState.builtTextStateFlow
        withTimeoutOrNull(1_000) {
            while (pane.value?.let { it.text == text && it.bufferId == bufferId } != true) delay(5)
        }
    }

    suspend fun waitForDatabaseText(noteId: Long, text: String) {
        waitUntil("note $noteId holds '$text' in the database, it holds '${databaseText(noteId)}'") {
            databaseText(noteId) == text
        }
    }

    suspend fun waitForTabs(count: Int) {
        waitUntil("$count tabs are shown") { tabs.tabListStateFlow.value.size == count }
    }

    // Lets the reactions to a click finish when there is nothing precise to wait for
    suspend fun settle() = delay(200)
}
