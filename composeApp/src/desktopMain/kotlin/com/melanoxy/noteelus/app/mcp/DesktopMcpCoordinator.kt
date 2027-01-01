package com.melanoxy.noteelus.app.mcp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.melanoxy.noteelus.data.agenda.AgendaRepository
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.core.database.dao.ContainerDao
import com.melanoxy.noteelus.core.database.dao.DocumentFileDao
import com.melanoxy.noteelus.core.database.databaseFile
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.mcp.DesktopMcpAttachmentPort
import com.melanoxy.noteelus.data.mcp.DesktopMcpBridge
import com.melanoxy.noteelus.data.mcp.DesktopMcpClientInstaller
import com.melanoxy.noteelus.data.mcp.DesktopMcpClipboardPort
import com.melanoxy.noteelus.data.mcp.DesktopMcpController
import com.melanoxy.noteelus.data.mcp.DesktopMcpHttpServer
import com.melanoxy.noteelus.data.mcp.DesktopMcpSettingsSnapshot
import com.melanoxy.noteelus.data.mcp.DesktopMcpTokenStore
import com.melanoxy.noteelus.data.mcp.MCP_KEYCHAIN_SERVICE
import com.melanoxy.noteelus.data.mcp.MCP_RUNTIME_FILE_NAME
import com.melanoxy.noteelus.data.mcp.MCP_SWITCH
import com.melanoxy.noteelus.data.mcp.McpActivityEntry
import com.melanoxy.noteelus.data.mcp.McpClientApp
import com.melanoxy.noteelus.data.mcp.McpClientInstallStatus
import com.melanoxy.noteelus.data.mcp.McpServerEngine
import com.melanoxy.noteelus.data.mcp.McpServerRunState
import com.melanoxy.noteelus.data.mcp.McpSettingsStore
import com.melanoxy.noteelus.data.mcp.McpSpaceChoice
import com.melanoxy.noteelus.data.mcp.McpToastNotification
import com.melanoxy.noteelus.data.mcp.McpUiActionsPort
import com.melanoxy.noteelus.data.mcp.maskMcpToken
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchService
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.platform.desktopNoteeKeyStore
import com.melanoxy.noteelus.core.platform.MemoryNoteeKeyStore
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.common.getAppVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.core.Koin
import java.awt.GraphicsEnvironment
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities

private const val MAX_ACTIVITY_ENTRIES = 30
private const val MCP_TOAST_DURATION_MS = 4_200L

class DesktopMcpCoordinator(
    private val koin: Koin,
    private val scope: CoroutineScope,
    private val clipboardStoreProvider: () -> ClipboardHistoryStore?,
    private val onOpenMainWindow: () -> Unit,
) : DesktopMcpController {

    private val lock = Any()
    private val deviceSettings: DeviceSettings = koin.get()
    private val noteRepository: NoteRepository = koin.get()
    private val containerDao: ContainerDao = koin.get()
    private val documentFileDao: DocumentFileDao? = koin.getOrNull()
    private val agendaRepository: AgendaRepository? = koin.getOrNull()
    private val versionHistoryStore: NoteVersionHistoryStore = koin.get()
    private val storage: FileStorageManager = koin.get()
    private val noteFiles: NoteFiles = koin.get()
    private val vault: ContainerVault? = koin.getOrNull()
    private val appLock: AppLock? = koin.getOrNull()
    private val driveSync: DriveSync? = koin.getOrNull()
    private val clipboard: SystemClipboard? = koin.getOrNull()
    private val whiteboardStorage: WhiteboardStorageService? = koin.getOrNull()

    private val settingsStore = McpSettingsStore(deviceSettings)
    private val tokenStore = DesktopMcpTokenStore(
        keyStore = if (System.getProperty(KEY_STORE_SWITCH) == "memory") {
            MemoryNoteeKeyStore()
        } else {
            desktopNoteeKeyStore(service = MCP_KEYCHAIN_SERVICE)
        },
    )
    private val clientInstaller = DesktopMcpClientInstaller()
    private val runtimeFile = File(databaseFile().parentFile, MCP_RUNTIME_FILE_NAME)

    private val activityLog = ArrayDeque<McpActivityEntry>()
    private val toastSeq = AtomicLong(0L)
    private val _toastFlow = MutableStateFlow<McpToastNotification?>(null)
    val toastFlow: StateFlow<McpToastNotification?> = _toastFlow.asStateFlow()
    private var toastDismissJob: Job? = null

    @Volatile
    private var cachedSpaces: List<SpaceEntity> = emptyList()
    @Volatile
    private var cachedClients: List<McpClientInstallStatus> = emptyList()
    @Volatile
    private var currentToken: String = ""
    @Volatile
    private var httpServer: DesktopMcpHttpServer? = null
    @Volatile
    private var lastServerError: String? = null
    @Volatile
    private var started = false

    private var spacesJob: Job? = null
    private var lockJob: Job? = null

    private val uiActionsPort = object : McpUiActionsPort {
        override suspend fun openNote(noteId: Long, focusWindow: Boolean): Boolean {
            noteRepository.openNoteAcrossSpaces(noteId)
            if (focusWindow) {
                SwingUtilities.invokeLater { onOpenMainWindow() }
            }
            return true
        }

        override fun onActivity(entry: McpActivityEntry) {
            synchronized(lock) {
                activityLog.addFirst(entry)
                while (activityLog.size > MAX_ACTIVITY_ENTRIES) activityLog.removeLast()
            }
            publishSnapshot()
            if (entry.isWrite && entry.success && settingsStore.current.showWriteToast) {
                showWriteToast(entry)
            }
        }
    }

    private val engine = McpServerEngine(
        noteRepository = noteRepository,
        containerDao = containerDao,
        documentFileDao = documentFileDao,
        agendaRepository = agendaRepository,
        versionHistoryStore = versionHistoryStore,
        settingsStore = settingsStore,
        appLock = appLock,
        attachmentPort = DesktopMcpAttachmentPort(storage = storage, noteFiles = noteFiles, vault = vault),
        clipboardPort = DesktopMcpClipboardPort(clipboardStoreProvider),
        uiActions = uiActionsPort,
        appVersion = getAppVersion(),
        whiteboardStorage = whiteboardStorage,
        comicLibraryPort = DesktopMcpComicLibraryPort(koin = koin, scope = scope),
        onLocalMutation = {
            scope.launch(Dispatchers.IO) { runCatching { driveSync?.flush() } }
        },
        semanticSearch = object : SemanticSearchService {
            override val settingsFlow: StateFlow<SemanticSettingsSnapshot>
                get() = SemanticSearchBridge.settingsFlow

            override suspend fun searchNotesAndFiles(
                query: String,
                scope: DeepSearchScope,
                corpus: DeepSearchCorpus,
                noteUuidByNoteId: Map<Long, String>,
                limit: Int,
            ) = SemanticSearchBridge.searchNotesAndFiles(query, scope, corpus, noteUuidByNoteId, limit)

            override suspend fun searchGalleryFiles(
                query: String,
                files: List<com.melanoxy.noteelus.data.notes.services.GalleryFile>,
                limit: Int,
            ) = SemanticSearchBridge.searchGalleryFiles(query, files, limit)

            override suspend fun findSimilarFiles(
                targetStoredName: String,
                files: List<com.melanoxy.noteelus.data.notes.services.GalleryFile>,
                limit: Int,
            ) = SemanticSearchBridge.findSimilarFiles(targetStoredName, files, limit)

            override suspend fun findSimilarNotes(
                openNoteUuid: String,
                limit: Int,
            ) = SemanticSearchBridge.findSimilarNotes(openNoteUuid, limit)
        },
    )

    fun start() {
        if (System.getProperty(MCP_SWITCH) == "off" ||
            System.getProperty(KEY_STORE_SWITCH) == "memory" ||
            GraphicsEnvironment.isHeadless()
        ) {
            return
        }
        synchronized(lock) {
            if (started) return
            started = true
        }
        DesktopMcpBridge.attach(this, buildSnapshot())

        spacesJob = scope.launch {
            noteRepository.spacesFlow.collect { spaces ->
                cachedSpaces = spaces
                publishSnapshot()
            }
        }
        lockJob = scope.launch {
            appLock?.state?.collect {
                publishSnapshot()
            }
        }
        scope.launch(Dispatchers.IO) {
            ensureTokenLoaded()
            cachedClients = runCatching { clientInstaller.inspectAll() }.getOrDefault(emptyList())
            synchronized(lock) {
                if (!started) return@launch
                if (settingsStore.current.enabled) {
                    startHttpServerLocked()
                }
            }
            publishSnapshot()
        }
    }

    fun stop() {
        synchronized(lock) {
            if (!started) return
            started = false
            stopHttpServerLocked()
        }
        spacesJob?.cancel()
        lockJob?.cancel()
        toastDismissJob?.cancel()
        _toastFlow.value = null
        DesktopMcpBridge.detach(this)
    }

    @Composable
    fun HostOverlays(appearance: UserPreferencesEntity) {
        val toast by toastFlow.collectAsState()
        DesktopMcpToastWindow(
            toast = toast,
            appearance = appearance,
            onOpenNote = ::openNoteFromActivity,
            onDismiss = {
                toastDismissJob?.cancel()
                _toastFlow.value = null
            },
        )
    }

    override fun setEnabled(enabled: Boolean) {
        settingsStore.setEnabled(enabled)
        synchronized(lock) {
            if (enabled) startHttpServerLocked() else stopHttpServerLocked()
        }
        publishSnapshot()
    }

    override fun setWriteEnabled(enabled: Boolean) {
        settingsStore.setWriteEnabled(enabled)
        publishSnapshot()
    }

    override fun setClipboardEnabled(enabled: Boolean) {
        settingsStore.setClipboardEnabled(enabled)
        publishSnapshot()
    }

    override fun setShowWriteToast(enabled: Boolean) {
        settingsStore.setShowWriteToast(enabled)
        publishSnapshot()
    }

    override fun setAllSpacesAllowed() {
        settingsStore.setAllowedSpaceUuids(emptySet())
        publishSnapshot()
    }

    override fun toggleSpaceAllowed(spaceUuid: String) {
        val allUuids = cachedSpaces.mapTo(HashSet()) { it.uuid }
        settingsStore.toggleAllowedSpace(spaceUuid, allUuids)
        publishSnapshot()
    }

    override fun regenerateToken() {
        val fresh = tokenStore.regenerateToken()
        currentToken = fresh
        synchronized(lock) {
            httpServer?.updateToken(fresh)
        }
        publishSnapshot()
    }

    override fun copyHttpConfig(): Boolean {
        val url = httpServer?.url ?: "http://127.0.0.1:${settingsStore.current.preferredPort}/mcp"
        val snippet = clientInstaller.buildHttpConfigSnippet(url, ensureTokenLoaded())
        return copyToClipboard(snippet, sensitive = true)
    }

    override fun copyStdioConfig(): Boolean {
        val snippet = clientInstaller.buildStdioConfigSnippet()
        return copyToClipboard(snippet, sensitive = false)
    }

    override fun installClient(client: McpClientApp): Result<String> {
        val res = clientInstaller.install(client)
        refreshClients()
        return res
    }

    override fun uninstallClient(client: McpClientApp): Result<String> {
        val res = clientInstaller.uninstall(client)
        refreshClients()
        return res
    }

    override fun refreshClients() {
        cachedClients = runCatching { clientInstaller.inspectAll() }.getOrDefault(emptyList())
        publishSnapshot()
    }

    override fun clearActivity() {
        synchronized(lock) { activityLog.clear() }
        publishSnapshot()
    }

    override fun openNoteFromActivity(noteId: Long) {
        scope.launch {
            noteRepository.openNoteAcrossSpaces(noteId)
            SwingUtilities.invokeLater { onOpenMainWindow() }
        }
    }

    private fun ensureTokenLoaded(): String {
        val existing = currentToken
        if (existing.isNotEmpty()) return existing
        return synchronized(lock) {
            if (currentToken.isEmpty()) {
                currentToken = tokenStore.getOrCreateToken()
            }
            currentToken
        }
    }

    private fun startHttpServerLocked() {
        if (httpServer != null) return
        lastServerError = null
        try {
            val token = ensureTokenLoaded()
            val server = DesktopMcpHttpServer(
                engine = engine,
                preferredPort = settingsStore.current.preferredPort,
                bearerToken = token,
                runtimeFile = runtimeFile,
            )
            httpServer = server
        } catch (t: Throwable) {
            lastServerError = t.message ?: "Failed to start local MCP HTTP server"
        }
    }

    private fun stopHttpServerLocked() {
        runCatching { httpServer?.close() }
        httpServer = null
        lastServerError = null
    }

    private fun showWriteToast(entry: McpActivityEntry) {
        val note = McpToastNotification(
            id = toastSeq.incrementAndGet(),
            summary = entry.summary,
            noteId = entry.noteId,
            noteTitle = entry.noteTitle,
        )
        _toastFlow.value = note
        toastDismissJob?.cancel()
        toastDismissJob = scope.launch {
            delay(MCP_TOAST_DURATION_MS)
            if (_toastFlow.value?.id == note.id) {
                _toastFlow.value = null
            }
        }
    }

    private fun copyToClipboard(text: String, sensitive: Boolean): Boolean {
        return runCatching {
            val clip = clipboard
            if (clip != null) {
                if (sensitive) clip.copySensitive(text) else clip.copy(text)
            } else {
                val sel = java.awt.datatransfer.StringSelection(text)
                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, null)
            }
            true
        }.getOrDefault(false)
    }

    private fun publishSnapshot() {
        DesktopMcpBridge.update(buildSnapshot())
    }

    private fun buildSnapshot(): DesktopMcpSettingsSnapshot {
        val cfg = settingsStore.current
        val isLocked = appLock?.state?.value?.isLocked == true
        val server = httpServer
        val runState = when {
            !cfg.enabled -> McpServerRunState.STOPPED
            lastServerError != null -> McpServerRunState.ERROR
            server == null || !server.isRunning -> McpServerRunState.STOPPED
            isLocked -> McpServerRunState.LOCKED
            else -> McpServerRunState.LISTENING
        }
        val activePort = server?.port ?: cfg.preferredPort
        val url = server?.url ?: "http://127.0.0.1:$activePort/mcp"
        val spaceChoices = cachedSpaces.map { s ->
            McpSpaceChoice(
                id = s.id,
                uuid = s.uuid,
                name = s.name,
                allowed = cfg.isSpaceAllowed(s.uuid),
            )
        }
        val logCopy = synchronized(lock) { activityLog.toList() }
        return DesktopMcpSettingsSnapshot(
            isAvailable = true,
            enabled = cfg.enabled,
            runState = runState,
            errorMessage = lastServerError,
            writeEnabled = cfg.writeEnabled,
            clipboardEnabled = cfg.clipboardEnabled,
            showWriteToast = cfg.showWriteToast,
            endpointUrl = url,
            activePort = activePort,
            maskedToken = maskMcpToken(currentToken),
            spaces = spaceChoices,
            allSpacesAllowed = cfg.allowedSpaceUuids.isEmpty(),
            clients = cachedClients,
            recentActivity = logCopy,
        )
    }
}
