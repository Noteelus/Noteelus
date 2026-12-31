package com.melanoxy.noteelus

import androidx.compose.runtime.RememberObserver
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.designsystem.window.LocalWindowClass
import com.melanoxy.noteelus.core.designsystem.window.ProvideWindowClass
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.platform.CrashAutoSendOutcome
import com.melanoxy.noteelus.core.platform.CrashEventReporter
import com.melanoxy.noteelus.core.platform.ExternalFileOpenQueue
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.buildGitHubCrashIssueUrl
import com.melanoxy.noteelus.core.platform.clearPendingCrashReport
import com.melanoxy.noteelus.core.platform.formatCrashReportMarkdown
import com.melanoxy.noteelus.core.platform.readPendingCrashReport
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.feature.tiny.TinyExternalSession
import com.melanoxy.noteelus.feature.tiny.TinyNoteelusScreen
import com.melanoxy.noteelus.feature.tiny.TinyUnsavedCloseDialog
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogHost
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.designsystem.theme.SystemAppearance
import com.melanoxy.noteelus.core.designsystem.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.core.designsystem.theme.behindTheNavigationBar
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.LocalNoteeAnimatesGifs
import androidx.compose.runtime.LaunchedEffect
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.update.AppUpdateState
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.AvailableUpdate
import com.melanoxy.noteelus.data.update.isReadyToInstallManual
import com.melanoxy.noteelus.data.update.isReadyToRestart
import com.melanoxy.noteelus.feature.shell.space.LanTransferCards
import com.melanoxy.noteelus.data.lan.LanDirectTransferService
import com.melanoxy.noteelus.feature.shell.update.AppUpdateBanner
import com.melanoxy.noteelus.feature.shell.update.AppUpdateBannerHostState
import com.melanoxy.noteelus.feature.shell.update.AppUpdateDialog
import com.melanoxy.noteelus.feature.shell.update.LocalAppUpdateBannerHost
import com.melanoxy.noteelus.feature.shell.update.LocalAppUpdater
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.feature.settings.CrashReportDialog
import com.melanoxy.noteelus.core.common.getAppVersion
import androidx.compose.material.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.melanoxy.noteelus.data.drive.DriveSync
import androidx.navigation.compose.rememberNavController
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.AppLockState
import com.melanoxy.noteelus.core.designsystem.utils.KeptScroll
import com.melanoxy.noteelus.core.designsystem.utils.BackAtTheRootLeaves
import com.melanoxy.noteelus.core.designsystem.utils.LocalKeptScroll
import com.melanoxy.noteelus.feature.shell.lock.LockScreen
import com.melanoxy.noteelus.feature.shell.lock.SetPasswordDialog
import com.melanoxy.noteelus.feature.settings.LockSettingsDialogHost
import kotlinx.coroutines.flow.MutableStateFlow
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictHost
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictQueue
import com.melanoxy.noteelus.feature.editor.drive.DriveExitSyncDialog
import com.melanoxy.noteelus.feature.shell.drive.ProvideDriveConflictQueue
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.common.getString
import kotlinx.coroutines.flow.filterNotNull
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.space_default_name
import com.melanoxy.noteelus.data.drive.DriveSyncProgress
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.platform.NoteeEvent
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.ObserveAsEvents
import com.melanoxy.noteelus.data.notes.services.keepTheLayout
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.core.common.asComposableString
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.components.NoteeLoadingSnackbar
import com.melanoxy.noteelus.core.designsystem.components.NoteeSnackbar
import com.melanoxy.noteelus.core.designsystem.components.NoteeSnackbarVisuals
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogSteps
import com.melanoxy.noteelus.app.navigation.AppNavigation
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.AppLanguageEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope

private lateinit var snackbarHostState: SnackbarHostState
private lateinit var noteeDialogBoxState: MutableState<NoteeDialogBoxStateItem?>

// Apart from App, so that a change of class composes this again and not the whole of it
@Composable
private fun ReportWindowClass(noteeManager: NoteeManager) {
    val windowClass = LocalWindowClass.current
    LaunchedEffect(noteeManager, windowClass) { noteeManager.setWindowClass(windowClass) }
}

@Composable
fun App(
    appConfiguration: AppConfiguration,
    // What a Back that nothing in the app takes does instead of closing it: a phone's Home
    onBackAtTheRoot: (() -> Unit)? = null,
    // Non-null while the desktop window waits on a Drive sync before closing: the action closes now
    onQuitWithoutWaitingForDrive: (() -> Unit)? = null,
    onCancelExit: (() -> Unit)? = null,
    exitSyncProgress: DriveSyncProgress? = null,
    exitSyncRemainingSeconds: Int? = null,
) {

    CompositionLocalProvider(
        LocalAppConfiguration provides appConfiguration
    ) {
        // Around everything that lays itself out: the window's class, under Réglages' « Mode tablette »
        val tabletSettings = currentKoinScope().getOrNull<TabletSettings>()
            ?: remember { TabletSettings(InMemoryDeviceSettings()) }
        val tabletMode by tabletSettings.mode.collectAsState()
        ProvideWindowClass(tabletMode) {
        // First, so that every other Back handler of the app comes before it
        BackAtTheRootLeaves(onBackAtTheRoot)

        // ---- DI -----
        val noteeManager = currentKoinScope().get<NoteeManager>()
        ReportWindowClass(noteeManager)
        val noteRepository = currentKoinScope().get<NoteRepository>()
        val userPreferencesRepository = currentKoinScope().get<UserPreferencesRepository>()
        val driveSync = currentKoinScope().get<DriveSync>()
        val sharedDriveService = currentKoinScope().getOrNull<com.melanoxy.noteelus.data.drive.SharedDriveService>()
        val lanSpaceService = currentKoinScope().getOrNull<com.melanoxy.noteelus.data.lan.LanSpaceService>()
        // Eagerly resolve so directIncomingHandler is registered before any ViewModel mounts.
        currentKoinScope().getOrNull<com.melanoxy.noteelus.data.lan.LanDirectTransferService>()
        val comicLanManager = currentKoinScope().getOrNull<com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager>()
        LaunchedEffect(comicLanManager) {
            comicLanManager?.startFromPreferences()
        }
        // Absent from a test's graph that does not need it: the app is then never locked
        val lockScope = currentKoinScope()
        val appLock = lockScope.getOrNull<AppLock>()
        val containerVault = lockScope.getOrNull<ContainerVault>()
        val containerDialogs = lockScope.getOrNull<ContainerDialogs>()
        val appUpdater = lockScope.getOrNull<AppUpdater>()
        val lanDirectTransferService = lockScope.getOrNull<LanDirectTransferService>()
        val crashEventReporter = lockScope.getOrNull<CrashEventReporter>()
        val fileStorageManager = lockScope.getOrNull<FileStorageManager>()
        val externalFileOpenQueue = lockScope.getOrNull<ExternalFileOpenQueue>()
        val tinyExternalSession = lockScope.getOrNull<TinyExternalSession>()
        val filePicker = lockScope.getOrNull<FilePicker>()
        val noteFiles = lockScope.getOrNull<NoteFiles>()
        val focusManager = LocalFocusManager.current
        val uriHandler = LocalUriHandler.current
        val clipboardManager = LocalClipboardManager.current

        // The desktop opens in the layout it was left in (main() reads it before the window opens),
        // and keeps each change of it at once. A phone shows one view at a time: nothing is read
        // nor written for it. It keeps the compact flag every phone always had, from the setting
        // « Ouverture d'une note » that it never showed and that said Minimal: the editor's search
        // icon starts from it there
        LaunchedEffect(userPreferencesRepository) {
            if (platformIsDesktop()) keepTheLayout(userPreferencesRepository, noteeManager)
            else noteeManager.setIsOnMinimalistVersion(true)
        }

        var isLaunchNoteReady by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            initUserPreferences(userPreferencesRepository)
            val chosenSpace = noteRepository.ensureDefaultSpace(
                defaultName = getString(Res.string.space_default_name),
                preferredSpaceId = noteRepository.activeSpaceIdFlow.value ?: userPreferencesRepository.activeSpaceIdFlow.value,
                reopenLastNote = false,
            )
            launch {
                noteRepository.activeSpaceIdFlow
                    .filterNotNull()
                    .distinctUntilChanged()
                    .collect { userPreferencesRepository.setActiveSpaceId(it) }
            }
            // After the row above is there, so that its id is the one a setting writes to
            reopenTheLastNoteThenKeepTrackOfIt(userPreferencesRepository, noteRepository, chosenSpace) {
                isLaunchNoteReady = true
            }
        }

        snackbarHostState = remember { SnackbarHostState() }
        noteeDialogBoxState = remember { mutableStateOf(null) }
        // The lock of a container (§4): the pane and the editor let go of what they were typing
        // first, and once the key is gone the dialog open, which may be about one of its rows, goes.
        // Remembered rather than an effect, so that App composes nothing more for it
        val dialogState = noteeDialogBoxState
        remember(containerVault) { containerVault?.let { ListeningToLocks(it, focusManager, dialogState) } }

        // ---- GLOBAL EVENTS ----

        val coroutineScope = rememberCoroutineScope()
        val appScope = currentKoinScope().getOrNull<CoroutineScope>() ?: coroutineScope

        // Android can end the process right after ON_PAUSE, before ON_STOP comes. ON_STOP still
        // saves what changed after the pause, and a save with nothing new is skipped.
        // Started undispatched: on the way out a dispatched launch may never get to run
        fun flushOpenNote() {
            appScope.launch(start = CoroutineStart.UNDISPATCHED) {
                noteRepository.noteEditorSession.flush()
                launch { runCatching { driveSync.flush() } }
                launch { runCatching { sharedDriveService?.flushForExit() } }
                launch { runCatching { lanSpaceService?.flushForExit() } }
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { flushOpenNote() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            flushOpenNote()
            noteeManager.requestStopVideoPlayback()
        }

        // Drive: at launch, after an edit, now and then, and on return to the app. Off the main
        // thread, and nothing at all while Drive is not set up or signed in
        LaunchedEffect(driveSync) { driveSync.start() }
        LaunchedEffect(sharedDriveService) { sharedDriveService?.start() }
        LaunchedEffect(lanSpaceService) { lanSpaceService?.start() }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            coroutineScope.launch { driveSync.syncOnResume() }
            coroutineScope.launch { comicLanManager?.refreshOrReconnectOnResume() }
            appUpdater?.checkIfDue()
        }
        LaunchedEffect(appUpdater) {
            if (appUpdater == null) return@LaunchedEffect
            appUpdater.checkIfDue()
            while (true) {
                delay(60L * 60L * 1000L)
                appUpdater.checkIfDue()
            }
        }

        // The lock: the time away counts from when the window lost the focus or the app went to
        // the background. Sync above goes on while locked; what the owner typed is saved at once
        // The encrypted containers count their time away from the same moments
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
            appLock?.wentAway()
            containerVault?.wentAway()
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            appLock?.cameBack()
            containerVault?.cameBack()
        }
        val lockState by remember(appLock) { appLock?.state ?: MutableStateFlow(AppLockState()) }.collectAsState()
        var isUpdateDialogOpen by remember { mutableStateOf(false) }
        val isLockedLatest by rememberUpdatedState(lockState.isLocked)
        LaunchedEffect(appUpdater) {
            appUpdater?.openDialogRequests?.collect {
                if (!isLockedLatest) isUpdateDialogOpen = true
            }
        }
        var pendingCrashReport by remember { mutableStateOf<String?>(null) }
        var pendingCrashAutoSent by remember { mutableStateOf(false) }
        var checkedPendingCrash by remember { mutableStateOf(false) }
        LaunchedEffect(fileStorageManager, lockState.isLocked, crashEventReporter) {
            if (!lockState.isLocked && !checkedPendingCrash && fileStorageManager != null) {
                checkedPendingCrash = true
                val report = fileStorageManager.readPendingCrashReport()
                pendingCrashReport = report
                pendingCrashAutoSent = false
                if (report != null && crashEventReporter != null) {
                    appScope.launch {
                        val outcome = crashEventReporter.reportPendingCrashIfEnabled(report)
                        if (outcome == CrashAutoSendOutcome.Sent || outcome == CrashAutoSendOutcome.DuplicateToday) {
                            if (pendingCrashReport == report) {
                                pendingCrashAutoSent = true
                            }
                        }
                    }
                }
            }
        }
        // What the owner typed is saved as the lock comes on, and what the lock hides is closed: a
        // dialog or a message of the note must not be waiting behind it when the password is typed
        LaunchedEffect(lockState.isLocked) {
            if (lockState.isLocked) {
                flushOpenNote()
                noteeManager.requestStopPlayback()
                noteeDialogBoxState.value = null
                isUpdateDialogOpen = false
                if (pendingCrashReport != null) {
                    pendingCrashReport = null
                    pendingCrashAutoSent = false
                    checkedPendingCrash = false
                }
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
        // Where the screens were scrolled, kept above the lock for the same note to come back to.
        // Set while composing, before the lock takes the screens out
        val keptScroll = remember { KeptScroll() }
        keptScroll.isLocking = lockState.isLocked
        // The screens read what was kept while they compose, before this runs: what is left is stale
        LaunchedEffect(lockState.isLocked) { if (!lockState.isLocked) keptScroll.clear() }

        ObserveAsEvents(
            flow = noteeManager.eventFlow, snackbarHostState
        ) { noteeEvent ->

            observeEvent(noteeEvent, coroutineScope)
        }

        // The theme follows Réglages (or the active Space's accent override when set); until
        // settings are read, the app stays as it launched
        val appearance by remember(userPreferencesRepository) { userPreferencesRepository.userPreferencesFlow }
            .collectAsState(initial = UserPreferencesEntity())
        val activeSpace by remember(noteRepository) { noteRepository.activeSpaceFlow }
            .collectAsState(initial = null)
        // Above the lock and the language: made again under either, the screens would come back
        // with new ViewModels (a new empty note, Réglages closed) while the old ones, never
        // cleared, kept working on the note
        val navController = rememberNavController()
        AppLanguageEnvironment(appearance.language) {
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = activeSpace?.accentColor ?: appearance.accentColor,
        ) {

            // What colours text outside composition (the editor, the pane) follows the theme resolved here
            val appearanceState = currentKoinScope().get<AppearanceState>()
            val themeColors = Notee.colors
            LaunchedEffect(themeColors) { appearanceState.publish(themeColors) }
            SystemAppearance(themeMode = appearance.themeMode, isDark = themeColors.isDark)

            // On mobile (Android / iOS), absorb incoming external files directly into Tiny Noteelus
            // so users can read, edit, and accumulate tabs without unlocking the library first
            if (!platformIsDesktop() && externalFileOpenQueue != null && tinyExternalSession != null) {
                val pendingExternalFiles by externalFileOpenQueue.pendingFiles.collectAsState()
                LaunchedEffect(pendingExternalFiles) {
                    if (pendingExternalFiles.isNotEmpty()) {
                        val batch = pendingExternalFiles
                        tinyExternalSession.openFiles(batch)
                        externalFileOpenQueue.removeBatch(batch)
                    }
                }
            }
            val tinyState = if (!platformIsDesktop() && tinyExternalSession != null) {
                tinyExternalSession.state.collectAsState().value
            } else {
                null
            }
            var confirmCloseMobileTiny by remember { mutableStateOf(false) }

            // The window's Drive warning, outside this screen on the Mac, asks the same queue
            val driveConflictQueue = currentKoinScope().getOrNull<DriveConflictQueue>() ?: remember { DriveConflictQueue() }
            if (!platformIsDesktop() && tinyExternalSession != null && tinyState?.hasOpenTabs == true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .safeDrawingPadding(),
                ) {
                    val tinyComicOpener = remember(lockScope) {
                        lockScope.getOrNull<com.melanoxy.noteelus.core.platform.ComicBookOpener>()
                    }
                    val tinyComicPrefs = remember(lockScope) {
                        lockScope.getOrNull<com.melanoxy.noteelus.core.common.DeviceSettings>()?.let {
                            com.melanoxy.noteelus.feature.comic.ComicReaderPreferences(it)
                        }
                    }
                    val tinyFileSaver = remember(lockScope) {
                        lockScope.getOrNull<com.melanoxy.noteelus.core.platform.FileSaver>()
                    }
                    TinyNoteelusScreen(
                        session = tinyExternalSession,
                        noteRepository = noteRepository,
                        noteFiles = noteFiles,
                        noteeManager = noteeManager,
                        fileStorageManager = fileStorageManager,
                        filePicker = filePicker,
                        appLock = appLock,
                        isDesktop = false,
                        comicBookOpener = tinyComicOpener,
                        comicReaderPreferences = tinyComicPrefs,
                        fileSaver = tinyFileSaver,
                        onRequestCloseAll = {
                            if (tinyState.hasUnsavedDiskEdits) {
                                confirmCloseMobileTiny = true
                            } else {
                                tinyExternalSession.closeAll()
                            }
                        },
                    )
                    if (confirmCloseMobileTiny) {
                        TinyUnsavedCloseDialog(
                            onSaveAndClose = {
                                confirmCloseMobileTiny = false
                                coroutineScope.launch {
                                    if (tinyExternalSession.saveAllDirtyToDisk()) {
                                        tinyExternalSession.closeAll()
                                    }
                                }
                            },
                            onDiscardAndClose = {
                                confirmCloseMobileTiny = false
                                tinyExternalSession.closeAll()
                            },
                            onCancel = { confirmCloseMobileTiny = false },
                        )
                    }
                }
            } else if (appLock != null && lockState.isLocked) {
                // Locked, the window shows the lock screen alone: the screens, the dialogs and the
                // conflicts, which hold the notes' text, are not composed at all
                // The colour is drawn before the padding: after it, the status bar kept the window's
                // light background and its icons vanished over the dark lock screen
                LockScreen(appLock, Modifier.background(MaterialTheme.colorScheme.surfaceVariant).safeDrawingPadding())
            } else {
            // The gifs read Réglages' « Animer les GIF » themselves, so that nothing here composes again for it
            val updateBannerHost = remember { AppUpdateBannerHostState() }
            CompositionLocalProvider(
                LocalKeptScroll provides keptScroll,
                LocalNoteeAnimatesGifs provides userPreferencesRepository.animateGifsFlow,
                LocalAppUpdater provides appUpdater,
                LocalAppUpdateBannerHost provides updateBannerHost,
            ) {
            ProvideDriveConflictQueue(driveConflictQueue) {
            val busyMessage by noteeManager.busySnackBarStateFlow.collectAsState()
            var lastBusyMessage by remember { mutableStateOf<NativeText?>(null) }
            if (busyMessage != null) {
                lastBusyMessage = busyMessage
            }
            LaunchedEffect(busyMessage != null) {
                if (busyMessage != null) {
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
            }
            Scaffold(
                modifier = Modifier,
                backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                snackbarHost = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding(), //status bar and camera cutout avoidance
                    ) {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.fillMaxSize(),
                            snackbar = { snackBarData ->
                                NoteeSnackbar(snackBarData)
                            },
                        )
                        AnimatedVisibility(
                            visible = busyMessage != null,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(150)),
                        ) {
                            lastBusyMessage?.let {
                                NoteeLoadingSnackbar(message = it.asComposableString())
                            }
                        }
                    }
                },

                ) { contentPadding ->

                AppNavigation(
                    // The strip under the navigation bar, which the padding below leaves free, is
                    // drawn here: the bottom bar's colour while the bar is on screen (a phone's activity)
                    modifier = Modifier.behindTheNavigationBar(LocalNavigationBarBackdrop.current)
                        .padding(contentPadding)
                        .safeDrawingPadding(), //status/nav bar/software keyboard avoidance
                    navController = navController,
                )

                // A dialog that draws itself (the gallery of « Utiliser d'anciens fichiers »), or the
                // app's dialog box
                val whole = noteeDialogBoxState.value?.wholeContent
                if (whole != null) whole(NoteeDialogSteps { next -> noteeDialogBoxState.value = next })
                else noteeDialogBoxState.value?.let {
                    NoteeDialogBox(
                        topCenterImageVector = it.topCenterImageVector,
                        dialogTitleResourceId = it.dialogTitleResourceId,
                        dialogTextResourceId = it.dialogTextResourceId,
                        dialogTextArgument = it.dialogTextArgument,
                        dialogTitleArgument = it.dialogTitleArgument,
                        dismissTextResourceId = it.dismissTextResourceId,
                        onDismissRequest = {
                            coroutineScope.launch {
                                it.onDismissRequest()
                            }
                            noteeDialogBoxState.value = null

                        },
                        confirmTextResourceId = it.confirmTextResourceId,
                        isConfirmDestructive = it.isConfirmDestructive,
                        onConfirmation = {
                            coroutineScope.launch {
                                it.onConfirmation()
                            }
                            if (it.keepsDialogOpenOnConfirm?.invoke() != true) {
                                noteeDialogBoxState.value = null
                            }

                        },
                        additionalButtonTextResourceId = it.additionalButtonTextResourceId,
                        onAdditionalButtonClicked = {
                            // A second step of the same flow takes the dialog's place at once
                            val step = it.additionalStep
                            if (step != null) noteeDialogBoxState.value = step() else {
                                coroutineScope.launch {
                                    it.onAdditionalButtonClicked()
                                }
                                noteeDialogBoxState.value = null
                            }
                        },
                        sideBySideAdditionalButton = it.sideBySideAdditionalButton,
                        showCloseButton = it.showCloseButton ?: (it.dismissTextResourceId != null),
                        maxWidth = it.maxWidth,
                        additionalContent = it.additionalContent,
                        // Files dropped on the window: the dialog closes as after a button (unless a follow-up step already replaced it)
                        onFilesDropped = it.onFilesDropped,
                        dropTextResourceId = it.dropTextResourceId,
                        onFilesTaken = { if (noteeDialogBoxState.value === it) noteeDialogBoxState.value = null },
                    )
                }

                // A note changed on two devices: the owner decides, one note after the other
                DriveConflictHostWhenIdle(driveSync, driveConflictQueue, containerDialogs)

                if (appUpdater != null) {
                    val updateState by appUpdater.state.collectAsState()
                    val available = updateState as? AppUpdateState.Available
                    val ready = updateState as? AppUpdateState.ReadyToInstall
                    val bannerUpdate = when {
                        available != null && !available.isDismissed -> available.update
                        ready != null && !ready.isDismissed -> ready.update
                        else -> null
                    }
                    var lastBannerUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
                    var lastReadyToRestart by remember { mutableStateOf(false) }
                    var lastReadyToInstallManual by remember { mutableStateOf(false) }
                    if (bannerUpdate != null) {
                        lastBannerUpdate = bannerUpdate
                        lastReadyToRestart = updateState.isReadyToRestart
                        lastReadyToInstallManual = updateState.isReadyToInstallManual
                    }
                    val showBanner = bannerUpdate != null && !isUpdateDialogOpen && !updateBannerHost.isSuppressed
                    val isDesktop = platformIsDesktop()
                    FloatingCards(contentPadding) {
                        AnimatedVisibility(
                            visible = showBanner,
                            enter = slideInVertically(initialOffsetY = { if (isDesktop) it else -it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { if (isDesktop) it else -it }) + fadeOut(),
                        ) {
                            lastBannerUpdate?.let { update ->
                                AppUpdateBanner(
                                    version = update.version,
                                    onOpenUpdate = { isUpdateDialogOpen = true },
                                    onDismiss = { appUpdater.dismissBanner() },
                                    isReadyToRestart = lastReadyToRestart,
                                    onRestartNow = { appUpdater.installDownloaded() },
                                    isReadyToInstallManual = lastReadyToInstallManual,
                                    onInstallNow = { appUpdater.installDownloaded() },
                                    summary = update.summary,
                                    currentVersion = appUpdater.currentVersion,
                                    isBeta = update.isBeta,
                                )
                            }
                        }
                        LanTransfers(lanDirectTransferService)
                    }
                    if (isUpdateDialogOpen) {
                        AppUpdateDialog(appUpdater) { isUpdateDialogOpen = false }
                    }
                } else {
                    FloatingCards(contentPadding) { LanTransfers(lanDirectTransferService) }
                }

                pendingCrashReport?.let { report ->
                    CrashReportDialog(
                        report = report,
                        autoSent = pendingCrashAutoSent,
                        onReportGitHub = {
                            runCatching {
                                uriHandler.openUri(
                                    buildGitHubCrashIssueUrl(report, version = getAppVersion(), keepEnd = false)
                                )
                            }
                            pendingCrashReport = null
                            pendingCrashAutoSent = false
                            coroutineScope.launch { fileStorageManager?.clearPendingCrashReport() }
                        },
                        onCopy = {
                            clipboardManager.setText(
                                AnnotatedString(formatCrashReportMarkdown(report, version = getAppVersion()))
                            )
                            coroutineScope.launch { fileStorageManager?.clearPendingCrashReport() }
                        },
                        onDismiss = {
                            pendingCrashReport = null
                            pendingCrashAutoSent = false
                            coroutineScope.launch { fileStorageManager?.clearPendingCrashReport() }
                        },
                    )
                }

            }
            } // ProvideDriveConflictQueue
            } // LocalKeptScroll
            } // the lock

            if (appLock != null && lockState.isAskingForPassword && !lockState.isLocked) SetPasswordDialog(appLock)
            if (appLock != null && !lockState.isLocked) lockState.settingsDialog?.let { LockSettingsDialogHost(appLock, it) }
            // The encrypted containers' dialogs: over the screens, never over the lock
            containerDialogs?.let { ContainerDialogHost(it, appLock?.state) }
            if (onQuitWithoutWaitingForDrive != null) {
                DriveExitSyncDialog(
                    onQuitNow = onQuitWithoutWaitingForDrive,
                    onCancelClose = onCancelExit,
                    progress = exitSyncProgress,
                    remainingSeconds = exitSyncRemainingSeconds,
                )
            }

        }
        } // AppLanguageEnvironment
        } // ProvideWindowClass

    }

}

private suspend fun initUserPreferences(
    userPreferencesRepository: UserPreferencesRepository,
) {
    val userPreferencesEntity = userPreferencesRepository.getUserPreferences().first()

    if (userPreferencesEntity == null) {
        userPreferencesRepository.upsertUserPreferences(
            UserPreferencesEntity().copy(
                platform = getPlatform()
            )
        )
    }
}

// The note this device had open last opens again, when the setting says so. Each note opened
// afterwards is kept for the next launch, a draft as none. Only once the kept one is read: the
// draft the app starts on would take its place
private suspend fun reopenTheLastNoteThenKeepTrackOfIt(
    userPreferencesRepository: UserPreferencesRepository,
    noteRepository: NoteRepository,
    initialSpace: SpaceEntity,
    onInitialNoteReady: () -> Unit,
) {
    val noteEditorSession = noteRepository.noteEditorSession
    try {
        val userPreferences = userPreferencesRepository.userPreferencesFlow.first()
        val fallbackNoteId = userPreferences.lastOpenNoteId?.takeIf { noteId ->
            val ownerSpaceId = noteRepository.spaceOfNote(noteId)
            ownerSpaceId == null || ownerSpaceId == initialSpace.id
        }
        val lastOpenNoteId = initialSpace.lastOpenNoteId ?: fallbackNoteId
        if (userPreferences.reopenLastNoteAtLaunch && lastOpenNoteId != null) {
            noteEditorSession.reopenAtLaunch(lastOpenNoteId, initialSpace.id)
        }
    } finally {
        onInitialNoteReady()
    }

    noteEditorSession.editorStateFlow
        .map { it.noteId }
        .distinctUntilChanged()
        .collect { userPreferencesRepository.setLastOpenNoteId(it) }
}

private fun observeEvent(
    noteeEvent: NoteeEvent, scope: CoroutineScope
) {
    when (noteeEvent) {

        // ---- SNACKBAR ----
        is NoteeEvent.DisplaySnackBar -> {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    NoteeSnackbarVisuals(noteeEvent.messageNativeText.toTextString(), noteeEvent.isSuccess)
                )
            }
        }

        is NoteeEvent.DisplayNoteeDialogBox -> {
            noteeDialogBoxState.value = noteeEvent.noteeDialogBoxStateItem
        }

    }
}

// The cards over the screens, one under the other: at the bottom right of a window, at the top of a phone
@Composable
private fun FloatingCards(contentPadding: PaddingValues, cards: @Composable ColumnScope.() -> Unit) {
    val isDesktop = platformIsDesktop()
    Box(Modifier.fillMaxSize().padding(contentPadding).safeDrawingPadding()) {
        Column(
            modifier = Modifier
                .align(if (isDesktop) Alignment.BottomEnd else Alignment.TopCenter)
                .then(
                    if (isDesktop) {
                        Modifier.widthIn(max = 420.dp).padding(end = 16.dp, bottom = 36.dp)
                    } else {
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                    }
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = cards,
        )
    }
}

@Composable
private fun LanTransfers(service: LanDirectTransferService?) {
    if (service != null) LanTransferCards(service.activeTransfersFlow, onCancel = service::cancelTransfer)
}

// What the screens do at the lock of a container, for as long as App is composed
private class ListeningToLocks(
    private val vault: ContainerVault,
    private val focusManager: FocusManager,
    private val dialog: MutableState<NoteeDialogBoxStateItem?>,
) : RememberObserver {
    private var stops: List<() -> Unit> = emptyList()

    override fun onRemembered() {
        stops = listOf(
            vault.onLock(beforeTheKeyGoes = true) { withContext(Dispatchers.Main) { focusManager.clearFocus(force = true) } },
            vault.onLock { withContext(Dispatchers.Main) { dialog.value = null } },
        )
    }

    override fun onForgotten() {
        stops.forEach { it() }
        stops = emptyList()
    }

    override fun onAbandoned() = onForgotten()
}

@Composable
private fun DriveConflictHostWhenIdle(
    driveSync: DriveSync?,
    queue: DriveConflictQueue,
    containerDialogs: ContainerDialogs?,
) {
    val hasContainerDialog = containerDialogs?.dialog?.collectAsState()?.value != null
    DriveConflictHost(driveSync, queue, suppressed = hasContainerDialog)
}
