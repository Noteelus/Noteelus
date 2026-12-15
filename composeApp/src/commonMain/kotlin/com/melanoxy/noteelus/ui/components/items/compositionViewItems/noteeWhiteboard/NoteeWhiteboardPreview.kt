package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.whiteboard.BoardPoint
import com.melanoxy.noteelus.data.whiteboard.WHITEBOARD_MAX_HEIGHT_DP
import com.melanoxy.noteelus.data.whiteboard.WHITEBOARD_MIN_HEIGHT_DP
import com.melanoxy.noteelus.data.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.data.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.notee.NoteePictureAlign
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerType
import com.melanoxy.noteelus.ui.components.fileKit.rememberFilePickerLauncher
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureFrame
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardEditor
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardEditorState
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardNoteCardDisplay
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardPalette
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardPeekNote
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardRenderAssets
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardRenderOverlay
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardSidePeekPanel
import com.melanoxy.noteelus.ui.components.items.whiteboard.cameraToFitBounds
import com.melanoxy.noteelus.ui.components.items.whiteboard.drawWhiteboardDocument
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.WhiteboardIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Transfer
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_graph_edit_data
import noteelus.composeapp.generated.resources.composition_graph_no_title
import noteelus.composeapp.generated.resources.composition_menu_delete
import noteelus.composeapp.generated.resources.composition_table_align_center
import noteelus.composeapp.generated.resources.composition_table_align_left
import noteelus.composeapp.generated.resources.composition_table_align_right
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.whiteboard_edit
import noteelus.composeapp.generated.resources.whiteboard_note_card_locked
import noteelus.composeapp.generated.resources.whiteboard_open_source
import noteelus.composeapp.generated.resources.whiteboard_preview_coming
import noteelus.composeapp.generated.resources.whiteboard_preview_empty
import noteelus.composeapp.generated.resources.whiteboard_preview_locked_source
import noteelus.composeapp.generated.resources.whiteboard_preview_missing_source
import noteelus.composeapp.generated.resources.whiteboard_settings
import noteelus.composeapp.generated.resources.whiteboard_settings_align
import noteelus.composeapp.generated.resources.whiteboard_settings_height
import noteelus.composeapp.generated.resources.whiteboard_settings_name
import noteelus.composeapp.generated.resources.whiteboard_settings_promote
import noteelus.composeapp.generated.resources.whiteboard_settings_title
import noteelus.composeapp.generated.resources.whiteboard_settings_width
import noteelus.composeapp.generated.resources.whiteboard_source_linked_badge
import noteelus.composeapp.generated.resources.whiteboard_tool_image
import noteelus.composeapp.generated.resources.whiteboard_untitled_frame
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

interface WhiteboardPeekHost {
    suspend fun loadNote(noteUuid: String): WhiteboardPeekNote?
    fun saveNoteContent(noteId: Long, content: String)
    fun openFullNote(noteUuid: String)
}

val LocalWhiteboardPeekHost = staticCompositionLocalOf<WhiteboardPeekHost?> { null }

@Composable
fun rememberWhiteboardRenderAssets(
    imagesByStoredName: Map<String, ImageBitmap>,
    noteCardsByUuid: Map<String, WhiteboardNoteCardDisplay>,
): WhiteboardRenderAssets {
    val defaultFilePainter = rememberVectorPainter(ActionbarIconPack.FileDescription)
    val lockPainter = rememberVectorPainter(ActionbarIconPack.Lock)
    val iconPainters = NoteIcon.entries.associate { icon ->
        icon.wireValue to rememberVectorPainter(noteIconVector(icon))
    }
    val lockedLabel = stringResource(Res.string.whiteboard_note_card_locked)
    val missingImageLabel = stringResource(Res.string.whiteboard_tool_image)
    val untitledNoteLabel = stringResource(Res.string.file_name_untitled)
    val untitledFrameLabel = stringResource(Res.string.whiteboard_untitled_frame)

    return remember(
        imagesByStoredName,
        noteCardsByUuid,
        defaultFilePainter,
        lockPainter,
        iconPainters,
        lockedLabel,
        missingImageLabel,
        untitledNoteLabel,
        untitledFrameLabel,
    ) {
        WhiteboardRenderAssets(
            imagesByStoredName = imagesByStoredName,
            noteCardsByUuid = noteCardsByUuid,
            noteIconPainter = { raw -> iconPainters[raw] ?: defaultFilePainter },
            lockPainter = lockPainter,
            lockedCardLabel = lockedLabel,
            missingImageLabel = missingImageLabel,
            untitledNoteLabel = untitledNoteLabel,
            untitledFrameLabel = untitledFrameLabel,
        )
    }
}

@Composable
fun NoteeWhiteboardPreview(
    uiState: NoteeWhiteboardUiState,
    isSettingsOpen: Boolean = false,
    onSettingsOpenChange: ((Boolean) -> Unit)? = null,
    onEditData: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    forceFullScreenEditor: Boolean = false,
    onDismissFullScreenEditor: (() -> Unit)? = null,
    alwaysShowHoverControls: Boolean = false,
) {
    val colors = Notee.colors
    val forPdf = LocalDrawsPdf.current
    val isExport = forPdf || LocalPictureLoads.current != null
    val peekHost = LocalWhiteboardPeekHost.current
    val textMeasurer = rememberTextMeasurer()
    val sansFont = NoteeFontFamily()
    val assets = rememberWhiteboardRenderAssets(uiState.imagesByStoredName, uiState.noteCardsByUuid)

    var fullScreenOpen by remember(uiState.itemKey) { mutableStateOf(forceFullScreenEditor) }
    LaunchedEffect(forceFullScreenEditor) {
        if (forceFullScreenEditor) fullScreenOpen = true
    }

    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val controlsAlpha by animateFloatAsState(
        targetValue = if (!isExport && (isHovered || isSettingsOpen || alwaysShowHoverControls)) 1f else 0f,
        animationSpec = tween(160),
        label = "whiteboardHoverControls",
    )

    var dragDeltaPx by remember(uiState.itemKey, uiState.heightDp) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val currentHeightDp = remember(uiState.heightDp, dragDeltaPx, density.density) {
        val deltaDp = dragDeltaPx / density.density
        (uiState.heightDp + deltaDp).roundToInt().coerceIn(WHITEBOARD_MIN_HEIGHT_DP, WHITEBOARD_MAX_HEIGHT_DP)
    }

    val frameLook = remember(uiState.widthFraction, uiState.align) {
        NoteePictureLook(width = uiState.widthFraction, align = uiState.align)
    }

    val cardShape = RoundedCornerShape(14.dp)

    Box(modifier = modifier) {
    NoteePictureFrame(look = frameLook) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(currentHeightDp.dp)
                .shadow(
                    elevation = if (isExport) 0.dp else 1.5.dp,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.14f),
                )
                .clip(cardShape)
                .background(WhiteboardPalette.canvasBackground(colors))
                .border(1.dp, colors.border, cardShape)
                .then(if (isExport) Modifier else Modifier.hoverable(hoverSource))
                .then(
                    if (!isExport && uiState.actions != null && !uiState.sourceLocked && !uiState.sourceMissing) {
                        Modifier
                            .clickable(role = Role.Button) { fullScreenOpen = true }
                            .pointerHoverIcon(PointerIcon.Hand)
                    } else {
                        Modifier
                    }
                ),
        ) {
            when {
                uiState.sourceLocked -> {
                    PreviewStatusOverlay(
                        icon = ActionbarIconPack.Lock,
                        text = stringResource(Res.string.whiteboard_preview_locked_source),
                        tint = colors.textMuted,
                    )
                }

                uiState.sourceMissing -> {
                    PreviewStatusOverlay(
                        icon = ActionbarIconPack.AlertTriangle,
                        text = stringResource(Res.string.whiteboard_preview_missing_source),
                        tint = colors.textMuted,
                    )
                }

                else -> {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val contentBounds = WhiteboardGeometry.contentBoundsOf(uiState.document.elements)
                        val fitCam = cameraToFitBounds(
                            bounds = contentBounds,
                            viewportWidthPx = size.width,
                            viewportHeightPx = size.height,
                            paddingPx = 28f,
                            minZoom = 0.12f,
                            maxZoom = 1.45f,
                        )
                        drawWhiteboardDocument(
                            doc = uiState.document,
                            camera = fitCam,
                            colors = colors,
                            textMeasurer = textMeasurer,
                            sansFontFamily = sansFont,
                            monoFontFamily = FontFamily.Monospace,
                            assets = assets,
                            overlay = WhiteboardRenderOverlay(
                                highlightedSearchElementId = if (isExport) null else uiState.focusedElementId,
                                showBackdrop = uiState.document.elements.isEmpty() || !forPdf,
                                isPdfExport = forPdf,
                            ),
                        )
                    }

                    if (uiState.document.elements.isEmpty() && !isExport && uiState.transfer == null) {
                        PreviewStatusOverlay(
                            icon = WhiteboardIcons.Whiteboard,
                            text = stringResource(Res.string.whiteboard_preview_empty),
                            tint = colors.textMuted,
                        )
                    }
                }
            }

            // Sync/Download status badge for Drive attachments
            if (uiState.transfer == AttachmentTransfer.Coming && !isExport) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = colors.cardBg.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Transfer,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(Res.string.whiteboard_preview_coming),
                            fontFamily = sansFont,
                            fontSize = 11.5.sp,
                            color = colors.textMuted,
                        )
                    }
                }
            }

            // Top-left title & linked badge
            if (uiState.title.isNotBlank() || (uiState.linkedNoteUuid != null && !isExport)) {
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = colors.cardBg.copy(alpha = if (isExport) 0.96f else 0.88f),
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (uiState.linkedNoteUuid != null) ActionbarIconPack.FileSymlink else WhiteboardIcons.Whiteboard,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = uiState.title.ifBlank { stringResource(Res.string.whiteboard_source_linked_badge) },
                            fontFamily = sansFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp),
                        )
                    }
                }
            }

            // Floating hover control pill (never drawn in exports)
            if (!isExport && controlsAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .alpha(controlsAlpha),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.cardBg.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, colors.border),
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (uiState.actions != null && !uiState.sourceLocked && !uiState.sourceMissing) {
                                NoteeIconButton(
                                    icon = ActionbarIconPack.Pencil,
                                    onClick = { fullScreenOpen = true },
                                    tooltip = Res.string.whiteboard_edit,
                                    size = 28.dp,
                                    iconSize = 15.dp,
                                    tint = colors.accent,
                                )
                            }
                            if (uiState.linkedNoteUuid != null && uiState.actions?.onOpenSourceBoard != null) {
                                NoteeIconButton(
                                    icon = ActionbarIconPack.FileSymlink,
                                    onClick = uiState.actions.onOpenSourceBoard,
                                    tooltip = Res.string.whiteboard_open_source,
                                    size = 28.dp,
                                    iconSize = 15.dp,
                                    tint = colors.icon,
                                )
                            }
                            if (uiState.settings != null && onSettingsOpenChange != null) {
                                NoteeIconButton(
                                    icon = ActionbarIconPack.Settings,
                                    onClick = { onSettingsOpenChange(!isSettingsOpen) },
                                    tooltip = Res.string.whiteboard_settings,
                                    size = 28.dp,
                                    iconSize = 15.dp,
                                    tint = if (isSettingsOpen) colors.accent else colors.icon,
                                )
                            }
                        }
                    }

                    if (isSettingsOpen && uiState.settings != null && onSettingsOpenChange != null) {
                        WhiteboardSettingsPopup(
                            settings = uiState.settings,
                            onEditData = onEditData,
                            onDelete = onDelete,
                            onDismiss = { onSettingsOpenChange(false) },
                        )
                    }
                }
            }

            // Bottom edge height resize handle
            if (!isExport && uiState.settings != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(14.dp)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .pointerInput(uiState.itemKey, uiState.heightDp) {
                            detectVerticalDragGestures(
                                onDragStart = { dragDeltaPx = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragDeltaPx += dragAmount
                                },
                                onDragEnd = {
                                    val deltaDp = dragDeltaPx / density.density
                                    val committed = (uiState.heightDp + deltaDp)
                                        .roundToInt()
                                        .coerceIn(WHITEBOARD_MIN_HEIGHT_DP, WHITEBOARD_MAX_HEIGHT_DP)
                                    dragDeltaPx = 0f
                                    if (committed != uiState.heightDp) {
                                        uiState.settings.onHeight(committed)
                                    }
                                },
                                onDragCancel = { dragDeltaPx = 0f },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (controlsAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .alpha(controlsAlpha)
                                .size(width = 42.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(colors.textHint.copy(alpha = 0.55f))
                        )
                    }
                }
            }
        }
    }
    }

    // Full-screen whiteboard editor overlay
    if (fullScreenOpen) {
        NoteeFullWindow(
            onClose = {
                fullScreenOpen = false
                onDismissFullScreenEditor?.invoke()
            },
        ) {
            FullScreenInlineWhiteboardModal(
                uiState = uiState,
                assets = assets,
                peekHost = peekHost,
                onClose = {
                    fullScreenOpen = false
                    onDismissFullScreenEditor?.invoke()
                },
            )
        }
    }
}

@Composable
private fun PreviewStatusOverlay(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = text,
                fontFamily = NoteeFontFamily(),
                fontSize = 13.sp,
                color = tint,
            )
        }
    }
}

@Composable
private fun FullScreenInlineWhiteboardModal(
    uiState: NoteeWhiteboardUiState,
    assets: WhiteboardRenderAssets,
    peekHost: WhiteboardPeekHost?,
    onClose: () -> Unit,
) {
    val colors = Notee.colors
    val scope = rememberCoroutineScope()
    val actions = uiState.actions
    var dirtyDoc by remember { mutableStateOf<WhiteboardDocument?>(null) }
    var lastSavedDoc by remember { mutableStateOf(uiState.document) }
    var saveNonce by remember { mutableIntStateOf(0) }

    val editorState = remember(uiState.itemKey) {
        WhiteboardEditorState(
            initialDocument = uiState.document,
            isReadOnly = actions == null,
            onCommitDocument = { nextDoc ->
                dirtyDoc = nextDoc
                saveNonce++
            },
        )
    }

    LaunchedEffect(uiState.document) {
        if (dirtyDoc == null && uiState.document != lastSavedDoc) {
            lastSavedDoc = uiState.document
            editorState.syncExternalDocument(uiState.document)
        }
    }

    LaunchedEffect(uiState.focusedElementId) {
        val target = uiState.focusedElementId ?: return@LaunchedEffect
        editorState.focusElement(target)
    }

    // Debounced save (450ms)
    LaunchedEffect(saveNonce) {
        if (saveNonce == 0) return@LaunchedEffect
        delay(450)
        val toSave = dirtyDoc ?: return@LaunchedEffect
        dirtyDoc = null
        lastSavedDoc = toSave
        actions?.onSaveDocument?.invoke(toSave)
    }

    fun flushPendingSave() {
        editorState.commitInlineTextEditIfAny()
        val pending = dirtyDoc ?: if (editorState.document != lastSavedDoc) editorState.document else null
        if (pending != null && actions != null) {
            dirtyDoc = null
            lastSavedDoc = pending
            actions.onSaveDocument(pending)
        }
    }

    DisposableEffect(Unit) {
        onDispose { flushPendingSave() }
    }

    var pendingImagePos by remember { mutableStateOf<BoardPoint?>(null) }
    val appConfig = LocalAppConfiguration.current
    val imagePicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Single,
        platformSettings = appConfig.platformSettings,
    ) { picked ->
        if (picked == null || actions == null) return@rememberFilePickerLauncher
        val worldPos = pendingImagePos
        pendingImagePos = null
        scope.launch {
            val bytes = runCatching { picked.readBytes() }.getOrNull() ?: return@launch
            val stored = actions.onStoreImage(picked.name, bytes) ?: return@launch
            editorState.placeImageElement(
                storedName = stored.storedName,
                caption = picked.name,
                pixelWidth = stored.width,
                pixelHeight = stored.height,
                worldPos = worldPos,
            )
        }
    }

    var peekedNoteUuid by remember { mutableStateOf<String?>(null) }
    var peekedNote by remember { mutableStateOf<WhiteboardPeekNote?>(null) }
    LaunchedEffect(peekedNoteUuid, peekHost) {
        val uuid = peekedNoteUuid
        peekedNote = if (uuid != null && peekHost != null) peekHost.loadNote(uuid) else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WhiteboardPalette.canvasBackground(colors))
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && event.type == KeyEventType.KeyDown &&
                    editorState.editingTextElementId == null && editorState.selectedIds.isEmpty()
                ) {
                    flushPendingSave()
                    onClose()
                    true
                } else {
                    false
                }
            },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                WhiteboardEditor(
                    state = editorState,
                    title = uiState.title,
                    pickableNotes = uiState.pickableNotes,
                    assets = rememberWhiteboardRenderAssets(uiState.imagesByStoredName, uiState.noteCardsByUuid),
                    onTitleChange = uiState.settings?.let { s ->
                        { nextTitle -> s.onTitle(nextTitle) }
                    } ?: actions?.onUpdateLinkedNoteTitle,
                    isLinkedSource = uiState.linkedNoteUuid != null,
                    onOpenSourceBoard = actions?.onOpenSourceBoard?.let { openSrc ->
                        {
                            flushPendingSave()
                            onClose()
                            openSrc()
                        }
                    },
                    onOpenNoteCard = { uuid ->
                        if (peekHost != null) {
                            peekedNoteUuid = uuid
                        } else {
                            actions?.onOpenNoteCard?.invoke(uuid)
                        }
                    },
                    onPickImage = { worldPos ->
                        if (actions != null) {
                            pendingImagePos = worldPos
                            imagePicker.launch()
                        }
                    },
                    onDropFiles = { files, worldPos ->
                        if (actions == null) return@WhiteboardEditor
                        scope.launch {
                            files.forEachIndexed { idx, file ->
                                val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@forEachIndexed
                                val stored = actions.onStoreImage(file.name, bytes) ?: return@forEachIndexed
                                editorState.placeImageElement(
                                    storedName = stored.storedName,
                                    caption = file.name,
                                    pixelWidth = stored.width,
                                    pixelHeight = stored.height,
                                    worldPos = BoardPoint(worldPos.x + idx * 24f, worldPos.y + idx * 24f),
                                )
                            }
                        }
                    },
                    hasSidePeek = peekHost != null && peekedNote != null,
                    isSidePeekOpen = peekedNote != null,
                    onToggleSidePeek = {
                        if (peekedNote != null) peekedNoteUuid = null
                    },
                    onClose = {
                        flushPendingSave()
                        onClose()
                    },
                )
            }

            AnimatedVisibility(
                visible = peekedNote != null,
                enter = expandHorizontally(tween(180)) + fadeIn(tween(150)),
                exit = shrinkHorizontally(tween(150)) + fadeOut(tween(120)),
            ) {
                peekedNote?.let { note ->
                    WhiteboardSidePeekPanel(
                        note = note,
                        onSaveContent = peekHost?.let { host -> { id, content -> host.saveNoteContent(id, content) } },
                        onOpenFullNote = {
                            val targetUuid = note.noteUuid
                            flushPendingSave()
                            onClose()
                            peekHost?.openFullNote(targetUuid)
                        },
                        onClose = { peekedNoteUuid = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun WhiteboardSettingsPopup(
    settings: NoteeWhiteboardSettingsUiState,
    onEditData: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    val sansFont = NoteeFontFamily()
    var titleDraft by remember(settings.title) { mutableStateOf(settings.title) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, 38),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier
                .width(292.dp)
                .heightIn(max = 460.dp)
                .onPreviewKeyEvent { ev ->
                    if (ev.key == Key.Escape && ev.type == KeyEventType.KeyDown) {
                        latestOnDismiss()
                        true
                    } else false
                },
            shape = RoundedCornerShape(14.dp),
            color = colors.screenBg,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(Res.string.whiteboard_settings_title),
                    fontFamily = sansFont,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                )

                // Title
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.whiteboard_settings_name),
                        fontSize = 11.5.sp,
                        color = colors.textMuted,
                    )
                    val placeholder = stringResource(Res.string.composition_graph_no_title)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardBg)
                            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        BasicTextField(
                            value = titleDraft,
                            onValueChange = {
                                titleDraft = it
                                settings.onTitle(it)
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = sansFont,
                                fontSize = 13.sp,
                                color = colors.text,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (titleDraft.isEmpty()) {
                            Text(
                                text = placeholder,
                                fontSize = 13.sp,
                                color = colors.textHint,
                            )
                        }
                    }
                }

                // Height
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.whiteboard_settings_height),
                            fontSize = 11.5.sp,
                            color = colors.textMuted,
                        )
                        Text(
                            text = "${settings.heightDp} dp",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.text,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SettingsChip("-40", false, Modifier.weight(1f)) {
                            settings.onHeight((settings.heightDp - 40).coerceIn(WHITEBOARD_MIN_HEIGHT_DP, WHITEBOARD_MAX_HEIGHT_DP))
                        }
                        listOf(280, 400, 560).forEach { h ->
                            SettingsChip("$h", settings.heightDp == h, Modifier.weight(1f)) {
                                settings.onHeight(h)
                            }
                        }
                        SettingsChip("+40", false, Modifier.weight(1f)) {
                            settings.onHeight((settings.heightDp + 40).coerceIn(WHITEBOARD_MIN_HEIGHT_DP, WHITEBOARD_MAX_HEIGHT_DP))
                        }
                    }
                }

                // Width
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = stringResource(Res.string.whiteboard_settings_width),
                        fontSize = 11.5.sp,
                        color = colors.textMuted,
                    )
                    val curPct = settings.widthFraction?.let { (it * 100f).roundToInt() }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(50, 75, 100).forEach { pct ->
                            val selected = (pct == 100 && curPct == null) || curPct == pct
                            SettingsChip("$pct%", selected, Modifier.weight(1f)) {
                                settings.onWidth(if (pct == 100) null else pct)
                            }
                        }
                    }
                }

                // Alignment
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = stringResource(Res.string.whiteboard_settings_align),
                        fontSize = 11.5.sp,
                        color = colors.textMuted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val effectiveAlign = settings.align ?: NoteePictureAlign.Center
                        SettingsChip(
                            label = stringResource(Res.string.composition_table_align_left),
                            selected = effectiveAlign == NoteePictureAlign.Left,
                            modifier = Modifier.weight(1f),
                        ) { settings.onAlign(NoteePictureAlign.Left) }
                        SettingsChip(
                            label = stringResource(Res.string.composition_table_align_center),
                            selected = effectiveAlign == NoteePictureAlign.Center,
                            modifier = Modifier.weight(1f),
                        ) { settings.onAlign(null) }
                        SettingsChip(
                            label = stringResource(Res.string.composition_table_align_right),
                            selected = effectiveAlign == NoteePictureAlign.Right,
                            modifier = Modifier.weight(1f),
                        ) { settings.onAlign(NoteePictureAlign.Right) }
                    }
                }

                if ((settings.canPromoteToStandalone && settings.onPromoteToStandalone != null) || onEditData != null || onDelete != null) {
                    HorizontalDivider(color = colors.divider)
                }

                if (settings.canPromoteToStandalone && settings.onPromoteToStandalone != null) {
                    SettingsActionRow(
                        icon = ActionbarIconPack.FileSymlink,
                        label = stringResource(Res.string.whiteboard_settings_promote),
                        tint = colors.accent,
                        onClick = {
                            onDismiss()
                            settings.onPromoteToStandalone.invoke()
                        },
                    )
                }
                if (onEditData != null) {
                    SettingsActionRow(
                        icon = ActionbarIconPack.Pencil,
                        label = stringResource(Res.string.composition_graph_edit_data),
                        tint = colors.text,
                        onClick = {
                            onDismiss()
                            onEditData()
                        },
                    )
                }
                if (onDelete != null) {
                    SettingsActionRow(
                        icon = ActionbarIconPack.Trash,
                        label = stringResource(Res.string.composition_menu_delete),
                        tint = colors.error,
                        onClick = {
                            onDismiss()
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.14f) else colors.cardBg)
            .border(1.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(7.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.accent else colors.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Text(text = label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = tint)
    }
}
