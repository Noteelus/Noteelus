package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Crop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Minimize
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Refresh
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_toolbar_more
import com.melanoxy.noteelus.core.resources.comic_adjust_title
import com.melanoxy.noteelus.core.resources.comic_bookmark_toggle
import com.melanoxy.noteelus.core.resources.comic_bookmarks_title
import com.melanoxy.noteelus.core.resources.comic_browse_next_page
import com.melanoxy.noteelus.core.resources.comic_browse_prev_page
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_direction_ltr
import com.melanoxy.noteelus.core.resources.comic_direction_rtl
import com.melanoxy.noteelus.core.resources.comic_downloading
import com.melanoxy.noteelus.core.resources.comic_end_of_issue
import com.melanoxy.noteelus.core.resources.comic_filmstrip_toggle
import com.melanoxy.noteelus.core.resources.comic_fit_height
import com.melanoxy.noteelus.core.resources.comic_fit_manual
import com.melanoxy.noteelus.core.resources.comic_fit_manual_adjust
import com.melanoxy.noteelus.core.resources.comic_fit_manual_hint
import com.melanoxy.noteelus.core.resources.comic_fit_manual_lock
import com.melanoxy.noteelus.core.resources.comic_fit_manual_reset
import com.melanoxy.noteelus.core.resources.comic_fit_manual_zoom_in
import com.melanoxy.noteelus.core.resources.comic_fit_manual_zoom_out
import com.melanoxy.noteelus.core.resources.comic_fit_original
import com.melanoxy.noteelus.core.resources.comic_fit_page
import com.melanoxy.noteelus.core.resources.comic_fit_width
import com.melanoxy.noteelus.core.resources.comic_goto_page
import com.melanoxy.noteelus.core.resources.comic_grid_toggle
import com.melanoxy.noteelus.core.resources.comic_info_title
import com.melanoxy.noteelus.core.resources.comic_library_mark_unread
import com.melanoxy.noteelus.core.resources.comic_loupe_toggle
import com.melanoxy.noteelus.core.resources.comic_tr_mode_vf
import com.melanoxy.noteelus.core.resources.comic_tr_mode_vo
import com.melanoxy.noteelus.core.resources.comic_tr_title
import com.melanoxy.noteelus.data.comictranslation.ComicPageTranslation
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationReadingOrder
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationRequest
import com.melanoxy.noteelus.data.comictranslation.isValidTranslationComicKey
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
import kotlinx.coroutines.launch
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
    comicPrefsKey: String = sessionKey.toString(),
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
    onResetProgress: (() -> Unit)? = null,
    onInsertImageIntoNote: ((ImageBitmap, normalizedCrop: Rect?) -> Unit)? = null,
    onCopyPageImage: ((ImageBitmap) -> Unit)? = null,
    onSavePageImage: ((ImageBitmap, suggestedName: String) -> Unit)? = null,
    previousIssueTitle: String? = null,
    nextIssueTitle: String? = null,
    onOpenPreviousIssue: (() -> Unit)? = null,
    onOpenNextIssue: (() -> Unit)? = null,
    metadataOverride: ComicBookMetadata? = null,
    translationKey: String? = null,
    sourcePathForTranslation: String? = null,
    sealedContainerUuid: String? = null,
    onExportTranslatedCbz: ((suggestedName: String, onPickedPath: (String) -> Unit) -> Unit)? = null,
    topBarExtra: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val controller = remember(sessionKey, comicPrefsKey) {
        ComicReaderController(
            scope = scope,
            preferences = preferences,
            comicKey = comicPrefsKey,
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
    var nextBannerDismissed by remember(sessionKey) { mutableStateOf(false) }
    var isManualDragActive by remember { mutableStateOf(false) }

    // Local comic translation state (VO/VF non-destructive layer)
    val trSettings by ComicTranslationBridge.settingsFlow.collectAsState()
    val trJobs by ComicTranslationBridge.jobsFlow.collectAsState()
    val effectiveTrKey = remember(translationKey, comicPrefsKey) {
        when {
            !translationKey.isNullOrBlank() && isValidTranslationComicKey(translationKey) -> translationKey
            isValidTranslationComicKey(comicPrefsKey) -> comicPrefsKey
            else -> null
        }
    }
    var trSourceLang by remember(sessionKey) { mutableStateOf(trSettings.config.defaultSourceLang) }
    var trTargetLang by remember(sessionKey) { mutableStateOf(trSettings.config.defaultTargetLang) }
    var trFontPreset by remember(sessionKey) { mutableStateOf(trSettings.config.defaultFontPreset) }
    var trSfxMode by remember(sessionKey) { mutableStateOf(trSettings.config.defaultSfxMode) }
    var showTranslated by remember(sessionKey) { mutableStateOf(false) }
    var isPeekingVo by remember { mutableStateOf(false) }
    var isEditingTranslation by remember(sessionKey) { mutableStateOf(false) }
    var translatingPageIndex by remember { mutableStateOf<Int?>(null) }
    var trStatusMsg by remember { mutableStateOf<String?>(null) }
    val translatedPages = remember(effectiveTrKey, trTargetLang) {
        mutableStateMapOf<Int, ComicPageTranslation>()
    }
    val activeTrJob = effectiveTrKey?.let { trJobs["$it::$trTargetLang"] }

    // Load persisted translation for current + neighbor pages (zero re-translation!).
    LaunchedEffect(effectiveTrKey, trTargetLang, controller.currentPageIndex, sealedContainerUuid) {
        val key = effectiveTrKey ?: return@LaunchedEffect
        val indices = listOf(
            controller.currentPageIndex - 1,
            controller.currentPageIndex,
            controller.currentPageIndex + 1,
            controller.currentPageIndex + 2,
        ).filter { it >= 0 }
        for (idx in indices) {
            if (idx !in translatedPages) {
                val page = ComicTranslationBridge.service.getPage(key, trTargetLang, idx, sealedContainerUuid)
                    ?: ComicTranslationBridge.readOnlyStore?.readPage(key, trTargetLang, idx, sealedContainerUuid)
                if (page != null) translatedPages[idx] = page
            }
        }
        if (activeTrJob?.isRunning == true) {
            ComicTranslationBridge.service.prioritizePage(key, trTargetLang, controller.currentPageIndex)
        }
    }

    // Stream live updates as background translation completes pages.
    LaunchedEffect(effectiveTrKey, trTargetLang) {
        val key = effectiveTrKey ?: return@LaunchedEffect
        ComicTranslationBridge.pageUpdatesFlow.collect { upd ->
            if (upd.comicKey == key && upd.targetLang == trTargetLang) {
                translatedPages[upd.pageIndex] = upd.page
            }
        }
    }

    val buildTrRequest: (List<Int>) -> ComicTranslationRequest? = { pages ->
        val key = effectiveTrKey
        if (key == null) null else {
            val order = when {
                controller.layoutMode == ComicLayoutMode.WEBTOON -> ComicTranslationReadingOrder.WEBTOON
                controller.readingDirection == ComicReadingDirection.RTL -> ComicTranslationReadingOrder.RTL
                else -> ComicTranslationReadingOrder.LTR
            }
            ComicTranslationRequest(
                comicKey = key,
                sourcePath = sourcePathForTranslation,
                fileName = title,
                sealedContainerUuid = sealedContainerUuid,
                sourceLang = trSourceLang,
                targetLang = trTargetLang,
                readingOrder = order,
                pageIndices = pages,
                pageCount = controller.pageCount,
            )
        }
    }

    LaunchedEffect(controller.isManualAdjusting) {
        if (!controller.isManualAdjusting) {
            isManualDragActive = false
        }
    }

    LaunchedEffect(controller.isOnLastSpread) {
        if (!controller.isOnLastSpread) {
            nextBannerDismissed = false
        }
    }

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
    var hasFocus by remember { mutableStateOf(false) }
    val requestReaderFocus: () -> Unit = {
        if (controller.activePopover != ComicReaderPopover.BOOKMARKS) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(
        sessionKey,
        isFullScreen,
        hudVisible,
        controller.activePopover,
        controller.isPageGridOpen,
        controller.isFilmstripOpen,
        controller.session != null,
        hasFocus,
    ) {
        if (!hasFocus && controller.activePopover != ComicReaderPopover.BOOKMARKS) {
            withFrameNanos { }
            requestReaderFocus()
            if (!hasFocus) {
                delay(50L)
                requestReaderFocus()
            }
        }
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .onPreviewKeyEvent { event ->
                // Handle KeyUp first so hold-to-peek VO (O key) always restores cleanly.
                if (event.type == KeyEventType.KeyUp) {
                    if (event.key == Key.O && isPeekingVo) {
                        isPeekingVo = false
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (controller.activePopover == ComicReaderPopover.BOOKMARKS && event.key != Key.Escape) {
                    return@onPreviewKeyEvent false
                }
                if (isEditingTranslation && event.key != Key.Escape) {
                    return@onPreviewKeyEvent false
                }
                val hasCmd = event.isCtrlPressed || event.isMetaPressed || event.isAltPressed
                if (controller.isManualAdjusting) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.Escape -> { controller.cancelManualAdjust(); true }
                        Key.Enter, Key.NumPadEnter -> { controller.confirmManualAdjust(); true }
                        Key.Plus, Key.Equals -> if (!hasCmd) { controller.adjustManualDraftZoom(1.1f); true } else false
                        Key.Minus -> if (!hasCmd) { controller.adjustManualDraftZoom(1f / 1.1f); true } else false
                        Key.Zero -> if (!hasCmd) { controller.resetManualAdjustDraft(); true } else false
                        Key.DirectionLeft -> if (!hasCmd) { controller.nudgeManualDraft(-0.015f, 0f); true } else false
                        Key.DirectionRight -> if (!hasCmd) { controller.nudgeManualDraft(0.015f, 0f); true } else false
                        Key.DirectionUp -> if (!hasCmd) { controller.nudgeManualDraft(0f, -0.015f); true } else false
                        Key.DirectionDown -> if (!hasCmd) { controller.nudgeManualDraft(0f, 0.015f); true } else false
                        else -> false
                    }
                }
                val canSwitchIssue = controller.activePopover == ComicReaderPopover.NONE && !controller.isPageGridOpen
                when (event.key) {
                    Key.Escape -> {
                        handleBack()
                        true
                    }
                    Key.DirectionRight -> if (!hasCmd) {
                        if (event.isShiftPressed && canSwitchIssue && onOpenNextIssue != null) {
                            onOpenNextIssue()
                            true
                        } else {
                            controller.navigateVisualRight()
                            true
                        }
                    } else false
                    Key.DirectionLeft -> if (!hasCmd) {
                        if (event.isShiftPressed && canSwitchIssue && onOpenPreviousIssue != null) {
                            onOpenPreviousIssue()
                            true
                        } else {
                            controller.navigateVisualLeft()
                            true
                        }
                    } else false
                    Key.RightBracket -> if (!hasCmd && canSwitchIssue && onOpenNextIssue != null) {
                        onOpenNextIssue()
                        true
                    } else false
                    Key.LeftBracket -> if (!hasCmd && canSwitchIssue && onOpenPreviousIssue != null) {
                        onOpenPreviousIssue()
                        true
                    } else false
                    Key.Enter, Key.NumPadEnter -> if (
                        !hasCmd &&
                        canSwitchIssue &&
                        controller.isOnLastSpread &&
                        !nextBannerDismissed &&
                        onOpenNextIssue != null
                    ) {
                        onOpenNextIssue()
                        true
                    } else false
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
                    Key.V -> if (!hasCmd) {
                        if (event.isShiftPressed) {
                            controller.togglePopover(ComicReaderPopover.TRANSLATION)
                        } else {
                            showTranslated = !showTranslated
                        }
                        wakeHud()
                        true
                    } else false
                    Key.O -> if (!hasCmd) {
                        if (showTranslated) {
                            isPeekingVo = true
                            true
                        } else false
                    } else false
                    Key.F -> if (!hasCmd && onToggleFullScreen != null) { onToggleFullScreen(); true } else false
                    Key.One -> if (!hasCmd) { controller.setFit(ComicFitMode.FIT_PAGE); wakeHud(); true } else false
                    Key.Two -> if (!hasCmd) { controller.setFit(ComicFitMode.FIT_WIDTH); wakeHud(); true } else false
                    Key.Three -> if (!hasCmd) { controller.setFit(ComicFitMode.FIT_HEIGHT); wakeHud(); true } else false
                    Key.Four -> if (!hasCmd) { controller.setFit(ComicFitMode.ORIGINAL); wakeHud(); true } else false
                    Key.Five -> if (!hasCmd) { controller.setFit(ComicFitMode.MANUAL); wakeHud(); true } else false
                    Key.Plus, Key.Equals -> if (!hasCmd) { controller.zoomIn(); true } else false
                    Key.Minus -> if (!hasCmd) { controller.zoomOut(); true } else false
                    Key.Zero -> if (!hasCmd) { controller.resetViewTransform(); true } else false
                    else -> false
                }
            }
            .onFocusChanged {
                hasFocus = it.hasFocus
                if (!it.hasFocus) isPeekingVo = false
            }
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        val isCompact = maxWidth < 680.dp
        val isLightBackdrop = controller.backdrop.isLightSurface

        // Main stage / loading / error
        when {
            controller.isLoadingSession -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NoteeHashLoader(size = 72.dp, isDark = true)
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
                    onRequestFocus = requestReaderFocus,
                    onManualDragActiveChange = { isManualDragActive = it },
                    pageOverlay = if (showTranslated && effectiveTrKey != null) { pageIdx ->
                        val pageTr = translatedPages[pageIdx]
                        if (pageTr != null) {
                            ComicTranslatedPageLayer(
                                comicKey = effectiveTrKey,
                                targetLang = trTargetLang,
                                sealedContainerUuid = sealedContainerUuid,
                                translation = pageTr,
                                fontPreset = trFontPreset,
                                sfxMode = trSfxMode,
                                isPeekingVo = isPeekingVo,
                                onPeekVoChange = if (isTouch && !isEditingTranslation) { { isPeekingVo = it } } else null,
                            )
                            if (isEditingTranslation && pageIdx == controller.currentPageIndex) {
                                ComicTranslationEditOverlay(
                                    page = pageTr,
                                    onSavePage = { updated ->
                                        translatedPages[pageIdx] = updated
                                        scope.launch {
                                            ComicTranslationBridge.service.saveEditedPage(
                                                comicKey = effectiveTrKey,
                                                targetLang = trTargetLang,
                                                page = updated,
                                                sealedContainerUuid = sealedContainerUuid,
                                            )
                                        }
                                    },
                                    onForceInpaintSfx = { regionId ->
                                        val req = buildTrRequest(listOf(pageIdx)) ?: return@ComicTranslationEditOverlay
                                        scope.launch {
                                            val res = ComicTranslationBridge.service.forceInpaintRegion(
                                                request = req,
                                                pageIndex = pageIdx,
                                                regionId = regionId,
                                                activeSession = controller.session,
                                            )
                                            res.onSuccess { translatedPages[pageIdx] = it }
                                            res.onFailure { trStatusMsg = it.message }
                                        }
                                    },
                                    onExitEdit = { isEditingTranslation = false },
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Floating Side Navigation Chevrons (desktop / pointer, when HUD visible & not Webtoon)
        if (!isTouch && controller.session != null && controller.layoutMode != ComicLayoutMode.WEBTOON && !controller.isPageGridOpen && !controller.isCropModeActive && !controller.isManualAdjusting) {
            val isRtl = controller.readingDirection == ComicReadingDirection.RTL
            val leftNavDesc = stringResource(if (isRtl) Res.string.comic_browse_next_page else Res.string.comic_browse_prev_page)
            val rightNavDesc = stringResource(if (isRtl) Res.string.comic_browse_prev_page else Res.string.comic_browse_next_page)
            AnimatedVisibility(
                visible = hudVisible && controller.canNavigateVisualLeft,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp),
            ) {
                RoundNavArrow(
                    icon = ActionbarIconPack.ChevronLeft,
                    contentDescription = leftNavDesc,
                    testTag = "comic_reader_nav_left",
                    onClick = { controller.navigateVisualLeft(); wakeHud() },
                )
            }
            AnimatedVisibility(
                visible = hudVisible && controller.canNavigateVisualRight,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
            ) {
                RoundNavArrow(
                    icon = ActionbarIconPack.ChevronRight,
                    contentDescription = rightNavDesc,
                    testTag = "comic_reader_nav_right",
                    onClick = { controller.navigateVisualRight(); wakeHud() },
                )
            }
        }

        // Next Issue Floating Banner when on final spread
        val targetBannerBottom = when {
            !hudVisible && !controller.isFilmstripOpen -> 16.dp
            controller.isFilmstripOpen -> if (isCompact) 244.dp else 190.dp
            isCompact -> 124.dp
            else -> 72.dp
        }
        val bannerBottom by animateDpAsState(targetValue = targetBannerBottom)
        AnimatedVisibility(
            visible = controller.isOnLastSpread && !nextBannerDismissed && onOpenNextIssue != null && nextIssueTitle != null && !controller.isPageGridOpen && !controller.isCropModeActive && !controller.isManualAdjusting,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier
                .align(if (isCompact) Alignment.BottomCenter else Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(
                    start = if (isCompact) 12.dp else 0.dp,
                    end = if (isCompact) 12.dp else 16.dp,
                    bottom = bannerBottom,
                ),
        ) {
            if (nextIssueTitle != null && onOpenNextIssue != null) {
                ComicNextIssueBanner(
                    nextIssueTitle = nextIssueTitle,
                    isCompact = isCompact,
                    isLightBackdrop = isLightBackdrop,
                    onOpenNextIssue = onOpenNextIssue,
                    onDismiss = { nextBannerDismissed = true },
                )
            }
        }

        // TOP FLOATING HUD ISLANDS
        AnimatedVisibility(
            visible = hudVisible && !controller.isPageGridOpen && !controller.isCropModeActive && !controller.isManualAdjusting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ComicTopHudBar(
                title = controller.session?.metadata?.title ?: title,
                format = controller.session?.format ?: format,
                controller = controller,
                isCompact = isCompact,
                isLightBackdrop = isLightBackdrop,
                isFullScreen = isFullScreen,
                canAnyNoteAction = canAnyNoteAction,
                onToggleFullScreen = onToggleFullScreen,
                onOpenExternal = onOpenExternal,
                onResetProgress = onResetProgress,
                previousIssueTitle = previousIssueTitle,
                nextIssueTitle = nextIssueTitle,
                onOpenPreviousIssue = onOpenPreviousIssue,
                onOpenNextIssue = onOpenNextIssue,
                topBarExtra = topBarExtra,
                showTranslated = showTranslated,
                hasTranslation = effectiveTrKey != null && (translatedPages.isNotEmpty() || activeTrJob?.isRunning == true),
                isTranslating = translatingPageIndex != null || activeTrJob?.isRunning == true,
                onToggleTranslated = {
                    if (effectiveTrKey != null) {
                        if (translatedPages.containsKey(controller.currentPageIndex)) {
                            showTranslated = !showTranslated
                        } else {
                            controller.togglePopover(ComicReaderPopover.TRANSLATION)
                        }
                    }
                    wakeHud()
                },
                onOpenTranslationPopover = {
                    controller.togglePopover(ComicReaderPopover.TRANSLATION)
                    wakeHud()
                },
                onClose = onClose,
                onActivity = wakeHud,
            )
        }

        // MANUAL FRAMING ADJUST BAR
        AnimatedVisibility(
            visible = controller.isManualAdjusting && controller.session != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ComicManualAdjustBar(
                controller = controller,
                isLightBackdrop = isLightBackdrop,
                isDragActive = isManualDragActive,
            )
        }

        // ACTIVE POPOVERS (TopCenter on compact phones, TopEnd on desktop/tablet)
        if (controller.activePopover != ComicReaderPopover.NONE && !controller.isPageGridOpen && !controller.isCropModeActive && !controller.isManualAdjusting) {
            Box(
                modifier = Modifier
                    .align(if (isCompact) Alignment.TopCenter else Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(
                        top = 68.dp,
                        start = if (isCompact) 12.dp else 0.dp,
                        end = if (isCompact) 12.dp else 16.dp,
                    ),
            ) {
                when (controller.activePopover) {
                    ComicReaderPopover.IMAGE_ADJUST -> ComicImageAdjustPopover(controller = controller)
                    ComicReaderPopover.COMIC_INFO -> {
                        val sessionMeta = controller.session?.metadata
                        val mergedMeta = when {
                            metadataOverride == null -> sessionMeta
                            sessionMeta == null -> metadataOverride
                            else -> ComicBookMetadata(
                                title = metadataOverride.title ?: sessionMeta.title,
                                series = metadataOverride.series ?: sessionMeta.series,
                                number = metadataOverride.number ?: sessionMeta.number,
                                volume = metadataOverride.volume ?: sessionMeta.volume,
                                count = metadataOverride.count ?: sessionMeta.count,
                                summary = metadataOverride.summary ?: sessionMeta.summary,
                                writer = metadataOverride.writer ?: sessionMeta.writer,
                                penciller = metadataOverride.penciller ?: sessionMeta.penciller,
                                inker = metadataOverride.inker ?: sessionMeta.inker,
                                colorist = metadataOverride.colorist ?: sessionMeta.colorist,
                                publisher = metadataOverride.publisher ?: sessionMeta.publisher,
                                year = metadataOverride.year ?: sessionMeta.year,
                                genre = metadataOverride.genre ?: sessionMeta.genre,
                                languageIso = metadataOverride.languageIso ?: sessionMeta.languageIso,
                                manga = if (metadataOverride.manga != com.melanoxy.noteelus.core.platform.ComicMangaMode.UNKNOWN) metadataOverride.manga else sessionMeta.manga,
                                pageCount = metadataOverride.pageCount ?: sessionMeta.pageCount,
                                pageMetadata = sessionMeta.pageMetadata,
                            )
                        }
                        ComicInfoPopover(
                            title = title,
                            metadata = mergedMeta,
                            formatLabel = (controller.session?.format ?: format).badgeLabel,
                            pageCount = controller.pageCount,
                        )
                    }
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
                    ComicReaderPopover.TRANSLATION -> {
                        val curIdx = controller.currentPageIndex
                        ComicTranslationPopover(
                            settings = trSettings,
                            sourceLang = trSourceLang,
                            targetLang = trTargetLang,
                            showTranslated = showTranslated,
                            fontPreset = trFontPreset,
                            sfxMode = trSfxMode,
                            jobState = activeTrJob,
                            hasCurrentPageTranslation = curIdx in translatedPages,
                            hasAnyTranslation = translatedPages.isNotEmpty(),
                            isTranslatingCurrentPage = translatingPageIndex == curIdx,
                            statusMessage = trStatusMsg,
                            onToggleShowTranslated = { showTranslated = it },
                            onSourceLangChange = { trSourceLang = it },
                            onTargetLangChange = { trTargetLang = it },
                            onFontPresetChange = { trFontPreset = it },
                            onSfxModeChange = { trSfxMode = it },
                            onTranslatePage = {
                                val req = buildTrRequest(listOf(curIdx)) ?: return@ComicTranslationPopover
                                translatingPageIndex = curIdx
                                trStatusMsg = null
                                scope.launch {
                                    val res = ComicTranslationBridge.service.translatePageNow(req, curIdx, controller.session)
                                    res.onSuccess {
                                        translatedPages[curIdx] = it
                                        showTranslated = true
                                    }
                                    res.onFailure { trStatusMsg = it.message }
                                    translatingPageIndex = null
                                }
                            },
                            onTranslateVolume = {
                                val req = buildTrRequest((0 until controller.pageCount).toList()) ?: return@ComicTranslationPopover
                                showTranslated = true
                                ComicTranslationBridge.service.enqueuePages(req)
                            },
                            onPauseResume = {
                                val key = effectiveTrKey ?: return@ComicTranslationPopover
                                if (activeTrJob?.isPaused == true) {
                                    ComicTranslationBridge.service.resumeJob(key, trTargetLang)
                                } else {
                                    ComicTranslationBridge.service.pauseJob(key, trTargetLang)
                                }
                            },
                            onCancelJob = {
                                val key = effectiveTrKey ?: return@ComicTranslationPopover
                                ComicTranslationBridge.service.cancelJob(key, trTargetLang)
                            },
                            onEditPage = {
                                showTranslated = true
                                isEditingTranslation = true
                                controller.dismissOverlays()
                            },
                            onExportCbz = {
                                val key = effectiveTrKey ?: return@ComicTranslationPopover
                                val baseName = title.substringBeforeLast('.').ifBlank { "comic" }
                                val suggested = "${baseName}_${trTargetLang}.cbz"
                                if (onExportTranslatedCbz != null) {
                                    onExportTranslatedCbz(suggested) { outPath ->
                                        scope.launch {
                                            val res = ComicTranslationBridge.service.exportTranslatedCbz(
                                                comicKey = key,
                                                targetLang = trTargetLang,
                                                sourcePath = sourcePathForTranslation,
                                                fileName = title,
                                                outputPath = outPath,
                                                fontPreset = trFontPreset,
                                                sfxMode = trSfxMode,
                                                sealedContainerUuid = sealedContainerUuid,
                                                activeSession = controller.session,
                                            )
                                            trStatusMsg = res.fold(
                                                onSuccess = { "$suggested (${it / 1024} KB)" },
                                                onFailure = { it.message },
                                            )
                                        }
                                    }
                                }
                            },
                            onDeleteTranslation = {
                                val key = effectiveTrKey ?: return@ComicTranslationPopover
                                ComicTranslationBridge.service.cancelJob(key, trTargetLang)
                                scope.launch {
                                    ComicTranslationBridge.service.deleteTranslation(key, trTargetLang, sealedContainerUuid)
                                    translatedPages.clear()
                                    showTranslated = false
                                    trStatusMsg = null
                                }
                            },
                            onInstallBaseBundle = {
                                ComicTranslationBridge.controller?.installBaseBundle()
                            },
                            onCancelBaseBundle = {
                                ComicTranslationBridge.controller?.cancelBaseBundle()
                            },
                            onInstallMangaPack = {
                                ComicTranslationBridge.controller?.installMangaPack()
                            },
                            onCancelMangaPack = {
                                ComicTranslationBridge.controller?.cancelMangaPack()
                            },
                        )
                    }
                    ComicReaderPopover.NONE -> Unit
                }
            }
        }

        // BOTTOM FLOATING HUD ISLANDS + FILMSTRIP DRAWER
        AnimatedVisibility(
            visible = (hudVisible || controller.isFilmstripOpen) && controller.session != null && !controller.isPageGridOpen && !controller.isCropModeActive && !controller.isManualAdjusting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ComicBottomHudBar(
                controller = controller,
                isCompact = isCompact,
                isLightBackdrop = isLightBackdrop,
                scrubberDraggingIndex = scrubberDraggingIndex,
                scrubberPreview = scrubberPreviewImg,
                onScrubberDragChange = { scrubberDraggingIndex = it; wakeHud() },
                onActivity = wakeHud,
            )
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
private fun ComicFloatingIsland(
    isLightBackdrop: Boolean,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = if (isLightBackdrop) Color(0xF2FFFFFF) else Color(0xEB161820),
        border = BorderStroke(
            1.dp,
            if (isLightBackdrop) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.12f),
        ),
        shadowElevation = 8.dp,
        content = content,
    )
}

@Composable
private fun ComicNextIssueBanner(
    nextIssueTitle: String,
    isCompact: Boolean,
    isLightBackdrop: Boolean,
    onOpenNextIssue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val primaryFg = if (isLightBackdrop) Color(0xFF181920) else Color.White
    val mutedFg = if (isLightBackdrop) Color(0xFF4B5563) else Color.White.copy(alpha = 0.65f)
    ComicFloatingIsland(
        isLightBackdrop = isLightBackdrop,
        shape = RoundedCornerShape(16.dp),
        modifier = if (isCompact) {
            Modifier.fillMaxWidth().widthIn(max = 420.dp)
        } else {
            Modifier.widthIn(min = 240.dp, max = 380.dp)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(Res.string.comic_end_of_issue).uppercase(),
                    color = mutedFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    ),
                )
                Text(
                    text = nextIssueTitle,
                    color = primaryFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Notee.colors.accent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onOpenNextIssue)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(Res.string.comic_next_volume),
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                )
                Icon(
                    imageVector = ActionbarIconPack.ChevronRight,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
            HudIconButton(
                icon = NoteeIconPack.X,
                label = Res.string.composition_large_close,
                active = false,
                isLightBackdrop = isLightBackdrop,
                buttonSize = 28.dp,
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun ComicIslandSeparator(isLightBackdrop: Boolean) {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(18.dp)
            .background(if (isLightBackdrop) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.14f)),
    )
}

private fun comicFitLabelOf(fitMode: ComicFitMode): StringResource = when (fitMode) {
    ComicFitMode.FIT_PAGE -> Res.string.comic_fit_page
    ComicFitMode.FIT_WIDTH -> Res.string.comic_fit_width
    ComicFitMode.FIT_HEIGHT -> Res.string.comic_fit_height
    ComicFitMode.ORIGINAL -> Res.string.comic_fit_original
    ComicFitMode.MANUAL -> Res.string.comic_fit_manual
}

@Composable
private fun ComicManualAdjustBar(
    controller: ComicReaderController,
    isLightBackdrop: Boolean,
    isDragActive: Boolean,
) {
    val barAlpha by animateFloatAsState(targetValue = if (isDragActive) 0.22f else 1f)
    val fg = if (isLightBackdrop) Color(0xFF181920) else Color.White
    val mutedFg = if (isLightBackdrop) Color(0xFF4B5563) else Color.White.copy(alpha = 0.68f)
    val pillBg = if (isLightBackdrop) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
    val zoomPercent = (controller.manualAdjustDraft.scale * 100f).roundToInt()

    Box(
        modifier = Modifier
            .safeDrawingPadding()
            .padding(top = 12.dp, start = 12.dp, end = 12.dp)
            .graphicsLayer { alpha = barAlpha },
    ) {
        ComicFloatingIsland(
            isLightBackdrop = isLightBackdrop,
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HudIconButton(
                        icon = ComicMinusIcon,
                        label = Res.string.comic_fit_manual_zoom_out,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { controller.adjustManualDraftZoom(1f / 1.08f) },
                    )
                    Text(
                        text = "$zoomPercent%",
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                    HudIconButton(
                        icon = ComicPlusIcon,
                        label = Res.string.comic_fit_manual_zoom_in,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { controller.adjustManualDraftZoom(1.08f) },
                    )
                    ComicIslandSeparator(isLightBackdrop)
                    HudIconButton(
                        icon = ActionbarIconPack.Refresh,
                        label = Res.string.comic_fit_manual_reset,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { controller.resetManualAdjustDraft() },
                    )
                    HudIconButton(
                        icon = NoteeIconPack.X,
                        label = Res.string.comic_crop_cancel,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { controller.cancelManualAdjust() },
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Notee.colors.accent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) { controller.confirmManualAdjust() }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = ComicCheckIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(Res.string.comic_fit_manual_lock),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                Text(
                    text = stringResource(Res.string.comic_fit_manual_hint),
                    color = mutedFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
        }
    }
}

@Composable
private fun ComicFitModeMenuButton(
    controller: ComicReaderController,
    isLightBackdrop: Boolean,
    buttonSize: androidx.compose.ui.unit.Dp,
    onActivity: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentFit = controller.fitMode
    val fitPageLabel = stringResource(Res.string.comic_fit_page)
    val fitWidthLabel = stringResource(Res.string.comic_fit_width)
    val fitHeightLabel = stringResource(Res.string.comic_fit_height)
    val fitOriginalLabel = stringResource(Res.string.comic_fit_original)
    val fitManualLabel = stringResource(Res.string.comic_fit_manual)
    val manualAdjustLabel = stringResource(Res.string.comic_fit_manual_adjust)
    val manualResetLabel = stringResource(Res.string.comic_fit_manual_reset)
    val accent = Notee.colors.accent

    val entries = buildList<NoteeMenuEntry> {
        add(
            NoteeMenuEntry.Action(
                label = fitPageLabel,
                icon = ComicFitPageIcon,
                dotColor = if (currentFit == ComicFitMode.FIT_PAGE) accent else null,
                onClick = { onActivity(); controller.setFit(ComicFitMode.FIT_PAGE) },
            ),
        )
        add(
            NoteeMenuEntry.Action(
                label = fitWidthLabel,
                icon = ComicFitWidthIcon,
                dotColor = if (currentFit == ComicFitMode.FIT_WIDTH) accent else null,
                onClick = { onActivity(); controller.setFit(ComicFitMode.FIT_WIDTH) },
            ),
        )
        add(
            NoteeMenuEntry.Action(
                label = fitHeightLabel,
                icon = ComicFitHeightIcon,
                dotColor = if (currentFit == ComicFitMode.FIT_HEIGHT) accent else null,
                onClick = { onActivity(); controller.setFit(ComicFitMode.FIT_HEIGHT) },
            ),
        )
        add(
            NoteeMenuEntry.Action(
                label = fitOriginalLabel,
                icon = ComicFitOriginalIcon,
                dotColor = if (currentFit == ComicFitMode.ORIGINAL) accent else null,
                onClick = { onActivity(); controller.setFit(ComicFitMode.ORIGINAL) },
            ),
        )
        add(
            NoteeMenuEntry.Action(
                label = fitManualLabel,
                icon = ComicFitManualIcon,
                dotColor = if (currentFit == ComicFitMode.MANUAL) accent else null,
                onClick = { onActivity(); controller.setFit(ComicFitMode.MANUAL) },
            ),
        )
        if (currentFit == ComicFitMode.MANUAL) {
            add(NoteeMenuEntry.Divider)
            add(
                NoteeMenuEntry.Action(
                    label = manualAdjustLabel,
                    icon = ComicFitManualIcon,
                    onClick = { onActivity(); controller.beginManualAdjust() },
                ),
            )
            if (!controller.manualTransform.isIdentity) {
                add(
                    NoteeMenuEntry.Action(
                        label = manualResetLabel,
                        icon = ActionbarIconPack.Refresh,
                        onClick = { onActivity(); controller.resetManualTransform() },
                    ),
                )
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            HudIconButton(
                icon = comicFitIconOf(currentFit),
                label = comicFitLabelOf(currentFit),
                active = expanded || currentFit == ComicFitMode.MANUAL,
                isLightBackdrop = isLightBackdrop,
                buttonSize = buttonSize,
                onClick = { onActivity(); expanded = true },
            )
            NoteeMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                entries = entries,
            )
        }
        if (currentFit == ComicFitMode.MANUAL && !controller.isManualAdjusting) {
            val pillBg = if (isLightBackdrop) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
            val pillFg = if (isLightBackdrop) Color(0xFF181920) else Color.White
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(pillBg)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = manualAdjustLabel }
                    .clickable(role = Role.Button) { onActivity(); controller.beginManualAdjust() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${(controller.manualTransform.scale * 100f).roundToInt()}%",
                    color = pillFg,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }
    }
}

@Composable
private fun ComicDirectionPillButton(
    controller: ComicReaderController,
    isLightBackdrop: Boolean,
    onActivity: () -> Unit,
) {
    val isRtl = controller.readingDirection == ComicReadingDirection.RTL
    val dirDesc = stringResource(if (isRtl) Res.string.comic_direction_rtl else Res.string.comic_direction_ltr)
    val bg = when {
        isRtl -> Notee.colors.accent
        isLightBackdrop -> Color.Black.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val fg = when {
        isRtl -> Color.White
        isLightBackdrop -> Color(0xFF181920)
        else -> Color.White
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = dirDesc }
            .clickable(role = Role.Button) { onActivity(); controller.toggleReadingDirection() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isRtl) "D→G" else "G→D",
            color = fg,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun ComicTopHudBar(
    title: String,
    format: ComicFormat,
    controller: ComicReaderController,
    isCompact: Boolean,
    isLightBackdrop: Boolean,
    isFullScreen: Boolean,
    canAnyNoteAction: Boolean,
    onToggleFullScreen: (() -> Unit)?,
    onOpenExternal: (() -> Unit)?,
    onResetProgress: (() -> Unit)?,
    previousIssueTitle: String?,
    nextIssueTitle: String?,
    onOpenPreviousIssue: (() -> Unit)?,
    onOpenNextIssue: (() -> Unit)?,
    topBarExtra: (@Composable () -> Unit)?,
    showTranslated: Boolean = false,
    hasTranslation: Boolean = false,
    isTranslating: Boolean = false,
    onToggleTranslated: () -> Unit = {},
    onOpenTranslationPopover: () -> Unit = {},
    onClose: () -> Unit,
    onActivity: () -> Unit,
) {
    val titleColor = if (isLightBackdrop) Color(0xFF181920) else Color.White
    val badgeBg = if (isLightBackdrop) Color(0x1F4338CA) else Color(0x33818CF8)
    val badgeFg = if (isLightBackdrop) Color(0xFF4338CA) else Color(0xFFA5B4FC)

    if (isCompact) {
        var overflowOpen by remember { mutableStateOf(false) }
        val noteActionsLabel = stringResource(Res.string.comic_note_actions)
        val bookmarksLabel = stringResource(Res.string.comic_bookmarks_title)
        val infoLabel = stringResource(Res.string.comic_info_title)
        val prevVolumeLabel = stringResource(Res.string.comic_prev_volume)
        val nextVolumeLabel = stringResource(Res.string.comic_next_volume)
        val openExternalLabel = stringResource(Res.string.comic_open_external)
        val resetProgressLabel = stringResource(Res.string.comic_library_mark_unread)
        val fullScreenLabel = stringResource(
            if (isFullScreen) Res.string.composition_large_exit_fullscreen else Res.string.composition_large_fullscreen,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            ComicFloatingIsland(
                isLightBackdrop = isLightBackdrop,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HudIconButton(
                        icon = NoteeIconPack.X,
                        label = Res.string.composition_large_close,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = onClose,
                    )

                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = title,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(badgeBg)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = format.badgeLabel,
                                    color = badgeFg,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                        if (topBarExtra != null) {
                            topBarExtra()
                        }
                    }

                    HudIconButton(
                        icon = if (controller.isCurrentPageBookmarked) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                        label = Res.string.comic_bookmark_toggle,
                        active = controller.isCurrentPageBookmarked,
                        activeTint = Color(0xFFFBBF24),
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.toggleBookmark() },
                    )
                    HudIconButton(
                        icon = ComicPageGridIcon,
                        label = Res.string.comic_grid_toggle,
                        active = controller.isPageGridOpen,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.togglePageGrid() },
                    )
                    Box {
                        HudIconButton(
                            icon = ActionbarIconPack.Dots,
                            label = Res.string.a11y_toolbar_more,
                            active = overflowOpen,
                            isLightBackdrop = isLightBackdrop,
                            buttonSize = 36.dp,
                            onClick = { onActivity(); overflowOpen = true },
                        )
                        val menuEntries = buildList<NoteeMenuEntry> {
                            if (canAnyNoteAction) {
                                add(
                                    NoteeMenuEntry.Action(
                                        label = noteActionsLabel,
                                        icon = ActionbarIconPack.Crop,
                                        onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.NOTE_ACTIONS) },
                                    ),
                                )
                            }
                            add(
                                NoteeMenuEntry.Action(
                                    label = bookmarksLabel,
                                    icon = ActionbarIconPack.Bookmark,
                                    onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.BOOKMARKS) },
                                ),
                            )
                            add(
                                NoteeMenuEntry.Action(
                                    label = infoLabel,
                                    icon = ComicInfoIcon,
                                    onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.COMIC_INFO) },
                                ),
                            )
                            val translationLabel = stringResource(Res.string.comic_tr_title)
                            add(
                                NoteeMenuEntry.Action(
                                    label = translationLabel,
                                    icon = ComicInfoIcon,
                                    onClick = { onActivity(); onOpenTranslationPopover() },
                                ),
                            )
                            val secondaryEntries = buildList<NoteeMenuEntry.Action> {
                                if (onOpenPreviousIssue != null && previousIssueTitle != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = prevVolumeLabel,
                                            icon = ActionbarIconPack.ChevronLeft,
                                            onClick = { onActivity(); onOpenPreviousIssue() },
                                        ),
                                    )
                                }
                                if (onOpenNextIssue != null && nextIssueTitle != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = nextVolumeLabel,
                                            icon = ActionbarIconPack.ChevronRight,
                                            onClick = { onActivity(); onOpenNextIssue() },
                                        ),
                                    )
                                }
                                if (onResetProgress != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = resetProgressLabel,
                                            icon = ActionbarIconPack.Refresh,
                                            onClick = { onActivity(); onResetProgress() },
                                        ),
                                    )
                                }
                                if (onOpenExternal != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = openExternalLabel,
                                            icon = ActionbarIconPack.ExternalLink,
                                            onClick = { onActivity(); onOpenExternal() },
                                        ),
                                    )
                                }
                                if (onToggleFullScreen != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = fullScreenLabel,
                                            icon = if (isFullScreen) ActionbarIconPack.Minimize else ActionbarIconPack.Maximize,
                                            onClick = { onActivity(); onToggleFullScreen() },
                                        ),
                                    )
                                }
                            }
                            if (secondaryEntries.isNotEmpty()) {
                                add(NoteeMenuEntry.Divider)
                                addAll(secondaryEntries)
                            }
                        }
                        NoteeMenu(
                            expanded = overflowOpen,
                            onDismissRequest = { overflowOpen = false },
                            entries = menuEntries,
                        )
                    }
                }
            }
        }
        return
    }

    // Desktop / Wide Tablet: 3 distinct Whiteboard-style floating islands
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Island 1: Title Island
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            ComicFloatingIsland(
                isLightBackdrop = isLightBackdrop,
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HudIconButton(
                        icon = NoteeIconPack.X,
                        label = Res.string.composition_large_close,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = onClose,
                    )
                    Column(
                        modifier = Modifier.weight(1f, fill = false).padding(horizontal = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = title,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(badgeBg)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = format.badgeLabel,
                                    color = badgeFg,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                        if (topBarExtra != null) {
                            topBarExtra()
                        }
                    }
                    if (onOpenPreviousIssue != null && previousIssueTitle != null) {
                        HudIconButton(
                            icon = ActionbarIconPack.ChevronLeft,
                            label = Res.string.comic_prev_volume,
                            active = false,
                            isLightBackdrop = isLightBackdrop,
                            buttonSize = 32.dp,
                            onClick = { onActivity(); onOpenPreviousIssue() },
                        )
                    }
                    if (onOpenNextIssue != null && nextIssueTitle != null) {
                        HudIconButton(
                            icon = ActionbarIconPack.ChevronRight,
                            label = Res.string.comic_next_volume,
                            active = false,
                            isLightBackdrop = isLightBackdrop,
                            buttonSize = 32.dp,
                            onClick = { onActivity(); onOpenNextIssue() },
                        )
                    }
                }
            }
        }

        // Island 2: Reading Mode Island
        ComicFloatingIsland(
            isLightBackdrop = isLightBackdrop,
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                HudIconButton(
                    icon = ComicSinglePageIcon,
                    label = Res.string.comic_mode_single,
                    active = controller.layoutMode == ComicLayoutMode.SINGLE,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.setLayout(ComicLayoutMode.SINGLE) },
                )
                HudIconButton(
                    icon = ComicDoublePageIcon,
                    label = Res.string.comic_mode_double,
                    active = controller.layoutMode == ComicLayoutMode.DOUBLE_SMART,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.setLayout(ComicLayoutMode.DOUBLE_SMART) },
                )
                HudIconButton(
                    icon = ComicWebtoonIcon,
                    label = Res.string.comic_mode_webtoon,
                    active = controller.layoutMode == ComicLayoutMode.WEBTOON,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.setLayout(ComicLayoutMode.WEBTOON) },
                )
                ComicIslandSeparator(isLightBackdrop)
                ComicDirectionPillButton(
                    controller = controller,
                    isLightBackdrop = isLightBackdrop,
                    onActivity = onActivity,
                )
                ComicIslandSeparator(isLightBackdrop)
                ComicFitModeMenuButton(
                    controller = controller,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onActivity = onActivity,
                )
            }
        }

        // Island 3: Tools Island
        ComicFloatingIsland(
            isLightBackdrop = isLightBackdrop,
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                HudIconButton(
                    icon = ComicLoupeIcon,
                    label = Res.string.comic_loupe_toggle,
                    active = controller.isLoupeActive,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.toggleLoupe() },
                )
                HudIconButton(
                    icon = ComicPageGridIcon,
                    label = Res.string.comic_grid_toggle,
                    active = controller.isPageGridOpen,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.togglePageGrid() },
                )
                HudIconButton(
                    icon = ComicImageAdjustIcon,
                    label = Res.string.comic_adjust_title,
                    active = controller.activePopover == ComicReaderPopover.IMAGE_ADJUST,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.IMAGE_ADJUST) },
                )
                HudIconButton(
                    icon = if (controller.isCurrentPageBookmarked) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                    label = Res.string.comic_bookmark_toggle,
                    active = controller.isCurrentPageBookmarked,
                    activeTint = Color(0xFFFBBF24),
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.toggleBookmark() },
                )
                ComicIslandSeparator(isLightBackdrop)
                // Compact VO | VF translation pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                showTranslated -> Notee.colors.accent.copy(alpha = 0.24f)
                                isTranslating -> Color(0x33FBBF24)
                                isLightBackdrop -> Color.Black.copy(alpha = 0.06f)
                                else -> Color.White.copy(alpha = 0.08f)
                            },
                        )
                        .clickable { onActivity(); onOpenTranslationPopover() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (showTranslated) Res.string.comic_tr_mode_vf else Res.string.comic_tr_mode_vo,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                showTranslated -> Notee.colors.accent
                                isLightBackdrop -> Color(0xFF181920)
                                else -> Color.White.copy(alpha = 0.85f)
                            },
                        ),
                    )
                }
                ComicIslandSeparator(isLightBackdrop)
                if (canAnyNoteAction) {
                    HudIconButton(
                        icon = ActionbarIconPack.Crop,
                        label = Res.string.comic_note_actions,
                        active = controller.activePopover == ComicReaderPopover.NOTE_ACTIONS,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.NOTE_ACTIONS) },
                    )
                }
                HudIconButton(
                    icon = ComicInfoIcon,
                    label = Res.string.comic_info_title,
                    active = controller.activePopover == ComicReaderPopover.COMIC_INFO,
                    isLightBackdrop = isLightBackdrop,
                    buttonSize = 32.dp,
                    onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.COMIC_INFO) },
                )
                if (onResetProgress != null && controller.currentPageIndex > 0) {
                    HudIconButton(
                        icon = ActionbarIconPack.Refresh,
                        label = Res.string.comic_library_mark_unread,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { onActivity(); onResetProgress() },
                    )
                }
                if (onOpenExternal != null) {
                    HudIconButton(
                        icon = ActionbarIconPack.ExternalLink,
                        label = Res.string.comic_open_external,
                        active = false,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { onActivity(); onOpenExternal() },
                    )
                }
                if (onToggleFullScreen != null) {
                    HudIconButton(
                        icon = if (isFullScreen) ActionbarIconPack.Minimize else ActionbarIconPack.Maximize,
                        label = if (isFullScreen) Res.string.composition_large_exit_fullscreen else Res.string.composition_large_fullscreen,
                        active = isFullScreen,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { onActivity(); onToggleFullScreen() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicBottomHudBar(
    controller: ComicReaderController,
    isCompact: Boolean,
    isLightBackdrop: Boolean,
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
    val fg = if (isLightBackdrop) Color(0xFF181920) else Color.White
    val pillBg = if (isLightBackdrop) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
    val inactiveTrack = if (isLightBackdrop) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.22f)
    val gotoDesc = stringResource(Res.string.comic_goto_page)

    var scrubberBarWidthPx by remember { mutableIntStateOf(0) }

    if (isCompact) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (controller.isFilmstripOpen) {
                ComicFilmstripDrawer(controller = controller)
            }

            // Island 1: Full-width Page Scrubber Island
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { scrubberBarWidthPx = it.width },
            ) {
                ComicFloatingIsland(
                    isLightBackdrop = isLightBackdrop,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HudIconButton(
                            icon = ComicFilmstripIcon,
                            label = Res.string.comic_filmstrip_toggle,
                            active = controller.isFilmstripOpen,
                            isLightBackdrop = isLightBackdrop,
                            buttonSize = 36.dp,
                            onClick = { onActivity(); controller.toggleFilmstrip() },
                        )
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
                                    inactiveTrackColor = inactiveTrack,
                                ),
                                modifier = Modifier.weight(1f).height(30.dp),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Text(
                            text = pageText,
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(pillBg)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = gotoDesc }
                                .clickable(role = Role.Button) {
                                    onActivity()
                                    controller.togglePopover(ComicReaderPopover.BOOKMARKS)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                if (scrubberDraggingIndex != null) {
                    ScrubberPreviewBubble(
                        scrubberDraggingIndex = scrubberDraggingIndex,
                        total = total,
                        scrubberPreview = scrubberPreview,
                        barWidthPx = scrubberBarWidthPx,
                    )
                }
            }

            // Island 2: Centered Tools Dock Island
            ComicFloatingIsland(
                isLightBackdrop = isLightBackdrop,
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HudIconButton(
                        icon = ComicSinglePageIcon,
                        label = Res.string.comic_mode_single,
                        active = controller.layoutMode == ComicLayoutMode.SINGLE,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.setLayout(ComicLayoutMode.SINGLE) },
                    )
                    HudIconButton(
                        icon = ComicDoublePageIcon,
                        label = Res.string.comic_mode_double,
                        active = controller.layoutMode == ComicLayoutMode.DOUBLE_SMART,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.setLayout(ComicLayoutMode.DOUBLE_SMART) },
                    )
                    HudIconButton(
                        icon = ComicWebtoonIcon,
                        label = Res.string.comic_mode_webtoon,
                        active = controller.layoutMode == ComicLayoutMode.WEBTOON,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.setLayout(ComicLayoutMode.WEBTOON) },
                    )
                    ComicIslandSeparator(isLightBackdrop)
                    ComicDirectionPillButton(
                        controller = controller,
                        isLightBackdrop = isLightBackdrop,
                        onActivity = onActivity,
                    )
                    ComicIslandSeparator(isLightBackdrop)
                    ComicFitModeMenuButton(
                        controller = controller,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onActivity = onActivity,
                    )
                    ComicIslandSeparator(isLightBackdrop)
                    HudIconButton(
                        icon = ComicLoupeIcon,
                        label = Res.string.comic_loupe_toggle,
                        active = controller.isLoupeActive,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.toggleLoupe() },
                    )
                    HudIconButton(
                        icon = ComicImageAdjustIcon,
                        label = Res.string.comic_adjust_title,
                        active = controller.activePopover == ComicReaderPopover.IMAGE_ADJUST,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 36.dp,
                        onClick = { onActivity(); controller.togglePopover(ComicReaderPopover.IMAGE_ADJUST) },
                    )
                }
            }
        }
        return
    }

    // Desktop / Wide Tablet: Centered floating scrubber island + optional filmstrip island
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (controller.isFilmstripOpen) {
            ComicFilmstripDrawer(
                controller = controller,
                modifier = Modifier.widthIn(max = 820.dp),
            )
        }
        Box(
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxWidth()
                .onSizeChanged { scrubberBarWidthPx = it.width },
        ) {
            ComicFloatingIsland(
                isLightBackdrop = isLightBackdrop,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HudIconButton(
                        icon = ComicFilmstripIcon,
                        label = Res.string.comic_filmstrip_toggle,
                        active = controller.isFilmstripOpen,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onClick = { onActivity(); controller.toggleFilmstrip() },
                    )
                    Text(
                        text = pageText,
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = gotoDesc }
                            .clickable(role = Role.Button) {
                                onActivity()
                                controller.togglePopover(ComicReaderPopover.BOOKMARKS)
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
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
                                inactiveTrackColor = inactiveTrack,
                            ),
                            modifier = Modifier.weight(1f).height(28.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    ComicIslandSeparator(isLightBackdrop)
                    ComicFitModeMenuButton(
                        controller = controller,
                        isLightBackdrop = isLightBackdrop,
                        buttonSize = 32.dp,
                        onActivity = onActivity,
                    )
                }
            }
            if (scrubberDraggingIndex != null) {
                ScrubberPreviewBubble(
                    scrubberDraggingIndex = scrubberDraggingIndex,
                    total = total,
                    scrubberPreview = scrubberPreview,
                    barWidthPx = scrubberBarWidthPx,
                )
            }
        }
    }
}

@Composable
private fun ScrubberPreviewBubble(
    scrubberDraggingIndex: Int,
    total: Int,
    scrubberPreview: ComicPageImage?,
    barWidthPx: Int,
) {
    val frac = if (total > 1) scrubberDraggingIndex.toFloat() / (total - 1).toFloat() else 0f
    Column(
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val xPx = (frac * (barWidthPx - placeable.width).coerceAtLeast(0)).roundToInt()
                val gapPx = 10.dp.roundToPx()
                // Report zero layout size so showing/hiding the bubble never shifts the scrubber bar.
                layout(0, 0) {
                    placeable.placeRelative(x = xPx, y = -placeable.height - gapPx)
                }
            }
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

@Composable
private fun HudIconButton(
    icon: ImageVector,
    label: StringResource,
    active: Boolean,
    activeTint: Color = Color.White,
    isLightBackdrop: Boolean = false,
    buttonSize: androidx.compose.ui.unit.Dp = 32.dp,
    onClick: () -> Unit,
) {
    val desc = stringResource(label)
    val bg = when {
        active && activeTint == Color.White -> Notee.colors.accent
        active -> activeTint.copy(alpha = 0.22f)
        isLightBackdrop -> Color.Black.copy(alpha = 0.05f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val tint = when {
        active -> activeTint
        isLightBackdrop -> Color(0xFF181920).copy(alpha = 0.88f)
        else -> Color.White.copy(alpha = 0.88f)
    }
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = desc }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(if (buttonSize >= 36.dp) 18.dp else 16.dp),
        )
    }
}

@Composable
private fun RoundNavArrow(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                this.contentDescription = contentDescription
                this.testTag = testTag
            }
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
