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
import androidx.compose.runtime.remember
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
import com.melanoxy.noteelus.data.capture.ScrollFrame
import com.melanoxy.noteelus.data.capture.ScrollStitcher
import com.melanoxy.noteelus.data.capture.StitchStepResult
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.awt.Color as AwtColor
import javax.swing.JWindow
import kotlin.math.roundToInt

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
    var totalHeight by remember(region) { mutableIntStateOf(region.height.roundToInt()) }
    var frameCount by remember(region) { mutableIntStateOf(0) }

    // 4 thin border windows around the capture region so the inside is completely untouched & clickable/scrollable
    DisposableEffect(region) {
        val thickness = 3
        val x = region.x.roundToInt()
        val y = region.y.roundToInt()
        val w = region.width.roundToInt().coerceAtLeast(16)
        val h = region.height.roundToInt().coerceAtLeast(16)
        val borderColor = AwtColor(0x3B, 0x99, 0xFC)

        fun makeEdge(bx: Int, by: Int, bw: Int, bh: Int): JWindow = JWindow().apply {
            isAlwaysOnTop = true
            focusableWindowState = false
            background = borderColor
            contentPane.background = borderColor
            setBounds(bx, by, bw, bh)
            isVisible = true
        }

        val edges = runCatching {
            listOf(
                makeEdge(x - thickness, y - thickness, w + thickness * 2, thickness), // top
                makeEdge(x - thickness, y + h, w + thickness * 2, thickness), // bottom
                makeEdge(x - thickness, y, thickness, h), // left
                makeEdge(x + w, y, thickness, h), // right
            )
        }.getOrDefault(emptyList())

        onDispose {
            edges.forEach { runCatching { it.dispose() } }
        }
    }

    // Periodic manual-scroll frame sampler (no simulated scroll input!)
    LaunchedEffect(region) {
        withContext(Dispatchers.IO) {
            delay(120)
            while (isActive) {
                val frame = platform.captureRectBgra(region.x, region.y, region.width, region.height)
                if (frame != null) {
                    val sf = ScrollFrame.fromBgraBytes(frame.width, frame.height, frame.bgra)
                    when (val res = stitcher.addFrame(sf)) {
                        is StitchStepResult.Initialized -> {
                            totalHeight = res.totalHeight
                            frameCount = 1
                        }
                        is StitchStepResult.Appended -> {
                            totalHeight = res.totalHeight
                            frameCount += 1
                        }
                        is StitchStepResult.LimitReached -> {
                            totalHeight = res.totalHeight
                            break
                        }
                        else -> Unit
                    }
                }
                delay(110)
            }
        }
    }

    fun finishAndEmit() {
        val png = stitcher.renderPngBytes()
        if (png != null && png.isNotEmpty()) onFinished(png)
        else onCancel()
    }

    val barWidth = 370
    val barHeight = 56
    val barX = (region.x + region.width / 2.0 - barWidth / 2.0)
        .roundToInt()
        .coerceIn(region.displayBounds.x + 8, (region.displayBounds.x + region.displayBounds.width - barWidth - 8).coerceAtLeast(region.displayBounds.x + 8))
    val belowY = (region.y + region.height + 12).roundToInt()
    val aboveY = (region.y - barHeight - 12).roundToInt()
    val barY = if (belowY + barHeight < region.displayBounds.y + region.displayBounds.height - 8) belowY
    else aboveY.coerceAtLeast(region.displayBounds.y + 28)

    val barState = rememberWindowState(
        position = WindowPosition(barX.dp, barY.dp),
        size = DpSize(barWidth.dp, barHeight.dp),
    )

    Window(
        onCloseRequest = onCancel,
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
                            Key.Escape -> { onCancel(); true }
                            Key.Enter -> { finishAndEmit(); true }
                            else -> false
                        }
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF3B99FC)))
                    Text(
                        text = "Scrollez · ${totalHeight}px ($frameCount)",
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallActionChip(label = "Annuler", isActive = false, onClick = onCancel)
                    SmallActionChip(label = "Arrêter", isActive = true, onClick = ::finishAndEmit)
                }
            }
        }
    }
}
