package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_exit_quit_now
import noteelus.composeapp.generated.resources.drive_exit_sync_message
import noteelus.composeapp.generated.resources.drive_exit_sync_title
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.sin

// A soft, wide vertical stream gliding along the left or right border with 2D vertical + lateral fading
private class EdgeWaveStream(
    val centerInsetDp: Float,
    val halfWidthDp: Float,
    val halfLengthFraction: Float,
    val speed: Int, // signed whole cycles per loop (+ upward, - downward) for seamless wraparound
    val phaseOffset: Float,
    val lightAlpha: Float,
    val darkAlpha: Float,
)

private val LEFT_STREAMS = listOf(
    EdgeWaveStream(centerInsetDp = 2f, halfWidthDp = 38f, halfLengthFraction = 0.34f, speed = 1, phaseOffset = 0.32f, lightAlpha = 0.24f, darkAlpha = 0.30f),
    EdgeWaveStream(centerInsetDp = 4f, halfWidthDp = 24f, halfLengthFraction = 0.25f, speed = -1, phaseOffset = 0.72f, lightAlpha = 0.26f, darkAlpha = 0.32f),
    EdgeWaveStream(centerInsetDp = 22f, halfWidthDp = 16f, halfLengthFraction = 0.22f, speed = 1, phaseOffset = 0.64f, lightAlpha = 0.20f, darkAlpha = 0.25f),
    EdgeWaveStream(centerInsetDp = 38f, halfWidthDp = 12f, halfLengthFraction = 0.18f, speed = 2, phaseOffset = 0.42f, lightAlpha = 0.15f, darkAlpha = 0.19f),
)

private val RIGHT_STREAMS = listOf(
    EdgeWaveStream(centerInsetDp = 2f, halfWidthDp = 38f, halfLengthFraction = 0.34f, speed = -1, phaseOffset = 0.62f, lightAlpha = 0.24f, darkAlpha = 0.30f),
    EdgeWaveStream(centerInsetDp = 4f, halfWidthDp = 24f, halfLengthFraction = 0.25f, speed = 1, phaseOffset = 0.28f, lightAlpha = 0.26f, darkAlpha = 0.32f),
    EdgeWaveStream(centerInsetDp = 22f, halfWidthDp = 16f, halfLengthFraction = 0.22f, speed = 1, phaseOffset = 0.76f, lightAlpha = 0.20f, darkAlpha = 0.25f),
    EdgeWaveStream(centerInsetDp = 38f, halfWidthDp = 12f, halfLengthFraction = 0.18f, speed = 2, phaseOffset = 0.52f, lightAlpha = 0.15f, darkAlpha = 0.19f),
)

// Full-window atmospheric veil shown when closing waits on Google Drive: whitens in the light
// theme, darkens in a dark theme, with soft vertical accent streams gliding along both borders
@Composable
fun DriveExitSyncDialog(
    onQuitNow: () -> Unit,
) {
    NoteeFullWindow(onClose = onQuitNow) {
        DriveExitSyncOverlay(onQuitNow = onQuitNow)
    }
}

@Composable
internal fun DriveExitSyncOverlay(
    onQuitNow: () -> Unit,
) {
    val colors = Notee.colors
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val enterAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    )

    val infinite = rememberInfiniteTransition()
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 3_400, easing = LinearEasing)),
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    )

    // Uniform flat veil so no 8-bit gradient banding appears on dark backgrounds
    val veilBase = if (colors.isDark) colors.inverseBar else colors.cardBg
    val veilAlpha = (if (colors.isDark) 0.88f else 0.90f) * enterAlpha
    val accent = colors.accent

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Absorbs stray clicks on the veiled window while keeping Escape and the button active
            .pointerInput(Unit) {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(color = veilBase.copy(alpha = veilAlpha))

            // Subtle breathing edge wash grounding the vertical streams along both window borders
            val washWidth = 68.dp.toPx()
            val washAlpha = (if (colors.isDark) 0.09f else 0.07f) * pulse * enterAlpha
            if (washWidth > 0f && size.width > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(accent.copy(alpha = washAlpha), Color.Transparent),
                        startX = 0f,
                        endX = washWidth,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(washWidth, size.height),
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, accent.copy(alpha = washAlpha)),
                        startX = size.width - washWidth,
                        endX = size.width,
                    ),
                    topLeft = Offset(size.width - washWidth, 0f),
                    size = Size(washWidth, size.height),
                )
            }

            LEFT_STREAMS.forEach { stream ->
                drawEdgeWaveStream(stream, onRight = false, isDark = colors.isDark, phase = phase, accent = accent, masterAlpha = enterAlpha)
            }
            RIGHT_STREAMS.forEach { stream ->
                drawEdgeWaveStream(stream, onRight = true, isDark = colors.isDark, phase = phase, accent = accent, masterAlpha = enterAlpha)
            }
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 48.dp)
                .widthIn(max = 400.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(Res.string.drive_exit_sync_title),
                style = NoteeStyle().copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text.copy(alpha = enterAlpha),
                    lineHeight = 24.sp,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(Res.string.drive_exit_sync_message),
                style = NoteeStyle().copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textMuted.copy(alpha = enterAlpha),
                    lineHeight = 20.sp,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onQuitNow,
                modifier = Modifier
                    .height(36.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .graphicsLayer { alpha = enterAlpha },
                shape = RoundedCornerShape(CornerShapeInSize),
                contentPadding = PaddingValues(horizontal = 20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(Res.string.drive_exit_quit_now),
                    style = NoteeStyle().copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
    }
}

private fun DrawScope.drawEdgeWaveStream(
    stream: EdgeWaveStream,
    onRight: Boolean,
    isDark: Boolean,
    phase: Float,
    accent: Color,
    masterAlpha: Float,
) {
    if (size.height <= 0f || size.width <= 0f) return
    val rx = stream.halfWidthDp.dp.toPx()
    val ry = (size.height * stream.halfLengthFraction).coerceAtLeast(rx)
    if (rx <= 0f || ry <= 0f) return

    val raw = (phase * stream.speed + stream.phaseOffset) % 1f
    val progress = if (raw < 0f) raw + 1f else raw
    val travel = size.height + 2f * ry
    val cy = (size.height + ry) - progress * travel
    if (cy + ry <= 0f || cy - ry >= size.height) return

    val normalizedY = (cy / size.height).coerceIn(0f, 1f)
    val envelope = sin(normalizedY * PI).toFloat().coerceIn(0f, 1f)
    val baseAlpha = if (isDark) stream.darkAlpha else stream.lightAlpha
    val peak = (baseAlpha * (0.40f + 0.60f * envelope) * masterAlpha).coerceIn(0f, 1f)
    if (peak <= 0.004f) return

    val inset = stream.centerInsetDp.dp.toPx()
    val cx = if (onRight) size.width - inset else inset
    val center = Offset(cx, cy)

    withTransform({
        scale(scaleX = 1f, scaleY = ry / rx, pivot = center)
    }) {
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to accent.copy(alpha = peak),
                0.32f to accent.copy(alpha = peak * 0.74f),
                0.62f to accent.copy(alpha = peak * 0.34f),
                0.86f to accent.copy(alpha = peak * 0.08f),
                1.00f to Color.Transparent,
                center = center,
                radius = rx,
            ),
            radius = rx,
            center = center,
        )
    }
}
