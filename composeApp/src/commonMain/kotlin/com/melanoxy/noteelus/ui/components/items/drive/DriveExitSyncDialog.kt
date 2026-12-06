package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.drive.DriveSyncProgress
import com.melanoxy.noteelus.data.drive.DriveSyncStage
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_exit_cancel
import noteelus.composeapp.generated.resources.drive_exit_quit_now
import noteelus.composeapp.generated.resources.drive_exit_sync_message
import noteelus.composeapp.generated.resources.drive_exit_sync_remaining
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_files
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_lan
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_notes
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_shared
import noteelus.composeapp.generated.resources.drive_exit_sync_title
import noteelus.composeapp.generated.resources.lan_exit_sync_title
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val HashMarkSize = 50.dp

// The four strokes of branding/hashnotee.svg on its 24x24 grid, ordered in a continuous clockwise loop:
// top bar (left -> right), right slant (top -> bottom), bottom bar (right -> left), left slant (bottom -> top)
private val HASH_BARS = arrayOf(
    floatArrayOf(5f, 9f, 19f, 9f),
    floatArrayOf(17f, 4f, 13f, 20f),
    floatArrayOf(19f, 15f, 5f, 15f),
    floatArrayOf(7f, 20f, 11f, 4f),
)

// Minimalist full-window veil shown when closing waits on Google Drive: whitens in the light theme,
// darkens in a dark theme, with the explanation and action centered and Noteelus's '#' mark
// animating discretely in the bottom-right corner
@Composable
fun DriveExitSyncDialog(
    onQuitNow: () -> Unit,
    onCancelClose: (() -> Unit)? = null,
    progress: DriveSyncProgress? = null,
    remainingSeconds: Int? = null,
) {
    NoteeFullWindow(onClose = onCancelClose ?: onQuitNow) {
        DriveExitSyncOverlay(
            onQuitNow = onQuitNow,
            onCancelClose = onCancelClose,
            progress = progress,
            remainingSeconds = remainingSeconds,
        )
    }
}

@Composable
internal fun DriveExitSyncOverlay(
    onQuitNow: () -> Unit,
    onCancelClose: (() -> Unit)? = null,
    progress: DriveSyncProgress? = null,
    remainingSeconds: Int? = null,
) {
    val colors = Notee.colors
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val enterAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
    )

    // Quasi-opaque veil (96.5%): whitens in light theme, darkens in dark theme
    val veilBase = if (colors.isDark) colors.inverseBar else Color.White
    val veilAlpha = 0.965f * enterAlpha

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(veilBase.copy(alpha = veilAlpha))
            // Absorbs stray clicks on the veiled window while keeping Escape and the button active
            .pointerInput(Unit) {},
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp)
                .widthIn(max = 400.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val titleText = if (progress?.stage == DriveSyncStage.Lan) {
                stringResource(Res.string.lan_exit_sync_title)
            } else {
                stringResource(Res.string.drive_exit_sync_title)
            }
            Text(
                text = titleText,
                style = NoteeStyle().copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text.copy(alpha = enterAlpha),
                    lineHeight = 23.sp,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(Res.string.drive_exit_sync_message),
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textMuted.copy(alpha = enterAlpha),
                    lineHeight = 19.sp,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            ExitSyncProgressBar(
                progress = progress,
                accent = colors.accent.copy(alpha = enterAlpha),
                track = colors.textMuted.copy(alpha = 0.16f * enterAlpha),
            )
            Spacer(Modifier.height(8.dp))
            val stageLabel = when {
                progress?.stage == DriveSyncStage.Files && progress.totalFiles > 0 ->
                    stringResource(Res.string.drive_exit_sync_stage_files, progress.completedFiles, progress.totalFiles)
                progress?.stage == DriveSyncStage.SharedLinks ->
                    stringResource(Res.string.drive_exit_sync_stage_shared)
                progress?.stage == DriveSyncStage.Lan ->
                    stringResource(Res.string.drive_exit_sync_stage_lan)
                else ->
                    stringResource(Res.string.drive_exit_sync_stage_notes)
            }
            val statusText = if (remainingSeconds != null && remainingSeconds > 0) {
                stringResource(Res.string.drive_exit_sync_remaining, stageLabel, remainingSeconds)
            } else {
                stageLabel
            }
            Text(
                text = statusText,
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    fontFeatureSettings = "tnum",
                    color = colors.textMuted.copy(alpha = enterAlpha),
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onCancelClose != null) {
                    OutlinedButton(
                        onClick = onCancelClose,
                        modifier = Modifier
                            .height(36.dp)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .graphicsLayer { alpha = enterAlpha },
                        shape = RoundedCornerShape(CornerShapeInSize),
                        border = BorderStroke(1.dp, colors.textMuted.copy(alpha = 0.28f)),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                    ) {
                        Text(
                            text = stringResource(Res.string.drive_exit_cancel),
                            style = NoteeStyle().copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.text,
                            ),
                        )
                    }
                }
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

        CornerHashMark(
            accent = colors.accent,
            isDark = colors.isDark,
            masterAlpha = enterAlpha,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(end = 28.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun CornerHashMark(
    accent: Color,
    isDark: Boolean,
    masterAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition()
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = HASH_BARS.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_500, easing = LinearEasing)),
    )
    val baseAlpha = (if (isDark) 0.24f else 0.20f) * masterAlpha
    val shadowScale = if (isDark) 0.52f else 0.42f

    Canvas(modifier.size(HashMarkSize)) {
        val unit = size.minDimension / 24f
        val strokePx = 2.4f * unit
        val shadowOffset = Offset(1.1f * unit, 1.2f * unit)
        val count = HASH_BARS.size.toFloat()

        // Resting '#' silhouette so the mark stays recognizable throughout the cycle
        for (bar in HASH_BARS) {
            drawLine(
                color = accent.copy(alpha = baseAlpha.coerceIn(0f, 1f)),
                start = Offset(bar[0] * unit, bar[1] * unit),
                end = Offset(bar[2] * unit, bar[3] * unit),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }

        // Sequential trace wave with Noteelus's blue offset shadow underneath the active strokes
        val window = 0.95f
        for (index in HASH_BARS.indices) {
            var delta = (phase - index.toFloat()) % count
            if (delta > count * 0.5f) delta -= count
            if (delta < -count * 0.5f) delta += count
            if (abs(delta) >= window) continue

            val u = delta / window // -1f .. +1f
            val tStart: Float
            val tEnd: Float
            if (u <= 0f) {
                tStart = 0f
                tEnd = smoothStep(1f + u)
            } else {
                tStart = smoothStep(u)
                tEnd = 1f
            }
            if (tEnd - tStart <= 0.01f) continue

            val envelope = sin(((u + 1f) * 0.5f) * PI).toFloat().coerceIn(0f, 1f)
            val segAlpha = (envelope * masterAlpha).coerceIn(0f, 1f)
            val bar = HASH_BARS[index]
            val x0 = bar[0] * unit
            val y0 = bar[1] * unit
            val dx = (bar[2] - bar[0]) * unit
            val dy = (bar[3] - bar[1]) * unit
            val start = Offset(x0 + dx * tStart, y0 + dy * tStart)
            val end = Offset(x0 + dx * tEnd, y0 + dy * tEnd)

            drawLine(
                color = ElectricBlueColor.copy(alpha = (segAlpha * shadowScale).coerceIn(0f, 1f)),
                start = start + shadowOffset,
                end = end + shadowOffset,
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }

        for (index in HASH_BARS.indices) {
            var delta = (phase - index.toFloat()) % count
            if (delta > count * 0.5f) delta -= count
            if (delta < -count * 0.5f) delta += count
            if (abs(delta) >= window) continue

            val u = delta / window
            val tStart: Float
            val tEnd: Float
            if (u <= 0f) {
                tStart = 0f
                tEnd = smoothStep(1f + u)
            } else {
                tStart = smoothStep(u)
                tEnd = 1f
            }
            if (tEnd - tStart <= 0.01f) continue

            val envelope = sin(((u + 1f) * 0.5f) * PI).toFloat().coerceIn(0f, 1f)
            val segAlpha = (envelope * masterAlpha).coerceIn(0f, 1f)
            val bar = HASH_BARS[index]
            val x0 = bar[0] * unit
            val y0 = bar[1] * unit
            val dx = (bar[2] - bar[0]) * unit
            val dy = (bar[3] - bar[1]) * unit
            val start = Offset(x0 + dx * tStart, y0 + dy * tStart)
            val end = Offset(x0 + dx * tEnd, y0 + dy * tEnd)

            drawLine(
                color = accent.copy(alpha = segAlpha),
                start = start,
                end = end,
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun smoothStep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

@Composable
private fun ExitSyncProgressBar(
    progress: DriveSyncProgress?,
    accent: Color,
    track: Color,
) {
    val isDeterminate = progress?.stage == DriveSyncStage.Files && progress.totalFiles > 0
    val targetFraction = if (isDeterminate) {
        (progress!!.completedFiles.toFloat() / progress.totalFiles.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    )
    val infinite = rememberInfiniteTransition()
    val sweep by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_200, easing = FastOutSlowInEasing)),
    )
    Canvas(modifier = Modifier.width(220.dp).height(3.dp)) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = track, cornerRadius = radius)
        if (isDeterminate) {
            val fillWidth = (size.width * fraction).coerceIn(0f, size.width)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = accent,
                    size = Size(fillWidth.coerceAtLeast(size.height), size.height),
                    cornerRadius = radius,
                )
            }
        } else {
            val segWidth = size.width * 0.35f
            val left = (sweep * size.width).coerceAtLeast(0f)
            val right = ((sweep * size.width) + segWidth).coerceAtMost(size.width)
            val clippedWidth = (right - left).coerceAtLeast(0f)
            if (clippedWidth > 0f) {
                drawRoundRect(
                    color = accent.copy(alpha = accent.alpha * 0.85f),
                    topLeft = Offset(left, 0f),
                    size = Size(clippedWidth, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
}
