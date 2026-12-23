package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBounds
import com.melanoxy.noteelus.core.notee.whiteboard.BoardCamera
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ArrowBack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ArrowForward
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorFilter
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_dialog_close
import com.melanoxy.noteelus.core.resources.whiteboard_action_style
import com.melanoxy.noteelus.core.resources.whiteboard_backdrop
import com.melanoxy.noteelus.core.resources.whiteboard_backdrop_blank
import com.melanoxy.noteelus.core.resources.whiteboard_backdrop_dots
import com.melanoxy.noteelus.core.resources.whiteboard_backdrop_grid
import com.melanoxy.noteelus.core.resources.whiteboard_done
import com.melanoxy.noteelus.core.resources.whiteboard_fit_content
import com.melanoxy.noteelus.core.resources.whiteboard_minimap
import com.melanoxy.noteelus.core.resources.whiteboard_open_source
import com.melanoxy.noteelus.core.resources.whiteboard_settings
import com.melanoxy.noteelus.core.resources.whiteboard_side_peek
import com.melanoxy.noteelus.core.resources.whiteboard_snap_grid
import com.melanoxy.noteelus.core.resources.whiteboard_source_linked_badge
import com.melanoxy.noteelus.core.resources.whiteboard_tool_arrow
import com.melanoxy.noteelus.core.resources.whiteboard_tool_connectors
import com.melanoxy.noteelus.core.resources.whiteboard_tool_diamond
import com.melanoxy.noteelus.core.resources.whiteboard_tool_ellipse
import com.melanoxy.noteelus.core.resources.whiteboard_tool_eraser
import com.melanoxy.noteelus.core.resources.whiteboard_tool_frame
import com.melanoxy.noteelus.core.resources.whiteboard_tool_hand
import com.melanoxy.noteelus.core.resources.whiteboard_tool_highlighter
import com.melanoxy.noteelus.core.resources.whiteboard_tool_image
import com.melanoxy.noteelus.core.resources.whiteboard_tool_laser
import com.melanoxy.noteelus.core.resources.whiteboard_tool_line
import com.melanoxy.noteelus.core.resources.whiteboard_tool_note_card
import com.melanoxy.noteelus.core.resources.whiteboard_tool_pen
import com.melanoxy.noteelus.core.resources.whiteboard_tool_pill
import com.melanoxy.noteelus.core.resources.whiteboard_tool_rect
import com.melanoxy.noteelus.core.resources.whiteboard_tool_rounded_rect
import com.melanoxy.noteelus.core.resources.whiteboard_tool_select
import com.melanoxy.noteelus.core.resources.whiteboard_tool_shapes
import com.melanoxy.noteelus.core.resources.whiteboard_tool_sticky
import com.melanoxy.noteelus.core.resources.whiteboard_tool_text
import com.melanoxy.noteelus.core.resources.whiteboard_undo
import com.melanoxy.noteelus.core.resources.whiteboard_redo
import com.melanoxy.noteelus.core.resources.whiteboard_untitled
import com.melanoxy.noteelus.core.resources.whiteboard_zoom_in
import com.melanoxy.noteelus.core.resources.whiteboard_zoom_out
import com.melanoxy.noteelus.core.resources.whiteboard_zoom_reset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
fun WhiteboardZenChrome(
    state: WhiteboardEditorState,
    title: String,
    onTitleChange: ((String) -> Unit)? = null,
    isLinkedSource: Boolean = false,
    onOpenSourceBoard: (() -> Unit)? = null,
    onPickImage: () -> Unit,
    onOpenNoteCardPicker: () -> Unit,
    hasSidePeek: Boolean = false,
    isSidePeekOpen: Boolean = false,
    onToggleSidePeek: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    assets: WhiteboardRenderAssets = WhiteboardRenderAssets(),
    forceShowChrome: Boolean = false,
) {
    // Zen auto-hide: smoothly fade pills out while actively drawing/dragging/panning, reappear ~220ms after release
    var debouncedVisible by remember { mutableStateOf(true) }
    LaunchedEffect(state.isActivelyInteracting, forceShowChrome) {
        if (forceShowChrome) {
            debouncedVisible = true
        } else if (state.isActivelyInteracting) {
            debouncedVisible = false
        } else {
            delay(220)
            debouncedVisible = true
        }
    }
    val chromeAlpha by animateFloatAsState(
        targetValue = if (debouncedVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (debouncedVisible) 200 else 140),
    )

    if (chromeAlpha <= 0.02f && !forceShowChrome) return

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .alpha(chromeAlpha)
    ) {
        val isPhone = maxWidth < 640.dp
        if (isPhone) {
            MobileWhiteboardChrome(
                state = state,
                title = title,
                isLinkedSource = isLinkedSource,
                onOpenSourceBoard = onOpenSourceBoard,
                onPickImage = onPickImage,
                onOpenNoteCardPicker = onOpenNoteCardPicker,
                hasSidePeek = hasSidePeek,
                isSidePeekOpen = isSidePeekOpen,
                onToggleSidePeek = onToggleSidePeek,
                onClose = onClose,
            )
        } else {
            DesktopWhiteboardChrome(
                state = state,
                title = title,
                onTitleChange = onTitleChange,
                isLinkedSource = isLinkedSource,
                onOpenSourceBoard = onOpenSourceBoard,
                onPickImage = onPickImage,
                onOpenNoteCardPicker = onOpenNoteCardPicker,
                hasSidePeek = hasSidePeek,
                isSidePeekOpen = isSidePeekOpen,
                onToggleSidePeek = onToggleSidePeek,
                onClose = onClose,
                assets = assets,
            )
        }
    }
}

@Composable
private fun DesktopWhiteboardChrome(
    state: WhiteboardEditorState,
    title: String,
    onTitleChange: ((String) -> Unit)?,
    isLinkedSource: Boolean,
    onOpenSourceBoard: (() -> Unit)?,
    onPickImage: () -> Unit,
    onOpenNoteCardPicker: () -> Unit,
    hasSidePeek: Boolean,
    isSidePeekOpen: Boolean,
    onToggleSidePeek: (() -> Unit)?,
    onClose: (() -> Unit)?,
    assets: WhiteboardRenderAssets,
) {
    val colors = Notee.colors
    var shapesMenuOpen by remember { mutableStateOf(false) }
    var connectorsMenuOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        // 1. Top-center Tool Island
        if (!state.isReadOnly) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter),
                shape = RoundedCornerShape(14.dp),
                color = colors.menuBg,
                border = BorderStroke(1.dp, colors.menuBorder),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ToolPillButton(
                        icon = WhiteboardIcons.SelectCursor,
                        tooltip = Res.string.whiteboard_tool_select,
                        selected = state.activeTool == WhiteboardTool.SELECT,
                        onClick = { state.selectTool(WhiteboardTool.SELECT) },
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.HandPan,
                        tooltip = Res.string.whiteboard_tool_hand,
                        selected = state.activeTool == WhiteboardTool.HAND,
                        onClick = { state.selectTool(WhiteboardTool.HAND) },
                    )

                    IslandSeparator()

                    Box {
                        val shapeSelected = state.activeTool in setOf(
                            WhiteboardTool.RECT, WhiteboardTool.ROUNDED_RECT,
                            WhiteboardTool.DIAMOND, WhiteboardTool.ELLIPSE, WhiteboardTool.PILL,
                        )
                        ToolPillButton(
                            icon = shapeIconFor(if (shapeSelected) state.activeTool else state.lastShapeTool),
                            tooltip = Res.string.whiteboard_tool_shapes,
                            selected = shapeSelected,
                            onClick = {
                                if (shapeSelected) shapesMenuOpen = true
                                else {
                                    state.selectTool(state.lastShapeTool)
                                    shapesMenuOpen = true
                                }
                            },
                        )
                        NoteeMenu(
                            expanded = shapesMenuOpen,
                            onDismissRequest = { shapesMenuOpen = false },
                            entries = listOf(
                                shapeMenuEntry(state, WhiteboardTool.RECT, Res.string.whiteboard_tool_rect),
                                shapeMenuEntry(state, WhiteboardTool.ROUNDED_RECT, Res.string.whiteboard_tool_rounded_rect),
                                shapeMenuEntry(state, WhiteboardTool.DIAMOND, Res.string.whiteboard_tool_diamond),
                                shapeMenuEntry(state, WhiteboardTool.ELLIPSE, Res.string.whiteboard_tool_ellipse),
                                shapeMenuEntry(state, WhiteboardTool.PILL, Res.string.whiteboard_tool_pill),
                            ),
                        )
                    }

                    Box {
                        val connSelected = state.activeTool == WhiteboardTool.ARROW || state.activeTool == WhiteboardTool.LINE
                        ToolPillButton(
                            icon = if ((if (connSelected) state.activeTool else state.lastConnectorTool) == WhiteboardTool.LINE) {
                                WhiteboardIcons.ConnectorLine
                            } else {
                                WhiteboardIcons.ConnectorArrow
                            },
                            tooltip = Res.string.whiteboard_tool_connectors,
                            selected = connSelected,
                            onClick = {
                                if (!connSelected) state.selectTool(state.lastConnectorTool)
                                connectorsMenuOpen = true
                            },
                        )
                        NoteeMenu(
                            expanded = connectorsMenuOpen,
                            onDismissRequest = { connectorsMenuOpen = false },
                            entries = listOf(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.whiteboard_tool_arrow),
                                    icon = WhiteboardIcons.ConnectorArrow,
                                    onClick = { state.selectTool(WhiteboardTool.ARROW) },
                                ),
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.whiteboard_tool_line),
                                    icon = WhiteboardIcons.ConnectorLine,
                                    onClick = { state.selectTool(WhiteboardTool.LINE) },
                                ),
                            ),
                        )
                    }

                    ToolPillButton(
                        icon = WhiteboardIcons.Pen,
                        tooltip = Res.string.whiteboard_tool_pen,
                        selected = state.activeTool == WhiteboardTool.PEN,
                        onClick = { state.selectTool(WhiteboardTool.PEN) },
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.Highlighter,
                        tooltip = Res.string.whiteboard_tool_highlighter,
                        selected = state.activeTool == WhiteboardTool.HIGHLIGHTER,
                        onClick = { state.selectTool(WhiteboardTool.HIGHLIGHTER) },
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.Eraser,
                        tooltip = Res.string.whiteboard_tool_eraser,
                        selected = state.activeTool == WhiteboardTool.ERASER,
                        onClick = { state.selectTool(WhiteboardTool.ERASER) },
                    )

                    IslandSeparator()

                    ToolPillButton(
                        icon = WhiteboardIcons.TextTool,
                        tooltip = Res.string.whiteboard_tool_text,
                        selected = state.activeTool == WhiteboardTool.TEXT,
                        onClick = { state.selectTool(WhiteboardTool.TEXT) },
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.StickyNote,
                        tooltip = Res.string.whiteboard_tool_sticky,
                        selected = state.activeTool == WhiteboardTool.STICKY,
                        onClick = { state.selectTool(WhiteboardTool.STICKY) },
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.FrameZone,
                        tooltip = Res.string.whiteboard_tool_frame,
                        selected = state.activeTool == WhiteboardTool.FRAME,
                        onClick = { state.selectTool(WhiteboardTool.FRAME) },
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.ImagePlace,
                        tooltip = Res.string.whiteboard_tool_image,
                        selected = state.activeTool == WhiteboardTool.IMAGE,
                        onClick = onPickImage,
                    )
                    ToolPillButton(
                        icon = WhiteboardIcons.NoteCard,
                        tooltip = Res.string.whiteboard_tool_note_card,
                        selected = state.activeTool == WhiteboardTool.NOTE_CARD,
                        onClick = onOpenNoteCardPicker,
                    )

                    IslandSeparator()

                    ToolPillButton(
                        icon = WhiteboardIcons.LaserPointer,
                        tooltip = Res.string.whiteboard_tool_laser,
                        selected = state.activeTool == WhiteboardTool.LASER,
                        onClick = { state.selectTool(WhiteboardTool.LASER) },
                    )
                }
            }
        }

        // 2. Top-right Board Header & Actions Island
        Surface(
            modifier = Modifier.align(Alignment.TopEnd),
            shape = RoundedCornerShape(14.dp),
            color = colors.menuBg,
            border = BorderStroke(1.dp, colors.menuBorder),
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isLinkedSource) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title.ifBlank { stringResource(Res.string.whiteboard_source_linked_badge) },
                            fontFamily = NoteeFontFamily(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp),
                        )
                    }
                } else if (onTitleChange != null && !state.isReadOnly) {
                    var draftTitle by remember(title) { mutableStateOf(title) }
                    val untitled = stringResource(Res.string.whiteboard_untitled)
                    Box(modifier = Modifier.widthIn(min = 60.dp, max = 160.dp).padding(horizontal = 4.dp)) {
                        if (draftTitle.isEmpty()) {
                            Text(
                                text = untitled,
                                fontFamily = NoteeFontFamily(),
                                fontSize = 12.sp,
                                color = colors.textHint,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = draftTitle,
                            onValueChange = {
                                draftTitle = it
                                onTitleChange(it)
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = NoteeFontFamily(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.text,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                        )
                    }
                }

                if (onOpenSourceBoard != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.FileSymlink,
                        onClick = onOpenSourceBoard,
                        tooltip = Res.string.whiteboard_open_source,
                        size = 28.dp,
                        iconSize = 16.dp,
                        tint = colors.accent,
                    )
                }

                if (!state.isReadOnly) {
                    NoteeIconButton(
                        icon = when (state.document.backdrop) {
                            BoardBackdrop.DOTS -> WhiteboardIcons.BackdropDots
                            BoardBackdrop.GRID -> WhiteboardIcons.BackdropGrid
                            BoardBackdrop.BLANK -> WhiteboardIcons.BackdropBlank
                        },
                        onClick = { state.cycleBackdrop() },
                        tooltip = Res.string.whiteboard_backdrop,
                        size = 28.dp,
                        iconSize = 16.dp,
                        tint = colors.icon,
                    )
                    NoteeIconButton(
                        icon = WhiteboardIcons.SnapGrid,
                        onClick = { state.toggleSnapToGrid() },
                        tooltip = Res.string.whiteboard_snap_grid,
                        size = 28.dp,
                        iconSize = 16.dp,
                        tint = if (state.document.snapToGrid) colors.accent else colors.icon,
                        isSelected = state.document.snapToGrid,
                    )
                }

                if (hasSidePeek && onToggleSidePeek != null) {
                    NoteeIconButton(
                        icon = WhiteboardIcons.SidePeek,
                        onClick = onToggleSidePeek,
                        tooltip = Res.string.whiteboard_side_peek,
                        size = 28.dp,
                        iconSize = 16.dp,
                        tint = if (isSidePeekOpen) colors.accent else colors.icon,
                        isSelected = isSidePeekOpen,
                    )
                }

                if (onClose != null) {
                    IslandSeparator()
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.accent)
                            .clickable(role = Role.Button, onClick = onClose)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.whiteboard_done),
                            fontFamily = NoteeFontFamily(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onAccent,
                        )
                    }
                }
            }
        }

        // 3. Left Contextual Style Inspector
        AnimatedVisibility(
            visible = shouldShowWhiteboardInspector(state),
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            WhiteboardInspectorPanel(state = state)
        }

        // 4. Bottom-left Undo/Redo + Zoom HUD
        Surface(
            modifier = Modifier.align(Alignment.BottomStart),
            shape = RoundedCornerShape(14.dp),
            color = colors.menuBg,
            border = BorderStroke(1.dp, colors.menuBorder),
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!state.isReadOnly) {
                    NoteeIconButton(
                        icon = ToolbarIconPack.ArrowBack,
                        onClick = { state.undo() },
                        tooltip = Res.string.whiteboard_undo,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = if (state.canUndo) colors.icon else colors.textHint.copy(alpha = 0.4f),
                    )
                    NoteeIconButton(
                        icon = ToolbarIconPack.ArrowForward,
                        onClick = { state.redo() },
                        tooltip = Res.string.whiteboard_redo,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = if (state.canRedo) colors.icon else colors.textHint.copy(alpha = 0.4f),
                    )
                    IslandSeparator()
                }
                val zoomOutDesc = stringResource(Res.string.whiteboard_zoom_out)
                TextButtonPill(
                    label = "−",
                    contentDescription = zoomOutDesc,
                    onClick = {
                        state.zoomAround(
                            Offset(state.viewportSize.width * 0.5f, state.viewportSize.height * 0.5f),
                            1f / 1.15f,
                            commit = true,
                        )
                    },
                )
                val zoomResetDesc = stringResource(Res.string.whiteboard_zoom_reset)
                Text(
                    text = "${(state.document.camera.zoom * 100f).roundToInt()}%",
                    fontFamily = NoteeFontFamily(),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.text,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .semantics { contentDescription = zoomResetDesc }
                        .clickable(role = Role.Button, onClick = { state.resetZoom() })
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                val zoomInDesc = stringResource(Res.string.whiteboard_zoom_in)
                TextButtonPill(
                    label = "+",
                    contentDescription = zoomInDesc,
                    onClick = {
                        state.zoomAround(
                            Offset(state.viewportSize.width * 0.5f, state.viewportSize.height * 0.5f),
                            1.15f,
                            commit = true,
                        )
                    },
                )
                NoteeIconButton(
                    icon = WhiteboardIcons.FitView,
                    onClick = { state.fitToContent() },
                    tooltip = Res.string.whiteboard_fit_content,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = colors.icon,
                )
                NoteeIconButton(
                    icon = WhiteboardIcons.Minimap,
                    onClick = { state.minimapOpen = !state.minimapOpen },
                    tooltip = Res.string.whiteboard_minimap,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = if (state.minimapOpen) colors.accent else colors.icon,
                    isSelected = state.minimapOpen,
                )
            }
        }

        // 5. Bottom-right Minimap HUD (avoids colliding with the left Inspector panel)
        AnimatedVisibility(
            visible = state.minimapOpen,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            WhiteboardMinimapCard(state = state, assets = assets)
        }
    }
}

@Composable
private fun MobileWhiteboardChrome(
    state: WhiteboardEditorState,
    title: String,
    isLinkedSource: Boolean,
    onOpenSourceBoard: (() -> Unit)?,
    onPickImage: () -> Unit,
    onOpenNoteCardPicker: () -> Unit,
    hasSidePeek: Boolean,
    isSidePeekOpen: Boolean,
    onToggleSidePeek: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val colors = Notee.colors
    var overflowOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
        // Top compact bar
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = colors.menuBg,
            border = BorderStroke(1.dp, colors.menuBorder),
            shadowElevation = 5.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onClose != null) {
                    NoteeIconButton(
                        icon = NoteeIconPack.X,
                        onClick = onClose,
                        tooltip = Res.string.whiteboard_done,
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = colors.icon,
                    )
                }
                Text(
                    text = title.ifBlank {
                        stringResource(if (isLinkedSource) Res.string.whiteboard_source_linked_badge else Res.string.whiteboard_untitled)
                    },
                    fontFamily = NoteeFontFamily(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                if (!state.isReadOnly) {
                    NoteeIconButton(
                        icon = ToolbarIconPack.ArrowBack,
                        onClick = { state.undo() },
                        tooltip = Res.string.whiteboard_undo,
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = if (state.canUndo) colors.icon else colors.textHint.copy(alpha = 0.4f),
                    )
                    NoteeIconButton(
                        icon = ToolbarIconPack.ArrowForward,
                        onClick = { state.redo() },
                        tooltip = Res.string.whiteboard_redo,
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = if (state.canRedo) colors.icon else colors.textHint.copy(alpha = 0.4f),
                    )
                    NoteeIconButton(
                        icon = ToolbarIconPack.ColorFilter,
                        onClick = { state.mobileInspectorOpen = true },
                        tooltip = Res.string.whiteboard_action_style,
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = if (state.selectedIds.isNotEmpty()) colors.accent else colors.icon,
                    )
                }
                if (hasSidePeek && onToggleSidePeek != null) {
                    NoteeIconButton(
                        icon = WhiteboardIcons.SidePeek,
                        onClick = onToggleSidePeek,
                        tooltip = Res.string.whiteboard_side_peek,
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = if (isSidePeekOpen) colors.accent else colors.icon,
                    )
                }
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { overflowOpen = true },
                        tooltip = Res.string.whiteboard_settings,
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = colors.icon,
                    )
                    val entries = buildList {
                        add(
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.whiteboard_fit_content),
                                icon = WhiteboardIcons.FitView,
                                onClick = { state.fitToContent() },
                            )
                        )
                        if (!state.isReadOnly) {
                            add(
                                NoteeMenuEntry.Action(
                                    label = when (state.document.backdrop) {
                                        BoardBackdrop.DOTS -> stringResource(Res.string.whiteboard_backdrop_dots)
                                        BoardBackdrop.GRID -> stringResource(Res.string.whiteboard_backdrop_grid)
                                        BoardBackdrop.BLANK -> stringResource(Res.string.whiteboard_backdrop_blank)
                                    },
                                    icon = WhiteboardIcons.BackdropDots,
                                    onClick = { state.cycleBackdrop() },
                                )
                            )
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.whiteboard_snap_grid),
                                    icon = WhiteboardIcons.SnapGrid,
                                    onClick = { state.toggleSnapToGrid() },
                                )
                            )
                        }
                        if (onOpenSourceBoard != null) {
                            add(
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.whiteboard_open_source),
                                    icon = ActionbarIconPack.FileSymlink,
                                    onClick = onOpenSourceBoard,
                                )
                            )
                        }
                    }
                    NoteeMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                        entries = entries,
                    )
                }
            }
        }

        // Bottom scrollable tool dock (>= 44dp touch targets)
        if (!state.isReadOnly) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = colors.menuBg,
                border = BorderStroke(1.dp, colors.menuBorder),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val tools = listOf(
                        Triple(WhiteboardTool.SELECT, WhiteboardIcons.SelectCursor, Res.string.whiteboard_tool_select),
                        Triple(WhiteboardTool.HAND, WhiteboardIcons.HandPan, Res.string.whiteboard_tool_hand),
                        Triple(WhiteboardTool.PEN, WhiteboardIcons.Pen, Res.string.whiteboard_tool_pen),
                        Triple(WhiteboardTool.HIGHLIGHTER, WhiteboardIcons.Highlighter, Res.string.whiteboard_tool_highlighter),
                        Triple(WhiteboardTool.ERASER, WhiteboardIcons.Eraser, Res.string.whiteboard_tool_eraser),
                        Triple(WhiteboardTool.ROUNDED_RECT, WhiteboardIcons.ShapeRoundedRect, Res.string.whiteboard_tool_rounded_rect),
                        Triple(WhiteboardTool.DIAMOND, WhiteboardIcons.ShapeDiamond, Res.string.whiteboard_tool_diamond),
                        Triple(WhiteboardTool.ELLIPSE, WhiteboardIcons.ShapeEllipse, Res.string.whiteboard_tool_ellipse),
                        Triple(WhiteboardTool.ARROW, WhiteboardIcons.ConnectorArrow, Res.string.whiteboard_tool_arrow),
                        Triple(WhiteboardTool.TEXT, WhiteboardIcons.TextTool, Res.string.whiteboard_tool_text),
                        Triple(WhiteboardTool.STICKY, WhiteboardIcons.StickyNote, Res.string.whiteboard_tool_sticky),
                        Triple(WhiteboardTool.FRAME, WhiteboardIcons.FrameZone, Res.string.whiteboard_tool_frame),
                    )
                    tools.forEach { (tool, icon, label) ->
                        NoteeIconButton(
                            icon = icon,
                            onClick = { state.selectTool(tool) },
                            tooltip = label,
                            size = 44.dp,
                            iconSize = 20.dp,
                            tint = if (state.activeTool == tool) colors.accent else colors.icon,
                            isSelected = state.activeTool == tool,
                        )
                    }
                    NoteeIconButton(
                        icon = WhiteboardIcons.ImagePlace,
                        onClick = onPickImage,
                        tooltip = Res.string.whiteboard_tool_image,
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = colors.icon,
                    )
                    NoteeIconButton(
                        icon = WhiteboardIcons.NoteCard,
                        onClick = onOpenNoteCardPicker,
                        tooltip = Res.string.whiteboard_tool_note_card,
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = colors.icon,
                    )
                }
            }
        }

        if (state.mobileInspectorOpen) {
            Dialog(
                onDismissRequest = { state.mobileInspectorOpen = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Surface(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.dialogBg,
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = 10.dp,
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.whiteboard_action_style),
                                fontFamily = NoteeFontFamily(),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.text,
                            )
                            NoteeIconButton(
                                icon = NoteeIconPack.X,
                                onClick = { state.mobileInspectorOpen = false },
                                tooltip = Res.string.a11y_dialog_close,
                                size = 36.dp,
                                iconSize = 16.dp,
                                tint = colors.textMuted,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = colors.divider)
                        Spacer(Modifier.height(8.dp))
                        WhiteboardInspectorBody(
                            state = state,
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhiteboardMinimapCard(
    state: WhiteboardEditorState,
    assets: WhiteboardRenderAssets,
) {
    val colors = Notee.colors
    val textMeasurer = rememberTextMeasurer()
    val sansFont = NoteeFontFamily()
    Surface(
        modifier = Modifier.size(width = 176.dp, height = 114.dp),
        shape = RoundedCornerShape(12.dp),
        color = colors.menuBg,
        border = BorderStroke(1.dp, colors.menuBorder),
        shadowElevation = 6.dp,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.document.elements, state.viewportSize) {
                    fun panToMinimapPoint(offset: Offset) {
                        val content = WhiteboardGeometry.contentBoundsOf(state.document.elements)
                            ?: BoardBounds(-400f, -300f, 400f, 300f)
                        val padded = content.expanded(120f)
                        val miniCam = cameraToFitBounds(padded, size.width.toFloat(), size.height.toFloat(), paddingPx = 8f, minZoom = 0.02f, maxZoom = 1f)
                        val worldTarget = screenToWorld(offset, miniCam)
                        val vpW = state.viewportSize.width.coerceAtLeast(1f)
                        val vpH = state.viewportSize.height.coerceAtLeast(1f)
                        val zoom = state.document.camera.zoom
                        state.updateCamera(
                            BoardCamera(
                                panX = vpW * 0.5f - worldTarget.x * zoom,
                                panY = vpH * 0.5f - worldTarget.y * zoom,
                                zoom = zoom,
                            )
                        )
                    }
                    detectTapGestures { pos -> panToMinimapPoint(pos) }
                }
                .pointerInput(state.document.elements, state.viewportSize) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val content = WhiteboardGeometry.contentBoundsOf(state.document.elements)
                            ?: BoardBounds(-400f, -300f, 400f, 300f)
                        val padded = content.expanded(120f)
                        val miniCam = cameraToFitBounds(padded, size.width.toFloat(), size.height.toFloat(), paddingPx = 8f, minZoom = 0.02f, maxZoom = 1f)
                        val worldTarget = screenToWorld(change.position, miniCam)
                        val vpW = state.viewportSize.width.coerceAtLeast(1f)
                        val vpH = state.viewportSize.height.coerceAtLeast(1f)
                        val zoom = state.document.camera.zoom
                        state.updateCamera(
                            BoardCamera(
                                panX = vpW * 0.5f - worldTarget.x * zoom,
                                panY = vpH * 0.5f - worldTarget.y * zoom,
                                zoom = zoom,
                            )
                        )
                    }
                }
        ) {
            val content = WhiteboardGeometry.contentBoundsOf(state.document.elements)
                ?: BoardBounds(-400f, -300f, 400f, 300f)
            val padded = content.expanded(120f)
            val miniCam = cameraToFitBounds(padded, size.width, size.height, paddingPx = 8f, minZoom = 0.02f, maxZoom = 1f)
            drawWhiteboardDocument(
                doc = state.document,
                camera = miniCam,
                colors = colors,
                textMeasurer = textMeasurer,
                sansFontFamily = sansFont,
                monoFontFamily = FontFamily.Monospace,
                assets = assets,
                overlay = WhiteboardRenderOverlay(showBackdrop = false),
            )
            // Current viewport rectangle in minimap coordinates
            val vpW = state.viewportSize.width.coerceAtLeast(1f)
            val vpH = state.viewportSize.height.coerceAtLeast(1f)
            val tlWorld = screenToWorld(Offset.Zero, state.document.camera)
            val brWorld = screenToWorld(Offset(vpW, vpH), state.document.camera)
            val tlMini = worldToScreen(tlWorld, miniCam)
            val brMini = worldToScreen(brWorld, miniCam)
            drawRect(
                color = colors.accent.copy(alpha = 0.14f),
                topLeft = tlMini,
                size = Size((brMini.x - tlMini.x).coerceAtLeast(4f), (brMini.y - tlMini.y).coerceAtLeast(4f)),
            )
            drawRect(
                color = colors.accent,
                topLeft = tlMini,
                size = Size((brMini.x - tlMini.x).coerceAtLeast(4f), (brMini.y - tlMini.y).coerceAtLeast(4f)),
                style = Stroke(width = 1.4f),
            )
        }
    }
}

@Composable
private fun ToolPillButton(
    icon: ImageVector,
    tooltip: StringResource,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    NoteeIconButton(
        icon = icon,
        onClick = onClick,
        tooltip = tooltip,
        size = 30.dp,
        iconSize = 17.dp,
        tint = if (selected) colors.accent else colors.icon,
        isSelected = selected,
    )
}

@Composable
private fun TextButtonPill(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = NoteeFontFamily(),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colors.icon,
        )
    }
}

@Composable
private fun IslandSeparator() {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(16.dp)
            .background(Notee.colors.divider)
    )
}

@Composable
private fun shapeMenuEntry(
    state: WhiteboardEditorState,
    tool: WhiteboardTool,
    label: StringResource,
): NoteeMenuEntry = NoteeMenuEntry.Action(
    label = stringResource(label),
    icon = shapeIconFor(tool),
    onClick = { state.selectTool(tool) },
)

private fun shapeIconFor(tool: WhiteboardTool): ImageVector = when (tool) {
    WhiteboardTool.RECT -> WhiteboardIcons.ShapeRect
    WhiteboardTool.DIAMOND -> WhiteboardIcons.ShapeDiamond
    WhiteboardTool.ELLIPSE -> WhiteboardIcons.ShapeEllipse
    WhiteboardTool.PILL -> WhiteboardIcons.ShapePill
    else -> WhiteboardIcons.ShapeRoundedRect
}
