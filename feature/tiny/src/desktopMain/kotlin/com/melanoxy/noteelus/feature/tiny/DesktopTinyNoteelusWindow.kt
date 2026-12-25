package com.melanoxy.noteelus.feature.tiny

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ExternalFileOpenQueue
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.editor.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.core.designsystem.theme.AppLanguageEnvironment
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.shell.window.drawUnderTheMacTitleBar
import com.melanoxy.noteelus.feature.shell.window.isMac
import kotlinx.coroutines.launch
import org.koin.core.Koin
import java.awt.Dimension
import java.awt.Frame
import javax.swing.SwingUtilities

/**
 * Independent lightweight Desktop window for "Tiny Noteelus" mode.
 * Absorbs external files from [ExternalFileOpenQueue] directly without disturbing or unlocking the
 * main Noteelus library window, accumulating each opened file as a tab.
 */
@Composable
fun DesktopTinyNoteelusHost(
    externalFileOpenQueue: ExternalFileOpenQueue,
    session: TinyExternalSession,
    appearance: UserPreferencesEntity,
    windowIcon: Painter?,
    koin: Koin,
    onOpenMainNoteelus: () -> Unit,
    onAllTabsClosed: () -> Unit,
) {
    val pendingFiles by externalFileOpenQueue.pendingFiles.collectAsState()
    LaunchedEffect(pendingFiles) {
        if (pendingFiles.isNotEmpty()) {
            val batch = pendingFiles
            session.openFiles(batch)
            externalFileOpenQueue.removeBatch(batch)
        }
    }

    val state by session.state.collectAsState()
    var hadOpenTabs by remember { mutableStateOf(false) }
    LaunchedEffect(state.hasOpenTabs) {
        if (state.hasOpenTabs) {
            hadOpenTabs = true
        } else if (hadOpenTabs) {
            hadOpenTabs = false
            onAllTabsClosed()
        }
    }

    if (!state.hasOpenTabs) return

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(940.dp, 680.dp),
    )
    val activeTitle = state.activeTab?.displayFileName?.let { "$it · Tiny Noteelus" } ?: "Tiny Noteelus"
    var confirmCloseUnsaved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Window(
        onCloseRequest = {
            if (state.hasUnsavedDiskEdits) {
                confirmCloseUnsaved = true
            } else {
                session.closeAll()
            }
        },
        visible = true,
        title = activeTitle,
        icon = windowIcon,
        state = windowState,
    ) {
        remember(window) {
            window.minimumSize = Dimension(520, 380)
            if (isMac()) window.drawUnderTheMacTitleBar()
            true
        }

        // Bring Tiny Noteelus to front whenever another external file arrives
        LaunchedEffect(window, externalFileOpenQueue) {
            externalFileOpenQueue.focusRequests.collect {
                SwingUtilities.invokeLater {
                    if (window.extendedState and Frame.ICONIFIED != 0) {
                        window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
                    }
                    window.isVisible = true
                    window.toFront()
                    window.requestFocus()
                }
            }
        }

        val isFullScreen = windowState.placement == WindowPlacement.Fullscreen
        val macInset = if (isMac() && !isFullScreen) 74.dp else 0.dp
        val fullScreenController = remember(windowState) {
            com.melanoxy.noteelus.feature.pane.items.noteeAttachment.DesktopWindowFullScreenController(windowState)
        }

        AppLanguageEnvironment(appearance.language) {
            NoteeTheme(
                themeMode = appearance.themeMode,
                darkBackground = appearance.darkBackground,
                accent = appearance.accentColor,
            ) {
                ProvideNoteeContextMenus {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.melanoxy.noteelus.feature.pane.items.noteeAttachment.LocalDesktopWindowFullScreenController provides fullScreenController,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                        TinyNoteelusScreen(
                            session = session,
                            noteRepository = remember(koin) { koin.getOrNull<NoteRepository>() },
                            noteFiles = remember(koin) { koin.getOrNull<NoteFiles>() },
                            noteeManager = remember(koin) { koin.getOrNull<NoteeManager>() },
                            fileStorageManager = remember(koin) { koin.getOrNull<FileStorageManager>() },
                            filePicker = remember(koin) { koin.getOrNull<FilePicker>() },
                            appLock = remember(koin) { koin.getOrNull<AppLock>() },
                            isDesktop = true,
                            macTrafficLightInset = macInset,
                            comicBookOpener = remember(koin) { koin.getOrNull<ComicBookOpener>() },
                            comicReaderPreferences = remember(koin) {
                                koin.getOrNull<DeviceSettings>()?.let { ComicReaderPreferences(it) }
                            },
                            fileSaver = remember(koin) { koin.getOrNull<FileSaver>() },
                            isWindowFullScreen = isFullScreen,
                            onToggleWindowFullScreen = {
                                if (windowState.placement == WindowPlacement.Fullscreen) {
                                    fullScreenController.exitFullScreen()
                                } else {
                                    fullScreenController.enterFullScreen()
                                }
                            },
                            onOpenMainNoteelus = onOpenMainNoteelus,
                        )

                        if (confirmCloseUnsaved) {
                            TinyUnsavedCloseDialog(
                                onSaveAndClose = {
                                    confirmCloseUnsaved = false
                                    scope.launch {
                                        if (session.saveAllDirtyToDisk()) {
                                            session.closeAll()
                                        }
                                    }
                                },
                                onDiscardAndClose = {
                                    confirmCloseUnsaved = false
                                    session.closeAll()
                                },
                                onCancel = { confirmCloseUnsaved = false },
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
