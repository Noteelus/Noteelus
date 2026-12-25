package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Crop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Minimize
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_adjust_title
import com.melanoxy.noteelus.core.resources.comic_bookmark_toggle
import com.melanoxy.noteelus.core.resources.comic_direction_ltr
import com.melanoxy.noteelus.core.resources.comic_direction_rtl
import com.melanoxy.noteelus.core.resources.comic_downloading
import com.melanoxy.noteelus.core.resources.comic_end_of_issue
import com.melanoxy.noteelus.core.resources.comic_filmstrip_toggle
import com.melanoxy.noteelus.core.resources.comic_fit_height
import com.melanoxy.noteelus.core.resources.comic_fit_original
import com.melanoxy.noteelus.core.resources.comic_fit_page
import com.melanoxy.noteelus.core.resources.comic_fit_width
import com.melanoxy.noteelus.core.resources.comic_goto_page
import com.melanoxy.noteelus.core.resources.comic_grid_toggle
import com.melanoxy.noteelus.core.resources.comic_info_title
import com.melanoxy.noteelus.core.resources.comic_loupe_toggle
import com.melanoxy.noteelus.core.resources.comic_mode_double
import com.melanoxy.noteelus.core.resources.comic_mode_single
import com.melanoxy.noteelus.core.resources.comic_mode_webtoon
import com.melanoxy.noteelus.core.resources.comic_next_volume
import com.melanoxy.noteelus.core.resources.comic_note_actions
import com.melanoxy.noteelus.core.resources.comic_open_external
import com.melanoxy.noteelus.core.resources.comic_preview_unavailable
import com.melanoxy.noteelus.core.resources.comic_prev_volume
import com.melanoxy.noteelus.core.resources.composition_large_close
import com.melanoxy.noteelus.core.resources.composition_large_exit_fullscreen
import com.melanoxy.noteelus.core.resources.composition_large_fullscreen
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val HUD_AUTO_HIDE_MILLIS = 3_200L

/**
 * Full YACReader-grade Comic Book Reader overlay, designed to be hosted cleanly inside:
 * - `NoteeFullWindow` (from Notes & Comic Library in Médias), or
 * - `TinyNoteelusScreen` (for external OS-opened `.cbz` / `.cbr` / `.cb7` / `.cbt` files).
 */
@Composable
fun ComicReaderOverlay(
    title: String,
    format: ComicFormat,
    openSession: suspend (onDownloadProgress: (Float?) -> Unit) -> ComicBookSession?,
    sessionKey: Any,
    preferences: ComicReaderPreferences?,
    isTouch: Boolean,
    isFullScreen: Boolean,
    onToggleFullScreen: (() -> Unit)?,
    onClose: () -> Unit,
    initialPage: Int = 0,
    initialBookmarks: List<Int> = emptyList(),
    initialDirectionOverride: ComicReadingDirection? = null,
    initialOffsetOverride: Int? = null,
    onProgressChanged: (
        currentPage: Int,
        pageCount: Int,
        isRead: Boolean,
        bookmarks: List<Int>,
        directionOverride: ComicReadingDirection?,
        offsetOverride: Int?,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onOpenExternal: (() -> Unit)? = null,
    onInsertImageIntoNote: ((ImageBitmap, normalizedCrop: Rect?) -> Unit)? = null,
    onCopyPageImage: ((ImageBitmap) -> Unit)? = null,
    onSavePageImage: ((ImageBitmap, suggestedName: String) -> Unit)? = null,
    previousIssueTitle: String? = null,
    nextIssueTitle: String? = null,
    onOpenPreviousIssue: (() -> Unit)? = null,
    onOpenNextIssue: (() -> Unit)? = null,
    topBarExtra: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val controller = remember(sessionKey) {
        ComicReaderController(
            scope = scope,
            preferences = preferences,
            initialPage = initialPage,
            initialBookmarks = initialBookmarks,
            initialDirectionOverride = initialDirectionOverride,
            initialOffsetOverride = initialOffsetOverride,
            onProgressChanged = onProgressChanged,
        )
    }

    LaunchedEffect(sessionKey) {
        val opened = runCatching {
            openSession { progress -> controller.setDownloadState(progress) }
        }.getOrNull()
        controller.setDownloadState(null)
        controller.attachSession(opened)
    }

    DisposableEffect(controller) {
        onDispose { controller.close() }
    }

    var hudVisible by remember { mutableStateOf(true) }
    var lastInteractionMillis by remember { mutableLongStateOf(0L) }
    var scrubberDraggingIndex by remember { mutableStateOf<Int?>(null) }
    var scrubberPreviewImg by remember { mutableStateOf<ComicPageImage?>(null) }

    val wakeHud: () -> Unit = {
        hudVisible = true
        lastInteractionMillis += 1L
    }

    // Auto-hide HUD on pointer devices when idle and no popovers/filmstrip are open
    LaunchedEffect(lastInteractionMillis, hudVisible, isTouch, controller.activePopover, controller.isFilmstripOpen, scrubberDraggingIndex) {
        if (!isTouch && hudVisible && controller.activePopover == ComicReaderPopover.NONE && !controller.isFilmstripOpen && scrubberDraggingIndex == null) {
            delay(HUD_AUTO_HIDE_MILLIS)
            hudVisible = false
        }
    }

    LaunchedEffect(scrubberDraggingIndex, controller.pageCache) {
        val target = scrubberDraggingIndex
        scrubberPreviewImg = if (target != null) controller.pageCache?.getThumbnail(target) else null
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(sessionKey) {
        runCatching { focusRequester.requestFocus() }
    }

    val handleBack = {
        if (!controller.dismissOverlays()) {
            onClose()
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = true,
        onBackCompleted = handleBack,
    )

    val bgColor = controller.backdrop.resolveColor(Notee.colors.windowBg)
    val canAnyNoteAction = onInsertImageIntoNote != null || onCopyPageImage != null || onSavePageImage != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val hasCmd = event.isCtrlPressed || event.isMetaPressed || event.isAltPressed
                when (event.key) {
                    Key.Escape -> {
                        handleBack()
                        true
                    }
                    Key.DirectionRight -> if (!hasCmd) { controller.navigateVisualRight(); true } else false
                    Key.DirectionLeft -> if (!hasCmd) { controller.navigateVisualLeft(); true } else false
                    Key.PageDown -> if (!hasCmd) { controller.stepForward(useSmartScroll = false); true } else false
                    Key.PageUp -> if (!hasCmd) { controller.stepBackward(useSmartScroll = false); true } else false
                    Key.Spacebar -> if (!hasCmd) {
                        if (event.isShiftPressed) controller.stepBackward(useSmartScroll = true)
                        else controller.stepForward(useSmartScroll = true)
                        true
                    } else false
                    Key.DirectionDown -> if (!hasCmd) { controller.stepForward(useSmartScroll = true); true } else false
                    Key.DirectionUp -> if (!hasCmd) { controller.stepBackward(useSmartScroll = true); true } else false
                    Key.MoveHome -> if (!hasCmd) { controller.goToPage(0); true } else false
                    Key.MoveEnd -> if (!hasCmd && controller.pageCount > 0) { controller.goToPage(controller.pageCount - 1); true } else false
                    Key.D -> if (!hasCmd) { controller.toggleDoublePage(); wakeHud(); true } else false
                    Key.M -> if (!hasCmd) { controller.toggleReadingDirection(); wakeHud(); true } else false
                    Key.W -> if (!hasCmd) {
                        controller.setLayout(if (controller.layoutMode == ComicLayoutMode.WEBTOON) ComicLayoutMode.SINGLE else ComicLayoutMode.WEBTOON)
                        wakeHud()
                        true
                    } else false
                    Key.S -> if (!hasCmd && controller.layoutMode == ComicLayoutMode.DOUBLE_SMART) {
                        controller.shiftDoublePageOffset()
                        wakeHud()
                        true
                    } else false
                    Key.Z -> if (!hasCmd) { controller.toggleLoupe(); wakeHud(); true } else false
                    Key.G -> if (!hasCmd) { controller.togglePageGrid(); true } else false
                    Key.T -> if (!hasCmd) { controller.toggleFilmstrip(); wakeHud(); true } else false
                    Key.I -> if (!hasCmd) { controller.togglePopover(ComicReaderPopover.COMIC_INFO); wakeHud(); true } else false
                    Key.B -> if (!hasCmd) { controller.toggleBookmark(); wakeHud(); true } else false
                    Key.F -> if (!hasCmd && onToggleFullScreen != null) { onToggleFullScreen(); true } else false
                    Key.One -> if (!hasCmd) { controller.setFit(ComicFitMode.FIT_PAGE); wakeHud(); true } else false
                    Key.Two -> if (!hasCmd) { controller.setFit(ComicFitMode.FIT_WIDTH); wakeHud(); true } else false
                    Key.Three -> if (!hasCmd) { controller.setFit(ComicFitMode.FIT_HEIGHT); wakeHud(); true } else false
                    Key.Four -> if (!hasCmd) { controller.setFit(ComicFitMode.ORIGINAL); wakeHud(); true } else false
                    Key.Plus, Key.Equals -> if (!hasCmd) { controller.zoomIn(); true } else false
                    Key.Minus -> if (!hasCmd) { controller.zoomOut(); true } else false
                    Key.Zero -> if (!hasCmd) { controller.resetViewTransform(); true } else false
                    else -> false
                }
            },
    ) {
        // Main stage / loading / error
        when {
            controller.isLoadingSession -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = Notee.colors.accent, strokeWidth = 2.5.dp)
                    val dlProgress = controller.downloadProgress
                    if (dlProgress != null) {
                        Text(
                            text = stringResource(Res.string.comic_downloading),
                            color = Color.White.copy(alpha = 0.85f),
                            style = NoteeStyle().copy(fontSize = SmallTextSize),
                        )
                        LinearProgressIndicator(
                            progress = { dlProgress.coerceIn(0f, 1f) },
                            color = Notee.colors.accent,
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.width(220.dp),
                        )
                    }
                }
            }
            controller.loadError != null || controller.session == null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = ComicBookIcon,
                        contentDescription = null,
                        tint = Notee.colors.accent,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_preview_unavailable),
                        color = if (controller.backdrop.isLightSurface) Color(0xFF1F2937) else Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        style = NoteeStyle(),
                    )
                    if (onOpenExternal != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Notee.colors.accent)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onOpenExternal)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_open_external),
                                color = Color.White,
                                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }
            else -> {
                ComicReaderStage(
                    controller = controller,
                    isTouch = isTouch,
                    onToggleHud = {
                        if (hudVisible) {
                            hudVisible = false
                        } else {
                            hudVisible = true
                            lastInteractionMillis += 1L
                        }
                    },
                    onPointerActivity = wakeHud,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Floating Side Navigation Chevrons (desktop / pointer, when HUD visible & not Webtoon)
        if (!isTouch && controller.session != null && controller.layoutMode != ComicLayoutMode.WEBTOON && !controller.isPageGridOpen && !controller.isCropModeActive) {
            AnimatedVisibility(
                visible = hudVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp),
            ) {
                RoundNavArrow(
                    icon = ActionbarIconPack.ChevronLeft,
                    onClick = { controller.navigateVisualLeft(); wakeHud() },
                )
            }
            AnimatedVisibility(
                visible = hudVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
            ) {
                RoundNavArrow(
                    icon = ActionbarIconPack.ChevronRight,
                    onClick = { controller.navigateVisualRight(); wakeHud() },
                )
            }
        }

        // Next Issue Floating Banner when on final spread
        if (controller.isOnLastSpread && onOpenNextIssue != null && nextIssueTitle != null && !controller.isPageGridOpen && !controller.isCropModeActive) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 20.dp, bottom = if (controller.isFilmstripOpen) 168.dp else 74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xF0161820))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column {
                    Text(
                        text = stringResource(Res.string.comic_end_of_issue),
                        color = Color.White.copy(alpha = 0.65f),
                        style = NoteeStyle().copy(fontSize = 10.sp),
                    )
                    Text(
                        text = nextIssueTitle,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.accent)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onOpenNextIssue)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_next_volume),
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        // TOP FLOATING HUD BAR
        AnimatedVisibility(
            visible = hudVisible && !controller.isPageGridOpen && !controller.isCropModeActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ComicTopHudBar(
                title = controller.session?.metadata?.title ?: title,
                format = controller.session?.format ?: format,
                controller = controller,
                isFullScreen = isFullScreen,
                canAnyNoteAction = canAnyNoteAction,
                onToggleFullScreen = onToggleFullScreen,
                onOpenExternal = onOpenExternal,
                previousIssueTitle = previousIssueTitle,
                nextIssueTitle = nextIssueTitle,
                onOpenPreviousIssue = onOpenPreviousIssue,
                onOpenNextIssue = onOpenNextIssue,
                topBarExtra = topBarExtra,
                onClose = onClose,
                onActivity = wakeHud,
            )
        }

        // ACTIVE POPOVERS (top-right below top bar)
        if (controller.activePopover != ComicReaderPopover.NONE && !controller.isPageGridOpen && !controller.isCropModeActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 56.dp, end = 16.dp),
            ) {
                when (controller.activePopover) {
                    ComicReaderPopover.IMAGE_ADJUST -> ComicImageAdjustPopover(controller = controller)
                    ComicReaderPopover.COMIC_INFO -> ComicInfoPopover(
                        title = title,
                        metadata = controller.session?.metadata,
                        formatLabel = (controller.session?.format ?: format).badgeLabel,
                        pageCount = controller.pageCount,
                    )
                    ComicReaderPopover.BOOKMARKS, ComicReaderPopover.GOTO_PAGE -> ComicBookmarksPopover(
                        controller = controller,
                        onDismiss = { controller.dismissOverlays() },
                    )
                    ComicReaderPopover.NOTE_ACTIONS -> {
                        val currentBitmap = controller.renderedPages[controller.currentPageIndex]?.picture
                        ComicNoteActionsPopover(
                            canInsertIntoNote = onInsertImageIntoNote != null && currentBitmap != null,
                            canCopyPage = onCopyPageImage != null && currentBitmap != null,
                            canSavePage = onSavePageImage != null && currentBitmap != null,
                            onCropPanel = { controller.openCropMode() },
                            onInsertFullPage = {
                                if (currentBitmap != null && onInsertImageIntoNote != null) {
                                    onInsertImageIntoNote(currentBitmap, null)
                                }
                                controller.dismissOverlays()
                            },
                            onCopyPage = {
                                if (currentBitmap != null && onCopyPageImage != null) {
                                    onCopyPageImage(currentBitmap)
                                }
                                controller.dismissOverlays()
                            },
                            onSavePage = {
                                if (currentBitmap != null && onSavePageImage != null) {
                                    val base = title.substringBeforeLast('.').ifBlank { "comic" }
                                    onSavePageImage(currentBitmap, "${base}_p${controller.currentPageIndex + 1}.png")
                                }
                                controller.dismissOverlays()
                            },
                        )
                    }
                    ComicReaderPopover.NONE -> Unit
                }
            }
        }

        // BOTTOM HUD + FILMSTRIP DRAWER
        AnimatedVisibility(
            visible = (hudVisible || controller.isFilmstripOpen) && controller.session != null && !controller.isPageGridOpen && !controller.isCropModeActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                if (controller.isFilmstripOpen) {
                    ComicFilmstripDrawer(controller = controller)
                }
                ComicBottomHudBar(
                    controller = controller,
                    scrubberDraggingIndex = scrubberDraggingIndex,
                    scrubberPreview = scrubberPreviewImg,
                    onScrubberDragChange = { scrubberDraggingIndex = it; wakeHud() },
                    onActivity = wakeHud,
                )
            }
        }

        // FULL PAGE GRID OVERLAY
        if (controller.isPageGridOpen) {
            ComicPageGridOverlay(
                controller = controller,
                onClose = { controller.togglePageGrid() },
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        // INTERACTIVE PANEL CROPPER OVERLAY (bridge to Noteelus note)
        if (controller.isCropModeActive) {
            val bmp = controller.renderedPages[controller.currentPageIndex]?.picture
            if (bmp != null && onInsertImageIntoNote != null) {
                ComicPanelCropOverlay(
                    bitmap = bmp,
                    onConfirmNormalizedRect = { normRect ->
                        onInsertImageIntoNote(bmp, normRect)
                        controller.closeCropMode()
                    },
                    onCancel = { controller.closeCropMode() },
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                )
            } else {
                controller.closeCropMode()
            }
        }
    }
}

@Composable
private fun ComicTopHudBar(
    title: String,
    format: ComicFormat,
    controller: ComicReaderController,
    isFullScreen: Boolean,
    canAnyNoteAction: Boolean,
    onToggleFullScreen: (() -> Unit)?,
    onOpenExternal: (() -> Unit)?,
    previousIssueTitle: String?,
    nextIssueTitle: String?,
    onOpenPreviousIssue: (() -> Unit)?,
    onOpenNextIssue: (() -> Unit)?,
    topBarExtra: (@Composable () -> Unit)?,
    onClose: () -> Unit,
    onActivity: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xE8101218))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HudIconButton(
            icon = NoteeIconPack.X,
            label = Res.string.composition_large_close,
            active = false,
            onClick = onClose,
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f, fill = false),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x33818CF8))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = format.badgeLabel,
                        color = Color(0xFFA5B4FC),
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
            if (topBarExtra != null) {
                topBarExtra()
            }
        }

        // Previous / Next Issue quick arrows if part of a series / folder
        if (onOpenPreviousIssue != null && previousIssueTitle != null) {
            HudIconButton(
                icon = ActionbarIconPack.ChevronLeft,
                label = Res.string.comic_prev_volume,
                active = false,
                onClick = { onActivity(); onOpenPreviousIssue() },
            )
        }
        if (onOpenNextIssue != null && nextIssueTitle != null) {
            HudIconButton(
                icon = ActionbarIconPack.ChevronRight,
                label = Res.string.comic_next_volume,
                active = false,
                onClick = { onActivity(); onOpenNextIssue() },
            )
        }

        // Layout Mode buttons
        HudIconButton(
            icon = ComicSinglePageIcon,
            label = Res.string.comic_mode_single,
            active = controller.layoutMode == ComicLayoutMode.SINGLE,
            onClick = { onActivity(); controller.setLayout(ComicLayoutMode.SINGLE) },
        )
        HudIconButton(
            icon = ComicDoublePageIcon,
            label = Res.string.comic_mode_double,
            active = controller.layoutMode == ComicLayoutMode.DOUBLE_SMART,
            onClick = { onActivity(); controller.setLayout(ComicLayoutMode.DOUBLE_SMART) },
        )
        HudIconButton(
            icon = ComicWebtoonIcon,
            label = Res.string.comic_mode_webtoon,
            active = controller.layoutMode == ComicLayoutMode.WEBTOON,
            onClick = { onActivity(); controller.setLayout(ComicLayoutMode.WEBTOON) },
        )

        // Reading direction pill (LTR / RTL Manga)
        val isRtl = controller.readingDirection == ComicReadingDirection.RTL
        val dirDesc = stringResource(if (isRtl) Res.string.comic_direction_rtl else Res.string.comic_direction_ltr)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (isRtl) Notee.colors.accent else Color.White.copy(alpha = 0.08f))
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = dirDesc }
                .clickable(role = Role.Button) { onActivity(); controller.toggleReadingDirection() }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = if (isRtl) "D→G" else "G→D",
                color = Color.White,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            )
        }

        // Interactive Tools: Loupe, Grid, Image Adjustments, Bookmark, Note Actions, Info, External, Fullscreen
        HudIconButton(
            icon = ComicLoupeIcon,
            label = Res.string.comic_loupe_toggle,
            active = controller.isLoupeActive,
            onClick = { onActivity(); controller.toggleLoupe() },
        )
        HudIconButton(
            icon = ComicPageGridIcon,
            label = Res.string.comic_grid_toggle,
            active = controller.isPageGridOpen,
            onClick = { onActivity(); controller.togglePageGrid() },
        )
        HudIconButton(
            icon = ComicImageAdjustIcon,
            label = Res.string.comic_adjust_title,
            active = controller.activePopover == ComicReaderPopover.IMAGE_ADJUST,
            onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.IMAGE_ADJUST) },
        )
        HudIconButton(
            icon = if (controller.isCurrentPageBookmarked) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
            label = Res.string.comic_bookmark_toggle,
            active = controller.isCurrentPageBookmarked,
            activeTint = Color(0xFFFBBF24),
            onClick = { onActivity(); controller.toggleBookmark() },
        )
        if (canAnyNoteAction) {
            HudIconButton(
                icon = ActionbarIconPack.Crop,
                label = Res.string.comic_note_actions,
                active = controller.activePopover == ComicReaderPopover.NOTE_ACTIONS,
                onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.NOTE_ACTIONS) },
            )
        }
        HudIconButton(
            icon = ComicInfoIcon,
            label = Res.string.comic_info_title,
            active = controller.activePopover == ComicReaderPopover.COMIC_INFO,
            onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.COMIC_INFO) },
        )
        if (onOpenExternal != null) {
            HudIconButton(
                icon = ActionbarIconPack.ExternalLink,
                label = Res.string.comic_open_external,
                active = false,
                onClick = { onActivity(); onOpenExternal() },
            )
        }
        if (onToggleFullScreen != null) {
            HudIconButton(
                icon = if (isFullScreen) ActionbarIconPack.Minimize else ActionbarIconPack.Maximize,
                label = if (isFullScreen) Res.string.composition_large_exit_fullscreen else Res.string.composition_large_fullscreen,
                active = isFullScreen,
                onClick = { onActivity(); onToggleFullScreen() },
            )
        }
    }
}

@Composable
private fun ComicBottomHudBar(
    controller: ComicReaderController,
    scrubberDraggingIndex: Int?,
    scrubberPreview: ComicPageImage?,
    onScrubberDragChange: (Int?) -> Unit,
    onActivity: () -> Unit,
) {
    val total = controller.pageCount
    val spread = controller.currentSpread
    val pageText = if (spread != null && spread.isDouble) {
        "${spread.firstPageIndex + 1}–${spread.lastPageIndex + 1} / $total"
    } else {
        "${controller.currentPageIndex + 1} / $total"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xEB101218))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // Floating Go To Flow thumbnail preview bubble while dragging the scrubber
        if (scrubberDraggingIndex != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val frac = if (total > 1) scrubberDraggingIndex.toFloat() / (total - 1).toFloat() else 0f
                val density = LocalDensity.current
                val bubbleW = with(density) { 82.dp.toPx() }
                val barW = with(density) { maxWidth.toPx() }
                val xPx = (frac * (barW - bubbleW)).coerceIn(0f, (barW - bubbleW).coerceAtLeast(0f))
                Column(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), with(density) { (-122).dp.roundToPx() }) }
                        .width(82.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xF2181A22))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 70.dp, height = 94.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF232630)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val img = scrubberPreview
                        if (img != null) {
                            Image(
                                bitmap = img.picture,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Text(
                        text = "${scrubberDraggingIndex + 1} / $total",
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HudIconButton(
                icon = ComicFilmstripIcon,
                label = Res.string.comic_filmstrip_toggle,
                active = controller.isFilmstripOpen,
                onClick = { onActivity(); controller.toggleFilmstrip() },
            )

            // Clickable page counter opens Go-To-Page & Bookmarks popover
            val gotoDesc = stringResource(Res.string.comic_goto_page)
            Text(
                text = pageText,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = gotoDesc }
                    .clickable(role = Role.Button) {
                        onActivity()
                        controller.togglePopover(ComicReaderPopover.BOOKMARKS)
                    }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )

            // Page scrubber slider
            if (total > 1) {
                val sliderVal = (scrubberDraggingIndex ?: controller.currentPageIndex).toFloat()
                Slider(
                    value = sliderVal,
                    onValueChange = { v ->
                        val target = v.roundToInt().coerceIn(0, total - 1)
                        onScrubberDragChange(target)
                    },
                    onValueChangeFinished = {
                        val target = scrubberDraggingIndex
                        onScrubberDragChange(null)
                        if (target != null) controller.goToPage(target)
                    },
                    valueRange = 0f..(total - 1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Notee.colors.accent,
                        activeTrackColor = Notee.colors.accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier.weight(1f).height(28.dp),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            // Fit Mode Pills
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                FitPill(
                    label = stringResource(Res.string.comic_fit_page),
                    active = controller.fitMode == ComicFitMode.FIT_PAGE,
                    onClick = { onActivity(); controller.setFit(ComicFitMode.FIT_PAGE) },
                )
                FitPill(
                    label = stringResource(Res.string.comic_fit_width),
                    active = controller.fitMode == ComicFitMode.FIT_WIDTH,
                    onClick = { onActivity(); controller.setFit(ComicFitMode.FIT_WIDTH) },
                )
                FitPill(
                    label = stringResource(Res.string.comic_fit_height),
                    active = controller.fitMode == ComicFitMode.FIT_HEIGHT,
                    onClick = { onActivity(); controller.setFit(ComicFitMode.FIT_HEIGHT) },
                )
                FitPill(
                    label = stringResource(Res.string.comic_fit_original),
                    active = controller.fitMode == ComicFitMode.ORIGINAL,
                    onClick = { onActivity(); controller.setFit(ComicFitMode.ORIGINAL) },
                )
            }
        }
    }
}

@Composable
private fun FitPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) Notee.colors.accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (active) Notee.colors.accent.copy(alpha = 0.65f) else Color.Transparent, RoundedCornerShape(7.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
        )
    }
}

@Composable
private fun HudIconButton(
    icon: ImageVector,
    label: StringResource,
    active: Boolean,
    activeTint: Color = Color.White,
    onClick: () -> Unit,
) {
    val desc = stringResource(label)
    val bg = when {
        active && activeTint == Color.White -> Notee.colors.accent
        active -> activeTint.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = desc }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) activeTint else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun RoundNavArrow(
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}
