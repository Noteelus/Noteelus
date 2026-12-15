package com.melanoxy.noteelus.ui.capture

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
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
    var semanticScores by remember(visible) { mutableStateOf<Map<String, Float>>(emptyMap()) }
    LaunchedEffect(visible, query, allEntries, semanticSearch) {
        val searchFn = semanticSearch
        val trimmed = query.trim()
        if (!visible || searchFn == null || trimmed.length < 2) {
            semanticScores = emptyMap()
        } else {
            kotlinx.coroutines.delay(140L)
            semanticScores = searchFn(trimmed, allEntries)
        }
    }
    val lexicalFiltered = remember(allEntries, query) { store.search(query, allEntries) }
    val (filtered, semanticOnlyIds) = remember<Pair<List<ClipboardEntry>, Set<String>>>(allEntries, query, lexicalFiltered, semanticScores) {
        if (query.trim().length < 2 || semanticScores.isEmpty()) {
            lexicalFiltered to emptySet()
        } else {
            val lexIds = lexicalFiltered.mapTo(HashSet()) { it.id }
            val extra = allEntries
                .filter { it.id !in lexIds && it.id in semanticScores }
                .sortedByDescending { semanticScores[it.id] ?: 0f }
            val ids = extra.mapTo(HashSet()) { it.id }
            (lexicalFiltered + extra) to ids
        }
    }

    LaunchedEffect(filtered.size) {
        if (selectedIndex > filtered.lastIndex) selectedIndex = filtered.lastIndex.coerceAtLeast(0)
    }

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Presse-papiers",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        state = windowState,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                onDismiss()
                true
            } else false
        },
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
                    onDismiss()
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

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .shadow(16.dp, shape)
                    .clip(shape)
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.borderSoft, shape)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val primary = if (KeychainPlatformActions.isMacOs) event.isMetaPressed else event.isCtrlPressed
                        val current = filtered.getOrNull(selectedIndex)
                        when {
                            event.key == Key.Escape -> {
                                onDismiss(); true
                            }
                            event.key == Key.DirectionDown -> {
                                if (filtered.isNotEmpty()) selectedIndex = (selectedIndex + 1) % filtered.size
                                true
                            }
                            event.key == Key.DirectionUp -> {
                                if (filtered.isNotEmpty()) selectedIndex = if (selectedIndex <= 0) filtered.lastIndex else selectedIndex - 1
                                true
                            }
                            event.key == Key.Enter && primary -> {
                                current?.let { onSendToNoteelus(it); onDismiss() }
                                true
                            }
                            event.key == Key.Enter -> {
                                current?.let { onInsertAtCursor(it, event.isShiftPressed); onDismiss() }
                                true
                            }
                            primary && event.key == Key.P -> {
                                current?.let { store.togglePin(it.id) }
                                true
                            }
                            primary && event.key == Key.Backspace -> {
                                current?.let { store.delete(it.id) }
                                true
                            }
                            else -> false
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
                            onQueryChange = {
                                query = it
                                selectedIndex = 0
                            },
                            selectedIndex = selectedIndex,
                            onSelectIndex = { selectedIndex = it },
                            isPaused = isPaused,
                            linkedNoteTitle = linkedNoteTitle,
                            imageFileOf = store::imageFileOf,
                            onCopyEntry = { entry, plain ->
                                onCopyEntry(entry, plain)
                                onDismiss()
                            },
                            onInsertAtCursor = { entry, plain ->
                                onInsertAtCursor(entry, plain)
                                onDismiss()
                            },
                            onTogglePin = { entry -> store.togglePin(entry.id) },
                            onDeleteEntry = { entry -> store.delete(entry.id) },
                            onTogglePaused = onTogglePaused,
                            onClearUnpinned = store::clearUnpinned,
                            autoFocusSearch = true,
                            semanticEntryIds = semanticOnlyIds,
                            onHoverEnter = { hoveredClipEntry = it },
                            onHoverExit = { id -> if (hoveredClipEntry?.id == id) hoveredClipEntry = null },
                            onHoverRowCenterY = { rowYDp ->
                                hoveredRowCenterY = (paletteBounds?.y?.minus(10) ?: windowState.position.y.value.roundToInt()) + rowYDp
                            },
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
