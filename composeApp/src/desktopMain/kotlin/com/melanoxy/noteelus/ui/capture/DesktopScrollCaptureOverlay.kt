package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.capture.DesktopCapturePlatform
import com.melanoxy.noteelus.data.capture.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.data.capture.ScrollFrame
import com.melanoxy.noteelus.data.capture.ScrollStitcher
import com.melanoxy.noteelus.data.capture.StitchStepResult
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Color as AwtColor
import java.awt.Dialog
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JDialog
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private enum class ScrollCaptureStatus {
    TRACKING,
    REWOUND,
    LOST_TRACKING,
    LIMIT_REACHED,
    FINISHING,
}

/**
 * Strictly manual scroll capture overlay:
 * Draws 4 thin non-focusable AWT border windows OUTSIDE [region] so scroll wheel & trackpad events
 * go directly to the underlying window without obstruction, plus a compact floating Stop/Cancel bar.
 */
@Composable
internal fun DesktopScrollCaptureOverlay(
    region: RegionSelectionResult?,
    platform: DesktopCapturePlatform,
    appearance: UserPreferencesEntity,
    onFinished: (ByteArray) -> Unit,
    onCancel: () -> Unit,
) {
    if (region == null) return

    val stitcher = remember(region) { ScrollStitcher() }
    val isStopping = remember(region) { AtomicBoolean(false) }
    val scope = rememberCoroutineScope()
    var totalHeight by remember(region) { mutableIntStateOf(region.height.roundToInt()) }
    var status by remember(region) { mutableStateOf(ScrollCaptureStatus.TRACKING) }
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnFinished by rememberUpdatedState(onFinished)

    // Global Escape cancels even though the floating bar is non-focusable
    DisposableEffect(region) {
        val stopEsc = DesktopGlobalHotkeyRegistry.registerEscapeKeyListener {
            if (isStopping.compareAndSet(false, true)) {
                currentOnCancel()
            }
        }
        onDispose { stopEsc() }
    }

    // 4 thin border windows placed strictly OUTSIDE the capture region (with shadow disabled and
    // macOS NSWindowSharingNone) so neither the blue frame nor its shadow can ever leak into frames
    // and scroll wheel / trackpad events pass directly through to the underlying window.
    DisposableEffect(region) {
        val gap = 4
        val thickness = 3
        val leftX = floor(region.x).toInt()
        val topY = floor(region.y).toInt()
        val rightX = ceil(region.x + region.width).toInt().coerceAtLeast(leftX + 16)
        val bottomY = ceil(region.y + region.height).toInt().coerceAtLeast(topY + 16)
        val spanW = rightX - leftX
        val spanH = bottomY - topY
        val borderColor = AwtColor(0x3B, 0x99, 0xFC)

        fun makeEdge(bx: Int, by: Int, bw: Int, bh: Int): JDialog = JDialog(null as Dialog?, "Noteelus Scroll Border", false).apply {
            isUndecorated = true
            isAlwaysOnTop = true
            focusableWindowState = false
            isFocusable = false
            rootPane.putClientProperty("Window.shadow", java.lang.Boolean.FALSE)
            background = borderColor
            contentPane.background = borderColor
            setBounds(bx, by, bw, bh)
            isVisible = true
        }

        val edges = runCatching {
            listOf(
                makeEdge(leftX - gap - thickness, topY - gap - thickness, spanW + (gap + thickness) * 2, thickness), // top
                makeEdge(leftX - gap - thickness, bottomY + gap, spanW + (gap + thickness) * 2, thickness), // bottom
                makeEdge(leftX - gap - thickness, topY - gap, thickness, spanH + gap * 2), // left
                makeEdge(rightX + gap, topY - gap, thickness, spanH + gap * 2), // right
            )
        }.getOrDefault(emptyList())

        platform.configureOverlayWindow("Noteelus Scroll Border", isScreenOverlay = false)

        onDispose {
            edges.forEach { runCatching { it.dispose() } }
        }
    }

    LaunchedEffect(region) {
        delay(40L)
        platform.configureOverlayWindow("Noteelus Scroll Border", isScreenOverlay = false)
    }

    // Periodic manual-scroll frame sampler (no simulated scroll input!)
    LaunchedEffect(region) {
        val captureX = floor(region.x)
        val captureY = floor(region.y)
        val captureW = floor(region.width).coerceAtLeast(16.0)
        val captureH = floor(region.height).coerceAtLeast(16.0)
        withContext(Dispatchers.IO) {
            delay(140)
            var consecutiveNoMatches = 0
            while (isActive && !isStopping.get()) {
                val frame = platform.captureRectBgra(captureX, captureY, captureW, captureH)
                if (frame != null && !isStopping.get()) {
                    val sf = ScrollFrame.fromBgraBytes(frame.width, frame.height, frame.bgra)
                    when (val res = stitcher.addFrame(sf)) {
                        is StitchStepResult.Initialized -> {
                            consecutiveNoMatches = 0
                            totalHeight = res.totalHeight
                            status = ScrollCaptureStatus.TRACKING
                        }
                        is StitchStepResult.Appended -> {
                            consecutiveNoMatches = 0
                            totalHeight = res.totalHeight
                            status = ScrollCaptureStatus.TRACKING
                        }
                        is StitchStepResult.Rewound -> {
                            consecutiveNoMatches = 0
                            totalHeight = res.totalHeight
                            status = ScrollCaptureStatus.REWOUND
                        }
                        is StitchStepResult.Unchanged -> {
                            consecutiveNoMatches = 0
                            totalHeight = res.totalHeight
                        }
                        is StitchStepResult.NoMatch -> {
                            consecutiveNoMatches += 1
                            if (consecutiveNoMatches >= 6) {
                                status = ScrollCaptureStatus.LOST_TRACKING
                            }
                        }
                        is StitchStepResult.LimitReached -> {
                            totalHeight = res.totalHeight
                            status = ScrollCaptureStatus.LIMIT_REACHED
                            break
                        }
                    }
                }
                delay(25)
            }
        }
    }

    fun finishAndEmit() {
        if (!isStopping.compareAndSet(false, true)) return
        status = ScrollCaptureStatus.FINISHING
        scope.launch {
            val png = withContext(Dispatchers.IO) { stitcher.renderPngBytes() }
            if (png != null && png.isNotEmpty()) currentOnFinished(png)
            else currentOnCancel()
        }
    }

    fun cancelCapture() {
        if (isStopping.compareAndSet(false, true)) {
            currentOnCancel()
        }
    }

    val barWidth = 410
    val barHeight = 56
    val barX = (region.x + region.width / 2.0 - barWidth / 2.0)
        .roundToInt()
        .coerceIn(
            region.displayBounds.x + 8,
            (region.displayBounds.x + region.displayBounds.width - barWidth - 8).coerceAtLeast(region.displayBounds.x + 8),
        )
    val belowY = (region.y + region.height + 12).roundToInt()
    val aboveY = (region.y - barHeight - 12).roundToInt()
    val barY = if (belowY + barHeight < region.displayBounds.y + region.displayBounds.height - 8) belowY
    else aboveY.coerceAtLeast(region.displayBounds.y + 28)

    val barState = rememberWindowState(
        position = WindowPosition(barX.dp, barY.dp),
        size = DpSize(barWidth.dp, barHeight.dp),
    )

    Window(
        onCloseRequest = ::cancelCapture,
        visible = true,
        title = "Noteelus Scroll Capture",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = barState,
    ) {
        LaunchedEffect(window) {
            platform.configureOverlayWindow("Noteelus Scroll Capture", isScreenOverlay = false)
            delay(50L)
            platform.configureOverlayWindow("Noteelus Scroll Capture", isScreenOverlay = false)
        }
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(12.dp)
            val dotColor = when (status) {
                ScrollCaptureStatus.TRACKING, ScrollCaptureStatus.FINISHING -> Color(0xFF3B99FC)
                ScrollCaptureStatus.REWOUND -> Color(0xFF22C55E)
                ScrollCaptureStatus.LOST_TRACKING, ScrollCaptureStatus.LIMIT_REACHED -> Color(0xFFF59E0B)
            }
            val labelText = when (status) {
                ScrollCaptureStatus.TRACKING -> "Scrollez · ${totalHeight} px"
                ScrollCaptureStatus.REWOUND -> "Déjà capturé · ${totalHeight} px"
                ScrollCaptureStatus.LOST_TRACKING -> "Trop rapide · remontez un peu"
                ScrollCaptureStatus.LIMIT_REACHED -> "Limite atteinte · ${totalHeight} px"
                ScrollCaptureStatus.FINISHING -> "Finalisation…"
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .shadow(10.dp, shape)
                    .clip(shape)
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.borderSoft, shape)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.Escape -> { cancelCapture(); true }
                            Key.Enter -> { finishAndEmit(); true }
                            else -> false
                        }
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                    Text(
                        text = labelText,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallActionChip(label = "Annuler", isActive = false, onClick = ::cancelCapture)
                    SmallActionChip(label = "Arrêter", isActive = true, onClick = ::finishAndEmit)
                }
            }
        }
    }
}
