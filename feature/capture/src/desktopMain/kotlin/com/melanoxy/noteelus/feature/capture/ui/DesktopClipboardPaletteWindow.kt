package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.feature.capture.data.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import kotlin.math.roundToInt

@Composable
internal fun DesktopClipboardPaletteWindow(
    visible: Boolean,
    isLockedHidden: Boolean,
    isPaused: Boolean,
    linkedNoteTitle: String?,
    store: ClipboardHistoryStore,
    appearance: UserPreferencesEntity,
    onDismiss: () -> Unit,
    onCopyEntry: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onInsertAtCursor: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onSendToNoteelus: (ClipboardEntry) -> Unit,
    onTranslateEntry: ((ClipboardEntry) -> Unit)? = null,
    onTogglePaused: () -> Unit,
    onUnlockApp: () -> Unit,
    onOpenClipboardUrl: (String) -> Unit = {},
    onExpandClipboardEntry: (ClipboardEntry) -> Unit = {},
    onRevealClipboardFile: (String) -> Unit = {},
    onConfigurePreviewWindow: () -> Unit = {},
    onRegisterOutsideClick: (onOutsideClick: () -> Unit) -> () -> Unit = { {} },
    semanticSearch: (suspend (String, List<ClipboardEntry>) -> Map<String, Float>)? = null,
) {
    if (!visible) return

    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(visible) {
        val stopOutside = onRegisterOutsideClick { currentOnDismiss() }
        val stopEsc = DesktopGlobalHotkeyRegistry.registerEscapeKeyListener { currentOnDismiss() }
        onDispose {
            stopEsc()
            stopOutside()
        }
    }

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(560.dp, 480.dp),
    )
    var query by remember(visible) { mutableStateOf("") }
    var selectedIndex by remember(visible) { mutableIntStateOf(0) }
    var hoveredClipEntry by remember(visible) { mutableStateOf<ClipboardEntry?>(null) }
    var hoveredRowCenterY by remember(visible) { mutableStateOf<Int?>(null) }
    var paletteBounds by remember(visible) { mutableStateOf<Rectangle?>(null) }
    val allEntries by store.entriesFlow.collectAsState()
    val (filtered, semanticOnlyIds) = rememberFilteredClipboardEntries(
        allEntries = allEntries,
        query = query,
        searchEntries = store::search,
        semanticSearch = semanticSearch,
    )

    LaunchedEffect(filtered.size) {
        if (selectedIndex > filtered.lastIndex) selectedIndex = filtered.lastIndex.coerceAtLeast(0)
    }

    CaptureThemedWindow(
        title = "Noteelus Presse-papiers",
        state = windowState,
        appearance = appearance,
        onCloseRequest = onDismiss,
    ) {
        DisposableEffect(window) {
            fun syncBounds() {
                paletteBounds = Rectangle(
                    window.x + 10,
                    window.y + 10,
                    (window.width - 20).coerceAtLeast(100),
                    (window.height - 20).coerceAtLeast(100),
                )
            }
            syncBounds()
            val focusListener = object : WindowFocusListener {
                override fun windowGainedFocus(e: WindowEvent?) = Unit
                override fun windowLostFocus(e: WindowEvent?) {
                    currentOnDismiss()
                }
            }
            val compListener = object : ComponentAdapter() {
                override fun componentMoved(e: ComponentEvent?) = syncBounds()
                override fun componentResized(e: ComponentEvent?) = syncBounds()
                override fun componentShown(e: ComponentEvent?) = syncBounds()
            }
            window.addWindowFocusListener(focusListener)
            window.addComponentListener(compListener)
            onDispose {
                window.removeWindowFocusListener(focusListener)
                window.removeComponentListener(compListener)
            }
        }

        DesktopClipboardPaletteContent(
            isLockedHidden = isLockedHidden,
            filtered = filtered,
            query = query,
            onQueryChange = {
                query = it
                selectedIndex = 0
            },
            selectedIndex = selectedIndex,
            onSelectIndex = { selectedIndex = it },
            isPaused = isPaused,
            linkedNoteTitle = linkedNoteTitle,
            semanticOnlyIds = semanticOnlyIds,
            imageFileOf = store::imageFileOf,
            onCopyEntry = onCopyEntry,
            onInsertAtCursor = onInsertAtCursor,
            onSendToNoteelus = onSendToNoteelus,
            onTranslateEntry = onTranslateEntry,
            onTogglePin = { entry -> store.togglePin(entry.id) },
            onDeleteEntry = { entry -> store.delete(entry.id) },
            onTogglePaused = onTogglePaused,
            onClearUnpinned = store::clearUnpinned,
            onUnlockApp = onUnlockApp,
            onDismiss = onDismiss,
            onHoverEnter = { hoveredClipEntry = it },
            onHoverExit = { id -> if (hoveredClipEntry?.id == id) hoveredClipEntry = null },
            onHoverRowCenterY = { rowYDp ->
                hoveredRowCenterY = (paletteBounds?.y?.minus(10) ?: windowState.position.y.value.roundToInt()) + rowYDp
            },
            modifier = Modifier.fillMaxSize().padding(10.dp),
        )
    }

    DesktopClipboardHoverPreviewWindow(
        entry = if (isLockedHidden) null else hoveredClipEntry,
        hostCardBounds = paletteBounds,
        anchorCenterY = if (isLockedHidden) null else hoveredRowCenterY,
        imageFileOf = store::imageFileOf,
        appearance = appearance,
        onOpenUrl = onOpenClipboardUrl,
        onExpandEntry = onExpandClipboardEntry,
        onRevealFile = onRevealClipboardFile,
        onConfigureWindow = onConfigurePreviewWindow,
    )
}

@Composable
internal fun DesktopClipboardPaletteContent(
    isLockedHidden: Boolean,
    filtered: List<ClipboardEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    isPaused: Boolean,
    linkedNoteTitle: String?,
    semanticOnlyIds: Set<String> = emptySet(),
    imageFileOf: (ClipboardEntry) -> java.io.File?,
    onCopyEntry: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onInsertAtCursor: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onSendToNoteelus: (ClipboardEntry) -> Unit,
    onTranslateEntry: ((ClipboardEntry) -> Unit)? = null,
    onTogglePin: (ClipboardEntry) -> Unit,
    onDeleteEntry: (ClipboardEntry) -> Unit,
    onTogglePaused: () -> Unit,
    onClearUnpinned: () -> Unit,
    onUnlockApp: () -> Unit,
    onDismiss: () -> Unit,
    autoFocusSearch: Boolean = true,
    onHoverEnter: (ClipboardEntry) -> Unit = {},
    onHoverExit: (String) -> Unit = {},
    onHoverRowCenterY: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .captureCardSurface(backgroundColor = Notee.colors.cardBg, borderColor = Notee.colors.borderSoft)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onDismiss()
                    true
                } else if (!isLockedHidden) {
                    handleClipboardListKeyEvent(
                        event = event,
                        entries = filtered,
                        selectedIndex = selectedIndex,
                        onSelectIndex = onSelectIndex,
                        onInsertAtCursor = { entry, plain ->
                            onDismiss()
                            onInsertAtCursor(entry, plain)
                        },
                        onSendToNoteelus = { entry ->
                            onDismiss()
                            onSendToNoteelus(entry)
                        },
                        onTogglePin = onTogglePin,
                        onDeleteEntry = onDeleteEntry,
                    )
                } else {
                    false
                }
            }
            .padding(12.dp),
    ) {
        if (isLockedHidden) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Historique masqué tant que Noteelus est verrouillé",
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                )
                Box(Modifier.padding(top = 12.dp)) {
                    SmallActionChip(label = "Ouvrir Noteelus", isActive = true) {
                        onDismiss()
                        onUnlockApp()
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClipboardHistoryListContent(
                    entries = filtered,
                    query = query,
                    onQueryChange = onQueryChange,
                    selectedIndex = selectedIndex,
                    onSelectIndex = onSelectIndex,
                    isPaused = isPaused,
                    linkedNoteTitle = linkedNoteTitle,
                    imageFileOf = imageFileOf,
                    onCopyEntry = { entry, plain ->
                        onCopyEntry(entry, plain)
                        onDismiss()
                    },
                    onInsertAtCursor = { entry, plain ->
                        onInsertAtCursor(entry, plain)
                        onDismiss()
                    },
                    onTogglePin = onTogglePin,
                    onDeleteEntry = onDeleteEntry,
                    onTogglePaused = onTogglePaused,
                    onClearUnpinned = onClearUnpinned,
                    onTranslateEntry = onTranslateEntry?.let { cb ->
                        { entry ->
                            onDismiss()
                            cb(entry)
                        }
                    },
                    autoFocusSearch = autoFocusSearch,
                    semanticEntryIds = semanticOnlyIds,
                    onHoverEnter = onHoverEnter,
                    onHoverExit = onHoverExit,
                    onHoverRowCenterY = onHoverRowCenterY,
                    modifier = Modifier.weight(1f),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Clic : copier · + / Entrée : écrire au curseur · ${if (KeychainPlatformActions.isMacOs) "Cmd" else "Ctrl"}+Entrée : Noteelus",
                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                    )
                    Text(
                        text = "${if (KeychainPlatformActions.isMacOs) "Cmd" else "Ctrl"}+P : épingler · Échap",
                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                    )
                }
            }
        }
    }
}

internal fun clipboardQuickPickIndex(key: Key): Int? = when (key) {
    Key.One, Key.NumPad1 -> 0
    Key.Two, Key.NumPad2 -> 1
    Key.Three, Key.NumPad3 -> 2
    Key.Four, Key.NumPad4 -> 3
    Key.Five, Key.NumPad5 -> 4
    Key.Six, Key.NumPad6 -> 5
    Key.Seven, Key.NumPad7 -> 6
    Key.Eight, Key.NumPad8 -> 7
    Key.Nine, Key.NumPad9 -> 8
    else -> null
}

internal fun handleClipboardListKeyEvent(
    event: KeyEvent,
    entries: List<ClipboardEntry>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onInsertAtCursor: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onSendToNoteelus: (ClipboardEntry) -> Unit,
    onTranslateEntry: ((ClipboardEntry) -> Unit)? = null,
    onTogglePin: (ClipboardEntry) -> Unit,
    onDeleteEntry: (ClipboardEntry) -> Unit,
    isMacOs: Boolean = KeychainPlatformActions.isMacOs,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val primary = if (isMacOs) event.isMetaPressed else event.isCtrlPressed
    val current = entries.getOrNull(selectedIndex)
    val quickIdx = if (primary && !event.isAltPressed) clipboardQuickPickIndex(event.key) else null
    return when {
        quickIdx != null -> {
            entries.getOrNull(quickIdx)?.let { onInsertAtCursor(it, event.isShiftPressed) }
            true
        }
        event.key == Key.DirectionDown -> {
            if (entries.isNotEmpty()) onSelectIndex((selectedIndex + 1) % entries.size)
            true
        }
        event.key == Key.DirectionUp -> {
            if (entries.isNotEmpty()) onSelectIndex(if (selectedIndex <= 0) entries.lastIndex else selectedIndex - 1)
            true
        }
        (event.key == Key.Enter || event.key == Key.NumPadEnter) && primary -> {
            current?.let(onSendToNoteelus)
            true
        }
        event.key == Key.Enter || event.key == Key.NumPadEnter -> {
            current?.let { onInsertAtCursor(it, event.isShiftPressed) }
            true
        }
        primary && !event.isAltPressed && event.key == Key.P -> {
            current?.let(onTogglePin)
            true
        }
        primary && !event.isAltPressed && (event.key == Key.Backspace || event.key == Key.Delete) -> {
            current?.let(onDeleteEntry)
            true
        }
        else -> false
    }
}
