package com.melanoxy.noteelus.ui.capture

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureShortcutAction
import com.melanoxy.noteelus.data.capture.DesktopCaptureSettingsSnapshot
import com.melanoxy.noteelus.data.capture.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.data.capture.TrayAnchorRect
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.screens.settings.SettingsSwitch
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import kotlin.math.roundToInt

@Composable
internal fun DesktopTrayPopoverWindow(
    visible: Boolean,
    initialTab: Int,
    anchorRect: TrayAnchorRect?,
    isRecording: Boolean,
    recordingSeconds: Int,
    isLockedHidden: Boolean,
    settingsSnapshot: DesktopCaptureSettingsSnapshot,
    clipboardStore: ClipboardHistoryStore,
    appearance: UserPreferencesEntity,
    onDismiss: () -> Unit,
    onFocusLostDismiss: () -> Unit = onDismiss,
    onOpenMainWindow: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuitApp: () -> Unit,
    onSelectDestination: (CaptureDestinationKind) -> Unit,
    onTogglePostCapturePreview: (Boolean) -> Unit = {},
    onTriggerAction: (CaptureShortcutAction) -> Unit,
    onTriggerOcr: () -> Unit,
    onStopRecording: () -> Unit,
    onCopyClipboard: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onInsertClipboardAtCursor: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onToggleClipboardPaused: () -> Unit,
    onOpenClipboardUrl: (String) -> Unit = {},
    onExpandClipboardEntry: (ClipboardEntry) -> Unit = {},
    onRevealClipboardFile: (String) -> Unit = {},
    onConfigureWindow: () -> Unit = {},
    onConfigurePreviewWindow: () -> Unit = {},
    onRegisterOutsideClick: (onOutsideClick: () -> Unit) -> () -> Unit = { {} },
    semanticSearch: (suspend (String, List<ClipboardEntry>) -> Map<String, Float>)? = null,
) {
    if (!visible) return

    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnFocusLostDismiss by rememberUpdatedState(onFocusLostDismiss)
    DisposableEffect(visible) {
        val stopOutside = onRegisterOutsideClick { currentOnDismiss() }
        val stopEsc = DesktopGlobalHotkeyRegistry.registerEscapeKeyListener { currentOnDismiss() }
        onDispose {
            stopEsc()
            stopOutside()
        }
    }

    var activeTab by remember(visible, initialTab) { mutableIntStateOf(initialTab) }
    var hoveredClipEntry by remember(visible, activeTab) { mutableStateOf<ClipboardEntry?>(null) }
    var hoveredRowCenterY by remember(visible, activeTab) { mutableStateOf<Int?>(null) }
    val allEntries by clipboardStore.entriesFlow.collectAsState()

    val popoverShadowPad = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 24.dp)
    val popoverW = 328.dp
    val popoverH = when {
        activeTab == 0 && isRecording -> 470.dp
        activeTab == 0 -> 428.dp
        isRecording -> 474.dp
        else -> 432.dp
    }
    val computedPos = remember(anchorRect, visible) {
        computePopoverPosition(anchorRect, widthPx = 328, heightPx = popoverH.value.toInt())
    }
    val windowState = rememberWindowState(
        position = computedPos,
        size = DpSize(popoverW, popoverH),
    )
    LaunchedEffect(popoverH) {
        windowState.size = DpSize(popoverW, popoverH)
    }
    LaunchedEffect(computedPos) {
        windowState.position = computedPos
    }

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Tray",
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
        remember(window) {
            if (!KeychainPlatformActions.isMacOs && !window.isDisplayable) {
                runCatching { window.type = java.awt.Window.Type.UTILITY }
            }
            Unit
        }
        LaunchedEffect(window) {
            onConfigureWindow()
            kotlinx.coroutines.delay(50L)
            onConfigureWindow()
        }
        DisposableEffect(window) {
            val focusListener = object : WindowFocusListener {
                override fun windowGainedFocus(e: WindowEvent?) = Unit
                override fun windowLostFocus(e: WindowEvent?) {
                    currentOnFocusLostDismiss()
                }
            }
            window.addWindowFocusListener(focusListener)
            onDispose { window.removeWindowFocusListener(focusListener) }
        }

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            TrayPopoverCardContent(
                activeTab = activeTab,
                onActiveTabChange = { activeTab = it },
                isRecording = isRecording,
                recordingSeconds = recordingSeconds,
                isLockedHidden = isLockedHidden,
                settingsSnapshot = settingsSnapshot,
                allEntries = allEntries,
                searchEntries = { query, list -> clipboardStore.search(query, list) },
                semanticSearch = semanticSearch,
                imageFileOf = clipboardStore::imageFileOf,
                onDismiss = onDismiss,
                onOpenMainWindow = onOpenMainWindow,
                onOpenSettings = onOpenSettings,
                onQuitApp = onQuitApp,
                onSelectDestination = onSelectDestination,
                onTogglePostCapturePreview = onTogglePostCapturePreview,
                onTriggerAction = onTriggerAction,
                onTriggerOcr = onTriggerOcr,
                onStopRecording = onStopRecording,
                onCopyClipboard = onCopyClipboard,
                onInsertClipboardAtCursor = onInsertClipboardAtCursor,
                onToggleClipboardPaused = onToggleClipboardPaused,
                onTogglePin = { clipboardStore.togglePin(it.id) },
                onDeleteEntry = { clipboardStore.delete(it.id) },
                onClearUnpinned = clipboardStore::clearUnpinned,
                onClipHoverEnter = { hoveredClipEntry = it },
                onClipHoverExit = { id -> if (hoveredClipEntry?.id == id) hoveredClipEntry = null },
                onClipHoverRowCenterY = { rowYDp ->
                    hoveredRowCenterY = windowState.position.y.value.roundToInt() + rowYDp
                },
                modifier = Modifier.fillMaxSize().padding(popoverShadowPad),
            )
        }
    }

    val hostCardBounds = remember(windowState.position, popoverH) {
        val px = windowState.position.x.value.roundToInt()
        val py = windowState.position.y.value.roundToInt()
        Rectangle(px + 20, py + 8, 288, (popoverH.value.toInt() - 32).coerceAtLeast(100))
    }
    DesktopClipboardHoverPreviewWindow(
        entry = if (activeTab == 1) hoveredClipEntry else null,
        hostCardBounds = hostCardBounds,
        anchorCenterY = if (activeTab == 1) hoveredRowCenterY else null,
        imageFileOf = clipboardStore::imageFileOf,
        appearance = appearance,
        onOpenUrl = onOpenClipboardUrl,
        onExpandEntry = onExpandClipboardEntry,
        onRevealFile = onRevealClipboardFile,
        onConfigureWindow = onConfigurePreviewWindow,
    )
}

@Composable
internal fun TrayPopoverCardContent(
    activeTab: Int,
    onActiveTabChange: (Int) -> Unit,
    isRecording: Boolean,
    recordingSeconds: Int,
    isLockedHidden: Boolean,
    settingsSnapshot: DesktopCaptureSettingsSnapshot,
    allEntries: List<ClipboardEntry>,
    searchEntries: (String, List<ClipboardEntry>) -> List<ClipboardEntry>,
    semanticSearch: (suspend (String, List<ClipboardEntry>) -> Map<String, Float>)? = null,
    imageFileOf: (ClipboardEntry) -> java.io.File?,
    onDismiss: () -> Unit,
    onOpenMainWindow: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuitApp: () -> Unit,
    onSelectDestination: (CaptureDestinationKind) -> Unit,
    onTogglePostCapturePreview: (Boolean) -> Unit = {},
    onTriggerAction: (CaptureShortcutAction) -> Unit,
    onTriggerOcr: () -> Unit,
    onStopRecording: () -> Unit,
    onCopyClipboard: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onInsertClipboardAtCursor: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onToggleClipboardPaused: () -> Unit,
    onTogglePin: (ClipboardEntry) -> Unit,
    onDeleteEntry: (ClipboardEntry) -> Unit,
    onClearUnpinned: () -> Unit,
    initialDestMenuOpen: Boolean = false,
    autoFocusClipboardSearch: Boolean = true,
    onClipHoverEnter: (ClipboardEntry) -> Unit = {},
    onClipHoverExit: (String) -> Unit = {},
    onClipHoverRowCenterY: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var destMenuOpen by remember(activeTab, initialDestMenuOpen) { mutableStateOf(initialDestMenuOpen) }
    var clipQuery by remember { mutableStateOf("") }
    var clipSelectedIdx by remember { mutableIntStateOf(0) }
    var semanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    LaunchedEffect(activeTab, clipQuery, allEntries, semanticSearch) {
        val searchFn = semanticSearch
        val trimmed = clipQuery.trim()
        if (activeTab != 1 || searchFn == null || trimmed.length < 2) {
            semanticScores = emptyMap()
        } else {
            kotlinx.coroutines.delay(140L)
            semanticScores = searchFn(trimmed, allEntries)
        }
    }
    val lexicalEntries = remember(allEntries, clipQuery) { searchEntries(clipQuery, allEntries) }
    val (filteredEntries, semanticOnlyIds) = remember<Pair<List<ClipboardEntry>, Set<String>>>(allEntries, clipQuery, lexicalEntries, semanticScores) {
        if (clipQuery.trim().length < 2 || semanticScores.isEmpty()) {
            lexicalEntries to emptySet()
        } else {
            val lexIds = lexicalEntries.mapTo(HashSet()) { it.id }
            val extra = allEntries
                .filter { it.id !in lexIds && it.id in semanticScores }
                .sortedByDescending { semanticScores[it.id] ?: 0f }
            val ids = extra.mapTo(HashSet()) { it.id }
            (lexicalEntries + extra) to ids
        }
    }
    val shape = RoundedCornerShape(12.dp)
    val shortcutsByAction = remember(settingsSnapshot.shortcuts) {
        settingsSnapshot.shortcuts.associateBy { it.action }
    }
    Column(
        modifier = modifier
            .captureWindowShadow(12.dp, Notee.colors.isDark)
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.5.dp, Notee.colors.menuBorder, shape)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    if (destMenuOpen) {
                        destMenuOpen = false
                    } else {
                        onDismiss()
                    }
                    true
                } else false
            }
            .padding(8.dp),
    ) {
        // Top sliding segmented tabs (no redundant app title header)
        PopoverSlidingTabs(
            activeTab = activeTab,
            onSelectTab = onActiveTabChange,
        )

        Spacer(Modifier.height(6.dp))

        if (isRecording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFFEB3B34).copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFEB3B34)))
                    Text(
                        text = "Enregistrement %02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60),
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    )
                }
                TrayFooterTextButton(
                    label = "Arrêter",
                    textColor = Color(0xFFEB3B34),
                    hoverTextColor = Color(0xFFEB3B34),
                    fontWeight = FontWeight.SemiBold,
                    onClick = {
                        onStopRecording()
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        if (activeTab == 0) {
            TraySectionHeader("ÉCRAN")
            TrayMenuRow(
                label = "Capture d’écran",
                shortcut = shortcutsByAction[CaptureShortcutAction.SCREENSHOT_AREA]?.takeIf { it.enabled }?.displayLabel,
                icon = CapturePopoverIcons.ScreenshotArea,
            ) {
                onTriggerAction(CaptureShortcutAction.SCREENSHOT_AREA)
            }
            TrayMenuRow(
                label = "Capture défilante",
                shortcut = shortcutsByAction[CaptureShortcutAction.SCROLL_SCREENSHOT]?.takeIf { it.enabled }?.displayLabel,
                icon = CapturePopoverIcons.ScrollCapture,
            ) {
                onTriggerAction(CaptureShortcutAction.SCROLL_SCREENSHOT)
            }
            TrayMenuRow(
                label = "Enregistrer la vidéo",
                shortcut = shortcutsByAction[CaptureShortcutAction.VIDEO_CAPTURE]?.takeIf { it.enabled }?.displayLabel,
                iconContent = { tint ->
                    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = CapturePopoverIcons.VideoRecordRing,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(16.dp),
                        )
                        Box(Modifier.size(5.dp).clip(CircleShape).background(Notee.colors.accent))
                    }
                },
            ) {
                onTriggerAction(CaptureShortcutAction.VIDEO_CAPTURE)
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                thickness = 0.5.dp,
                color = Notee.colors.menuBorder,
            )

            TraySectionHeader("CONTENU")
            TrayMenuRow(
                label = "Note rapide",
                shortcut = shortcutsByAction[CaptureShortcutAction.TEXT_CAPTURE]?.takeIf { it.enabled }?.displayLabel,
                icon = CapturePopoverIcons.QuickNote,
            ) {
                onTriggerAction(CaptureShortcutAction.TEXT_CAPTURE)
            }
            TrayMenuRow(
                label = "Extraire le texte (OCR)",
                shortcut = shortcutsByAction[CaptureShortcutAction.OCR_CAPTURE]?.takeIf { it.enabled }?.displayLabel,
                icon = CapturePopoverIcons.OcrScan,
            ) {
                onTriggerAction(CaptureShortcutAction.OCR_CAPTURE)
            }
            TrayMenuRow(
                label = "Webclip",
                shortcut = shortcutsByAction[CaptureShortcutAction.WEBCLIP]?.takeIf { it.enabled }?.displayLabel,
                icon = CapturePopoverIcons.WebClipCard,
            ) {
                onTriggerAction(CaptureShortcutAction.WEBCLIP)
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                thickness = 0.5.dp,
                color = Notee.colors.menuBorder,
            )

            val specificNoteTitle = remember(settingsSnapshot.defaultDestinationNoteId, settingsSnapshot.availableNotes) {
                settingsSnapshot.defaultDestinationNoteId?.let { id ->
                    settingsSnapshot.availableNotes.firstOrNull { it.noteId == id }?.title?.takeIf { it.isNotBlank() }
                }
            }
            DestinationSelectorRow(
                label = destinationLabel(settingsSnapshot),
                currentKind = settingsSnapshot.defaultDestinationKind,
                specificNoteTitle = specificNoteTitle,
                expanded = destMenuOpen,
                onExpandedChange = { destMenuOpen = it },
                onSelect = { kind -> onSelectDestination(kind) },
            )
            PostCapturePreviewToggleRow(
                showPreview = !settingsSnapshot.directSilentSave,
                onToggle = onTogglePostCapturePreview,
            )
            Spacer(Modifier.weight(1f))
        } else {
            if (isLockedHidden) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Historique masqué (app verrouillée)",
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                    )
                }
            } else {
                ClipboardHistoryListContent(
                    entries = filteredEntries,
                    query = clipQuery,
                    onQueryChange = { clipQuery = it; clipSelectedIdx = 0 },
                    selectedIndex = clipSelectedIdx,
                    onSelectIndex = { clipSelectedIdx = it },
                    isPaused = settingsSnapshot.clipboardPaused,
                    linkedNoteTitle = if (settingsSnapshot.linkedNoteEnabled) settingsSnapshot.linkedNoteTitle else null,
                    imageFileOf = imageFileOf,
                    onCopyEntry = { entry, plain ->
                        onDismiss()
                        onCopyClipboard(entry, plain)
                    },
                    onInsertAtCursor = { entry, plain ->
                        onDismiss()
                        onInsertClipboardAtCursor(entry, plain)
                    },
                    onTogglePin = onTogglePin,
                    onDeleteEntry = onDeleteEntry,
                    onTogglePaused = onToggleClipboardPaused,
                    onClearUnpinned = onClearUnpinned,
                    autoFocusSearch = autoFocusClipboardSearch,
                    compact = true,
                    semanticEntryIds = semanticOnlyIds,
                    shortcutHint = shortcutsByAction[CaptureShortcutAction.CLIPBOARD_HISTORY]?.takeIf { it.enabled }?.displayLabel,
                    onHoverEnter = onClipHoverEnter,
                    onHoverExit = onClipHoverExit,
                    onHoverRowCenterY = onClipHoverRowCenterY,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            thickness = 0.5.dp,
            color = Notee.colors.menuBorder,
        )

        // Flat native footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrayFooterTextButton(
                label = "Ouvrir Noteelus",
                textColor = Notee.colors.text,
                hoverTextColor = Notee.colors.text,
                fontWeight = FontWeight.Medium,
                onClick = {
                    onOpenMainWindow()
                },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TraySettingsIconButton {
                    onOpenSettings()
                }
                TrayFooterTextButton(
                    label = "Quitter",
                    textColor = Notee.colors.textMuted,
                    hoverTextColor = Notee.colors.text,
                    fontWeight = FontWeight.Normal,
                    onClick = {
                        onQuitApp()
                    },
                )
            }
        }
    }
}

private fun destinationLabel(snapshot: DesktopCaptureSettingsSnapshot): String =
    when (snapshot.defaultDestinationKind) {
        CaptureDestinationKind.INBOX -> "Captures (Inbox)"
        CaptureDestinationKind.ACTIVE_NOTE -> "Note active"
        CaptureDestinationKind.NEW_NOTE -> "Nouvelle note"
        CaptureDestinationKind.CLIPBOARD -> "Presse-papiers"
        CaptureDestinationKind.SPECIFIC_NOTE -> {
            snapshot.availableNotes.firstOrNull { it.noteId == snapshot.defaultDestinationNoteId }?.title
                ?: "Note choisie"
        }
    }

@Composable
private fun PopoverSlidingTabs(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
) {
    val trackBg = if (Notee.colors.isDark) {
        Notee.colors.windowBg.copy(alpha = 0.7f)
    } else {
        Notee.colors.windowBg
    }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val latestActiveTab by rememberUpdatedState(activeTab)
    val thumbFraction by animateFloatAsState(
        targetValue = dragFraction ?: activeTab.toFloat(),
        animationSpec = if (dragFraction != null) {
            snap()
        } else {
            spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioNoBouncy,
            )
        },
        label = "TrayTabSliderThumb",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(trackBg)
            .padding(2.dp),
    ) {
        val halfWidth = maxWidth / 2
        val halfWidthPx = with(LocalDensity.current) { halfWidth.toPx().coerceAtLeast(1f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(halfWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragFraction = latestActiveTab.toFloat() },
                        onDragEnd = {
                            val target = if ((dragFraction ?: latestActiveTab.toFloat()) >= 0.5f) 1 else 0
                            dragFraction = null
                            onSelectTab(target)
                        },
                        onDragCancel = { dragFraction = null },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val cur = dragFraction ?: latestActiveTab.toFloat()
                            dragFraction = (cur + dragAmount / halfWidthPx).coerceIn(0f, 1f)
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .offset(x = halfWidth * thumbFraction)
                    .width(halfWidth)
                    .fillMaxHeight()
                    .shadow(if (Notee.colors.isDark) 0.dp else 1.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.selectedBg),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                listOf("Captures", "Presse-papiers").forEachIndexed { index, label ->
                    val interaction = remember { MutableInteractionSource() }
                    val hovered by interaction.collectIsHoveredAsState()
                    val activeAmount = if (index == 0) {
                        (1f - thumbFraction).coerceIn(0f, 1f)
                    } else {
                        thumbFraction.coerceIn(0f, 1f)
                    }
                    val baseColor = lerp(Notee.colors.textMuted, Notee.colors.text, activeAmount)
                    val textColor = if (hovered && activeAmount < 0.5f) {
                        lerp(baseColor, Notee.colors.text, 0.35f)
                    } else {
                        baseColor
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .hoverable(interaction)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelectTab(index) },
                            )
                            .pointerHoverIcon(PointerIcon.Hand),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            textAlign = TextAlign.Center,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = textColor,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TraySectionHeader(title: String) {
    Text(
        text = title,
        style = NoteeStyle().copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            color = Notee.colors.textHint,
        ),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun TrayMenuRow(
    label: String,
    shortcut: String?,
    icon: ImageVector? = null,
    iconContent: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val tint = if (hovered) Notee.colors.text else Notee.colors.icon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        when {
            iconContent != null -> iconContent(tint)
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!shortcut.isNullOrBlank()) {
            Text(
                text = shortcut,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    color = Notee.colors.textHint,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PostCapturePreviewToggleRow(
    showPreview: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp)
            .clip(RoundedCornerShape(6.dp))
            .toggleable(
                value = showPreview,
                role = Role.Switch,
                onValueChange = onToggle,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Aperçu après capture",
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
                color = Notee.colors.textMuted,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        SettingsSwitch(checked = showPreview)
    }
}

@Composable
private fun DestinationSelectorRow(
    label: String,
    currentKind: CaptureDestinationKind,
    specificNoteTitle: String?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (CaptureDestinationKind) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pillBg = when {
        expanded || hovered -> Notee.colors.menuLit
        Notee.colors.isDark -> Notee.colors.windowBg.copy(alpha = 0.65f)
        else -> Notee.colors.windowBg
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Enregistrer dans",
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
                color = Notee.colors.textMuted,
            ),
        )
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(pillBg)
                    .hoverable(interaction)
                    .clickable { onExpandedChange(!expanded) }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = label,
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.text,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "▾",
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                )
            }

            NoteeDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = false),
                modifier = Modifier.widthIn(min = 176.dp, max = 216.dp),
            ) {
                DestinationDropdownOption(
                    label = "Captures (Inbox)",
                    selected = currentKind == CaptureDestinationKind.INBOX,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.INBOX)
                    },
                )
                DestinationDropdownOption(
                    label = "Note active",
                    selected = currentKind == CaptureDestinationKind.ACTIVE_NOTE,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.ACTIVE_NOTE)
                    },
                )
                DestinationDropdownOption(
                    label = "Nouvelle note",
                    selected = currentKind == CaptureDestinationKind.NEW_NOTE,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.NEW_NOTE)
                    },
                )
                DestinationDropdownOption(
                    label = "Presse-papiers",
                    selected = currentKind == CaptureDestinationKind.CLIPBOARD,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(CaptureDestinationKind.CLIPBOARD)
                    },
                )
                if (!specificNoteTitle.isNullOrBlank()) {
                    DestinationDropdownOption(
                        label = specificNoteTitle,
                        selected = currentKind == CaptureDestinationKind.SPECIFIC_NOTE,
                        onClick = {
                            onExpandedChange(false)
                            onSelect(CaptureDestinationKind.SPECIFIC_NOTE)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun DestinationDropdownOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = Notee.colors.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Notee.colors.text,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun TrayFooterTextButton(
    label: String,
    textColor: Color,
    hoverTextColor: Color,
    fontWeight: FontWeight,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = fontWeight,
                color = if (hovered) hoverTextColor else textColor,
            ),
        )
    }
}

@Composable
private fun TraySettingsIconButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ActionbarIconPack.Settings,
            contentDescription = null,
            tint = if (hovered) Notee.colors.text else Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
    }
}

internal fun pickScreenForAnchor(
    anchor: TrayAnchorRect?,
    pointer: Point?,
    screens: List<Rectangle>,
): Rectangle {
    if (screens.isEmpty()) return Rectangle(0, 0, 1440, 900)
    if (anchor != null) {
        val cx = anchor.x + anchor.width / 2.0
        val cy = anchor.y + anchor.height / 2.0
        screens.firstOrNull { r ->
            cx >= r.x && cx < r.x + r.width && cy >= r.y && cy < r.y + r.height
        }?.let { return it }
        return screens.minByOrNull { r ->
            val dx = when {
                cx < r.x -> r.x - cx
                cx > r.x + r.width -> cx - (r.x + r.width)
                else -> 0.0
            }
            val dy = when {
                cy < r.y -> r.y - cy
                cy > r.y + r.height -> cy - (r.y + r.height)
                else -> 0.0
            }
            dx * dx + dy * dy
        } ?: screens.first()
    }
    if (pointer != null) {
        screens.firstOrNull { r -> r.contains(pointer) }?.let { return it }
    }
    return screens.first()
}

internal fun activeScreenConfiguration(anchor: TrayAnchorRect? = null): GraphicsConfiguration? {
    val ge = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment() }.getOrNull() ?: return null
    val configs = runCatching { ge.screenDevices.mapNotNull { it.defaultConfiguration } }.getOrNull().orEmpty()
    if (configs.isEmpty()) return ge.defaultScreenDevice?.defaultConfiguration
    val pointer = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
    val pickedBounds = pickScreenForAnchor(anchor, pointer, configs.map { it.bounds })
    return configs.firstOrNull { it.bounds == pickedBounds } ?: ge.defaultScreenDevice?.defaultConfiguration
}

internal fun computePopoverPositionForBounds(
    anchor: TrayAnchorRect?,
    widthPx: Int,
    heightPx: Int,
    bounds: Rectangle,
    topInset: Int,
    bottomInset: Int,
    isMacOs: Boolean,
): WindowPosition {
    if (anchor == null) {
        val x = (bounds.x + bounds.width - widthPx - 16).coerceAtLeast(bounds.x + 8)
        val y = if (isMacOs) {
            bounds.y + topInset + 6
        } else {
            (bounds.y + bounds.height - heightPx - bottomInset - 8).coerceAtLeast(bounds.y + 8)
        }
        return WindowPosition(x.dp, y.dp)
    }
    val centeredX = (anchor.x + anchor.width / 2.0 - widthPx / 2.0).toInt()
    val maxX = bounds.x + bounds.width - widthPx - 8
    val x = centeredX.coerceIn(bounds.x + 8, maxX.coerceAtLeast(bounds.x + 8))
    val y = if (isMacOs) {
        val maxY = bounds.y + bounds.height - heightPx - 8
        (anchor.y + anchor.height + 6).toInt().coerceIn(bounds.y + topInset.coerceAtLeast(24), maxY.coerceAtLeast(bounds.y + 24))
    } else {
        val maxY = (bounds.y + bounds.height - heightPx - bottomInset + 16).coerceAtLeast(bounds.y + 8)
        if (anchor.y < bounds.y + bounds.height / 2.0) {
            (anchor.y + anchor.height + 6).toInt().coerceIn(bounds.y + topInset.coerceAtLeast(8), maxY)
        } else {
            (anchor.y - heightPx - 8).toInt().coerceIn(bounds.y + 8, maxY)
        }
    }
    return WindowPosition(x.dp, y.dp)
}

private fun computePopoverPosition(anchor: TrayAnchorRect?, widthPx: Int, heightPx: Int): WindowPosition {
    val screen = activeScreenConfiguration(anchor)
    val bounds = screen?.bounds ?: Rectangle(0, 0, 1440, 900)
    val insets = runCatching {
        if (screen != null) Toolkit.getDefaultToolkit().getScreenInsets(screen) else null
    }.getOrNull()
    return computePopoverPositionForBounds(
        anchor = anchor,
        widthPx = widthPx,
        heightPx = heightPx,
        bounds = bounds,
        topInset = insets?.top ?: 28,
        bottomInset = insets?.bottom ?: 48,
        isMacOs = KeychainPlatformActions.isMacOs,
    )
}
