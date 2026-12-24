package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.feature.capture.data.CaptureAudioSource
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoFormat
import com.melanoxy.noteelus.feature.capture.data.CaptureWindowInfo
import com.melanoxy.noteelus.feature.capture.data.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.feature.capture.data.FrozenScreenSnapshot
import com.melanoxy.noteelus.feature.capture.data.SelectorScreenEntry
import com.melanoxy.noteelus.feature.capture.data.computeFrozenBackdropSourceRect
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import java.awt.Cursor
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class SelectionSubMode {
    AREA,
    WINDOW,
    FULLSCREEN,
}

enum class CaptureOverlayPurpose {
    SCREENSHOT,
    OCR,
    SCROLL_MANUAL,
    VIDEO,
    WEBCLIP_EASEL,
}

data class RegionSelectionResult(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val windowId: Long = 0L,
    val videoFormat: CaptureVideoFormat = CaptureVideoFormat.MP4,
    val audioSource: CaptureAudioSource = CaptureAudioSource.MICROPHONE,
    val displayBounds: java.awt.Rectangle = java.awt.Rectangle(0, 0, 1440, 900),
)

internal fun resolveOverlayScreens(
    screenBoundsList: List<java.awt.Rectangle>,
    pointer: java.awt.Point?,
): Pair<List<java.awt.Rectangle>, Int> {
    val screens = screenBoundsList.ifEmpty { listOf(java.awt.Rectangle(0, 0, 1440, 900)) }
    val activeIdx = if (pointer != null) {
        screens.indexOfFirst { it.contains(pointer) }.takeIf { it >= 0 } ?: 0
    } else 0
    return screens to activeIdx
}

internal fun toggleAreaWindowSubMode(
    current: SelectionSubMode,
    purpose: CaptureOverlayPurpose,
    isDragging: Boolean,
): SelectionSubMode {
    val allowWindow = purpose == CaptureOverlayPurpose.SCREENSHOT || purpose == CaptureOverlayPurpose.VIDEO
    if (!allowWindow || isDragging) return current
    return when (current) {
        SelectionSubMode.WINDOW -> SelectionSubMode.AREA
        SelectionSubMode.AREA, SelectionSubMode.FULLSCREEN -> SelectionSubMode.WINDOW
    }
}

internal fun computeGlobalSelectionRect(
    originX: Double,
    originY: Double,
    startPx: Offset,
    endPx: Offset,
    density: Float,
): DoubleArray {
    val safeDensity = if (density > 0f) density else 1f
    val rx = originX + (min(startPx.x, endPx.x) / safeDensity).toDouble()
    val ry = originY + (min(startPx.y, endPx.y) / safeDensity).toDouble()
    val rw = (abs(endPx.x - startPx.x) / safeDensity).toDouble()
    val rh = (abs(endPx.y - startPx.y) / safeDensity).toDouble()
    return doubleArrayOf(rx, ry, rw, rh)
}

@Composable
internal fun DesktopRegionSelectorOverlay(
    visible: Boolean,
    purpose: CaptureOverlayPurpose,
    windows: List<CaptureWindowInfo>,
    screens: List<SelectorScreenEntry> = emptyList(),
    initialActiveScreenIndex: Int = 0,
    initialVideoFormat: CaptureVideoFormat,
    initialAudioSource: CaptureAudioSource,
    showCrosshair: Boolean = false,
    appearance: UserPreferencesEntity,
    onConfigureScreenWindow: (windowTitle: String, bounds: java.awt.Rectangle) -> Unit = { _, _ -> },
    onSelected: (RegionSelectionResult) -> Unit,
    onCancel: () -> Unit,
) {
    if (!visible) return

    val (resolvedScreens, initialActiveIndex) = remember(visible, screens, initialActiveScreenIndex) {
        if (screens.isNotEmpty()) {
            screens to initialActiveScreenIndex.coerceIn(0, screens.lastIndex)
        } else {
            val rawScreens = runCatching {
                GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
            }.getOrDefault(emptyList())
            val pointer = runCatching { java.awt.MouseInfo.getPointerInfo()?.location }.getOrNull()
            val (boundsList, idx) = resolveOverlayScreens(rawScreens, pointer)
            boundsList.map { SelectorScreenEntry(bounds = it, frozen = null) } to idx
        }
    }

    var activeScreenIndex by remember(visible, initialActiveIndex) { mutableIntStateOf(initialActiveIndex) }
    var subMode by remember(visible, purpose) {
        mutableStateOf(
            if (purpose == CaptureOverlayPurpose.SCROLL_MANUAL) SelectionSubMode.AREA
            else SelectionSubMode.AREA
        )
    }
    var dragScreenIndex by remember(visible) { mutableStateOf<Int?>(null) }
    var dragStart by remember(visible) { mutableStateOf<Offset?>(null) }
    var dragEnd by remember(visible) { mutableStateOf<Offset?>(null) }
    var hoverScreenIndex by remember(visible) { mutableStateOf<Int?>(null) }
    var hoverPos by remember(visible) { mutableStateOf<Offset?>(null) }
    var hoverGlobalPoint by remember(visible) {
        mutableStateOf(runCatching { java.awt.MouseInfo.getPointerInfo()?.location }.getOrNull())
    }
    var videoFormat by remember(visible, initialVideoFormat) { mutableStateOf(initialVideoFormat) }
    var audioSource by remember(visible, initialAudioSource) { mutableStateOf(initialAudioSource) }

    val allowWindowAndFull = purpose == CaptureOverlayPurpose.SCREENSHOT || purpose == CaptureOverlayPurpose.VIDEO

    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnToggleSpace by rememberUpdatedState(
        newValue = {
            val next = toggleAreaWindowSubMode(
                current = subMode,
                purpose = purpose,
                isDragging = dragScreenIndex != null,
            )
            if (next != subMode) {
                subMode = next
                val ptr = runCatching { java.awt.MouseInfo.getPointerInfo()?.location }.getOrNull()
                if (ptr != null) {
                    hoverGlobalPoint = ptr
                    val idx = resolvedScreens.indexOfFirst { it.bounds.contains(ptr) }
                    if (idx >= 0) {
                        activeScreenIndex = idx
                        hoverScreenIndex = idx
                    }
                }
            }
        }
    )
    DisposableEffect(visible, allowWindowAndFull) {
        var spaceKeyHeld = false
        var lastSpaceToggleMs = 0L
        fun triggerSpaceToggleDebounced() {
            val now = System.currentTimeMillis()
            if (now - lastSpaceToggleMs < 60L) return
            lastSpaceToggleMs = now
            currentOnToggleSpace()
        }
        val dispatcher = KeyEventDispatcher { event ->
            when {
                event.id == AwtKeyEvent.KEY_PRESSED && event.keyCode == AwtKeyEvent.VK_ESCAPE -> {
                    currentOnCancel()
                    true
                }
                allowWindowAndFull && event.id == AwtKeyEvent.KEY_PRESSED && event.keyCode == AwtKeyEvent.VK_SPACE -> {
                    val hasMods = (event.modifiersEx and (
                        AwtKeyEvent.CTRL_DOWN_MASK or
                            AwtKeyEvent.ALT_DOWN_MASK or
                            AwtKeyEvent.META_DOWN_MASK or
                            AwtKeyEvent.SHIFT_DOWN_MASK
                        )) != 0
                    if (!hasMods) {
                        if (!spaceKeyHeld) {
                            spaceKeyHeld = true
                            triggerSpaceToggleDebounced()
                        }
                        true
                    } else {
                        false
                    }
                }
                event.id == AwtKeyEvent.KEY_RELEASED && event.keyCode == AwtKeyEvent.VK_SPACE -> {
                    spaceKeyHeld = false
                    allowWindowAndFull
                }
                else -> false
            }
        }
        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        manager.addKeyEventDispatcher(dispatcher)
        val stopGlobalEsc = DesktopGlobalHotkeyRegistry.registerEscapeKeyListener {
            currentOnCancel()
        }
        val stopGlobalSpace = if (allowWindowAndFull) {
            DesktopGlobalHotkeyRegistry.registerSpaceKeyListener {
                triggerSpaceToggleDebounced()
            }
        } else {
            {}
        }
        onDispose {
            stopGlobalSpace()
            stopGlobalEsc()
            manager.removeKeyEventDispatcher(dispatcher)
        }
    }

    resolvedScreens.forEachIndexed { screenIndex, screenEntry ->
        val screenBounds = screenEntry.bounds
        val frozenSnapshot = screenEntry.frozen
        key(screenIndex, screenBounds) {
            val winTitle = "Noteelus Sélection #$screenIndex"
            val windowState = rememberWindowState(
                position = WindowPosition(screenBounds.x.dp, screenBounds.y.dp),
                size = DpSize(screenBounds.width.dp, screenBounds.height.dp),
            )

            Window(
                onCloseRequest = onCancel,
                visible = true,
                title = winTitle,
                undecorated = true,
                transparent = true,
                resizable = false,
                alwaysOnTop = true,
                state = windowState,
                onPreviewKeyEvent = { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                        onCancel()
                        true
                    } else false
                },
            ) {
                var windowOrigin by remember(window, screenBounds) {
                    val loc = runCatching { window.locationOnScreen }.getOrNull()
                    mutableStateOf((loc?.x ?: screenBounds.x).toDouble() to (loc?.y ?: screenBounds.y).toDouble())
                }
                DisposableEffect(window, screenBounds) {
                    fun syncOrigin() {
                        runCatching { window.locationOnScreen }.getOrNull()?.let { loc ->
                            windowOrigin = loc.x.toDouble() to loc.y.toDouble()
                        }
                    }
                    syncOrigin()
                    val listener = object : ComponentAdapter() {
                        override fun componentMoved(e: ComponentEvent?) = syncOrigin()
                        override fun componentResized(e: ComponentEvent?) = syncOrigin()
                        override fun componentShown(e: ComponentEvent?) = syncOrigin()
                    }
                    window.addComponentListener(listener)
                    onDispose { window.removeComponentListener(listener) }
                }
                LaunchedEffect(window, screenBounds) {
                    onConfigureScreenWindow(winTitle, screenBounds)
                    delay(50L)
                    onConfigureScreenWindow(winTitle, screenBounds)
                    runCatching { window.locationOnScreen }.getOrNull()?.let { loc ->
                        windowOrigin = loc.x.toDouble() to loc.y.toDouble()
                    }
                }

                val density = LocalDensity.current.density
                fun currentOrigin(): Pair<Double, Double> {
                    val loc = runCatching { window.locationOnScreen }.getOrNull()
                    return (loc?.x ?: screenBounds.x).toDouble() to (loc?.y ?: screenBounds.y).toDouble()
                }

                val hoveredWindow = remember(hoverScreenIndex, activeScreenIndex, hoverPos, hoverGlobalPoint, windows, subMode, screenBounds, windowOrigin, density) {
                    if (subMode != SelectionSubMode.WINDOW || (hoverScreenIndex != screenIndex && activeScreenIndex != screenIndex)) null
                    else {
                        val p = if (hoverScreenIndex == screenIndex) hoverPos else null
                        val (globalX, globalY) = if (p != null) {
                            val (ox, oy) = currentOrigin()
                            (ox + (p.x / density)) to (oy + (p.y / density))
                        } else {
                            val gp = hoverGlobalPoint ?: return@remember null
                            if (!screenBounds.contains(gp)) return@remember null
                            gp.x.toDouble() to gp.y.toDouble()
                        }
                        windows.firstOrNull { w ->
                            globalX >= w.x && globalX <= w.x + w.w && globalY >= w.y && globalY <= w.y + w.h
                        }
                    }
                }

                val latestHoveredWindow by rememberUpdatedState(hoveredWindow)

                NoteeTheme(
                    themeMode = appearance.themeMode,
                    darkBackground = appearance.darkBackground,
                    accent = appearance.accentColor,
                ) {
                    val activeRectPx: Rect? = when {
                        subMode == SelectionSubMode.AREA && dragScreenIndex == screenIndex && dragStart != null && dragEnd != null -> {
                            val s = dragStart!!
                            val e = dragEnd!!
                            Rect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                        }
                        subMode == SelectionSubMode.WINDOW && hoveredWindow != null -> {
                            val (ox, oy) = currentOrigin()
                            Rect(
                                ((hoveredWindow.x - ox) * density).toFloat(),
                                ((hoveredWindow.y - oy) * density).toFloat(),
                                ((hoveredWindow.x - ox + hoveredWindow.w) * density).toFloat(),
                                ((hoveredWindow.y - oy + hoveredWindow.h) * density).toFloat(),
                            )
                        }
                        else -> null
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusable()
                            .pointerHoverIcon(
                                PointerIcon(
                                    Cursor.getPredefinedCursor(
                                        if (subMode == SelectionSubMode.WINDOW) Cursor.HAND_CURSOR
                                        else Cursor.CROSSHAIR_CURSOR
                                    )
                                )
                            )
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                                    onCancel()
                                    true
                                } else false
                            }
                            .pointerInput(screenIndex, subMode, screenBounds, density) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            event.changes.forEach { it.consume() }
                                            currentOnCancel()
                                            continue
                                        }
                                        if (event.type == PointerEventType.Enter || event.type == PointerEventType.Move) {
                                            if (dragScreenIndex == null) {
                                                activeScreenIndex = screenIndex
                                            }
                                            hoverScreenIndex = screenIndex
                                            hoverPos = event.changes.firstOrNull()?.position
                                        }
                                    }
                                }
                            }
                            .pointerInput(screenIndex, subMode, windows, videoFormat, audioSource, screenBounds, density) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        if (subMode == SelectionSubMode.AREA) {
                                            activeScreenIndex = screenIndex
                                            dragScreenIndex = screenIndex
                                            dragStart = start
                                            dragEnd = start
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        if (subMode == SelectionSubMode.AREA && dragScreenIndex == screenIndex) {
                                            dragEnd = change.position
                                        }
                                    },
                                    onDragEnd = {
                                        if (subMode == SelectionSubMode.AREA && dragScreenIndex == screenIndex) {
                                            val s = dragStart
                                            val e = dragEnd
                                            if (s != null && e != null) {
                                                val (ox, oy) = currentOrigin()
                                                val rect = computeGlobalSelectionRect(ox, oy, s, e, density)
                                                val rx = rect[0]
                                                val ry = rect[1]
                                                val rw = rect[2]
                                                val rh = rect[3]
                                                if (rw >= 12 && rh >= 12) {
                                                    onSelected(
                                                        RegionSelectionResult(
                                                            x = rx,
                                                            y = ry,
                                                            width = rw,
                                                            height = rh,
                                                            windowId = 0L,
                                                            videoFormat = videoFormat,
                                                            audioSource = audioSource,
                                                            displayBounds = screenBounds,
                                                        )
                                                    )
                                                    return@detectDragGestures
                                                }
                                            }
                                            dragScreenIndex = null
                                            dragStart = null
                                            dragEnd = null
                                        }
                                    },
                                    onDragCancel = {
                                        if (dragScreenIndex == screenIndex) {
                                            dragScreenIndex = null
                                            dragStart = null
                                            dragEnd = null
                                        }
                                    },
                                )
                            }
                            .pointerInput(screenIndex, subMode, videoFormat, audioSource, screenBounds) {
                                detectTapGestures {
                                    activeScreenIndex = screenIndex
                                    when (subMode) {
                                        SelectionSubMode.WINDOW -> {
                                            val w = latestHoveredWindow ?: return@detectTapGestures
                                            onSelected(
                                                RegionSelectionResult(
                                                    x = w.x.toDouble(),
                                                    y = w.y.toDouble(),
                                                    width = w.w.toDouble(),
                                                    height = w.h.toDouble(),
                                                    windowId = w.id,
                                                    videoFormat = videoFormat,
                                                    audioSource = audioSource,
                                                    displayBounds = screenBounds,
                                                )
                                            )
                                        }
                                        SelectionSubMode.FULLSCREEN -> {
                                            onSelected(
                                                RegionSelectionResult(
                                                    x = screenBounds.x.toDouble(),
                                                    y = screenBounds.y.toDouble(),
                                                    width = screenBounds.width.toDouble(),
                                                    height = screenBounds.height.toDouble(),
                                                    windowId = 0L,
                                                    videoFormat = videoFormat,
                                                    audioSource = audioSource,
                                                    displayBounds = screenBounds,
                                                )
                                            )
                                        }
                                        SelectionSubMode.AREA -> Unit
                                    }
                                }
                            },
                    ) {
                        RegionSelectorCanvas(
                            frozenSnapshot = frozenSnapshot,
                            screenBounds = screenBounds,
                            windowOriginX = windowOrigin.first,
                            windowOriginY = windowOrigin.second,
                            density = density,
                            activeRectPx = activeRectPx,
                            showCrosshair = showCrosshair,
                            hoverPosPx = if (hoverScreenIndex == screenIndex) hoverPos else null,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Live size pill
                        if (activeRectPx != null && activeRectPx.width > 12f && activeRectPx.height > 12f) {
                            val wDp = (activeRectPx.width / density).roundToInt()
                            val hDp = (activeRectPx.height / density).roundToInt()
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xD916181C))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "${wDp} × ${hDp} px",
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Color.White),
                                )
                            }
                        }

                        // Top floating toolbar (follows pointer to whichever monitor is active; clears menu bar & notch)
                        if (screenIndex == activeScreenIndex) {
                            val barShape = RoundedCornerShape(12.dp)
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 48.dp)
                                    .shadow(10.dp, barShape)
                                    .clip(barShape)
                                    .background(Notee.colors.cardBg.copy(alpha = 0.96f))
                                    .border(1.dp, Notee.colors.borderSoft, barShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    )
                                    .pointerInput(Unit) {
                                        detectDragGestures { _, _ -> }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val hint = when (purpose) {
                                    CaptureOverlayPurpose.SCREENSHOT -> "Screenshot"
                                    CaptureOverlayPurpose.OCR -> "OCR texte"
                                    CaptureOverlayPurpose.SCROLL_MANUAL -> "Scroll manuel : tracez la zone à capturer"
                                    CaptureOverlayPurpose.VIDEO -> "Vidéo"
                                    CaptureOverlayPurpose.WEBCLIP_EASEL -> "Webclip : tracez la carte"
                                }
                                Text(
                                    text = hint,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                                )
                                if (allowWindowAndFull) {
                                    SmallActionChip("Zone", subMode == SelectionSubMode.AREA) { subMode = SelectionSubMode.AREA }
                                    SmallActionChip("Fenêtre (Espace)", subMode == SelectionSubMode.WINDOW) { subMode = SelectionSubMode.WINDOW }
                                    SmallActionChip("Plein écran", subMode == SelectionSubMode.FULLSCREEN) {
                                        subMode = SelectionSubMode.FULLSCREEN
                                        onSelected(
                                            RegionSelectionResult(
                                                x = screenBounds.x.toDouble(),
                                                y = screenBounds.y.toDouble(),
                                                width = screenBounds.width.toDouble(),
                                                height = screenBounds.height.toDouble(),
                                                windowId = 0L,
                                                videoFormat = videoFormat,
                                                audioSource = audioSource,
                                                displayBounds = screenBounds,
                                            )
                                        )
                                    }
                                }
                                if (purpose == CaptureOverlayPurpose.VIDEO) {
                                    SmallActionChip("MP4", videoFormat == CaptureVideoFormat.MP4) { videoFormat = CaptureVideoFormat.MP4 }
                                    SmallActionChip("GIF", videoFormat == CaptureVideoFormat.GIF) { videoFormat = CaptureVideoFormat.GIF }
                                    if (videoFormat == CaptureVideoFormat.MP4) {
                                        SmallActionChip("Muet", audioSource == CaptureAudioSource.NONE) { audioSource = CaptureAudioSource.NONE }
                                        SmallActionChip("Micro", audioSource == CaptureAudioSource.MICROPHONE) { audioSource = CaptureAudioSource.MICROPHONE }
                                        SmallActionChip("Système", audioSource == CaptureAudioSource.SYSTEM) { audioSource = CaptureAudioSource.SYSTEM }
                                        SmallActionChip("Les 2", audioSource == CaptureAudioSource.BOTH) { audioSource = CaptureAudioSource.BOTH }
                                    }
                                }
                                SmallActionChip("Annuler (Échap)", isActive = false, onClick = onCancel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RegionSelectorCanvas(
    frozenSnapshot: FrozenScreenSnapshot?,
    screenBounds: java.awt.Rectangle,
    windowOriginX: Double,
    windowOriginY: Double,
    density: Float,
    activeRectPx: Rect?,
    showCrosshair: Boolean = false,
    hoverPosPx: Offset? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        if (frozenSnapshot != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val safeDensity = if (density > 0f) density else 1f
                val dstW = size.width.roundToInt().coerceAtLeast(1)
                val dstH = size.height.roundToInt().coerceAtLeast(1)
                val (srcOffset, srcSize) = computeFrozenBackdropSourceRect(
                    screenBounds = screenBounds,
                    imageWidthPx = frozenSnapshot.pixelWidth,
                    imageHeightPx = frozenSnapshot.pixelHeight,
                    windowOriginX = windowOriginX,
                    windowOriginY = windowOriginY,
                    windowLogicalWidth = (size.width / safeDensity).toDouble(),
                    windowLogicalHeight = (size.height / safeDensity).toDouble(),
                )
                val quality = if (srcSize.width == dstW && srcSize.height == dstH) {
                    FilterQuality.None
                } else {
                    FilterQuality.Low
                }
                drawImage(
                    image = frozenSnapshot.imageBitmap,
                    srcOffset = srcOffset,
                    srcSize = srcSize,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = quality,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            drawRect(Color.Black.copy(alpha = 0.36f))
            if (activeRectPx != null && activeRectPx.width > 2f && activeRectPx.height > 2f) {
                drawRect(
                    color = Color.Transparent,
                    topLeft = activeRectPx.topLeft,
                    size = Size(activeRectPx.width, activeRectPx.height),
                    blendMode = BlendMode.Clear,
                )
                drawRect(
                    color = Color(0xFF4BA3FF),
                    topLeft = activeRectPx.topLeft,
                    size = Size(activeRectPx.width, activeRectPx.height),
                    style = Stroke(width = 2.5f),
                )
            } else if (showCrosshair && hoverPosPx != null) {
                val guideColor = Color.White.copy(alpha = 0.55f)
                val cx = hoverPosPx.x
                val cy = hoverPosPx.y
                drawLine(
                    color = guideColor,
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = 1f,
                )
                drawLine(
                    color = guideColor,
                    start = Offset(cx, 0f),
                    end = Offset(cx, size.height),
                    strokeWidth = 1f,
                )
            }
        }
    }
}
