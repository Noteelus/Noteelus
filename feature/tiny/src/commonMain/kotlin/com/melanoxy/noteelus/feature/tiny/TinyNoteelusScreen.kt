package com.melanoxy.noteelus.feature.tiny

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.database.model.EditorFont
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.feature.comic.ComicReaderOverlay
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.explorer.IMPORTED_EXTENSIONS
import com.melanoxy.noteelus.core.notee.code.utils.highlightNotee
import com.melanoxy.noteelus.core.filekit.drop.filesDropTarget
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeView
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeViewer
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateIcon
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.feature.shell.localai.LocalTranslatorPanel
import com.melanoxy.noteelus.core.resources.local_ai_translator_title
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.NoteeCompositionItem
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.CoralOrangeColor
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.OceanTealColor
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_tiny_folder_position
import com.melanoxy.noteelus.core.resources.tiny_action_close
import com.melanoxy.noteelus.core.resources.tiny_action_close_tab
import com.melanoxy.noteelus.core.resources.tiny_action_integrate
import com.melanoxy.noteelus.core.resources.tiny_action_integrate_all
import com.melanoxy.noteelus.core.resources.tiny_action_open_file
import com.melanoxy.noteelus.core.resources.tiny_action_open_noteelus
import com.melanoxy.noteelus.core.resources.tiny_action_save
import com.melanoxy.noteelus.core.resources.tiny_badge_converted
import com.melanoxy.noteelus.core.resources.tiny_badge_read_only
import com.melanoxy.noteelus.core.resources.tiny_drop_hint
import com.melanoxy.noteelus.core.resources.tiny_empty_hint
import com.melanoxy.noteelus.core.resources.tiny_loading
import com.melanoxy.noteelus.core.resources.tiny_mode_rendered
import com.melanoxy.noteelus.core.resources.tiny_mode_source
import com.melanoxy.noteelus.core.resources.tiny_mode_split
import org.jetbrains.compose.resources.stringResource

internal fun tinyFormatAccent(format: TinyFileFormat): Color = when (format) {
    TinyFileFormat.Markdown -> ElectricBlueColor
    TinyFileFormat.Json -> AmberGoldColor
    TinyFileFormat.RichDocument -> OceanTealColor
    TinyFileFormat.PlainText -> ForestGreenColor
    TinyFileFormat.Comic -> Color(0xFF6366F1)
    TinyFileFormat.Unsupported -> CoralOrangeColor
}

// Formats the parent directory of a disk file concisely (last 2 folders, e.g. "Documents / Q4")
private fun formatCompactParentPath(fullPath: String): String {
    val parts = fullPath.replace('\\', '/').split('/').filter { it.isNotEmpty() }
    if (parts.size <= 1) return ""
    val parentParts = parts.dropLast(1)
    return parentParts.takeLast(2).joinToString(" / ")
}

@Composable
fun TinyNoteelusScreen(
    session: TinyExternalSession,
    noteRepository: NoteRepository?,
    noteFiles: NoteFiles?,
    noteeManager: NoteeManager?,
    fileStorageManager: FileStorageManager?,
    filePicker: FilePicker?,
    appLock: AppLock?,
    isDesktop: Boolean,
    macTrafficLightInset: Dp = 0.dp,
    comicBookOpener: ComicBookOpener? = null,
    comicReaderPreferences: ComicReaderPreferences? = null,
    fileSaver: FileSaver? = null,
    isWindowFullScreen: Boolean = false,
    onToggleWindowFullScreen: (() -> Unit)? = null,
    onOpenMainNoteelus: (() -> Unit)? = null,
    onRequestCloseAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by session.state.collectAsState()
    val activeTab = state.activeTab
    val scope = rememberCoroutineScope()

    var integrateTargets by remember { mutableStateOf<List<TinyExternalTab>?>(null) }
    var pendingCloseTabId by remember { mutableStateOf<Long?>(null) }
    var isDraggingFiles by remember { mutableStateOf(false) }
    var showTranslatorMode by remember { mutableStateOf(false) }

    // Clear transient save confirmation after a brief beat
    LaunchedEffect(activeTab?.id, activeTab?.statusMessage) {
        val tabId = activeTab?.id ?: return@LaunchedEffect
        val msg = activeTab.statusMessage ?: return@LaunchedEffect
        if (!activeTab.isStatusError && msg.isNotEmpty()) {
            delay(2600L)
            session.clearStatus(tabId)
        }
    }

    fun requestCloseTab(tab: TinyExternalTab) {
        if (tab.canSaveNow) {
            pendingCloseTabId = tab.id
        } else {
            session.closeTab(tab.id)
        }
    }

    CompositionLocalProvider(LocalContentColor provides Notee.colors.text) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Notee.colors.windowBg)
            .filesDropTarget(
                canDrop = { true },
                onMove = { isDraggingFiles = true },
                onExit = { isDraggingFiles = false },
                onDrop = { dropped, _ ->
                    isDraggingFiles = false
                    if (dropped.isNotEmpty()) session.openFiles(dropped)
                },
            )
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val cmd = ev.isMetaPressed || ev.isCtrlPressed
                if (!cmd) return@onPreviewKeyEvent false
                val current = activeTab ?: return@onPreviewKeyEvent false
                when {
                    ev.key == Key.S && !ev.isShiftPressed -> {
                        if (current.canSaveNow) scope.launch { session.saveToDisk(current.id) }
                        true
                    }
                    ev.key == Key.W && !ev.isShiftPressed -> {
                        requestCloseTab(current)
                        true
                    }
                    ev.key == Key.One && current.format != TinyFileFormat.Comic -> {
                        session.setViewMode(current.id, TinyViewMode.Rendered)
                        true
                    }
                    ev.key == Key.Two && current.format != TinyFileFormat.Comic -> {
                        session.setViewMode(current.id, TinyViewMode.Split)
                        true
                    }
                    ev.key == Key.Three && current.format != TinyFileFormat.Comic -> {
                        session.setViewMode(current.id, TinyViewMode.Source)
                        true
                    }
                    ev.key == Key.I && ev.isShiftPressed && current.canIntegrate && noteRepository != null -> {
                        integrateTargets = listOf(current)
                        true
                    }
                    ev.key == Key.LeftBracket && ev.isShiftPressed -> {
                        session.selectRelativeTab(-1)
                        true
                    }
                    ev.key == Key.RightBracket && ev.isShiftPressed -> {
                        session.selectRelativeTab(1)
                        true
                    }
                    else -> false
                }
            },
    ) {
        val allowSplit = maxWidth >= 640.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Row 1: Unified Tab Strip (+ open file + open Noteelus / close)
            TinyTabStrip(
                tabs = state.tabs,
                activeTabId = if (showTranslatorMode) null else activeTab?.id,
                leadingInset = macTrafficLightInset,
                isDesktop = isDesktop,
                onToggleTranslator = { showTranslatorMode = !showTranslatorMode },
                onSelectTab = { id ->
                    showTranslatorMode = false
                    session.selectTab(id)
                },
                onCloseTab = ::requestCloseTab,
                onPickMoreFiles = filePicker?.let { picker ->
                    {
                        scope.launch {
                            val picked = picker.pickFiles(IMPORTED_EXTENSIONS + COMIC_TINY_EXTENSIONS)
                            if (picked.isNotEmpty()) {
                                showTranslatorMode = false
                                session.openFiles(picked)
                            }
                        }
                    }
                },
                onOpenMainNoteelus = onOpenMainNoteelus,
                onCloseAll = onRequestCloseAll,
            )

            HorizontalDivider(thickness = 1.dp, color = Notee.colors.cardBorder)

            // Row 2: Slim Mode Switcher + File Actions (Save / Integrate / Integrate All)
            // Hidden for Comic tabs or when Local Translator mode is active.
            if (!showTranslatorMode && activeTab != null && activeTab.format != TinyFileFormat.Comic) {
                TinyActionToolbar(
                    tab = activeTab,
                    allowSplit = allowSplit,
                    integrableCount = state.integrableTabs.size,
                    canIntegrateToLibrary = noteRepository != null,
                    onModeChange = { mode -> session.setViewMode(activeTab.id, mode) },
                    onSave = { scope.launch { session.saveToDisk(activeTab.id) } },
                    onIntegrateOne = { integrateTargets = listOf(activeTab) },
                    onIntegrateAll = { integrateTargets = state.integrableTabs },
                )
                HorizontalDivider(thickness = 1.dp, color = Notee.colors.cardBorder.copy(alpha = 0.7f))
            }

            // Main Content Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Notee.colors.cardBg),
            ) {
                if (showTranslatorMode) {
                    val prefill = remember(activeTab?.id, showTranslatorMode) {
                        (activeTab?.loadState as? TinyTabLoadState.Ready)?.sourceText?.take(3_500).orEmpty()
                    }
                    LocalTranslatorPanel(
                        initialSourceText = prefill,
                        onSaveAsNote = noteRepository?.let { repo ->
                            { title, body ->
                                scope.launch {
                                    val place = repo.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
                                    if (place != null) repo.importNotes(place, listOf(title to body))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (activeTab != null) {
                    TinyTabContentStage(
                        tab = activeTab,
                        effectiveMode = if (!allowSplit && activeTab.viewMode == TinyViewMode.Split) {
                            TinyViewMode.Rendered
                        } else {
                            activeTab.viewMode
                        },
                        isTouch = !isDesktop,
                        fileStorageManager = fileStorageManager,
                        comicBookOpener = comicBookOpener,
                        comicReaderPreferences = comicReaderPreferences,
                        fileSaver = fileSaver,
                        isWindowFullScreen = isWindowFullScreen,
                        onToggleWindowFullScreen = onToggleWindowFullScreen,
                        canIntegrate = noteRepository != null,
                        onIntegrateTab = { integrateTargets = listOf(activeTab) },
                        onCloseTab = { requestCloseTab(activeTab) },
                        onNavigateComicSibling = { delta -> session.navigateComicSibling(activeTab.id, delta) },
                        onEditText = { newText -> session.updateSourceText(activeTab.id, newText) },
                        onUndo = { session.undo(activeTab.id) },
                        onRedo = { session.redo(activeTab.id) },
                    )
                }
            }
        }

        // Translucent drag-and-drop overlay when hovering external files over Tiny Noteelus
        AnimatedVisibility(
            visible = isDraggingFiles,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Notee.colors.windowBg.copy(alpha = 0.86f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Notee.colors.cardBg)
                        .border(1.5.dp, Notee.colors.accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Download,
                        contentDescription = null,
                        tint = Notee.colors.accent,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(Res.string.tiny_drop_hint),
                        style = NoteeStyle().copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.text,
                        ),
                    )
                }
            }
        }

        // Integrate into Noteelus dialog (with inline AppLock unlock if locked)
        val targets = integrateTargets
        if (targets != null && noteRepository != null) {
            TinyIntegrateDialog(
                tabsToIntegrate = targets,
                totalOpenTabCount = state.tabs.size,
                noteRepository = noteRepository,
                appLock = appLock,
                showOpenAfterOption = onOpenMainNoteelus != null,
                onDismiss = { integrateTargets = null },
                onConfirmIntegrate = { spaceId, place, openMainAfter ->
                    val summary = session.integrateTabs(
                        tabIds = targets.map { it.id },
                        targetSpaceId = spaceId,
                        targetPlace = place,
                        noteRepository = noteRepository,
                        noteFiles = noteFiles,
                        noteeManager = noteeManager,
                    )
                    integrateTargets = null
                    if (summary.isSuccess && openMainAfter) {
                        onOpenMainNoteelus?.invoke()
                    }
                },
            )
        }

        // Unsaved disk edit confirmation when closing a single dirty tab
        val closeId = pendingCloseTabId
        if (closeId != null) {
            TinyUnsavedCloseDialog(
                onSaveAndClose = {
                    pendingCloseTabId = null
                    scope.launch {
                        if (session.saveToDisk(closeId)) {
                            session.closeTab(closeId)
                        }
                    }
                },
                onDiscardAndClose = {
                    pendingCloseTabId = null
                    session.closeTab(closeId)
                },
                onCancel = { pendingCloseTabId = null },
            )
        }
    }
    }
}

@Composable
private fun TinyTabStrip(
    tabs: List<TinyExternalTab>,
    activeTabId: Long?,
    leadingInset: Dp,
    isDesktop: Boolean,
    onToggleTranslator: () -> Unit,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (TinyExternalTab) -> Unit,
    onPickMoreFiles: (() -> Unit)?,
    onOpenMainNoteelus: (() -> Unit)?,
    onCloseAll: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isDesktop) 42.dp else 48.dp)
            .background(Notee.colors.windowBg)
            .padding(start = leadingInset + 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            tabs.forEach { tab ->
                TinyTabChip(
                    tab = tab,
                    isActive = tab.id == activeTabId,
                    onClick = { onSelectTab(tab.id) },
                    onClose = { onCloseTab(tab) },
                )
            }
            if (onPickMoreFiles != null) {
                NoteeTooltip(labelResourceId = Res.string.tiny_action_open_file) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onPickMoreFiles),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Plus,
                            contentDescription = stringResource(Res.string.tiny_action_open_file),
                            tint = Notee.colors.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        if (isDesktop) {
            TinyChromeButton(
                label = stringResource(Res.string.local_ai_translator_title),
                icon = LocalTranslateIcon,
                onClick = onToggleTranslator,
            )
            Spacer(Modifier.width(6.dp))
        }

        if (isDesktop && onOpenMainNoteelus != null) {
            TinyChromeButton(
                label = stringResource(Res.string.tiny_action_open_noteelus),
                icon = ActionbarIconPack.FolderOpen,
                onClick = onOpenMainNoteelus,
            )
        } else if (!isDesktop && onCloseAll != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Notee.colors.controlRestBg)
                    .clickable(role = Role.Button, onClick = onCloseAll),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.tiny_action_close),
                    tint = Notee.colors.text,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun TinyTabChip(
    tab: TinyExternalTab,
    isActive: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(
        when {
            isActive -> Notee.colors.cardBg
            isHovered -> Notee.colors.cardBg.copy(alpha = 0.55f)
            else -> Color.Transparent
        }
    )
    val border by animateColorAsState(
        if (isActive) Notee.colors.cardBorder else Color.Transparent,
    )
    val extColor = tinyFormatAccent(tab.format)
    val extTag = tab.displayExtension.uppercase().take(4).ifEmpty { "TXT" }

    Row(
        modifier = Modifier
            .height(30.dp)
            .widthIn(min = 96.dp, max = 210.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(tab.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isTertiaryPressed) {
                            onClose()
                        }
                    }
                }
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .padding(start = 8.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Subtle color-coded extension pill
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(extColor.copy(alpha = if (Notee.colors.isDark) 0.20f else 0.13f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        ) {
            Text(
                text = extTag,
                style = NoteeStyle().copy(
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = extColor,
                ),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = tab.displayFileName,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isActive) Notee.colors.text else Notee.colors.textMuted,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (tab.isDirty) {
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Notee.colors.accent),
            )
        }
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = NoteeIconPack.X,
                contentDescription = stringResource(Res.string.tiny_action_close_tab),
                tint = if (isActive || isHovered) Notee.colors.textMuted else Notee.colors.textHint,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

@Composable
private fun TinyActionToolbar(
    tab: TinyExternalTab,
    allowSplit: Boolean,
    integrableCount: Int,
    canIntegrateToLibrary: Boolean,
    onModeChange: (TinyViewMode) -> Unit,
    onSave: () -> Unit,
    onIntegrateOne: () -> Unit,
    onIntegrateAll: () -> Unit,
) {
    val ready = tab.ready
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (Notee.colors.isDark) Notee.colors.headerBg else Color(0xFFF7F8FA))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // View mode segmented pill (Preview / Split / Source)
        if (ready != null) {
            val modes = if (allowSplit) {
                listOf(
                    TinyViewMode.Rendered to stringResource(Res.string.tiny_mode_rendered),
                    TinyViewMode.Split to stringResource(Res.string.tiny_mode_split),
                    TinyViewMode.Source to stringResource(Res.string.tiny_mode_source),
                )
            } else {
                listOf(
                    TinyViewMode.Rendered to stringResource(Res.string.tiny_mode_rendered),
                    TinyViewMode.Source to stringResource(Res.string.tiny_mode_source),
                )
            }
            val effectiveMode = if (!allowSplit && tab.viewMode == TinyViewMode.Split) TinyViewMode.Rendered else tab.viewMode
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Notee.colors.insetBg)
                    .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(9.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                modes.forEach { (mode, label) ->
                    val selected = mode == effectiveMode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) Notee.colors.cardBg else Color.Transparent)
                            .then(
                                if (selected) Modifier.border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(7.dp))
                                else Modifier
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.RadioButton) { onModeChange(mode) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = label,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Notee.colors.text else Notee.colors.textMuted,
                            ),
                        )
                    }
                }
            }
        }

        // Subtle format / status badge (fills available middle space cleanly)
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ready != null && ready.isConvertedPreview) {
                TinySubtleBadge(
                    text = stringResource(Res.string.tiny_badge_converted),
                    tint = OceanTealColor,
                )
            } else if (ready != null && !ready.canSaveToDisk) {
                TinySubtleBadge(
                    text = stringResource(Res.string.tiny_badge_read_only),
                    tint = Notee.colors.textMuted,
                )
            } else if (tab.path != null && allowSplit) {
                val compactPath = remember(tab.path) { formatCompactParentPath(tab.path) }
                if (compactPath.isNotEmpty()) {
                    Text(
                        text = compactPath,
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.textHint,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (tab.statusMessage != null) {
                Text(
                    text = tab.statusMessage,
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (tab.isStatusError) Notee.colors.error else ForestGreenColor,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Save back to original disk file (only for direct text formats: md/txt/json)
        if (ready != null && ready.canSaveToDisk) {
            val enabled = tab.canSaveNow
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (enabled) Notee.colors.cardBg else Color.Transparent)
                    .border(
                        1.dp,
                        if (enabled) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.cardBorder,
                        RoundedCornerShape(8.dp),
                    )
                    .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onSave)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (tab.isDirty) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Notee.colors.accent),
                    )
                }
                Text(
                    text = stringResource(Res.string.tiny_action_save),
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (enabled) Notee.colors.text else Notee.colors.textHint,
                    ),
                )
            }
        }

        // Integrate All (shown when >= 2 integrable files are accumulated in tabs)
        if (canIntegrateToLibrary && integrableCount >= 2) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onIntegrateAll)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.tiny_action_integrate_all, integrableCount.toString()),
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.text,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Primary Integrate button
        if (canIntegrateToLibrary && tab.canIntegrate) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.accent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onIntegrateOne)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Download,
                    contentDescription = null,
                    tint = Notee.colors.onAccent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(Res.string.tiny_action_integrate),
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.onAccent,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TinyChromeButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(if (hovered) Notee.colors.cardBg else Notee.colors.controlRestBg)
    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Notee.colors.textMuted,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun TinySubtleBadge(text: String, tint: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = if (Notee.colors.isDark) 0.16f else 0.10f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun TinyTabContentStage(
    tab: TinyExternalTab,
    effectiveMode: TinyViewMode,
    isTouch: Boolean,
    fileStorageManager: FileStorageManager?,
    comicBookOpener: ComicBookOpener?,
    comicReaderPreferences: ComicReaderPreferences?,
    fileSaver: FileSaver?,
    isWindowFullScreen: Boolean,
    onToggleWindowFullScreen: (() -> Unit)?,
    canIntegrate: Boolean,
    onIntegrateTab: () -> Unit,
    onCloseTab: () -> Unit,
    onNavigateComicSibling: (Int) -> Unit,
    onEditText: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    when (val load = tab.loadState) {
        TinyTabLoadState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        color = Notee.colors.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(Res.string.tiny_loading),
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                    )
                }
            }
        }

        is TinyTabLoadState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Notee.colors.insetBg)
                        .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.AlertTriangle,
                        contentDescription = null,
                        tint = Notee.colors.error,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = tab.fileName,
                        style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = load.message,
                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                    )
                }
            }
        }

        is TinyTabLoadState.ComicReady -> {
            val progressKey = load.activePath ?: "tiny-comic-${load.activeFileName}"
            val initialPage = remember(progressKey, comicReaderPreferences) {
                comicReaderPreferences?.loadLocalExternalPage(progressKey) ?: 0
            }
            val initialBookmarks = remember(progressKey, comicReaderPreferences) {
                comicReaderPreferences?.loadLocalExternalBookmarks(progressKey).orEmpty()
            }
            var portableTranslationKey by remember(progressKey) { mutableStateOf<String?>(null) }
            LaunchedEffect(progressKey, load.activePath) {
                val src = tab.file.openRandomAccess()
                    ?: runCatching { ByteArrayRandomAccessSource(tab.file.readBytes()) }.getOrNull()
                if (src != null) {
                    val fp = runCatching { com.melanoxy.noteelus.core.platform.computeComicContentFingerprint(src) }.getOrNull()
                    if (!fp.isNullOrBlank()) portableTranslationKey = fp
                }
            }
            ComicReaderOverlay(
                title = load.title,
                format = load.format,
                openSession = { _ ->
                    val opener = comicBookOpener ?: return@ComicReaderOverlay null
                    val activePath = load.activePath
                    if (!activePath.isNullOrBlank()) {
                        opener.open(activePath, load.activeFileName)
                    } else {
                        val src = tab.file.openRandomAccess()
                            ?: runCatching { ByteArrayRandomAccessSource(tab.file.readBytes()) }.getOrNull()
                            ?: return@ComicReaderOverlay null
                        opener.openSource(src, load.format, load.activeFileName)
                    }
                },
                sessionKey = progressKey,
                preferences = comicReaderPreferences,
                comicPrefsKey = progressKey,
                translationKey = portableTranslationKey,
                sourcePathForTranslation = load.activePath,
                isTouch = isTouch,
                isFullScreen = isWindowFullScreen,
                onToggleFullScreen = onToggleWindowFullScreen,
                onClose = onCloseTab,
                initialPage = initialPage,
                initialBookmarks = initialBookmarks,
                onProgressChanged = { currentPage, _, _, bookmarks, _, _ ->
                    comicReaderPreferences?.saveLocalExternalPage(progressKey, currentPage)
                    comicReaderPreferences?.saveLocalExternalBookmarks(progressKey, bookmarks)
                },
                onSavePageImage = fileSaver?.let { saver ->
                    { bmp, suggestedName ->
                        scope.launch {
                            val bytes = encodeComicBitmapToJpeg(bmp, quality = 92) ?: return@launch
                            saver.saveFile(bytes, suggestedName, "jpg")
                        }
                    }
                },
                previousIssueTitle = load.previousSiblingName,
                nextIssueTitle = load.nextSiblingName,
                onOpenPreviousIssue = if (load.hasPreviousSibling) { { onNavigateComicSibling(-1) } } else null,
                onOpenNextIssue = if (load.hasNextSibling) { { onNavigateComicSibling(1) } } else null,
                topBarExtra = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (load.folderSiblings.size > 1 && load.siblingIndex >= 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        Res.string.comic_tiny_folder_position,
                                        (load.siblingIndex + 1).toString(),
                                        load.folderSiblings.size.toString(),
                                    ),
                                    style = NoteeStyle().copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White.copy(alpha = 0.88f),
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                        if (canIntegrate) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Notee.colors.accent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = onIntegrateTab)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Download,
                                    contentDescription = null,
                                    tint = Notee.colors.onAccent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.tiny_action_integrate),
                                    style = NoteeStyle().copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.onAccent,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        is TinyTabLoadState.Ready -> {
            when (effectiveMode) {
                TinyViewMode.Rendered -> {
                    TinyRenderedDocumentPane(
                        tab = tab,
                        ready = load,
                        isTouch = isTouch,
                        fileStorageManager = fileStorageManager,
                        centered = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                TinyViewMode.Source -> {
                    TinySourceEditorPane(
                        tab = tab,
                        text = load.sourceText,
                        onTextChange = onEditText,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                TinyViewMode.Split -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        TinySourceEditorPane(
                            tab = tab,
                            text = load.sourceText,
                            onTextChange = onEditText,
                            onUndo = onUndo,
                            onRedo = onRedo,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        VerticalDivider(thickness = 1.dp, color = Notee.colors.cardBorder)
                        TinyRenderedDocumentPane(
                            tab = tab,
                            ready = load,
                            isTouch = isTouch,
                            fileStorageManager = fileStorageManager,
                            centered = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TinyRenderedDocumentPane(
    tab: TinyExternalTab,
    ready: TinyTabLoadState.Ready,
    isTouch: Boolean,
    fileStorageManager: FileStorageManager?,
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val renderedText = remember(tab.format, ready.sourceText) { tab.renderedNoteeText() }
    val sourceDir = remember(tab.path) {
        val p = tab.path ?: return@remember null
        val slash = maxOf(p.lastIndexOf('/'), p.lastIndexOf('\\'))
        if (slash > 0) p.substring(0, slash) else null
    }
    val openSections = remember(tab.id) { mutableStateMapOf<String, Boolean>() }
    var sectionVersion by remember(tab.id) { mutableStateOf(0) }
    var items by remember(tab.id) { mutableStateOf<List<CompositionItem>>(emptyList()) }

    LaunchedEffect(tab.id, renderedText, colors, sectionVersion) {
        items = renderTinyNoteeItems(
            tabId = tab.id,
            text = renderedText,
            colors = colors,
            sections = openSections.toMap(),
            onToggleSection = { key, isOpen ->
                openSections[key] = isOpen
                sectionVersion++
            },
            previewPicturePaths = ready.previewPicturePaths,
            sourceDirectoryPath = sourceDir,
            fileStorageManager = fileStorageManager,
        )
    }

    val largeViewer = remember(tab.id) { NoteeLargeViewer() }
    val listState = rememberLazyListState()

    CompositionLocalProvider(LocalNoteeLargeViewer provides largeViewer) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (renderedText.isBlank()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(Res.string.tiny_empty_hint),
                        style = NoteeStyle().copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.textHint,
                        ),
                    )
                }
            } else {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(if (centered) Modifier.widthIn(max = 780.dp).fillMaxWidth() else Modifier.fillMaxWidth()),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(items = items, key = { it.key }) { item ->
                            NoteeCompositionItem(item = item, onEditInEditor = null)
                        }
                        if (ready.lossNotice != null) {
                            item(key = "tiny-loss-${tab.id}") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Notee.colors.insetBg)
                                        .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = ready.lossNotice,
                                        style = NoteeStyle().copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = Notee.colors.textMuted,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Fullscreen viewer when clicking any image inside an external document
            NoteeLargeView(viewer = largeViewer, isTouch = isTouch)
        }
    }
}

@Composable
private fun TinySourceEditorPane(
    tab: TinyExternalTab,
    text: String,
    onTextChange: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val codeTheme = remember(colors) { codeThemeOf(colors) }
    val visualTransformation = remember(tab.format, colors, codeTheme) {
        if (tab.format == TinyFileFormat.Markdown || tab.format == TinyFileFormat.RichDocument) {
            VisualTransformation { original ->
                val highlighted = highlightNotee(original.text, colors, codeTheme)
                TransformedText(highlighted, OffsetMapping.Identity)
            }
        } else {
            VisualTransformation.None
        }
    }

    val scrollState = rememberScrollState()
    val editorStyle = EditorStyle(font = EditorFont.Mono).copy(
        fontSize = 13.5.sp,
        lineHeight = 20.5.sp,
        fontWeight = FontWeight.Normal,
        color = colors.text,
    )

    Box(
        modifier = modifier
            .background(colors.cardBg)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            textStyle = editorStyle,
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = visualTransformation,
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val cmd = ev.isMetaPressed || ev.isCtrlPressed
                    if (!cmd) return@onPreviewKeyEvent false
                    when {
                        ev.key == Key.Z && ev.isShiftPressed -> {
                            onRedo()
                            true
                        }
                        ev.key == Key.Z -> {
                            onUndo()
                            true
                        }
                        ev.key == Key.Y -> {
                            onRedo()
                            true
                        }
                        else -> false
                    }
                },
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.tiny_empty_hint),
                            style = editorStyle.copy(color = colors.textHint),
                        )
                    }
                    inner()
                }
            },
        )
    }
}
