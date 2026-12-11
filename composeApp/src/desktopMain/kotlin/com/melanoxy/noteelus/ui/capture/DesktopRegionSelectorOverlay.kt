package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.CaptureAudioSource
import com.melanoxy.noteelus.data.capture.CaptureVideoFormat
import com.melanoxy.noteelus.data.capture.CaptureWindowInfo
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.awt.Cursor
import java.awt.Desktop
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent as AwtKeyEvent
import javax.swing.SwingUtilities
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

@Composable
internal fun DesktopRegionSelectorOverlay(
    visible: Boolean,
    purpose: CaptureOverlayPurpose,
    windows: List<CaptureWindowInfo>,
    initialVideoFormat: CaptureVideoFormat,
    initialAudioSource: CaptureAudioSource,
    appearance: UserPreferencesEntity,
    onSelected: (RegionSelectionResult) -> Unit,
    onCancel: () -> Unit,
) {
    if (!visible) return

    val screenBounds = remember(visible) {
        runCatching {
            val devices = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
            val pointer = java.awt.MouseInfo.getPointerInfo()?.location
            val picked = devices.firstOrNull { pointer != null && it.defaultConfiguration.bounds.contains(pointer) }
                ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
            picked.defaultConfiguration.bounds
        }.getOrElse { java.awt.Rectangle(0, 0, 1440, 900) }
    }

    val windowState = rememberWindowState(
        position = WindowPosition(screenBounds.x.dp, screenBounds.y.dp),
        size = DpSize(screenBounds.width.dp, screenBounds.height.dp),
    )

    var subMode by remember(visible, purpose) {
        mutableStateOf(
            if (purpose == CaptureOverlayPurpose.SCROLL_MANUAL) SelectionSubMode.AREA
            else SelectionSubMode.AREA
        )
    }
    var dragStart by remember(visible) { mutableStateOf<Offset?>(null) }
    var dragEnd by remember(visible) { mutableStateOf<Offset?>(null) }
    var hoverPos by remember(visible) { mutableStateOf<Offset?>(null) }
    var videoFormat by remember(visible, initialVideoFormat) { mutableStateOf(initialVideoFormat) }
    var audioSource by remember(visible, initialAudioSource) { mutableStateOf(initialAudioSource) }

    val allowWindowAndFull = purpose == CaptureOverlayPurpose.SCREENSHOT || purpose == CaptureOverlayPurpose.VIDEO

    Window(
        onCloseRequest = onCancel,
        visible = true,
        title = "Noteelus Sélection",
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
        val currentOnCancel by rememberUpdatedState(onCancel)
        val focusRequester = remember { FocusRequester() }

        DisposableEffect(window) {
            val dispatcher = KeyEventDispatcher { event ->
                if (event.id == AwtKeyEvent.KEY_PRESSED && event.keyCode == AwtKeyEvent.VK_ESCAPE) {
                    currentOnCancel()
                    true
                } else {
                    false
                }
            }
            val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
            manager.addKeyEventDispatcher(dispatcher)
            onDispose { manager.removeKeyEventDispatcher(dispatcher) }
        }

        LaunchedEffect(window) {
            fun claimFocus() {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
                    runCatching { Desktop.getDesktop().requestForeground(false) }
                }
                runCatching {
                    window.toFront()
                    window.requestFocus()
                    window.requestFocusInWindow()
                }
                runCatching { focusRequester.requestFocus() }
            }
            claimFocus()
            delay(60L)
            SwingUtilities.invokeLater { claimFocus() }
        }

        val density = LocalDensity.current.density
        val hoveredWindow = remember(hoverPos, windows, subMode, screenBounds) {
            if (subMode != SelectionSubMode.WINDOW) null
            else {
                val p = hoverPos ?: return@remember null
                val globalX = screenBounds.x + (p.x / density)
                val globalY = screenBounds.y + (p.y / density)
                windows.firstOrNull { w ->
                    globalX >= w.x && globalX <= w.x + w.w && globalY >= w.y && globalY <= w.y + w.h
                }
            }
        }

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val activeRectPx: Rect? = when {
                subMode == SelectionSubMode.AREA && dragStart != null && dragEnd != null -> {
                    val s = dragStart!!
                    val e = dragEnd!!
                    Rect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                }
                subMode == SelectionSubMode.WINDOW && hoveredWindow != null -> {
                    Rect(
                        ((hoveredWindow.x - screenBounds.x) * density).toFloat(),
                        ((hoveredWindow.y - screenBounds.y) * density).toFloat(),
                        ((hoveredWindow.x - screenBounds.x + hoveredWindow.w) * density).toFloat(),
                        ((hoveredWindow.y - screenBounds.y + hoveredWindow.h) * density).toFloat(),
                    )
                }
                else -> null
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .focusable()
                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR)))
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                            onCancel()
                            true
                        } else false
                    }
                    .pointerInput(subMode, screenBounds, density) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Move) {
                                    hoverPos = event.changes.firstOrNull()?.position
                                }
                            }
                        }
                    }
                    .pointerInput(subMode, windows, videoFormat, audioSource, screenBounds, density) {
                        detectDragGestures(
                            onDragStart = { start ->
                                if (subMode == SelectionSubMode.AREA) {
                                    dragStart = start
                                    dragEnd = start
                                }
                            },
                            onDrag = { change, _ ->
                                if (subMode == SelectionSubMode.AREA) {
                                    dragEnd = change.position
                                }
                            },
                            onDragEnd = {
                                if (subMode == SelectionSubMode.AREA) {
                                    val s = dragStart
                                    val e = dragEnd
                                    if (s != null && e != null) {
                                        val rx = screenBounds.x + (min(s.x, e.x) / density).toDouble()
                                        val ry = screenBounds.y + (min(s.y, e.y) / density).toDouble()
                                        val rw = (abs(e.x - s.x) / density).toDouble()
                                        val rh = (abs(e.y - s.y) / density).toDouble()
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
                                    dragStart = null
                                    dragEnd = null
                                }
                            },
                            onDragCancel = {
                                dragStart = null
                                dragEnd = null
                            },
                        )
                    }
                    .pointerInput(subMode, hoveredWindow, videoFormat, audioSource, screenBounds) {
                        detectTapGestures {
                            when (subMode) {
                                SelectionSubMode.WINDOW -> {
                                    val w = hoveredWindow ?: return@detectTapGestures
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
                    }
                }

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

                // Top floating toolbar
                val barShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 24.dp)
                        .shadow(10.dp, barShape)
                        .clip(barShape)
                        .background(Notee.colors.cardBg.copy(alpha = 0.96f))
                        .border(1.dp, Notee.colors.borderSoft, barShape)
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
                        SmallActionChip("Fenêtre", subMode == SelectionSubMode.WINDOW) { subMode = SelectionSubMode.WINDOW }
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
