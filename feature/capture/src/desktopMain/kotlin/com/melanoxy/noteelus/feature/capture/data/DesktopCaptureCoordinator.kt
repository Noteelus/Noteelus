package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
import com.melanoxy.noteelus.core.platform.CaptureTempCleanup
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.feature.capture.data.clipboard.ClipboardHistoryMonitor
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.feature.capture.data.clipboard.ClipboardPasteResult
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.keychain.DesktopAutoType
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.notee.NoteeWebClipMode
import com.melanoxy.noteelus.feature.capture.ui.CaptureOverlayPurpose
import com.melanoxy.noteelus.feature.capture.ui.CapturedArtifact
import com.melanoxy.noteelus.feature.capture.ui.DesktopAnnotationEditorWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopClipboardExpandedPreviewWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopClipboardPaletteWindow
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.feature.capture.ui.DesktopLocalTranslatorWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopPostCaptureHudWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopQuickTextCaptureWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopRegionSelectorOverlay
import com.melanoxy.noteelus.feature.capture.ui.DesktopScrollCaptureOverlay
import com.melanoxy.noteelus.feature.capture.ui.DesktopSilentToastWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopTrayPopoverWindow
import com.melanoxy.noteelus.feature.capture.ui.DesktopVideoCountdownOverlay
import com.melanoxy.noteelus.feature.capture.ui.DesktopVideoRecorderBar
import com.melanoxy.noteelus.feature.capture.ui.DesktopWebClipDialog
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import com.melanoxy.noteelus.feature.capture.ui.SilentCaptureToast
import com.melanoxy.noteelus.feature.capture.ui.VIDEO_COUNTDOWN_WINDOW_TITLE
import com.melanoxy.noteelus.feature.capture.ui.VideoCountdownState
import com.melanoxy.noteelus.feature.capture.ui.normalizePreviewUrl
import com.melanoxy.noteelus.feature.capture.ui.openClipboardExternalUrl
import com.melanoxy.noteelus.feature.capture.ui.resolveOverlayScreens
import com.melanoxy.noteelus.feature.capture.ui.revealFileInFileManager
import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.melanoxy.noteelus.core.filekit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.common.NativeText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.Image as SkiaImage
import org.koin.core.Koin
import java.awt.GraphicsEnvironment
import java.awt.Image
import java.awt.MouseInfo
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.event.KeyEvent as AwtKeyEvent
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities

data class DesktopCaptureUiState(
    val popoverVisible: Boolean = false,
    val popoverTab: Int = 0,
    val popoverAnchor: TrayAnchorRect? = null,
    val clipboardPaletteVisible: Boolean = false,
    val expandedClipboardEntry: ClipboardEntry? = null,
    val quickTextVisible: Boolean = false,
    val quickTextInitial: String = "",
    val quickTextHiddenForOcr: Boolean = false,
    val pendingQuickTextOcr: String? = null,
    val translatorVisible: Boolean = false,
    val translatorInitialText: String = "",
    val translatorAutoRun: Boolean = false,
    val selectorPurpose: CaptureOverlayPurpose? = null,
    val selectorWindows: List<CaptureWindowInfo> = emptyList(),
    val selectorScreens: List<SelectorScreenEntry> = emptyList(),
    val selectorInitialActiveScreen: Int = 0,
    val scrollRegion: RegionSelectionResult? = null,
    val videoCountdown: VideoCountdownState? = null,
    val hudArtifact: CapturedArtifact? = null,
    val editingArtifact: CapturedArtifact? = null,
    val editingHiddenForSubCapture: Boolean = false,
    val pendingEditorOverlay: CapturedArtifact.Image? = null,
    val webClipVisible: Boolean = false,
    val webClipUrl: String = "",
    val webClipTitle: String = "",
    val pendingEaselUrl: String = "",
    val pendingEaselTitle: String = "",
    val pendingEaselDestKind: CaptureDestinationKind = CaptureDestinationKind.CLIPBOARD,
    val silentToast: SilentCaptureToast? = null,
)

internal fun shouldSuppressTrayReopenAfterFocusDismiss(
    nowMs: Long,
    lastFocusDismissAtMs: Long,
    guardWindowMs: Long = 350L,
): Boolean = lastFocusDismissAtMs > 0L && (nowMs - lastFocusDismissAtMs) in 0L..guardWindowMs

internal fun shouldAbortLaunchForMissingScreenPermission(
    isMacOs: Boolean,
    hasScreenPermission: Boolean,
): Boolean = isMacOs && !hasScreenPermission

private const val DEFAULT_VIDEO_COUNTDOWN_SECONDS = 3
private const val DEFAULT_VIDEO_COUNTDOWN_STEP_MS = 1_000L
// Above the 8 s the Linux platform waits before it interrupts wf-recorder
private const val VIDEO_EXIT_STOP_TIMEOUT_MS = 10_000L

class DesktopCaptureCoordinator(
    private val koin: Koin,
    private val scope: CoroutineScope,
    private val onOpenMainWindow: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onQuitApp: () -> Unit,
    private val autoStart: DesktopAutoStart = DesktopAutoStart(),
    private val videoCountdownSeconds: Int = DEFAULT_VIDEO_COUNTDOWN_SECONDS,
    private val videoCountdownStepMs: Long = DEFAULT_VIDEO_COUNTDOWN_STEP_MS,
) : DesktopCaptureController {

    private val isMacOs = KeychainPlatformActions.isMacOs
    private val platform: DesktopCapturePlatform = koin.get()
    private val deviceSettings: DeviceSettings = koin.get()
    private val noteRepository: NoteRepository = koin.get()
    private val noteWriter: CaptureNoteWriter = koin.get()
    private val webClipService: DesktopWebClipService = koin.get()
    private val noteeManager: NoteeManager = koin.get()
    private val appLock: AppLock? = koin.getOrNull()
    private val vault: ContainerVault? = koin.getOrNull()
    private val driveSync: DriveSync? = koin.getOrNull()
    private val storage: FileStorageManager = koin.get()
    private val mediaEditorEngine: MediaEditorEngine = koin.get()
    private val videoPlayer: VideoPlayer? = koin.getOrNull()

    val settings = DesktopCaptureSettings(deviceSettings, isMacOs)
    private val trayController = DesktopTrayController(platform, isMacOs)
    private val hotkeyRegistry = DesktopGlobalHotkeyRegistry(
        macVkResolver = { code ->
            if (code in AwtKeyEvent.VK_A..AwtKeyEvent.VK_Z) platform.macVirtualKeyCodeForAscii(code) else null
        },
    )
    @Volatile
    private var isShortcutRecording = false
    val clipboardStore = ClipboardHistoryStore(
        baseDir = File(appDataDirectory(), "clipboard-history"),
        maxUnpinnedItems = { settings.clipboardMaxItems },
        deferInitialLoad = true,
        onEntriesRemoved = { removed, remaining ->
            val removedPaths = removed.flatMap { it.filePaths }
            if (removedPaths.isNotEmpty()) {
                val protected = remaining.flatMapTo(HashSet()) { it.filePaths }.apply {
                    addAll(activeCapturePaths())
                }
                scope.launch(Dispatchers.IO) {
                    CaptureTempCleanup.deleteIfManagedAndUnused(
                        paths = removedPaths,
                        captureDir = CaptureTempCleanup.defaultCaptureTempDir(),
                        stillProtectedPaths = protected,
                    )
                }
            }
        },
    )
    private val clipboardMonitor = ClipboardHistoryMonitor(
        platform = platform,
        store = clipboardStore,
        settings = settings,
        noteWriter = noteWriter,
        scope = scope,
        shouldSkipNoteelusCopy = { vault?.isAnyOpen == true || appLock?.state?.value?.isLocked == true },
    )
    val videoService = DesktopVideoCaptureService(platform, trayController, scope)

    private val _uiState = MutableStateFlow(DesktopCaptureUiState())
    val uiState: StateFlow<DesktopCaptureUiState> = _uiState.asStateFlow()

    private var availableNotesCache: List<CaptureNoteSummary> = emptyList()
    private var notesObserverJob: Job? = null
    private var entriesObserverJob: Job? = null
    private var toastDismissJob: Job? = null
    private var selectorLaunchJob: Job? = null
    private var selectorLaunchToken = AtomicLong(0L)
    private var videoCountdownJob: Job? = null
    private val videoCountdownToken = AtomicLong(0L)
    @Volatile
    private var isPreparingSelector: Boolean = false
    @Volatile
    private var isNativeSelectorActive: Boolean = false
    @Volatile
    private var videoPendingStart: Boolean = false
    @Volatile
    private var toastHovered: Boolean = false
    @Volatile
    private var lastPopoverFocusDismissAtMs: Long = 0L
    @Volatile
    var clipboardSemanticSearch: (suspend (String, List<ClipboardEntry>) -> Map<String, Float>)? = null

    private val backgroundSession = BackgroundCaptureSessionController(platform)

    private fun hasActiveBackgroundOverlay(): Boolean {
        val s = _uiState.value
        return s.popoverVisible ||
            s.clipboardPaletteVisible ||
            s.expandedClipboardEntry != null ||
            s.quickTextVisible ||
            s.translatorVisible ||
            s.webClipVisible ||
            s.selectorPurpose != null ||
            isPreparingSelector ||
            isNativeSelectorActive ||
            videoPendingStart ||
            s.videoCountdown != null ||
            s.scrollRegion != null ||
            s.hudArtifact != null ||
            s.editingArtifact != null ||
            s.silentToast != null ||
            videoService.state.value.isBusy
    }

    private fun activeCapturePaths(): Set<String> = buildSet {
        videoService.state.value.outputPath?.let(::add)
        val s = _uiState.value
        (s.hudArtifact as? CapturedArtifact.Video)?.localPath?.let(::add)
        (s.editingArtifact as? CapturedArtifact.Video)?.localPath?.let(::add)
        (s.silentToast?.editableArtifact as? CapturedArtifact.Video)?.localPath?.let(::add)
        s.expandedClipboardEntry?.filePaths?.let(::addAll)
    }

    private fun pruneCaptureTempDir(
        orphanGraceMs: Long = CaptureTempCleanup.DEFAULT_ORPHAN_GRACE_MS,
        keepPaths: Set<String> = emptySet(),
    ) {
        if (!clipboardStore.isLoaded) return
        val entries = clipboardStore.entriesFlow.value
        val pinned = entries.filter { it.isPinned }.flatMapTo(HashSet()) { it.filePaths }
        val unpinned = entries.filterNot { it.isPinned }.flatMapTo(HashSet()) { it.filePaths }
        CaptureTempCleanup.pruneCaptureDir(
            captureDir = CaptureTempCleanup.defaultCaptureTempDir(),
            activePaths = activeCapturePaths() + keepPaths,
            pinnedClipboardPaths = pinned,
            unpinnedClipboardPaths = unpinned,
            orphanGraceMs = orphanGraceMs,
        )
    }

    private fun pruneCaptureTempDirAsync() {
        scope.launch(Dispatchers.IO) {
            pruneCaptureTempDir()
        }
    }

    private fun deleteUnusedCapturedVideoAsync(video: CapturedArtifact.Video?) {
        if (video == null || !clipboardStore.isLoaded) return
        val protected = clipboardStore.entriesFlow.value.flatMapTo(HashSet()) { it.filePaths }.apply {
            addAll(activeCapturePaths())
        }
        scope.launch(Dispatchers.IO) {
            CaptureTempCleanup.deleteIfManagedAndUnused(
                paths = listOf(video.localPath),
                captureDir = CaptureTempCleanup.defaultCaptureTempDir(),
                stillProtectedPaths = protected,
            )
        }
    }

    private fun endBackgroundCaptureIfIdle() {
        backgroundSession.onOverlaysIdle(hasActiveBackgroundOverlay())
    }

    private fun openMainWindowCleanly() {
        _uiState.update {
            it.copy(
                popoverVisible = false,
                clipboardPaletteVisible = false,
                expandedClipboardEntry = null,
            )
        }
        backgroundSession.onOpenMainWindow()
        setDockVisible(true)
        onOpenMainWindow()
    }

    private fun dismissPopover(fromFocusLoss: Boolean = false) {
        lastPopoverFocusDismissAtMs = if (fromFocusLoss && !isMacOs) System.currentTimeMillis() else 0L
        _uiState.update { it.copy(popoverVisible = false) }
        backgroundSession.onPopoverDismissed(hasActiveBackgroundOverlay())
    }

    internal fun cancelVideoCountdown(endBgIfIdle: Boolean = true) {
        val hasCountdown = _uiState.value.videoCountdown != null
        val hadJob = videoCountdownJob != null
        val wasPending = videoPendingStart
        val isPreparing = videoService.state.value.isPreparing
        if (!hasCountdown && !hadJob && !wasPending && !isPreparing) return
        videoCountdownToken.incrementAndGet()
        videoCountdownJob?.cancel()
        videoCountdownJob = null
        videoPendingStart = false
        if (hasCountdown) {
            _uiState.update { it.copy(videoCountdown = null) }
        }
        if (!videoService.state.value.isRecording) {
            videoService.cancel(
                onComplete = if (endBgIfIdle) {
                    { endBackgroundCaptureIfIdle() }
                } else {
                    null
                },
            )
        } else if (endBgIfIdle) {
            endBackgroundCaptureIfIdle()
        }
    }

    private fun startVideoWithCountdown(sel: RegionSelectionResult, initialDelayMs: Long = 0L) {
        cancelVideoCountdown(endBgIfIdle = false)
        val token = videoCountdownToken.incrementAndGet()
        videoPendingStart = true
        backgroundSession.onAuxiliaryOverlayOpening()

        if (videoCountdownSeconds <= 0) {
            videoCountdownJob = scope.launch(Dispatchers.IO) {
                var started = false
                try {
                    if (initialDelayMs > 0L) delay(initialDelayMs)
                    if (!isActive || videoCountdownToken.get() != token) return@launch
                    started = videoService.start(
                        selection = sel,
                        fps = settings.videoFps,
                        quality = settings.videoQuality,
                        captureClicks = settings.captureClicks,
                        captureKeystrokes = settings.captureKeystrokes,
                        recordCamera = settings.recordCamera,
                        startPaused = false,
                    ) { err ->
                        showToast(-1L, "", err)
                    }
                } finally {
                    if (videoCountdownToken.get() == token) {
                        videoPendingStart = false
                        videoCountdownJob = null
                        if (!started && !videoService.state.value.isRecording) {
                            endBackgroundCaptureIfIdle()
                        }
                    }
                }
            }
            return
        }

        _uiState.update {
            it.copy(
                videoCountdown = VideoCountdownState(
                    selection = sel,
                    remainingSeconds = videoCountdownSeconds,
                    totalSeconds = videoCountdownSeconds,
                    stepDurationMs = videoCountdownStepMs,
                ),
            )
        }

        videoCountdownJob = scope.launch(Dispatchers.IO) {
            try {
                if (platform.supportsPausedVideoStart) {
                    val prewarmFailed = CompletableDeferred<String>()
                    val prewarmDeferred = async(Dispatchers.IO) {
                        if (initialDelayMs > 0L) delay(initialDelayMs)
                        if (!isActive || videoCountdownToken.get() != token) return@async false
                        val ok = videoService.start(
                            selection = sel,
                            fps = settings.videoFps,
                            quality = settings.videoQuality,
                            captureClicks = settings.captureClicks,
                            captureKeystrokes = settings.captureKeystrokes,
                            recordCamera = settings.recordCamera,
                            startPaused = true,
                        ) { err ->
                            prewarmFailed.complete(err)
                        }
                        if (!ok && !prewarmFailed.isCompleted) {
                            prewarmFailed.complete("Impossible de démarrer la capture vidéo")
                        }
                        ok
                    }

                    for (sec in videoCountdownSeconds downTo 1) {
                        if (!isActive || videoCountdownToken.get() != token) return@launch
                        _uiState.update {
                            it.copy(
                                videoCountdown = VideoCountdownState(
                                    selection = sel,
                                    remainingSeconds = sec,
                                    totalSeconds = videoCountdownSeconds,
                                    stepDurationMs = videoCountdownStepMs,
                                ),
                            )
                        }
                        val earlyErr = withTimeoutOrNull(videoCountdownStepMs) { prewarmFailed.await() }
                        if (earlyErr != null) {
                            showToast(-1L, "", earlyErr)
                            return@launch
                        }
                    }

                    if (!isActive || videoCountdownToken.get() != token) return@launch
                    if (!prewarmDeferred.isCompleted) {
                        _uiState.update {
                            it.copy(
                                videoCountdown = VideoCountdownState(
                                    selection = sel,
                                    remainingSeconds = 0,
                                    totalSeconds = videoCountdownSeconds,
                                    stepDurationMs = videoCountdownStepMs,
                                    isFinalizingStart = true,
                                ),
                            )
                        }
                    }
                    val prewarmOk = prewarmDeferred.await()
                    _uiState.update { it.copy(videoCountdown = null) }
                    if (!isActive || videoCountdownToken.get() != token) return@launch
                    if (!prewarmOk) {
                        if (prewarmFailed.isCompleted) {
                            showToast(-1L, "", prewarmFailed.await())
                        }
                        return@launch
                    }
                    val activated = videoService.activatePreparedRecording()
                    if (!activated) {
                        showToast(-1L, "", "Impossible de démarrer la capture vidéo")
                    }
                } else {
                    for (sec in videoCountdownSeconds downTo 1) {
                        if (!isActive || videoCountdownToken.get() != token) return@launch
                        _uiState.update {
                            it.copy(
                                videoCountdown = VideoCountdownState(
                                    selection = sel,
                                    remainingSeconds = sec,
                                    totalSeconds = videoCountdownSeconds,
                                    stepDurationMs = videoCountdownStepMs,
                                ),
                            )
                        }
                        delay(videoCountdownStepMs)
                    }
                    _uiState.update { it.copy(videoCountdown = null) }
                    if (!isActive || videoCountdownToken.get() != token) return@launch
                    delay(60L)
                    if (!isActive || videoCountdownToken.get() != token) return@launch
                    videoService.start(
                        selection = sel,
                        fps = settings.videoFps,
                        quality = settings.videoQuality,
                        captureClicks = settings.captureClicks,
                        captureKeystrokes = settings.captureKeystrokes,
                        recordCamera = settings.recordCamera,
                        startPaused = false,
                    ) { err ->
                        showToast(-1L, "", err)
                    }
                }
            } finally {
                if (videoCountdownToken.get() == token) {
                    videoPendingStart = false
                    videoCountdownJob = null
                    _uiState.update { it.copy(videoCountdown = null) }
                    if (videoService.state.value.isPreparing) {
                        videoService.cancel {
                            endBackgroundCaptureIfIdle()
                        }
                    } else if (!videoService.state.value.isRecording) {
                        endBackgroundCaptureIfIdle()
                    }
                }
            }
        }
    }

    private fun cancelSelector() {
        selectorLaunchToken.incrementAndGet()
        selectorLaunchJob?.cancel()
        selectorLaunchJob = null
        isPreparingSelector = false
        isNativeSelectorActive = false
        cancelVideoCountdown(endBgIfIdle = false)
        platform.cancelNativeRegionSelector()
        _uiState.update {
            it.copy(
                selectorPurpose = null,
                selectorScreens = emptyList(),
                editingHiddenForSubCapture = false,
                quickTextHiddenForOcr = false,
            )
        }
        endBackgroundCaptureIfIdle()
    }

    fun isEnabledEnvironment(): Boolean =
        !GraphicsEnvironment.isHeadless() && System.getProperty("noteelus.keystore") != "memory"

    fun shouldCloseToTray(): Boolean =
        isEnabledEnvironment() && settings.trayEnabled && settings.closeToTray && trayController.isInstalled

    fun setDockVisible(visible: Boolean) {
        if (isEnabledEnvironment()) {
            platform.setDockVisible(visible)
        }
    }

    fun start() {
        if (!isEnabledEnvironment()) return
        DesktopCaptureBridge.attach(this, buildSnapshot())
        platform.initKeyboardLayoutListener {
            SwingUtilities.invokeLater {
                if (!isShortcutRecording) syncHotkeys()
            }
        }
        syncHotkeys()
        clipboardMonitor.start()
        scope.launch(Dispatchers.IO) {
            clipboardStore.ensureLoaded()
            pruneCaptureTempDir()
            syncTray()
            if (autoStart.isSupported()) {
                val osEnabled = autoStart.isEnabled()
                if (settings.launchAtStartup != osEnabled) {
                    settings.launchAtStartup = osEnabled
                }
                if (osEnabled) {
                    autoStart.syncExecutablePathIfEnabled()
                }
            }
            publishSettingsSnapshot()
            delay(2_500L)
            platform.warmupOcr()
        }

        notesObserverJob = scope.launch {
            noteRepository.getNotesMetadataTreeFlow().collectLatest { tree ->
                val nextNotes = tree.allNotes
                    .filter { it.deletedAt == null }
                    .map { note ->
                        CaptureNoteSummary(
                            noteId = note.id,
                            title = note.title.ifBlank { "Sans titre" },
                            isLocked = false,
                        )
                    }
                if (nextNotes != availableNotesCache) {
                    availableNotesCache = nextNotes
                    publishSettingsSnapshot()
                }
            }
        }
        entriesObserverJob = scope.launch {
            clipboardStore.entriesFlow.collectLatest {
                publishSettingsSnapshot()
            }
        }
    }

    fun stop() {
        notesObserverJob?.cancel()
        entriesObserverJob?.cancel()
        toastDismissJob?.cancel()
        selectorLaunchToken.incrementAndGet()
        selectorLaunchJob?.cancel()
        selectorLaunchJob = null
        isPreparingSelector = false
        isNativeSelectorActive = false
        cancelVideoCountdown(endBgIfIdle = false)
        platform.cancelNativeRegionSelector()
        val interruptedClip = stopVideoForExit()
        backgroundSession.end(restorePreviousApp = false)
        clipboardMonitor.stop()
        runCatching { pruneCaptureTempDir(orphanGraceMs = 0L, keepPaths = setOfNotNull(interruptedClip)) }
        hotkeyRegistry.stopAll()
        trayController.dispose()
        DesktopCaptureBridge.detach()
    }

    // Quitting mid-recording must finalise the clip and end the recorder process before the JVM
    // goes. The work runs on its own job so that a stuck recorder cannot hold the exit: a blocking
    // stop cannot be cancelled, only left behind. Returns the clip that was being recorded
    private fun stopVideoForExit(): String? {
        val recording = videoService.state.value
        if (!recording.isBusy) return null
        val stopping = CoroutineScope(Dispatchers.IO).launch {
            if (recording.isRecording) videoService.stop() else videoService.cancel()
            videoService.state.first { !it.isBusy }
        }
        runBlocking { withTimeoutOrNull(VIDEO_EXIT_STOP_TIMEOUT_MS) { stopping.join() } }
        return recording.outputPath
    }

    private fun syncTray() {
        trayController.syncEnabled(
            enabled = settings.trayEnabled,
            openLabel = "Ouvrir Noteelus",
            settingsLabel = "Réglages…",
            quitLabel = "Quitter Noteelus",
            onAction = { action ->
                when (action) {
                    TrayEventAction.TOGGLE_POPOVER -> togglePopover(0)
                    TrayEventAction.OPEN_APP -> openMainWindowCleanly()
                    TrayEventAction.OPEN_SETTINGS -> {
                        openMainWindowCleanly()
                        onOpenSettings()
                    }
                    TrayEventAction.QUIT_APP -> {
                        _uiState.update { it.copy(popoverVisible = false) }
                        onQuitApp()
                    }
                }
            },
        )
    }

    private fun syncHotkeys() {
        if (isShortcutRecording) {
            hotkeyRegistry.setBindings(emptyList())
            return
        }
        val bindings = CaptureShortcutAction.entries.mapNotNull { action ->
            if (!settings.isShortcutEnabled(action)) return@mapNotNull null
            HotkeyBinding(
                id = 100 + action.ordinal,
                keyCode = settings.shortcutKeyCode(action),
                modifiersMask = settings.shortcutModifiers(action),
                onTrigger = { triggerCapture(action) },
            )
        }
        hotkeyRegistry.setBindings(bindings)
    }

    private fun publishSettingsSnapshot() {
        DesktopCaptureBridge.update(buildSnapshot())
    }

    private fun buildSnapshot(): DesktopCaptureSettingsSnapshot =
        settings.toSnapshot(
            clipboardCount = clipboardStore.entriesFlow.value.size,
            availableNotes = availableNotesCache,
        )

    private fun togglePopover(tab: Int = 0) {
        val cur = _uiState.value
        if (cur.popoverVisible) {
            dismissPopover(fromFocusLoss = false)
        } else if (!isMacOs && shouldSuppressTrayReopenAfterFocusDismiss(System.currentTimeMillis(), lastPopoverFocusDismissAtMs)) {
            lastPopoverFocusDismissAtMs = 0L
            return
        } else {
            lastPopoverFocusDismissAtMs = 0L
            backgroundSession.onPopoverOpening()
            DesktopAutoType.capturePreviousTarget()
            _uiState.update {
                it.copy(
                    popoverVisible = true,
                    popoverTab = tab,
                    popoverAnchor = trayController.anchorRect(),
                    clipboardPaletteVisible = false,
                )
            }
        }
    }

    private fun hasActiveCaptureOverlay(state: DesktopCaptureUiState): Boolean =
        state.popoverVisible || state.clipboardPaletteVisible || state.expandedClipboardEntry != null || state.quickTextVisible

    private fun cancelActiveSelectorIfNeeded() {
        cancelVideoCountdown(endBgIfIdle = false)
        val cur = _uiState.value
        if (isNativeSelectorActive ||
            isPreparingSelector ||
            selectorLaunchJob != null ||
            cur.selectorPurpose != null ||
            cur.editingHiddenForSubCapture ||
            cur.quickTextHiddenForOcr
        ) {
            cancelSelector()
        }
    }

    override fun openClipboardPalette() {
        val cur = _uiState.value
        val opening = !cur.clipboardPaletteVisible
        if (opening) {
            cancelActiveSelectorIfNeeded()
            backgroundSession.onAuxiliaryOverlayOpening()
            if (!hasActiveCaptureOverlay(_uiState.value)) {
                DesktopAutoType.capturePreviousTarget()
            }
        }
        _uiState.update {
            it.copy(
                clipboardPaletteVisible = opening,
                popoverVisible = false,
            )
        }
        if (!opening) {
            endBackgroundCaptureIfIdle()
        }
    }

    override fun openCapturePopover() {
        togglePopover(0)
    }

    override fun triggerCapture(action: CaptureShortcutAction) {
        if (appLock?.state?.value?.isLocked == true) return
        when (action) {
            CaptureShortcutAction.CLIPBOARD_HISTORY -> openClipboardPalette()
            CaptureShortcutAction.TEXT_CAPTURE -> openQuickTextCapture()
            CaptureShortcutAction.SCREENSHOT_AREA -> launchSelector(CaptureOverlayPurpose.SCREENSHOT)
            CaptureShortcutAction.SCROLL_SCREENSHOT -> launchSelector(CaptureOverlayPurpose.SCROLL_MANUAL)
            CaptureShortcutAction.VIDEO_CAPTURE -> {
                val recState = videoService.state.value
                if (_uiState.value.videoCountdown != null || recState.isPreparing) {
                    cancelVideoCountdown()
                } else if (recState.isRecording) {
                    stopActiveVideoRecording()
                } else if (!recState.isStopping) {
                    launchSelector(CaptureOverlayPurpose.VIDEO)
                }
            }
            CaptureShortcutAction.OCR_CAPTURE -> triggerOcrCapture()
            CaptureShortcutAction.WEBCLIP -> openWebClipDialog()
        }
    }

    fun triggerOcrCapture(fromQuickText: Boolean = false) {
        val dismissTitle = if (fromQuickText && _uiState.value.quickTextVisible) "Capture texte Noteelus" else null
        launchSelector(
            purpose = CaptureOverlayPurpose.OCR,
            explicitDismissTitle = dismissTitle,
            preserveQuickTextForOcr = fromQuickText,
        )
    }

    private fun openQuickTextCapture() {
        cancelActiveSelectorIfNeeded()
        val cur = _uiState.value
        backgroundSession.onAuxiliaryOverlayOpening()
        if (!hasActiveCaptureOverlay(cur)) {
            DesktopAutoType.capturePreviousTarget()
        }
        _uiState.update {
            it.copy(
                quickTextVisible = true,
                quickTextInitial = "",
                quickTextHiddenForOcr = false,
                pendingQuickTextOcr = null,
                popoverVisible = false,
                clipboardPaletteVisible = false,
            )
        }
    }

    private fun openWebClipDialog() {
        cancelActiveSelectorIfNeeded()
        backgroundSession.onAuxiliaryOverlayOpening()
        val ctx = webClipService.detectInitialWebContext()
        _uiState.update {
            it.copy(
                webClipVisible = true,
                webClipUrl = ctx.url,
                webClipTitle = ctx.title,
                popoverVisible = false,
                clipboardPaletteVisible = false,
            )
        }
    }

    internal fun launchSelector(
        purpose: CaptureOverlayPurpose,
        waitForWindowDismiss: Boolean = false,
        explicitDismissTitle: String? = null,
        preserveQuickTextForOcr: Boolean = false,
        preserveEditorForSubCapture: Boolean = false,
    ) {
        toastDismissJob?.cancel()
        toastHovered = false
        cancelVideoCountdown(endBgIfIdle = false)
        _uiState.update { it.copy(silentToast = null) }

        val hasPermission = if (isMacOs) {
            platform.hasScreenCapturePermission().also { granted ->
                if (!granted) platform.requestScreenCapturePermission()
            }
        } else {
            true
        }
        if (shouldAbortLaunchForMissingScreenPermission(isMacOs = isMacOs, hasScreenPermission = hasPermission)) {
            val preserveQuickText = preserveQuickTextForOcr &&
                purpose == CaptureOverlayPurpose.OCR &&
                _uiState.value.quickTextVisible
            _uiState.update {
                it.copy(
                    popoverVisible = false,
                    clipboardPaletteVisible = false,
                    expandedClipboardEntry = null,
                    quickTextVisible = preserveQuickText,
                    quickTextHiddenForOcr = false,
                    pendingQuickTextOcr = if (preserveQuickText) it.pendingQuickTextOcr else null,
                    webClipVisible = false,
                    editingHiddenForSubCapture = false,
                )
            }
            endBackgroundCaptureIfIdle()
            showToast(-1L, "", "Autorisez l’enregistrement d’écran pour Noteelus dans Réglages Système")
            return
        }
        val cur = _uiState.value
        val keepEditorForSubCapture = preserveEditorForSubCapture &&
            purpose == CaptureOverlayPurpose.SCREENSHOT &&
            cur.editingArtifact is CapturedArtifact.Image &&
            cur.editingHiddenForSubCapture
        val hideQuickTextForOcr = preserveQuickTextForOcr &&
            purpose == CaptureOverlayPurpose.OCR &&
            cur.quickTextVisible
        val shouldDismissEditor = cur.editingArtifact != null && !keepEditorForSubCapture
        val displacedHudVideo = cur.hudArtifact as? CapturedArtifact.Video
        val displacedEditorVideo = if (shouldDismissEditor) cur.editingArtifact as? CapturedArtifact.Video else null

        if (platform.supportsNativeRegionSelector) {
            val dismissWindowTitle = explicitDismissTitle ?: when {
                keepEditorForSubCapture -> "Annoter la capture"
                cur.popoverVisible -> "Noteelus Tray"
                cur.clipboardPaletteVisible -> "Noteelus Presse-papiers"
                cur.expandedClipboardEntry != null -> "Aperçu presse-papiers étendu"
                cur.quickTextVisible -> "Capture texte Noteelus"
                cur.webClipVisible -> "Noteelus Webclip"
                cur.hudArtifact != null -> "Aperçu capture"
                shouldDismissEditor -> if (cur.editingArtifact is CapturedArtifact.Video) "Éditer la vidéo" else "Annoter la capture"
                cur.scrollRegion != null -> "Noteelus Scroll Capture"
                else -> null
            }
            val dismissDelayMs = when {
                keepEditorForSubCapture -> 60
                waitForWindowDismiss || dismissWindowTitle != null -> 24
                else -> 0
            }
            val token = selectorLaunchToken.incrementAndGet()
            selectorLaunchJob?.cancel()
            selectorLaunchJob = null
            isPreparingSelector = false
            _uiState.update {
                it.withOverlaysHidden(hideQuickTextForOcr, shouldDismissEditor, keepEditorForSubCapture)
            }
            deleteUnusedCapturedVideoAsync(displacedHudVideo)
            deleteUnusedCapturedVideoAsync(displacedEditorVideo)
            if (backgroundSession.hasActiveSession) {
                backgroundSession.onCaptureOverlayLaunching()
            }
            isNativeSelectorActive = true
            val freeze = shouldFreezeScreenFor(purpose, isMacOs = isMacOs, hasScreenPermission = hasPermission)
            val started = platform.startNativeRegionSelector(
                NativeSelectorRequest(
                    purpose = purpose,
                    freezeScreen = freeze,
                    showCrosshair = settings.showCrosshair,
                    initialVideoFormat = settings.videoFormat,
                    initialAudioSource = settings.videoAudioSource,
                    dismissWindowTitle = dismissWindowTitle,
                    dismissDelayMs = dismissDelayMs,
                ),
            ) { outcome ->
                scope.launch(Dispatchers.IO) {
                    handleNativeSelectorOutcome(token, purpose, outcome)
                }
            }
            if (started) {
                return
            }
            isNativeSelectorActive = false
        }

        val shouldWaitForDismiss = waitForWindowDismiss ||
            cur.popoverVisible ||
            cur.clipboardPaletteVisible ||
            cur.expandedClipboardEntry != null ||
            cur.quickTextVisible ||
            cur.webClipVisible ||
            cur.scrollRegion != null ||
            cur.hudArtifact != null ||
            shouldDismissEditor ||
            cur.selectorPurpose != null
        val token = selectorLaunchToken.incrementAndGet()
        selectorLaunchJob?.cancel()
        isPreparingSelector = true

        if (shouldWaitForDismiss) {
            _uiState.update {
                it.withOverlaysHidden(hideQuickTextForOcr, shouldDismissEditor, keepEditorForSubCapture)
            }
            deleteUnusedCapturedVideoAsync(displacedHudVideo)
            deleteUnusedCapturedVideoAsync(displacedEditorVideo)
            backgroundSession.onCaptureOverlayLaunching()
        }

        val initialRawScreens = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
        }.getOrDefault(emptyList())
        val initialPointer = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
        val (allScreens, activeIdx) = resolveOverlayScreens(initialRawScreens, initialPointer)
        val freeze = shouldFreezeScreenFor(purpose, isMacOs = isMacOs, hasScreenPermission = hasPermission)

        selectorLaunchJob = scope.launch(Dispatchers.IO) {
            var openedOverlay = false
            try {
                if (shouldWaitForDismiss) {
                    delay(120L)
                }
                if (!isActive || selectorLaunchToken.get() != token) return@launch

                // Capture the frozen screen BEFORE hiding windows or showing the overlay so
                // hover tooltips, popovers, and dropdown menus stay completely intact.
                val frozenByIndex = if (freeze) {
                    captureFrozenScreens(platform, allScreens, activeIdx)
                } else {
                    emptyMap()
                }
                val windows = runCatching { platform.listWindows() }.getOrDefault(emptyList())
                if (!isActive || selectorLaunchToken.get() != token) return@launch

                if (!shouldWaitForDismiss) {
                    backgroundSession.onCaptureOverlayLaunching()
                }
                val screenEntries = allScreens.mapIndexed { idx, bounds ->
                    SelectorScreenEntry(bounds = bounds, frozen = frozenByIndex[idx])
                }
                _uiState.update {
                    it.withOverlaysHidden(hideQuickTextForOcr, shouldDismissEditor, keepEditorForSubCapture).copy(
                        selectorPurpose = purpose,
                        selectorWindows = windows,
                        selectorScreens = screenEntries,
                        selectorInitialActiveScreen = activeIdx,
                    )
                }
                openedOverlay = true
            } finally {
                if (selectorLaunchToken.get() == token) {
                    isPreparingSelector = false
                    if (!openedOverlay) {
                        _uiState.update {
                            it.copy(
                                editingHiddenForSubCapture = false,
                                quickTextHiddenForOcr = false,
                            )
                        }
                        endBackgroundCaptureIfIdle()
                    }
                }
            }
        }
    }

    private fun decodePngDimensions(pngBytes: ByteArray): Pair<Int, Int>? = runCatching {
        SkiaImage.makeFromEncoded(pngBytes).use { it.width to it.height }
    }.getOrNull()

    private suspend fun deliverCapturedScreenshot(artifact: CapturedArtifact.Image) {
        val state = _uiState.value
        if (state.editingHiddenForSubCapture && state.editingArtifact is CapturedArtifact.Image) {
            _uiState.update {
                it.copy(
                    editingHiddenForSubCapture = false,
                    pendingEditorOverlay = artifact,
                )
            }
            return
        }
        presentCapturedArtifact(artifact)
    }

    private fun launchEditorOverlaySubCapture() {
        if (_uiState.value.editingArtifact !is CapturedArtifact.Image) return
        _uiState.update { it.copy(editingHiddenForSubCapture = true) }
        launchSelector(
            CaptureOverlayPurpose.SCREENSHOT,
            waitForWindowDismiss = true,
            preserveEditorForSubCapture = true,
        )
    }

    // Decoded screenshot bytes go to the delivery path; unreadable ones only raise a toast
    private suspend fun deliverScreenshotPng(
        pngBytes: ByteArray,
        dims: Pair<Int, Int>?,
        beforeDeliver: () -> Unit = {},
    ) {
        if (dims != null) {
            val artifact = CapturedArtifact.Image(
                pngBytes = pngBytes,
                width = dims.first,
                height = dims.second,
                fileName = "screenshot-${System.currentTimeMillis()}.png",
            )
            beforeDeliver()
            deliverCapturedScreenshot(artifact)
        } else {
            _uiState.update { it.copy(editingHiddenForSubCapture = false) }
            showToast(-1L, "", "Capture d'écran impossible")
        }
    }

    private fun DesktopCaptureUiState.withOverlaysHidden(
        hideQuickTextForOcr: Boolean,
        shouldDismissEditor: Boolean,
        keepEditorForSubCapture: Boolean,
    ) = copy(
        popoverVisible = false,
        clipboardPaletteVisible = false,
        expandedClipboardEntry = null,
        quickTextVisible = hideQuickTextForOcr,
        quickTextHiddenForOcr = hideQuickTextForOcr,
        webClipVisible = false,
        scrollRegion = null,
        hudArtifact = null,
        editingArtifact = if (shouldDismissEditor) null else editingArtifact,
        editingHiddenForSubCapture = keepEditorForSubCapture,
        pendingEditorOverlay = if (shouldDismissEditor) null else pendingEditorOverlay,
        selectorPurpose = null,
        selectorScreens = emptyList(),
    )

    private fun onRegionSelected(purpose: CaptureOverlayPurpose, sel: RegionSelectionResult) {
        val frozenSnapshot = findFrozenSnapshotForSelection(_uiState.value.selectorScreens, sel)
        _uiState.update { it.copy(selectorPurpose = null, selectorScreens = emptyList()) }
        when (purpose) {
            CaptureOverlayPurpose.SCREENSHOT -> scope.launch(Dispatchers.IO) {
                val frozenPng = if (sel.windowId == 0L && frozenSnapshot != null) {
                    cropFrozenSnapshotToPng(frozenSnapshot, sel)
                } else null
                if (frozenPng != null) {
                    try {
                        deliverScreenshotPng(frozenPng, decodePngDimensions(frozenPng))
                    } finally {
                        endBackgroundCaptureIfIdle()
                    }
                    return@launch
                }
                delay(120L) // allow selector overlay to disappear cleanly
                val tmp = File.createTempFile("noteelus-shot-", ".png")
                try {
                    val res = platform.captureRectToPng(sel.x, sel.y, sel.width, sel.height, sel.windowId, tmp.absolutePath)
                    if (res.isSuccess && tmp.isFile && tmp.length() > 0L) {
                        val pngBytes = tmp.readBytes()
                        deliverScreenshotPng(pngBytes, decodePngDimensions(pngBytes))
                    } else {
                        _uiState.update { it.copy(editingHiddenForSubCapture = false) }
                        noteeManager.triggerNoteeSnackBar(
                            NativeText.StringText(res.exceptionOrNull()?.message ?: "Capture d'écran impossible")
                        )
                    }
                } finally {
                    runCatching { tmp.delete() }
                    endBackgroundCaptureIfIdle()
                }
            }
            CaptureOverlayPurpose.OCR -> scope.launch(Dispatchers.IO) {
                val tmp = File.createTempFile("noteelus-ocr-", ".png")
                val wasHiddenForQuickText = _uiState.value.quickTextVisible && _uiState.value.quickTextHiddenForOcr
                try {
                    val frozenPng = if (sel.windowId == 0L && frozenSnapshot != null) {
                        cropFrozenSnapshotToPng(frozenSnapshot, sel)
                    } else null
                    if (frozenPng != null) {
                        tmp.writeBytes(frozenPng)
                    } else {
                        delay(120L)
                        val cap = platform.captureRectToPng(sel.x, sel.y, sel.width, sel.height, sel.windowId, tmp.absolutePath)
                        if (cap.isFailure) {
                            if (wasHiddenForQuickText) {
                                _uiState.update { it.copy(quickTextHiddenForOcr = false) }
                            }
                            noteeManager.triggerNoteeSnackBar(NativeText.StringText(cap.exceptionOrNull()?.message ?: "Capture OCR impossible"))
                            return@launch
                        }
                    }
                    val ocrRes = platform.ocrPng(tmp.absolutePath)
                    val text = ocrRes.getOrElse {
                        if (wasHiddenForQuickText) {
                            _uiState.update { it.copy(quickTextHiddenForOcr = false) }
                        }
                        noteeManager.triggerNoteeSnackBar(NativeText.StringText(it.message ?: "OCR indisponible"))
                        return@launch
                    }
                    if (wasHiddenForQuickText) {
                        if (text.isBlank()) {
                            _uiState.update { it.copy(quickTextHiddenForOcr = false) }
                            showToast(-1L, "", "Aucun texte détecté")
                        } else {
                            _uiState.update {
                                it.copy(
                                    quickTextVisible = true,
                                    quickTextHiddenForOcr = false,
                                    pendingQuickTextOcr = text,
                                )
                            }
                        }
                        return@launch
                    }
                    if (settings.directSilentSave) {
                        if (text.isBlank()) {
                            showToast(-1L, "", "Aucun texte détecté")
                            return@launch
                        }
                        if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD) {
                            copyTextToClipboard(text)
                            showToast(-1L, "Presse-papiers", "Texte OCR copié")
                            return@launch
                        } else {
                            val res = noteWriter.writeTextCapture(destinationForKind(settings.defaultDestinationKind), text)
                            if (res is CaptureWriteResult.Saved) {
                                flushDriveInBackground()
                                showToast(res.noteId, res.noteTitle, "Texte OCR enregistré dans ${res.noteTitle}")
                                return@launch
                            }
                        }
                    }
                    if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD && text.isNotBlank()) {
                        copyTextToClipboard(text)
                    }
                    _uiState.update {
                        it.copy(
                            quickTextVisible = true,
                            quickTextInitial = text,
                            quickTextHiddenForOcr = false,
                            pendingQuickTextOcr = null,
                        )
                    }
                } finally {
                    if (wasHiddenForQuickText && _uiState.value.quickTextHiddenForOcr) {
                        _uiState.update { it.copy(quickTextHiddenForOcr = false) }
                    }
                    runCatching { tmp.delete() }
                    endBackgroundCaptureIfIdle()
                }
            }
            CaptureOverlayPurpose.SCROLL_MANUAL -> {
                _uiState.update { it.copy(scrollRegion = sel) }
            }
            CaptureOverlayPurpose.VIDEO -> {
                startVideoWithCountdown(sel, initialDelayMs = 120L)
            }
            CaptureOverlayPurpose.WEBCLIP_EASEL -> {
                val cur = _uiState.value
                val url = cur.pendingEaselUrl
                val title = cur.pendingEaselTitle
                val destKind = cur.pendingEaselDestKind
                scope.launch(Dispatchers.IO) {
                    try {
                        val frozenPng = if (sel.windowId == 0L && frozenSnapshot != null) {
                            cropFrozenSnapshotToPng(frozenSnapshot, sel)
                        } else null
                        if (destKind == CaptureDestinationKind.CLIPBOARD) {
                            val pngBytes = if (frozenPng != null) {
                                frozenPng
                            } else {
                                delay(120L)
                                val tmp = File.createTempFile("noteelus-easel-clip-", ".png")
                                try {
                                    val cap = platform.captureRectToPng(sel.x, sel.y, sel.width, sel.height, sel.windowId, tmp.absolutePath)
                                    if (cap.isSuccess && tmp.isFile && tmp.length() > 0L) {
                                        tmp.readBytes()
                                    } else {
                                        noteeManager.triggerNoteeSnackBar(
                                            NativeText.StringText(cap.exceptionOrNull()?.message ?: "Capture webclip impossible")
                                        )
                                        null
                                    }
                                } finally {
                                    runCatching { tmp.delete() }
                                }
                            }
                            if (pngBytes != null) {
                                val dims = decodePngDimensions(pngBytes)
                                if (dims != null) {
                                    val easelArtifact = CapturedArtifact.Image(
                                        pngBytes = pngBytes,
                                        width = dims.first,
                                        height = dims.second,
                                        fileName = "webclip-${System.currentTimeMillis()}.png",
                                    )
                                    copyArtifactToClipboard(easelArtifact)
                                    showToast(-1L, "", "Copié dans le presse-papiers", editableArtifact = easelArtifact)
                                } else {
                                    showToast(-1L, "", "Capture webclip impossible")
                                }
                            }
                        } else {
                            if (frozenPng == null) {
                                delay(120L)
                            }
                            val res = webClipService.clipEaselRegion(
                                url = url,
                                customTitle = title,
                                region = sel,
                                destination = destinationForKind(destKind),
                                preCapturedPngBytes = frozenPng,
                            )
                            if (res is CaptureWriteResult.Saved) {
                                showToast(res.noteId, res.noteTitle, "Carte Webclip enregistrée")
                            } else if (res is CaptureWriteResult.Error) {
                                noteeManager.triggerNoteeSnackBar(NativeText.StringText(res.message))
                            }
                        }
                    } finally {
                        endBackgroundCaptureIfIdle()
                    }
                }
            }
        }
    }

    internal suspend fun handleNativeSelectorOutcome(
        token: Long,
        purpose: CaptureOverlayPurpose,
        outcome: NativeSelectorOutcome,
    ) {
        if (selectorLaunchToken.get() != token) return
        isNativeSelectorActive = false

        when (outcome) {
            is NativeSelectorOutcome.Cancelled -> {
                _uiState.update {
                    it.copy(
                        editingHiddenForSubCapture = false,
                        quickTextHiddenForOcr = false,
                    )
                }
                endBackgroundCaptureIfIdle()
            }
            is NativeSelectorOutcome.Error -> {
                _uiState.update {
                    it.copy(
                        editingHiddenForSubCapture = false,
                        quickTextHiddenForOcr = false,
                    )
                }
                showToast(-1L, "", outcome.message)
                endBackgroundCaptureIfIdle()
            }
            is NativeSelectorOutcome.Selected -> {
                val sel = outcome.selection
                when (purpose) {
                    CaptureOverlayPurpose.SCREENSHOT -> {
                        try {
                            val isSubCapture = _uiState.value.editingHiddenForSubCapture &&
                                _uiState.value.editingArtifact is CapturedArtifact.Image
                            val pngBytes = outcome.pngBytes
                            if (pngBytes != null && pngBytes.isNotEmpty()) {
                                val dims = if (outcome.imageWidth > 0 && outcome.imageHeight > 0) {
                                    outcome.imageWidth to outcome.imageHeight
                                } else {
                                    decodePngDimensions(pngBytes)
                                }
                                deliverScreenshotPng(pngBytes, dims) {
                                    if (!isSubCapture && !settings.directSilentSave) {
                                        backgroundSession.onAuxiliaryOverlayOpening()
                                    }
                                }
                            } else {
                                val tmp = File.createTempFile("noteelus-shot-", ".png")
                                try {
                                    val res = platform.captureRectToPng(sel.x, sel.y, sel.width, sel.height, sel.windowId, tmp.absolutePath)
                                    if (res.isSuccess && tmp.isFile && tmp.length() > 0L) {
                                        val fallbackBytes = tmp.readBytes()
                                        deliverScreenshotPng(fallbackBytes, decodePngDimensions(fallbackBytes)) {
                                            if (!isSubCapture && !settings.directSilentSave) {
                                                backgroundSession.onAuxiliaryOverlayOpening()
                                            }
                                        }
                                    } else {
                                        _uiState.update { it.copy(editingHiddenForSubCapture = false) }
                                        showToast(-1L, "", res.exceptionOrNull()?.message ?: "Capture d'écran impossible")
                                    }
                                } finally {
                                    runCatching { tmp.delete() }
                                }
                            }
                        } finally {
                            endBackgroundCaptureIfIdle()
                        }
                    }
                    CaptureOverlayPurpose.OCR -> {
                        val wasHiddenForQuickText = _uiState.value.quickTextVisible && _uiState.value.quickTextHiddenForOcr
                        try {
                            val text = outcome.ocrText.orEmpty()
                            if (wasHiddenForQuickText) {
                                if (text.isBlank()) {
                                    _uiState.update { it.copy(quickTextHiddenForOcr = false) }
                                    showToast(-1L, "", "Aucun texte détecté")
                                } else {
                                    _uiState.update {
                                        it.copy(
                                            quickTextVisible = true,
                                            quickTextHiddenForOcr = false,
                                            pendingQuickTextOcr = text,
                                        )
                                    }
                                }
                                return
                            }
                            if (text.isBlank()) {
                                showToast(-1L, "", "Aucun texte détecté")
                                return
                            }
                            if (settings.directSilentSave) {
                                if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD) {
                                    copyTextToClipboard(text)
                                    showToast(-1L, "Presse-papiers", "Texte OCR copié")
                                    return
                                } else {
                                    val res = noteWriter.writeTextCapture(destinationForKind(settings.defaultDestinationKind), text)
                                    if (res is CaptureWriteResult.Saved) {
                                        flushDriveInBackground()
                                        showToast(res.noteId, res.noteTitle, "Texte OCR enregistré dans ${res.noteTitle}")
                                        return
                                    }
                                }
                            }
                            if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD) {
                                copyTextToClipboard(text)
                            }
                            backgroundSession.onAuxiliaryOverlayOpening()
                            _uiState.update {
                                it.copy(
                                    quickTextVisible = true,
                                    quickTextInitial = text,
                                    quickTextHiddenForOcr = false,
                                    pendingQuickTextOcr = null,
                                )
                            }
                        } finally {
                            if (wasHiddenForQuickText && _uiState.value.quickTextHiddenForOcr) {
                                _uiState.update { it.copy(quickTextHiddenForOcr = false) }
                            }
                            endBackgroundCaptureIfIdle()
                        }
                    }
                    CaptureOverlayPurpose.WEBCLIP_EASEL -> {
                        val cur = _uiState.value
                        val url = cur.pendingEaselUrl
                        val title = cur.pendingEaselTitle
                        val destKind = cur.pendingEaselDestKind
                        try {
                            val preBytes = outcome.pngBytes
                            if (destKind == CaptureDestinationKind.CLIPBOARD) {
                                val pngBytes = if (preBytes != null && preBytes.isNotEmpty()) {
                                    preBytes
                                } else {
                                    val tmp = File.createTempFile("noteelus-easel-clip-", ".png")
                                    try {
                                        val cap = platform.captureRectToPng(sel.x, sel.y, sel.width, sel.height, sel.windowId, tmp.absolutePath)
                                        if (cap.isSuccess && tmp.isFile && tmp.length() > 0L) tmp.readBytes()
                                        else {
                                            showToast(-1L, "", cap.exceptionOrNull()?.message ?: "Capture webclip impossible")
                                            null
                                        }
                                    } finally {
                                        runCatching { tmp.delete() }
                                    }
                                }
                                if (pngBytes != null) {
                                    val dims = if (outcome.imageWidth > 0 && outcome.imageHeight > 0 && pngBytes === preBytes) {
                                        outcome.imageWidth to outcome.imageHeight
                                    } else {
                                        decodePngDimensions(pngBytes)
                                    }
                                    if (dims != null) {
                                        val easelArtifact = CapturedArtifact.Image(
                                            pngBytes = pngBytes,
                                            width = dims.first,
                                            height = dims.second,
                                            fileName = "webclip-${System.currentTimeMillis()}.png",
                                        )
                                        copyArtifactToClipboard(easelArtifact)
                                        showToast(-1L, "", "Copié dans le presse-papiers", editableArtifact = easelArtifact)
                                    } else {
                                        showToast(-1L, "", "Capture webclip impossible")
                                    }
                                }
                            } else {
                                val res = webClipService.clipEaselRegion(
                                    url = url,
                                    customTitle = title,
                                    region = sel,
                                    destination = destinationForKind(destKind),
                                    preCapturedPngBytes = preBytes,
                                )
                                if (res is CaptureWriteResult.Saved) {
                                    showToast(res.noteId, res.noteTitle, "Carte Webclip enregistrée")
                                } else if (res is CaptureWriteResult.Error) {
                                    showToast(-1L, "", res.message)
                                }
                            }
                        } finally {
                            endBackgroundCaptureIfIdle()
                        }
                    }
                    CaptureOverlayPurpose.SCROLL_MANUAL -> {
                        backgroundSession.onAuxiliaryOverlayOpening()
                        _uiState.update { it.copy(scrollRegion = sel) }
                    }
                    CaptureOverlayPurpose.VIDEO -> {
                        startVideoWithCountdown(sel, initialDelayMs = 0L)
                    }
                }
            }
        }
    }

    private suspend fun presentCapturedArtifact(artifact: CapturedArtifact) {
        if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD) {
            copyArtifactToClipboard(artifact)
            if (settings.directSilentSave) {
                showToast(-1L, "Presse-papiers", "Copié dans le presse-papiers", editableArtifact = artifact)
                return
            }
        } else if (settings.directSilentSave) {
            val res = saveCapturedArtifact(artifact, settings.defaultDestinationKind, "")
            if (res is CaptureWriteResult.Saved) {
                showToast(res.noteId, res.noteTitle, "Enregistré dans ${res.noteTitle}", editableArtifact = artifact)
                return
            }
        }
        backgroundSession.onAuxiliaryOverlayOpening()
        val displacedHudVideo = _uiState.value.hudArtifact as? CapturedArtifact.Video
        _uiState.update { it.copy(hudArtifact = artifact) }
        if (displacedHudVideo != null && displacedHudVideo.localPath != (artifact as? CapturedArtifact.Video)?.localPath) {
            deleteUnusedCapturedVideoAsync(displacedHudVideo)
        }
    }

    private fun stopActiveVideoRecording() {
        val recState = videoService.state.value
        if (!recState.isRecording || recState.isStopping) return
        _uiState.update { it.copy(popoverVisible = false) }
        scope.launch {
            try {
                val res = videoService.stop()
                if (res.isSuccess) {
                    val (file, snap) = res.getOrThrow()
                    val artifact = CapturedArtifact.Video(
                        localPath = file.absolutePath,
                        durationSeconds = snap.elapsedSeconds,
                        isGif = snap.isGif,
                        fileName = file.name,
                    )
                    presentCapturedArtifact(artifact)
                    pruneCaptureTempDirAsync()
                } else {
                    noteeManager.triggerNoteeSnackBar(
                        NativeText.StringText(res.exceptionOrNull()?.message ?: "Enregistrement vidéo échoué")
                    )
                }
            } finally {
                endBackgroundCaptureIfIdle()
            }
        }
    }

    private suspend fun saveCapturedArtifact(
        artifact: CapturedArtifact,
        destKind: CaptureDestinationKind,
        caption: String,
    ): CaptureWriteResult {
        if (destKind == CaptureDestinationKind.CLIPBOARD) {
            copyArtifactToClipboard(artifact)
            return CaptureWriteResult.Saved(noteId = -1L, noteTitle = "Presse-papiers")
        }
        val dest = destinationForKind(destKind)
        val input = when (artifact) {
            is CapturedArtifact.Image -> CaptureAttachmentInput(
                fileName = artifact.fileName,
                extension = artifact.extension,
                bytes = artifact.pngBytes,
                caption = caption,
            )
            is CapturedArtifact.Video -> CaptureAttachmentInput(
                fileName = artifact.fileName,
                extension = artifact.extension,
                localFilePath = artifact.localPath,
                caption = caption,
            )
        }
        val res = noteWriter.writeMediaCapture(dest, input, caption)
        if (res is CaptureWriteResult.Saved) {
            if (artifact is CapturedArtifact.Video) {
                runCatching { File(artifact.localPath).delete() }
            }
            flushDriveInBackground()
        }
        return res
    }

    private fun flushDriveInBackground() {
        val sync = driveSync ?: return
        scope.launch(Dispatchers.IO) {
            runCatching { sync.flush() }
        }
    }

    private suspend fun saveArtifactToFile(
        artifact: CapturedArtifact,
        parentWindow: java.awt.Window?,
        ownerWindowTitle: String = "Aperçu capture",
    ): Boolean {
        val baseName = artifact.fileName.substringBeforeLast('.').ifBlank { "capture" }
        val platformSettings = parentWindow?.let { FileKitPlatformSettings(it) }
        val saved = try {
            platform.setOverlayModalChildActive(ownerWindowTitle, true)
            when (artifact) {
                is CapturedArtifact.Image -> FileKit.saveFile(
                    bytes = artifact.pngBytes,
                    baseName = baseName,
                    extension = artifact.extension,
                    initialDirectory = null,
                    platformSettings = platformSettings,
                )
                is CapturedArtifact.Video -> {
                    val target = FileKit.saveFile(
                        bytes = null,
                        baseName = baseName,
                        extension = artifact.extension,
                        initialDirectory = null,
                        platformSettings = platformSettings,
                    )
                    if (target != null) {
                        val copied = withContext(Dispatchers.IO) {
                            runCatching {
                                File(artifact.localPath).copyTo(target.file, overwrite = true)
                                true
                            }.getOrDefault(false)
                        }
                        if (!copied) null else target
                    } else null
                }
            }
        } finally {
            platform.setOverlayModalChildActive(ownerWindowTitle, false)
        }
        if (saved != null) {
            showToast(-1L, "", "Fichier enregistré : ${saved.file.name}")
            return true
        }
        return false
    }

    internal fun openClipboardUrl(url: String) {
        val normalized = normalizePreviewUrl(url) ?: return
        _uiState.update { it.copy(popoverVisible = false, clipboardPaletteVisible = false) }
        val hadBgSession = backgroundSession.hasActiveSession
        backgroundSession.endForExternalApp()
        scope.launch(Dispatchers.IO) {
            if (!openClipboardExternalUrl(normalized) && hadBgSession) {
                platform.reactivatePreviousFrontApp()
            }
        }
    }

    internal fun revealClipboardFile(path: String) {
        _uiState.update { it.copy(popoverVisible = false, clipboardPaletteVisible = false) }
        val hadBgSession = backgroundSession.hasActiveSession
        backgroundSession.endForExternalApp()
        scope.launch(Dispatchers.IO) {
            if (!revealFileInFileManager(path) && hadBgSession) {
                platform.reactivatePreviousFrontApp()
            }
        }
    }

    private fun openExpandedClipboardPreview(entry: ClipboardEntry) {
        backgroundSession.onAuxiliaryOverlayOpening()
        _uiState.update {
            it.copy(
                popoverVisible = false,
                clipboardPaletteVisible = false,
                expandedClipboardEntry = entry,
            )
        }
    }

    private fun editClipboardImage(entry: ClipboardEntry) {
        if (entry.kind != ClipboardItemKind.IMAGE) return
        val imageFile = clipboardStore.imageFileOf(entry) ?: return
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val bytes = runCatching { imageFile.takeIf { it.isFile }?.readBytes() }.getOrNull()
                    ?: return@withContext null
                val dims = runCatching {
                    org.jetbrains.skia.Image.makeFromEncoded(bytes).use { it.width to it.height }
                }.getOrNull()
                val w = (dims?.first ?: entry.imageWidth).coerceAtLeast(1)
                val h = (dims?.second ?: entry.imageHeight).coerceAtLeast(1)
                val base = imageFile.nameWithoutExtension.ifBlank { "clipboard-${entry.createdAtMs}" }
                CapturedArtifact.Image(
                    pngBytes = bytes,
                    width = w,
                    height = h,
                    fileName = "$base.png",
                )
            } ?: return@launch
            _uiState.update {
                it.copy(
                    expandedClipboardEntry = null,
                    hudArtifact = null,
                    editingArtifact = loaded,
                )
            }
        }
    }

    private suspend fun saveClipboardImageToFile(
        entry: ClipboardEntry,
        parentWindow: java.awt.Window?,
    ): Boolean {
        val imageFile = clipboardStore.imageFileOf(entry) ?: return false
        val pngBytes = withContext(Dispatchers.IO) {
            runCatching { imageFile.takeIf { it.isFile }?.readBytes() }.getOrNull()
        } ?: return false
        val baseName = imageFile.nameWithoutExtension.ifBlank { "clipboard-${entry.createdAtMs}" }
        val platformSettings = parentWindow?.let { FileKitPlatformSettings(it) }
        val saved = try {
            platform.setOverlayModalChildActive("Aperçu presse-papiers étendu", true)
            FileKit.saveFile(
                bytes = pngBytes,
                baseName = baseName,
                extension = "png",
                initialDirectory = null,
                platformSettings = platformSettings,
            )
        } finally {
            platform.setOverlayModalChildActive("Aperçu presse-papiers étendu", false)
        }
        if (saved != null) {
            showToast(-1L, "", "Image enregistrée : ${saved.file.name}")
            return true
        }
        return false
    }

    private fun copyArtifactToClipboard(artifact: CapturedArtifact) {
        val cb = Toolkit.getDefaultToolkit().systemClipboard
        when (artifact) {
            is CapturedArtifact.Image -> {
                val ok = clipboardMonitor.runInternalClipboardWrite(expectedHash = null) {
                    copyPngToSystemClipboard(platform, artifact.pngBytes)
                }
                if (!ok) return
                clipboardMonitor.recordFromCaptureImage(artifact.pngBytes, artifact.width, artifact.height)
            }
            is CapturedArtifact.Video -> {
                val file = File(artifact.localPath)
                if (!file.isFile) return
                val expectedHash = "files:${file.absolutePath}"
                val ok = clipboardMonitor.runInternalClipboardWrite(expectedHash = expectedHash) {
                    runCatching {
                        cb.setContents(object : Transferable {
                            override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
                            override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
                            override fun getTransferData(flavor: DataFlavor): Any =
                                if (flavor == DataFlavor.javaFileListFlavor) listOf(file) else throw UnsupportedFlavorException(flavor)
                        }, null)
                    }.isSuccess
                }
                if (!ok) return
                clipboardMonitor.recordFromCaptureFiles(listOf(file.absolutePath))
            }
        }
    }

    private fun copyTextToClipboard(text: String) {
        val expectedHash = if (text.isNotEmpty()) "txt:${text.hashCode()}:${text.length}" else null
        val ok = clipboardMonitor.runInternalClipboardWrite(expectedHash = expectedHash) {
            runCatching {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
            }.isSuccess
        }
        if (ok && text.isNotEmpty()) {
            clipboardMonitor.recordFromCaptureText(text)
        }
    }

    private fun copyClipboardEntryOnly(entry: ClipboardEntry, plainTextOnly: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            if (clipboardMonitor.restoreToClipboard(entry, plainTextOnly, pasteImmediately = false)) {
                showToast(-1L, "Presse-papiers", "Copié dans le presse-papiers")
            }
        }
    }

    private fun insertClipboardEntryAtCursor(entry: ClipboardEntry, plainTextOnly: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            when (clipboardMonitor.restoreAndPasteAtCursor(entry, plainTextOnly)) {
                ClipboardPasteResult.Pasted -> Unit
                ClipboardPasteResult.CopiedNeedsAccessibility -> {
                    DesktopAutoType.requestMacAccessibilityPermission()
                    showToast(
                        -1L,
                        "Presse-papiers",
                        "Copié — autorisez Noteelus dans Accessibilité pour écrire au curseur",
                    )
                }
                ClipboardPasteResult.CopiedOnly ->
                    showToast(-1L, "Presse-papiers", "Copié dans le presse-papiers")
                ClipboardPasteResult.Failed ->
                    showToast(-1L, "Presse-papiers", "Impossible d’écrire cet élément")
            }
        }
    }

    private fun openLocalTranslator(initialText: String = "", autoRun: Boolean = false) {
        backgroundSession.onAuxiliaryOverlayOpening()
        _uiState.update {
            it.copy(
                popoverVisible = false,
                clipboardPaletteVisible = false,
                hudArtifact = null,
                translatorVisible = true,
                translatorInitialText = initialText,
                translatorAutoRun = autoRun,
            )
        }
    }

    private fun translateClipboardEntry(entry: ClipboardEntry) {
        when (entry.kind) {
            ClipboardItemKind.TEXT, ClipboardItemKind.URL -> {
                val txt = entry.text.orEmpty().trim()
                if (txt.isNotEmpty()) {
                    openLocalTranslator(txt, autoRun = true)
                }
            }
            ClipboardItemKind.IMAGE -> {
                scope.launch(Dispatchers.IO) {
                    val file = clipboardStore.imageFileOf(entry)
                    val bytes = runCatching { file?.readBytes() }.getOrNull()
                    if (bytes == null || bytes.isEmpty()) {
                        showToast(-1L, "", "Image introuvable")
                        return@launch
                    }
                    val extracted = LocalAiBridge.service.extractTextFromImage(bytes).getOrNull().orEmpty().trim()
                    if (extracted.isNotEmpty()) {
                        openLocalTranslator(extracted, autoRun = true)
                    } else {
                        showToast(-1L, "", "Aucun texte détecté dans l'image")
                    }
                }
            }
            ClipboardItemKind.FILES -> Unit
        }
    }

    private fun ocrAndTranslateScreenshot(artifact: CapturedArtifact.Image) {
        _uiState.update { it.copy(hudArtifact = null) }
        scope.launch(Dispatchers.IO) {
            val extracted = LocalAiBridge.service.extractTextFromImage(artifact.pngBytes).getOrNull().orEmpty().trim()
            if (extracted.isNotEmpty()) {
                openLocalTranslator(extracted, autoRun = true)
            } else {
                showToast(-1L, "", "Aucun texte détecté dans la capture")
                endBackgroundCaptureIfIdle()
            }
        }
    }

    private fun sendClipboardEntryToNoteelus(entry: ClipboardEntry) {
        scope.launch {
            val dest = settings.currentDestination()
            val res = when (entry.kind) {
                ClipboardItemKind.TEXT, ClipboardItemKind.URL ->
                    noteWriter.writeTextCapture(
                        destination = dest,
                        text = entry.text.orEmpty(),
                        sourceUrl = if (entry.kind == ClipboardItemKind.URL) entry.text else null,
                    )
                ClipboardItemKind.IMAGE -> {
                    val file = clipboardStore.imageFileOf(entry)
                    if (file == null) CaptureWriteResult.Error("Image introuvable")
                    else noteWriter.writeMediaCapture(
                        destination = dest,
                        attachment = CaptureAttachmentInput(
                            fileName = file.name,
                            extension = "png",
                            bytes = file.readBytes(),
                        ),
                    )
                }
                ClipboardItemKind.FILES ->
                    noteWriter.writeTextCapture(dest, entry.filePaths.joinToString("\n"))
            }
            when (res) {
                is CaptureWriteResult.Saved -> showToast(res.noteId, res.noteTitle, "Ajouté à ${res.noteTitle}")
                is CaptureWriteResult.RequiresAppUnlock,
                is CaptureWriteResult.RequiresVaultUnlock -> {
                    openMainWindowCleanly()
                    noteeManager.triggerNoteeSnackBar(NativeText.StringText("Déverrouillez Noteelus pour enregistrer cette capture"))
                }
                is CaptureWriteResult.Error ->
                    noteeManager.triggerNoteeSnackBar(NativeText.StringText(res.message))
            }
        }
    }

    private fun showToast(
        noteId: Long,
        noteTitle: String,
        summary: String,
        editableArtifact: CapturedArtifact? = null,
    ) {
        toastDismissJob?.cancel()
        toastHovered = false
        backgroundSession.onAuxiliaryOverlayOpening()
        _uiState.update { it.copy(silentToast = SilentCaptureToast(noteId, noteTitle, summary, editableArtifact)) }
        toastDismissJob = scope.launch {
            delay(if (editableArtifact != null) 5_000L else 4_000L)
            while (toastHovered) {
                delay(200L)
                if (!toastHovered) delay(1_000L)
            }
            _uiState.update { it.copy(silentToast = null) }
            endBackgroundCaptureIfIdle()
        }
    }

    internal fun dismissSilentToast() {
        toastDismissJob?.cancel()
        toastHovered = false
        cancelVideoCountdown(endBgIfIdle = false)
        _uiState.update { it.copy(silentToast = null) }
        endBackgroundCaptureIfIdle()
    }

    internal fun editFromSilentToast(artifact: CapturedArtifact) {
        toastDismissJob?.cancel()
        toastHovered = false
        backgroundSession.onAuxiliaryOverlayOpening()
        _uiState.update { it.copy(silentToast = null, editingArtifact = artifact) }
    }

    private fun destinationForKind(kind: CaptureDestinationKind): CaptureDestination = when (kind) {
        CaptureDestinationKind.INBOX -> CaptureDestination.Inbox
        CaptureDestinationKind.ACTIVE_NOTE -> CaptureDestination.ActiveNote
        CaptureDestinationKind.SPECIFIC_NOTE -> settings.defaultDestinationNoteId?.let { CaptureDestination.SpecificNote(it) } ?: CaptureDestination.Inbox
        CaptureDestinationKind.NEW_NOTE -> CaptureDestination.NewNote()
        CaptureDestinationKind.CLIPBOARD -> CaptureDestination.Inbox
    }

    // ---- DesktopCaptureController implementation ----

    override fun setTrayEnabled(enabled: Boolean) {
        settings.trayEnabled = enabled
        syncTray()
        publishSettingsSnapshot()
    }

    override fun setCloseToTray(enabled: Boolean) {
        settings.closeToTray = enabled
        publishSettingsSnapshot()
    }

    override fun setLaunchAtStartup(enabled: Boolean) {
        if (autoStart.isSupported()) {
            val applied = autoStart.setEnabled(enabled)
            settings.launchAtStartup = if (applied) enabled else autoStart.isEnabled()
        } else {
            settings.launchAtStartup = enabled
        }
        if (settings.launchAtStartup && !settings.trayEnabled) {
            settings.trayEnabled = true
            syncTray()
        }
        publishSettingsSnapshot()
    }

    override fun setDefaultDestination(kind: CaptureDestinationKind, noteId: Long?) {
        settings.defaultDestinationKind = kind
        if (noteId != null) settings.defaultDestinationNoteId = noteId
        publishSettingsSnapshot()
    }

    override fun setDirectSilentSave(enabled: Boolean) {
        settings.directSilentSave = enabled
        publishSettingsSnapshot()
    }

    override fun setShowCrosshair(enabled: Boolean) {
        settings.showCrosshair = enabled
        publishSettingsSnapshot()
    }

    override fun setVideoFormat(format: CaptureVideoFormat) {
        settings.videoFormat = format
        publishSettingsSnapshot()
    }

    override fun setVideoQuality(quality: CaptureVideoQuality) {
        settings.videoQuality = quality
        publishSettingsSnapshot()
    }

    override fun setVideoFps(fps: Int) {
        settings.videoFps = fps
        publishSettingsSnapshot()
    }

    override fun setVideoAudioSource(source: CaptureAudioSource) {
        settings.videoAudioSource = source
        publishSettingsSnapshot()
    }

    override fun setCaptureClicks(enabled: Boolean) {
        settings.captureClicks = enabled
        publishSettingsSnapshot()
    }

    override fun setCaptureKeystrokes(enabled: Boolean) {
        settings.captureKeystrokes = enabled
        publishSettingsSnapshot()
    }

    override fun setRecordCamera(enabled: Boolean) {
        settings.recordCamera = enabled
        if (enabled && isMacOs) {
            platform.requestCameraPermission()
        }
        publishSettingsSnapshot()
    }

    override fun requestCameraPermissionIfNeeded() {
        if (isMacOs) {
            platform.requestCameraPermission()
        }
    }

    override fun setClipboardEnabled(enabled: Boolean) {
        settings.clipboardEnabled = enabled
        publishSettingsSnapshot()
    }

    override fun setClipboardPaused(paused: Boolean) {
        settings.clipboardPaused = paused
        publishSettingsSnapshot()
    }

    override fun setClipboardMaxItems(maxItems: Int) {
        settings.clipboardMaxItems = maxItems
        clipboardStore.enforceLimit()
        publishSettingsSnapshot()
    }

    override fun setClipboardHideWhenLocked(hide: Boolean) {
        settings.clipboardHideWhenLocked = hide
        publishSettingsSnapshot()
    }

    override fun setClipboardExcludedApps(appsCsv: String) {
        settings.clipboardExcludedApps = appsCsv
        publishSettingsSnapshot()
    }

    override fun clearClipboardHistory() {
        clipboardStore.clearUnpinned()
        publishSettingsSnapshot()
    }

    override fun setLinkedNoteEnabled(enabled: Boolean) {
        settings.linkedNoteEnabled = enabled
        publishSettingsSnapshot()
    }

    override fun setLinkedNoteId(noteId: Long?) {
        settings.linkedNoteId = noteId
        publishSettingsSnapshot()
    }

    override fun setLinkedNoteNewestFirst(newestFirst: Boolean) {
        settings.linkedNoteNewestFirst = newestFirst
        publishSettingsSnapshot()
    }

    override fun setLinkedNoteIncludeSourceApp(include: Boolean) {
        settings.linkedNoteIncludeSourceApp = include
        publishSettingsSnapshot()
    }

    override fun setLinkedNoteIncludeImages(include: Boolean) {
        settings.linkedNoteIncludeImages = include
        publishSettingsSnapshot()
    }

    override fun setShortcut(action: CaptureShortcutAction, enabled: Boolean, keyCode: Int, modifiersMask: Int) {
        isShortcutRecording = false
        DesktopCaptureBridge.setShortcutRecording(false)
        settings.setShortcut(action, enabled, keyCode, modifiersMask)
        syncHotkeys()
        publishSettingsSnapshot()
    }

    override fun resetShortcutsToDefaults() {
        isShortcutRecording = false
        DesktopCaptureBridge.setShortcutRecording(false)
        settings.resetShortcuts()
        syncHotkeys()
        publishSettingsSnapshot()
    }

    override fun setShortcutRecording(active: Boolean) {
        isShortcutRecording = active
        DesktopCaptureBridge.setShortcutRecording(active)
        if (active) hotkeyRegistry.setBindings(emptyList()) else syncHotkeys()
    }

    override fun resolveShortcutKeyCode(nativeKeyEvent: Any?): Int? {
        val awtEvent = nativeKeyEvent as? AwtKeyEvent ?: return null
        return DesktopGlobalHotkeyRegistry.resolveAwtShortcutKeyCode(awtEvent)
    }

    @Composable
    fun HostOverlays(appearance: UserPreferencesEntity) {
        val state by uiState.collectAsState()
        val recState by videoService.state.collectAsState()
        val settingsSnapshot by DesktopCaptureBridge.settingsFlow.collectAsState()
        val clipboardEntries by clipboardStore.entriesFlow.collectAsState()
        val lockState by (appLock?.state ?: MutableStateFlow(com.melanoxy.noteelus.data.notes.lock.AppLockState())).collectAsState()
        val isLockedHidden = settingsSnapshot.clipboardHideWhenLocked && lockState.isLocked

        DesktopTrayPopoverWindow(
            visible = state.popoverVisible,
            initialTab = state.popoverTab,
            anchorRect = state.popoverAnchor,
            isRecording = recState.isRecording,
            recordingSeconds = recState.elapsedSeconds,
            isLockedHidden = isLockedHidden,
            settingsSnapshot = settingsSnapshot,
            clipboardStore = clipboardStore,
            appearance = appearance,
            onDismiss = { dismissPopover(fromFocusLoss = false) },
            onFocusLostDismiss = { dismissPopover(fromFocusLoss = true) },
            onOpenMainWindow = ::openMainWindowCleanly,
            onOpenSettings = {
                openMainWindowCleanly()
                onOpenSettings()
            },
            onQuitApp = {
                _uiState.update { it.copy(popoverVisible = false) }
                onQuitApp()
            },
            onSelectDestination = { kind -> setDefaultDestination(kind, null) },
            onTogglePostCapturePreview = { show -> setDirectSilentSave(!show) },
            onTriggerAction = ::triggerCapture,
            onTriggerOcr = { triggerOcrCapture() },
            onStopRecording = ::stopActiveVideoRecording,
            onCopyClipboard = ::copyClipboardEntryOnly,
            onInsertClipboardAtCursor = ::insertClipboardEntryAtCursor,
            onSendClipboardToNoteelus = ::sendClipboardEntryToNoteelus,
            onTranslateClipboard = ::translateClipboardEntry,
            onOpenTranslator = { openLocalTranslator() },
            onToggleClipboardPaused = { setClipboardPaused(!settings.clipboardPaused) },
            onOpenClipboardUrl = ::openClipboardUrl,
            onExpandClipboardEntry = ::openExpandedClipboardPreview,
            onRevealClipboardFile = ::revealClipboardFile,
            onConfigureWindow = { platform.configureOverlayWindow("Noteelus Tray", isScreenOverlay = false) },
            onConfigurePreviewWindow = { platform.configureOverlayWindow("Aperçu presse-papiers", isScreenOverlay = false) },
            onRegisterOutsideClick = { cb -> platform.registerOutsideClickDismiss("Noteelus Tray", cb) },
            semanticSearch = clipboardSemanticSearch,
        )

        DesktopClipboardPaletteWindow(
            visible = state.clipboardPaletteVisible,
            isLockedHidden = isLockedHidden,
            isPaused = settingsSnapshot.clipboardPaused,
            linkedNoteTitle = if (settingsSnapshot.linkedNoteEnabled) settingsSnapshot.linkedNoteTitle else null,
            store = clipboardStore,
            appearance = appearance,
            onDismiss = {
                _uiState.update { it.copy(clipboardPaletteVisible = false) }
                endBackgroundCaptureIfIdle()
            },
            onCopyEntry = ::copyClipboardEntryOnly,
            onInsertAtCursor = ::insertClipboardEntryAtCursor,
            onSendToNoteelus = ::sendClipboardEntryToNoteelus,
            onTranslateEntry = ::translateClipboardEntry,
            onTogglePaused = { setClipboardPaused(!settings.clipboardPaused) },
            onUnlockApp = ::openMainWindowCleanly,
            onOpenClipboardUrl = ::openClipboardUrl,
            onExpandClipboardEntry = ::openExpandedClipboardPreview,
            onRevealClipboardFile = ::revealClipboardFile,
            onConfigurePreviewWindow = { platform.configureOverlayWindow("Aperçu presse-papiers", isScreenOverlay = false) },
            onRegisterOutsideClick = { cb -> platform.registerOutsideClickDismiss("Noteelus Presse-papiers", cb) },
            semanticSearch = clipboardSemanticSearch,
        )

        val liveExpandedEntry = if (isLockedHidden) {
            null
        } else {
            state.expandedClipboardEntry?.let { cur ->
                clipboardEntries.firstOrNull { it.id == cur.id } ?: cur
            }
        }
        DesktopClipboardExpandedPreviewWindow(
            entry = liveExpandedEntry,
            imageFileOf = clipboardStore::imageFileOf,
            appearance = appearance,
            onOpenUrl = { url -> scope.launch(Dispatchers.IO) { openClipboardExternalUrl(url) } },
            onRevealFile = { path -> scope.launch(Dispatchers.IO) { revealFileInFileManager(path) } },
            onCopyEntry = { entry, plain ->
                scope.launch(Dispatchers.IO) {
                    if (clipboardMonitor.restoreToClipboard(entry, plain, pasteImmediately = false)) {
                        showToast(-1L, "Presse-papiers", "Copié dans le presse-papiers")
                    }
                }
            },
            onSendToNoteelus = ::sendClipboardEntryToNoteelus,
            onSaveImageToFile = ::saveClipboardImageToFile,
            onEditImage = ::editClipboardImage,
            onTogglePin = { entry -> clipboardStore.togglePin(entry.id) },
            onConfigureWindow = { platform.configureOverlayWindow("Aperçu presse-papiers étendu", isScreenOverlay = false) },
            onDismiss = {
                _uiState.update { it.copy(expandedClipboardEntry = null) }
                endBackgroundCaptureIfIdle()
            },
        )

        DesktopQuickTextCaptureWindow(
            visible = state.quickTextVisible,
            hiddenForOcr = state.quickTextHiddenForOcr,
            initialText = state.quickTextInitial,
            pendingOcrText = state.pendingQuickTextOcr,
            onConsumePendingOcrText = {
                _uiState.update { it.copy(pendingQuickTextOcr = null) }
            },
            initialDestKind = settingsSnapshot.defaultDestinationKind,
            appearance = appearance,
            appLock = appLock,
            vault = vault,
            onPrefillSelection = {
                withContext(Dispatchers.IO) { DesktopAutoType.copySelectionFromPreviousTarget() }
            },
            onPickOcrRegion = { triggerOcrCapture(fromQuickText = true) },
            onTranslateText = { text -> openLocalTranslator(text, autoRun = true) },
            onSave = { title, body, destKind ->
                if (destKind == CaptureDestinationKind.CLIPBOARD) {
                    val content = if (title.isNotBlank()) "$title\n$body" else body
                    copyTextToClipboard(content)
                    showToast(-1L, "", "Copié dans le presse-papiers")
                    CaptureWriteResult.Saved(-1L, "Presse-papiers")
                } else {
                    val res = noteWriter.writeTextCapture(destinationForKind(destKind), body, title = title)
                    if (res is CaptureWriteResult.Saved) {
                        flushDriveInBackground()
                        showToast(res.noteId, res.noteTitle, "Note rapide enregistrée")
                    }
                    res
                }
            },
            onDismiss = {
                _uiState.update {
                    it.copy(
                        quickTextVisible = false,
                        quickTextHiddenForOcr = false,
                        pendingQuickTextOcr = null,
                    )
                }
                endBackgroundCaptureIfIdle()
            },
            onConfigureWindow = { platform.configureOverlayWindow("Capture texte Noteelus", isScreenOverlay = false) },
        )

        val purpose = state.selectorPurpose
        DesktopRegionSelectorOverlay(
            visible = purpose != null,
            purpose = purpose ?: CaptureOverlayPurpose.SCREENSHOT,
            windows = state.selectorWindows,
            screens = state.selectorScreens,
            initialActiveScreenIndex = state.selectorInitialActiveScreen,
            initialVideoFormat = settingsSnapshot.videoFormat,
            initialAudioSource = settingsSnapshot.videoAudioSource,
            showCrosshair = settingsSnapshot.showCrosshair,
            appearance = appearance,
            onConfigureScreenWindow = { title, bounds ->
                platform.configureScreenOverlayWindow(
                    title,
                    bounds.x.toDouble(),
                    bounds.y.toDouble(),
                    bounds.width.toDouble(),
                    bounds.height.toDouble(),
                )
            },
            onSelected = { sel ->
                if (purpose != null) onRegionSelected(purpose, sel)
            },
            onCancel = ::cancelSelector,
        )

        DesktopScrollCaptureOverlay(
            region = state.scrollRegion,
            platform = platform,
            appearance = appearance,
            onFinished = { pngBytes ->
                _uiState.update { it.copy(scrollRegion = null) }
                scope.launch(Dispatchers.IO) {
                    try {
                        val dims = decodePngDimensions(pngBytes)
                        if (dims != null) {
                            val artifact = CapturedArtifact.Image(
                                pngBytes = pngBytes,
                                width = dims.first,
                                height = dims.second,
                                fileName = "scroll-${System.currentTimeMillis()}.png",
                                isScrollCapture = true,
                            )
                            presentCapturedArtifact(artifact)
                        } else {
                            showToast(-1L, "", "Capture défilante impossible")
                        }
                    } finally {
                        endBackgroundCaptureIfIdle()
                    }
                }
            },
            onCancel = {
                _uiState.update { it.copy(scrollRegion = null) }
                endBackgroundCaptureIfIdle()
            },
        )

        DesktopVideoCountdownOverlay(
            state = state.videoCountdown,
            appearance = appearance,
            onCancel = ::cancelVideoCountdown,
            onConfigureWindow = { platform.configureOverlayWindow(VIDEO_COUNTDOWN_WINDOW_TITLE, isScreenOverlay = false) },
        )

        DesktopVideoRecorderBar(
            state = recState,
            appearance = appearance,
            onTogglePause = videoService::togglePause,
            onToggleMicMute = videoService::toggleMicMute,
            onToggleCamera = videoService::toggleCameraHidden,
            onStop = ::stopActiveVideoRecording,
            onCancel = {
                videoService.cancel { endBackgroundCaptureIfIdle() }
            },
            onConfigureWindow = { platform.configureOverlayWindow("Enregistrement Noteelus", isScreenOverlay = false) },
        )

        val hudSpecificNoteTitle = settingsSnapshot.defaultDestinationNoteId?.let { id ->
            settingsSnapshot.availableNotes.firstOrNull { it.noteId == id }?.title?.takeIf { it.isNotBlank() }
        }
        DesktopPostCaptureHudWindow(
            artifact = state.hudArtifact,
            initialDestKind = settingsSnapshot.defaultDestinationKind,
            specificNoteTitle = hudSpecificNoteTitle,
            alreadyInClipboard = settingsSnapshot.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD,
            appearance = appearance,
            appLock = appLock,
            vault = vault,
            onSave = { artifact, destKind, caption ->
                saveCapturedArtifact(artifact, destKind, caption)
            },
            onSaveToFile = { artifact, parentWindow ->
                saveArtifactToFile(artifact, parentWindow)
            },
            onCopy = { artifact ->
                scope.launch(Dispatchers.IO) { copyArtifactToClipboard(artifact) }
            },
            onEdit = { artifact ->
                backgroundSession.onAuxiliaryOverlayOpening()
                _uiState.update { it.copy(hudArtifact = null, editingArtifact = artifact) }
            },
            onOcrTranslate = { imgArtifact ->
                ocrAndTranslateScreenshot(imgArtifact)
            },
            onDismiss = {
                val dismissedVideo = _uiState.value.hudArtifact as? CapturedArtifact.Video
                _uiState.update { it.copy(hudArtifact = null) }
                deleteUnusedCapturedVideoAsync(dismissedVideo)
                endBackgroundCaptureIfIdle()
            },
            onConfigureWindow = { platform.configureOverlayWindow("Aperçu capture", isScreenOverlay = false) },
        )

        DesktopAnnotationEditorWindow(
            artifact = state.editingArtifact,
            hiddenForSubCapture = state.editingHiddenForSubCapture,
            pendingOverlayImage = state.pendingEditorOverlay,
            onConsumePendingOverlay = { _uiState.update { it.copy(pendingEditorOverlay = null) } },
            onRequestAddScreenshot = { launchEditorOverlaySubCapture() },
            appearance = appearance,
            mediaEditorEngine = mediaEditorEngine,
            videoPlayer = videoPlayer,
            storage = storage,
            vaultState = vault?.state,
            onSaveImageToFile = { renderedArtifact, parentWindow ->
                saveArtifactToFile(
                    artifact = renderedArtifact,
                    parentWindow = parentWindow,
                    ownerWindowTitle = "Annoter la capture",
                )
            },
            onApplyImage = { newPng, w, h ->
                val cur = state.editingArtifact as? CapturedArtifact.Image
                val updated = CapturedArtifact.Image(
                    pngBytes = newPng,
                    width = w,
                    height = h,
                    fileName = cur?.fileName ?: "edited-${System.currentTimeMillis()}.png",
                    isScrollCapture = cur?.isScrollCapture ?: false,
                )
                if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD) {
                    scope.launch(Dispatchers.IO) { copyArtifactToClipboard(updated) }
                }
                _uiState.update {
                    it.copy(
                        editingArtifact = null,
                        editingHiddenForSubCapture = false,
                        pendingEditorOverlay = null,
                        hudArtifact = updated,
                    )
                }
            },
            onApplyVideo = { newPath ->
                val cur = (_uiState.value.editingArtifact as? CapturedArtifact.Video)
                    ?: (state.editingArtifact as? CapturedArtifact.Video)
                val updated = CapturedArtifact.Video(
                    localPath = newPath,
                    durationSeconds = cur?.durationSeconds ?: 0,
                    isGif = cur?.isGif ?: false,
                    fileName = File(newPath).name,
                )
                if (settings.defaultDestinationKind == CaptureDestinationKind.CLIPBOARD) {
                    scope.launch(Dispatchers.IO) { copyArtifactToClipboard(updated) }
                }
                _uiState.update { it.copy(editingArtifact = null, hudArtifact = updated) }
                if (cur != null && cur.localPath != newPath) {
                    deleteUnusedCapturedVideoAsync(cur)
                }
            },
            onConfigureWindow = { title -> platform.configureOverlayWindow(title, isScreenOverlay = false) },
            onDismiss = {
                val dismissedVideo = _uiState.value.editingArtifact as? CapturedArtifact.Video
                _uiState.update {
                    it.copy(
                        editingArtifact = null,
                        editingHiddenForSubCapture = false,
                        pendingEditorOverlay = null,
                    )
                }
                deleteUnusedCapturedVideoAsync(dismissedVideo)
                endBackgroundCaptureIfIdle()
            },
        )

        DesktopWebClipDialog(
            visible = state.webClipVisible,
            initialUrl = state.webClipUrl,
            initialTitle = state.webClipTitle,
            initialDestKind = settingsSnapshot.defaultDestinationKind,
            appearance = appearance,
            appLock = appLock,
            vault = vault,
            onClipArticleOrBookmark = { url, title, mode, destKind ->
                if (destKind == CaptureDestinationKind.CLIPBOARD) {
                    val clipText = if (title.isNotBlank()) "[$title]($url)" else url
                    copyTextToClipboard(clipText)
                    showToast(-1L, "", "Copié dans le presse-papiers")
                    CaptureWriteResult.Saved(-1L, "Presse-papiers")
                } else {
                    val res = webClipService.clipArticleOrBookmark(url, title, mode, destinationForKind(destKind))
                    if (res is CaptureWriteResult.Saved) {
                        flushDriveInBackground()
                        showToast(res.noteId, res.noteTitle, "Webclip enregistré")
                    }
                    res
                }
            },
            onSelectEaselRegion = { url, title, destKind ->
                _uiState.update {
                    it.copy(
                        webClipVisible = false,
                        pendingEaselUrl = url,
                        pendingEaselTitle = title,
                        pendingEaselDestKind = destKind,
                    )
                }
                launchSelector(
                    purpose = CaptureOverlayPurpose.WEBCLIP_EASEL,
                    waitForWindowDismiss = true,
                    explicitDismissTitle = "Noteelus Webclip",
                )
            },
            onConfigureWindow = { platform.configureOverlayWindow("Noteelus Webclip", isScreenOverlay = false) },
            onDismiss = {
                _uiState.update { it.copy(webClipVisible = false) }
                endBackgroundCaptureIfIdle()
            },
        )

        DesktopLocalTranslatorWindow(
            visible = state.translatorVisible,
            initialText = state.translatorInitialText,
            autoTranslateOnOpen = state.translatorAutoRun,
            appearance = appearance,
            onSaveAsNote = { title, body ->
                scope.launch {
                    val dest = destinationForKind(CaptureDestinationKind.NEW_NOTE)
                    val res = noteWriter.writeTextCapture(dest, body, title = title)
                    if (res is CaptureWriteResult.Saved) {
                        flushDriveInBackground()
                        showToast(res.noteId, res.noteTitle, "Traduction enregistrée")
                    }
                }
            },
            onDismiss = {
                _uiState.update {
                    it.copy(
                        translatorVisible = false,
                        translatorInitialText = "",
                        translatorAutoRun = false,
                    )
                }
                endBackgroundCaptureIfIdle()
            },
            onConfigureWindow = { platform.configureOverlayWindow("Traducteur local Noteelus", isScreenOverlay = false) },
        )

        DesktopSilentToastWindow(
            toast = state.silentToast,
            appearance = appearance,
            onOpenNote = { noteId ->
                toastDismissJob?.cancel()
                toastHovered = false
                _uiState.update { it.copy(silentToast = null) }
                openMainWindowCleanly()
                scope.launch { noteRepository.openNoteAcrossSpaces(noteId) }
            },
            onEdit = ::editFromSilentToast,
            onHoverChanged = { hovered ->
                toastHovered = hovered
            },
            onDismiss = ::dismissSilentToast,
            onConfigureWindow = { platform.configureOverlayWindow("Noteelus Toast", isScreenOverlay = false) },
        )
    }
}
