package com.melanoxy.noteelus

import com.melanoxy.noteelus.core.common.CRASH_REPORT_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.common.UPDATE_SWITCH
import com.melanoxy.noteelus.core.platform.DesktopUiFreezeWatchdog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import java.awt.Desktop
import org.koin.mp.KoinPlatform
import kotlinx.coroutines.flow.map
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.melanoxy.noteelus.feature.pane.LocalWindowTitleBarHostsMaximizedNoteHeader
import com.melanoxy.noteelus.feature.pane.PaneNoteHeader
import com.melanoxy.noteelus.feature.pane.PaneNoteHeaderController
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.editor.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.feature.shell.window.MacTitleBar
import com.melanoxy.noteelus.feature.shell.window.MacTitleBarHeight
import com.melanoxy.noteelus.feature.shell.window.MacUnifiedTitleBarHeight
import com.melanoxy.noteelus.feature.shell.window.TitleBarExitFullScreenPretty
import com.melanoxy.noteelus.feature.shell.actionBar.DesktopTopBarSlot
import com.melanoxy.noteelus.feature.shell.actionBar.LocalDesktopTopBarSlot
import com.melanoxy.noteelus.feature.shell.window.ReopenFromTheMacDock
import com.melanoxy.noteelus.feature.shell.window.reopenWindowFromDock
import com.melanoxy.noteelus.feature.shell.window.drawUnderTheMacTitleBar
import com.melanoxy.noteelus.feature.shell.window.isMac
import com.melanoxy.noteelus.feature.tiny.DesktopTinyNoteelusHost
import com.melanoxy.noteelus.feature.tiny.TinyExternalSession
import com.melanoxy.noteelus.app.window.KeepTheWindow
import com.melanoxy.noteelus.app.window.setMinimumSizeKeepingTheSize
import com.melanoxy.noteelus.app.window.placeOnScreens
import com.melanoxy.noteelus.data.notes.services.restoreLayoutFrom
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPosition
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureBridge
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictQueue
import com.melanoxy.noteelus.feature.shell.drive.DriveWarning
import com.melanoxy.noteelus.feature.shell.drive.ProvideDriveConflictQueue
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.AppLockState
import com.melanoxy.noteelus.feature.shell.window.requestSettingsAtCaptureUnlessLocked
import com.melanoxy.noteelus.feature.shell.window.requestSettingsUnlessLocked
import com.melanoxy.noteelus.app.window.takeHistoryKeyUnlessLocked
import com.melanoxy.noteelus.app.window.takeHistoryMouseButtonUnlessLocked
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import androidx.compose.runtime.DisposableEffect
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.desktop.AppForegroundEvent
import java.awt.desktop.AppForegroundListener
import java.awt.desktop.AppHiddenEvent
import java.awt.desktop.AppHiddenListener
import java.awt.event.AWTEventListener
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.agenda.AgendaReminderService
import com.melanoxy.noteelus.data.agenda.MacNotificationNative
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.feature.agenda.DesktopAgendaReminderToastWindow
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureCoordinator
import com.melanoxy.noteelus.core.platform.MacLoginItemNative
import com.melanoxy.noteelus.app.semantic.DesktopSemanticCoordinator
import com.melanoxy.noteelus.app.comictranslation.DesktopComicTranslationCoordinator
import com.melanoxy.noteelus.app.localai.DesktopLocalAiCoordinator
import com.melanoxy.noteelus.data.mcp.BACKGROUND_ARGUMENT
import com.melanoxy.noteelus.app.mcp.DesktopMcpCoordinator
import com.melanoxy.noteelus.data.mcp.MCP_ARGUMENT
import com.melanoxy.noteelus.data.mcp.runMcpStdioBridge
import com.melanoxy.noteelus.data.keychain.DesktopAutoType
import com.melanoxy.noteelus.data.keychain.DesktopGlobalHotkey
import com.melanoxy.noteelus.feature.keychain.DesktopQuickFillWindow
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.database.databaseFile
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.platform.DesktopSingleInstanceServer
import com.melanoxy.noteelus.core.platform.DesktopGraphicsConfig
import com.melanoxy.noteelus.core.platform.ExternalFileOpenQueue
import com.melanoxy.noteelus.app.services.SaveOnExit
import com.melanoxy.noteelus.data.notes.services.StartupCrashGuard
import com.melanoxy.noteelus.core.platform.SystemAccessibility
import com.melanoxy.noteelus.core.platform.SystemTrust
import com.melanoxy.noteelus.core.platform.extractFileArguments
import com.melanoxy.noteelus.core.platform.tryForwardToRunningInstance
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.feature.shell.update.LocalAppUpdater
import com.melanoxy.noteelus.app.di.initKoin
import com.melanoxy.noteelus.core.filekit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.core.filekit.core.PlatformDirectory
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.app.selftest.SELF_TEST_ARGUMENT
import com.melanoxy.noteelus.app.selftest.runSelfTest
import com.melanoxy.noteelus.app.demo.DEMO_ARGUMENT
import com.melanoxy.noteelus.app.demo.holdTheDataFolder
import com.melanoxy.noteelus.app.demo.runDemo
import com.melanoxy.noteelus.app.perf.PerfRun
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    // Before any AWT/Swing/Skiko call, including --self-test: strip unavailable assistive technologies
    // so Toolkit.getDefaultToolkit() cannot abort with AWTError on a missing provider
    SystemAccessibility.sanitizeAtStart()
    // Before any connection, for the self-test and the demo too: on Windows, HTTPS also trusts the
    // roots of Windows's store, where an antivirus that scans HTTPS puts its own
    SystemTrust.installAtStart()
    // Noteelus --mcp: stdio JSON-RPC bridge for MCP hosts (Claude Desktop, Cursor, Antigravity...).
    // Runs before AWT/Compose or Room init so it never opens a window or locks the SQLite database.
    if (args.firstOrNull() == MCP_ARGUMENT) {
        exitProcess(runMcpStdioBridge())
    }
    // Noteelus --self-test [report]: the checks of a shrunk build, with no window and away from the
    // notes. Before anything else, so that nothing is opened in the real data folder
    if (args.firstOrNull() == SELF_TEST_ARGUMENT) {
        exitProcess(runSelfTest(args.getOrNull(1)?.let(::File)))
    }
    // Noteelus --demo [report]: the demonstration notes in the real notes, with no window
    if (args.firstOrNull() == DEMO_ARGUMENT) {
        exitProcess(runDemo(args.getOrNull(1)?.let(::File)))
    }
    // Before any AWT/Swing/Skiko window or --perf-run: apply saved Windows graphics settings / defaults
    DesktopGraphicsConfig.applyAtStart()
    // Noteelus --perf-run [report]: the real window on demo notes of a folder of its own, played
    // through a scripted session and measured (perf/PerfRun.kt). Before anything opens the notes
    val perfRun = PerfRun.startIfAsked(args)
    if (perfRun != null) StartupCrashGuard.suppressDialog()
    try {
        launchDesktopApp(perfRun, args)
    } catch (throwable: Throwable) {
        StartupCrashGuard.handleFatalStartupFailure(throwable)
        exitProcess(1)
    }
}

private fun launchDesktopApp(perfRun: PerfRun?, args: Array<String>) {
    if (perfRun == null) {
        MacLoginItemNative.installLoginLaunchObserver()
        MacNotificationNative.installEarly()
    }
    val startInBackground = perfRun == null && args.any { it == BACKGROUND_ARGUMENT }
    val initialFiles = if (perfRun == null) extractFileArguments(args) else emptyList()
    val ipcFile = File(databaseFile().parentFile, "noteelus.ipc")

    // Held while the window runs, so that a --demo run can tell the app is open.
    // If another desktop instance already holds the lock, hand off any opened files and exit.
    if (perfRun == null && holdTheDataFolder() == false) {
        if (startInBackground) {
            exitProcess(0)
        }
        if (tryForwardToRunningInstance(ipcFile, initialFiles)) {
            exitProcess(0)
        }
    }

    // Cmd+Q, the Dock's Quit and a kill never close the window: the hook saves for them
    val saveOnExit = SaveOnExit()
    Runtime.getRuntime().addShutdownHook(saveOnExit.shutdownHook)

    // Koin starts once, here: the application block below runs again each time the pin changes,
    // and a second start throws and closes the app
    // Read before the database is opened, which makes its file
    val isFirstLaunch = !databaseFile().exists()
    initKoin()
    val koin = KoinPlatform.getKoin()
    perfRun?.afterKoin(koin)
    if (perfRun == null) {
        DesktopGraphicsConfig.attachController(koin.get())
    }

    val externalFileOpenQueue = koin.get<ExternalFileOpenQueue>()
    val tinyExternalSession = koin.get<TinyExternalSession>()
    if (initialFiles.isNotEmpty()) {
        externalFileOpenQueue.enqueue(initialFiles.map(::PlatformFile))
    }
    if (perfRun == null && Desktop.isDesktopSupported()) {
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.APP_OPEN_FILE)) {
            desktop.setOpenFileHandler { event ->
                val files = event.files.orEmpty().filter { it.isFile }.map(::PlatformFile)
                if (files.isNotEmpty()) {
                    externalFileOpenQueue.enqueue(files)
                }
            }
        }
    }
    if (perfRun == null) {
        val ipcServer = runCatching {
            DesktopSingleInstanceServer(ipcFile) { incomingFiles ->
                if (incomingFiles.isNotEmpty()) {
                    externalFileOpenQueue.enqueue(incomingFiles.map(::PlatformFile))
                } else {
                    externalFileOpenQueue.requestMainWindowFocus()
                }
            }
        }.getOrNull()
        if (ipcServer != null) {
            Runtime.getRuntime().addShutdownHook(Thread { ipcServer.close() })
        }
    }
    // A new installation starts with the demo notes, « Bienvenue » open
    CoroutineScope(Dispatchers.IO).launch { DemoContent.createOnFirstLaunch(isFirstLaunch, koin.get(), koin.get()) }

    // The layout the window was left in, read before it opens: it opens in it, at the window's size
    // and place (one window for the three layouts), with no frame of another layout first. A new
    // installation opens on the rendered pane alone. A disk too slow, or a database that cannot be
    // read, leaves it to App: the window then opens at the default size, and the layout is never a
    // reason not to open
    val noteeManager = koin.get<NoteeManager>()
    try {
        runBlocking { withTimeoutOrNull(LAYOUT_READ_TIMEOUT_MILLIS) { noteeManager.restoreLayoutFrom(koin.get()) } }
    } catch (exception: Exception) {
        exception.printStackTrace()
    }
    val firstPlace = noteeManager.windowBoundsStateFlow.value?.let { placeOnScreens(it) }

    application {

        // The pin and Réglages keep the window above the others; the setting stays on this device
        val alwaysOnTop by remember {
            koin.get<UserPreferencesRepository>().userPreferencesFlow.map { it.noteeIsAlwaysOnTop }
        }.collectAsState(initial = false)
        // The title band follows Réglages' theme, as the app does
        val appearance by remember { koin.get<UserPreferencesRepository>().userPreferencesFlow }
            .collectAsState(initial = UserPreferencesEntity())

        var isQuickFillVisible by remember { mutableStateOf(false) }
        if (perfRun == null) {
            DisposableEffect(Unit) {
                KeychainPlatformActions.onAutoTypeCredentials = DesktopAutoType::autoTypeCredentials
                KeychainPlatformActions.onAutoTypeText = DesktopAutoType::autoTypeText
                KeychainPlatformActions.onCheckMacAccessibility = DesktopAutoType::isMacAccessibilityGranted
                KeychainPlatformActions.onRequestMacAccessibility = DesktopAutoType::requestMacAccessibilityPermission
                val openPalette = {
                    DesktopAutoType.capturePreviousTarget()
                    isQuickFillVisible = true
                }
                KeychainPlatformActions.onOpenQuickFill = openPalette
                val hotkey = DesktopGlobalHotkey {
                    javax.swing.SwingUtilities.invokeLater { openPalette() }
                }
                if (KeychainPlatformActions.isDesktopGlobalHotkeyEnabled()) hotkey.start()
                KeychainPlatformActions.onHotkeyPreferenceChanged = { enabled ->
                    if (enabled) hotkey.start() else hotkey.stop()
                }
                onDispose {
                    hotkey.stop()
                    KeychainPlatformActions.onHotkeyPreferenceChanged = null
                    KeychainPlatformActions.onOpenQuickFill = null
                }
            }
            DesktopQuickFillWindow(
                visible = isQuickFillVisible,
                onDismiss = { isQuickFillVisible = false },
                appearance = appearance,
                koin = koin,
            )
        }

        // The Mac's app menu gets « Réglages… » with Cmd+, as every Mac app does, and Cmd+Q goes
        // through closeWindow so the Drive sync dialog can show while recent edits go up
        LaunchedEffect(Unit) {
            if (Desktop.isDesktopSupported()) {
                val desktop = Desktop.getDesktop()
                if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
                    // Locked, Cmd+, does nothing: Réglages would open behind the lock and show once it lifts
                    desktop.setPreferencesHandler {
                        requestSettingsUnlessLocked(koin.getOrNull<AppLock>(), koin.get<NoteeManager>())
                    }
                }
                if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                    desktop.setQuitHandler { _, response ->
                        response.cancelQuit()
                        closeWindow(saveOnExit)
                    }
                }
            }
        }

        // Hoisted so the Mac's band can tell when the window is in full screen
        val windowState = rememberWindowState(
            position = firstPlace?.position ?: WindowPosition.PlatformDefault,
            size = firstPlace?.size ?: DpSize(800.dp, 600.dp),
        )
        // Launched directly by double-clicking an external file: open Tiny Noteelus alone first
        val launchedInBackground = startInBackground ||
            (perfRun == null && initialFiles.isEmpty() && MacLoginItemNative.wasLaunchedAsLoginItem())
        var isMainWindowVisible by remember { mutableStateOf(!launchedInBackground && initialFiles.isEmpty()) }
        var reopenRequestSeq by remember { mutableStateOf(0) }
        val captureCoordinator = remember(perfRun) {
            if (perfRun != null) null
            else DesktopCaptureCoordinator(
                koin = koin,
                scope = koin.get(),
                onOpenMainWindow = {
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                },
                onOpenSettings = {
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                    requestSettingsAtCaptureUnlessLocked(koin.getOrNull<AppLock>(), koin.get<NoteeManager>())
                },
                onQuitApp = { closeWindow(saveOnExit) },
            )
        }
        if (captureCoordinator != null) {
            DisposableEffect(captureCoordinator) {
                captureCoordinator.start()
                onDispose { captureCoordinator.stop() }
            }
            val tinyState by tinyExternalSession.state.collectAsState()
            val captureSettings by DesktopCaptureBridge.settingsFlow.collectAsState()
            val shouldShowDock = isMainWindowVisible || tinyState.hasOpenTabs || !captureSettings.trayEnabled
            LaunchedEffect(shouldShowDock) {
                captureCoordinator.setDockVisible(shouldShowDock)
            }
            captureCoordinator.HostOverlays(appearance)
        }
        val mcpCoordinator = remember(perfRun) {
            if (perfRun != null) null
            else DesktopMcpCoordinator(
                koin = koin,
                scope = koin.get(),
                clipboardStoreProvider = { captureCoordinator?.clipboardStore },
                onOpenMainWindow = {
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                },
            )
        }
        if (mcpCoordinator != null) {
            DisposableEffect(mcpCoordinator) {
                mcpCoordinator.start()
                val shutdownThread = Thread { mcpCoordinator.stop() }
                runCatching { Runtime.getRuntime().addShutdownHook(shutdownThread) }
                onDispose {
                    runCatching { Runtime.getRuntime().removeShutdownHook(shutdownThread) }
                    mcpCoordinator.stop()
                }
            }
            mcpCoordinator.HostOverlays(appearance)
        }
        val agendaReminderService = remember(perfRun) {
            if (perfRun != null) null else koin.getOrNull<AgendaReminderService>()
        }
        if (agendaReminderService != null) {
            DisposableEffect(agendaReminderService) {
                agendaReminderService.onRequestFocusWindow = {
                    captureCoordinator?.setDockVisible(true)
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                }
                MacNotificationNative.setClickHandler { payload ->
                    javax.swing.SwingUtilities.invokeLater {
                        val dateIso = payload.dateIso?.takeIf { it.isNotBlank() }
                        if (dateIso != null) {
                            agendaReminderService.requestOpenFromExternal(
                                dateIso = dateIso,
                                calendarId = payload.calendarId,
                                eventId = payload.eventId,
                                taskUuid = payload.taskUuid,
                                subtaskId = payload.subtaskId,
                            )
                        } else {
                            agendaReminderService.onRequestFocusWindow?.invoke()
                        }
                    }
                }
                agendaReminderService.start()
                onDispose {
                    MacNotificationNative.setClickHandler(null)
                    agendaReminderService.onRequestFocusWindow = null
                    agendaReminderService.stop()
                }
            }
            val activeReminderBanner by agendaReminderService.activeBanner.collectAsState()
            if (!isMac() || !MacNotificationNative.shouldSuppressDesktopToast()) {
                DesktopAgendaReminderToastWindow(
                    batch = activeReminderBanner,
                    appearance = appearance,
                    onOpenItem = agendaReminderService::requestOpenFromReminder,
                    onOpenBatch = agendaReminderService::requestOpenFromBatch,
                    onDismiss = agendaReminderService::dismissBanner,
                )
            }
        }
        val semanticCoordinator = remember(perfRun) {
            if (perfRun != null) null
            else DesktopSemanticCoordinator(
                koin = koin,
                scope = koin.get(),
                clipboardStoreProvider = { captureCoordinator?.clipboardStore },
                clipboardImageProvider = { entry -> captureCoordinator?.clipboardStore?.imageFileOf(entry) },
            )
        }
        if (semanticCoordinator != null) {
            captureCoordinator?.clipboardSemanticSearch = { query, entries ->
                semanticCoordinator.clipboardIndex.searchSemantic(query, entries)
            }
            DisposableEffect(semanticCoordinator) {
                val lanService = koin.getOrNull<com.melanoxy.noteelus.data.lan.LanSpaceService>()
                val comicLanManager = koin.getOrNull<com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager>()
                lanService?.semanticQueryEmbedder = { query ->
                    semanticCoordinator.embedQueryQuantizedForLan(query)
                }
                comicLanManager?.semanticQueryEmbedder = { query ->
                    semanticCoordinator.embedQueryQuantizedForLan(query)
                }
                semanticCoordinator.start()
                val shutdownThread = Thread {
                    lanService?.semanticQueryEmbedder = null
                    comicLanManager?.semanticQueryEmbedder = null
                    semanticCoordinator.stop()
                }
                runCatching { Runtime.getRuntime().addShutdownHook(shutdownThread) }
                onDispose {
                    runCatching { Runtime.getRuntime().removeShutdownHook(shutdownThread) }
                    lanService?.semanticQueryEmbedder = null
                    comicLanManager?.semanticQueryEmbedder = null
                    semanticCoordinator.stop()
                }
            }
        }
        val comicTranslationCoordinator = remember(perfRun) {
            if (perfRun != null) null
            else DesktopComicTranslationCoordinator(
                koin = koin,
                scope = koin.get(),
            )
        }
        if (comicTranslationCoordinator != null) {
            val localAiCoordinator = remember(comicTranslationCoordinator) {
                DesktopLocalAiCoordinator(
                    comicCoordinator = comicTranslationCoordinator,
                    scope = koin.get(),
                )
            }
            DisposableEffect(comicTranslationCoordinator, localAiCoordinator) {
                comicTranslationCoordinator.start()
                localAiCoordinator.start()
                val shutdownThread = Thread {
                    localAiCoordinator.stop()
                    comicTranslationCoordinator.stop()
                }
                runCatching { Runtime.getRuntime().addShutdownHook(shutdownThread) }
                onDispose {
                    runCatching { Runtime.getRuntime().removeShutdownHook(shutdownThread) }
                    localAiCoordinator.stop()
                    comicTranslationCoordinator.stop()
                }
            }
        }

        // On Windows and Linux a window with no icon shows Java's in the taskbar. The Mac shows
        // the app's own icon in the Dock and needs none
        val windowIcon = remember {
            if (isMac()) null
            else Thread.currentThread().contextClassLoader.getResourceAsStream("noteelus-icon.png")?.use {
                BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap())
            }
        }

        // Précédent and Suivant are the window's: its keys before anything of the screen, and a
        // mouse's back and forward buttons wherever the pointer is
        val historyScope = rememberCoroutineScope()
        val noteSession = remember { koin.get<NoteRepository>().noteEditorSession }
        DisposableEffect(Unit) {
            val listener = AWTEventListener { event ->
                if (event is MouseEvent && event.id == MouseEvent.MOUSE_PRESSED) {
                    takeHistoryMouseButtonUnlessLocked(event.button, koin.getOrNull<AppLock>(), noteSession, historyScope)
                }
            }
            Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK)
            onDispose { Toolkit.getDefaultToolkit().removeAWTEventListener(listener) }
        }

        if (perfRun == null) {
            DesktopTinyNoteelusHost(
                externalFileOpenQueue = externalFileOpenQueue,
                session = tinyExternalSession,
                appearance = appearance,
                windowIcon = windowIcon,
                koin = koin,
                onOpenMainNoteelus = {
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                },
                onAllTabsClosed = {
                    if (!isMainWindowVisible && captureCoordinator?.shouldCloseToTray() != true) {
                        closeWindow(saveOnExit)
                    }
                },
            )
        }

        Window(
            visible = isMainWindowVisible,
            onCloseRequest = {
                if (captureCoordinator?.shouldCloseToTray() == true || tinyExternalSession.hasOpenTabs) {
                    noteeManager.requestStopPlayback()
                    koin.get<CoroutineScope>().launch {
                        runCatching { noteSession.flush() }
                        runCatching { koin.getOrNull<DriveSync>()?.flush() }
                    }
                    isMainWindowVisible = false
                } else {
                    closeWindow(saveOnExit)
                }
            },
            title = "Noteelus",
            icon = windowIcon,
            state = windowState,
            alwaysOnTop = alwaysOnTop && !windowState.isMinimized,
            onPreviewKeyEvent = { event ->
                if (DesktopCaptureBridge.isRecordingShortcut) return@Window false
                takeHistoryKeyUnlessLocked(event, koin.getOrNull<AppLock>(), noteSession, historyScope) ||
                    com.melanoxy.noteelus.app.window.takeFilesKeyUnlessLocked(event, koin.getOrNull<AppLock>(), koin.getOrNull<com.melanoxy.noteelus.core.platform.NoteeManager>())
            },
        ) {
            LaunchedEffect(Unit) {
                StartupCrashGuard.markWindowOpened()
            }
            LaunchedEffect(window) {
                DesktopGraphicsConfig.publishWindowRenderer(window)
                if (com.melanoxy.noteelus.core.platform.DesktopGraphicsBridge.stateFlow.value.activeRenderApi == null) {
                    delay(400L)
                    DesktopGraphicsConfig.publishWindowRenderer(window)
                    if (perfRun == null && com.melanoxy.noteelus.core.platform.DesktopGraphicsBridge.stateFlow.value.activeRenderApi == null) {
                        DesktopGraphicsConfig.reportMissingSkiaLayerIfUnresolved()
                    }
                }
            }
            DisposableEffect(Unit) {
                val watchdogEnabled = perfRun == null &&
                    System.getProperty(CRASH_REPORT_SWITCH) != "off" &&
                    System.getProperty(UPDATE_SWITCH) != "off" &&
                    System.getProperty(KEY_STORE_SWITCH) != "memory"
                val watchdog = if (watchdogEnabled) DesktopUiFreezeWatchdog().also { it.start() } else null
                onDispose {
                    watchdog?.stop()
                }
            }
            val latestAlwaysOnTop by rememberUpdatedState(alwaysOnTop)
            LaunchedEffect(reopenRequestSeq) {
                if (reopenRequestSeq > 0) {
                    javax.swing.SwingUtilities.invokeLater {
                        reopenWindowFromDock(window, windowState, latestAlwaysOnTop)
                    }
                }
            }
            LaunchedEffect(window, externalFileOpenQueue) {
                externalFileOpenQueue.mainWindowFocusRequests.collect {
                    captureCoordinator?.setDockVisible(true)
                    isMainWindowVisible = true
                    javax.swing.SwingUtilities.invokeLater {
                        reopenWindowFromDock(window, windowState, latestAlwaysOnTop)
                    }
                }
            }
            // The window cannot be dragged smaller than what the compact layout needs: under it the
            // bars and the explorer were crushed into a strip (the owner, 12 November)
            remember { setMinimumSizeKeepingTheSize(window, windowState) }
            KeepTheWindow(windowState, noteeManager)
            DisposableEffect(saveOnExit) {
                val updater = koin.getOrNull<AppUpdater>()
                updater?.onRequestAppExit = { closeWindow(saveOnExit) }
                onDispose {
                    updater?.onRequestAppExit = null
                }
            }
            DisposableEffect(window, noteeManager) {
                val appScope = koin.get<CoroutineScope>()
                fun flushInBackground() {
                    appScope.launch {
                        runCatching { noteSession.flush() }
                        runCatching { koin.getOrNull<DriveSync>()?.flush() }
                    }
                }
                val windowListener = object : WindowAdapter() {
                    override fun windowIconified(e: WindowEvent?) {
                        noteeManager.requestStopVideoPlayback()
                        flushInBackground()
                    }

                    override fun windowDeactivated(e: WindowEvent?) {
                        flushInBackground()
                    }
                }
                window.addWindowListener(windowListener)
                val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else null
                val hiddenListener = object : AppHiddenListener {
                    override fun appHidden(e: AppHiddenEvent?) {
                        noteeManager.requestStopVideoPlayback()
                        flushInBackground()
                    }
                    override fun appUnhidden(e: AppHiddenEvent?) = Unit
                }
                val foregroundListener = object : AppForegroundListener {
                    override fun appMovedToBackground(e: AppForegroundEvent?) {
                        // Pause rather than destroy when another desktop app takes focus so returning
                        // to a video in large view keeps its position and stream buffer intact.
                        noteeManager.requestPausePlayback()
                        flushInBackground()
                    }
                    override fun appRaisedToForeground(e: AppForegroundEvent?) = Unit
                }
                runCatching { desktop?.addAppEventListener(hiddenListener) }
                runCatching { desktop?.addAppEventListener(foregroundListener) }
                onDispose {
                    window.removeWindowListener(windowListener)
                    runCatching { desktop?.removeAppEventListener(hiddenListener) }
                    runCatching { desktop?.removeAppEventListener(foregroundListener) }
                }
            }
            val scope = rememberCoroutineScope()
            val isWaitingForDriveOnExit by saveOnExit.isWaitingForDrive.collectAsState()
            val exitSyncStatus by saveOnExit.exitSyncStatus.collectAsState()
            LaunchedEffect(isWaitingForDriveOnExit) {
                if (isWaitingForDriveOnExit && !isMainWindowVisible) {
                    captureCoordinator?.setDockVisible(true)
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                }
            }
            // Compose's own right-click menus take the app's look and language
            val fullScreenController = remember(windowState) {
                com.melanoxy.noteelus.feature.pane.items.noteeAttachment.DesktopWindowFullScreenController(windowState)
            }
            val app = @Composable {
                ProvideNoteeContextMenus {
                    CompositionLocalProvider(
                        com.melanoxy.noteelus.feature.pane.items.noteeAttachment.LocalDesktopWindowFullScreenController provides fullScreenController,
                    ) {
                        App(
                            appConfiguration = AppConfiguration(
                                // Dialogs are sized on the first window, 800 by 600, whatever its size now
                                screenWidthInDp = 800.dp,
                                screenHeightInDp = 600.dp,
                                platformSettings = FileKitPlatformSettings(this.window),
                            ),
                            onQuitWithoutWaitingForDrive = if (isWaitingForDriveOnExit) {
                                { saveOnExit.quitWithoutWaiting(::exitApplication) }
                            } else null,
                            onCancelExit = if (isWaitingForDriveOnExit) saveOnExit::cancelClose else null,
                            exitSyncProgress = exitSyncStatus?.progress,
                            exitSyncRemainingSeconds = exitSyncStatus?.remainingSeconds,
                        )
                    }
                }
            }

            if (isMac()) {
                // The app draws under the Mac's title bar, which keeps its three buttons, and the pin
                // sits at its right end. In full screen macOS hides the bar, and the band goes too
                remember { window.drawUnderTheMacTitleBar() }
                ReopenFromTheMacDock(window, windowState, alwaysOnTop) {
                    captureCoordinator?.setDockVisible(true)
                    isMainWindowVisible = true
                    reopenRequestSeq += 1
                }
                val isFullScreen = windowState.placement == WindowPlacement.Fullscreen
                val headerController = remember { koin.get<PaneNoteHeaderController>() }
                val isPaneMaximized by noteeManager.isCompositionScreenMaximizedStateFlow.collectAsState()
                val topBarSlot = remember { DesktopTopBarSlot() }
                val lockState by remember { koin.getOrNull<AppLock>()?.state ?: MutableStateFlow(AppLockState()) }.collectAsState()
                val hostedTopBar = if (!isPaneMaximized) topBarSlot.content else null
                val effectiveTitleBarHeight = if (hostedTopBar != null && !lockState.isLocked) {
                    MacUnifiedTitleBarHeight
                } else {
                    MacTitleBarHeight
                }
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().padding(top = if (isFullScreen) 0.dp else effectiveTitleBarHeight)) {
                        CompositionLocalProvider(
                            LocalWindowTitleBarHostsMaximizedNoteHeader provides !isFullScreen,
                            LocalDesktopTopBarSlot provides if (isFullScreen) null else topBarSlot,
                        ) {
                            app()
                        }
                    }
                    if (!isFullScreen) {
                        NoteeTheme(
                            themeMode = appearance.themeMode,
                            darkBackground = appearance.darkBackground,
                            accent = appearance.accentColor,
                        ) {
                            LaunchedEffect(Unit) {
                                window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                            }
                            ProvideDriveConflictQueue(koin.get<DriveConflictQueue>()) {
                                CompositionLocalProvider(LocalAppUpdater provides koin.getOrNull<AppUpdater>()) {
                                    MacTitleBar(
                                        isLocked = lockState.isLocked,
                                        isAlwaysOnTop = alwaysOnTop,
                                        onTogglePin = {
                                            scope.launch { koin.get<UserPreferencesRepository>().toggleAlwaysOnTop() }
                                        },
                                        height = effectiveTitleBarHeight,
                                        centerContent = hostedTopBar,
                                        leftContent = {
                                            if (isPaneMaximized) {
                                                Spacer(Modifier.width(76.dp))
                                                PaneNoteHeader(headerController)
                                            }
                                        },
                                        beforePin = {
                                            DriveWarning(modifier = Modifier.padding(end = 2.dp))
                                            if (isPaneMaximized) {
                                                TitleBarExitFullScreenPretty(onExit = noteeManager::toggleIsCompositionScreenMaximized)
                                                Spacer(Modifier.width(2.dp))
                                            }
                                        },
                                        onLock = koin.getOrNull<AppLock>()?.takeIf { it.canLock }?.let { lock -> lock::onPadlock },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                app()
            }
        }
    }
}

// The red button and Cmd+Q. The window waits briefly for the save and Drive; if Drive takes
// longer, the dialog shows why and lets the owner quit without waiting
fun ApplicationScope.closeWindow(saveOnExit: SaveOnExit) {
    saveOnExit.closeWindow(::exitApplication)
}

private const val LAYOUT_READ_TIMEOUT_MILLIS = 2_000L
