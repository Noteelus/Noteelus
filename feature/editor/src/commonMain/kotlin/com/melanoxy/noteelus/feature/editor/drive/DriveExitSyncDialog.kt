package com.melanoxy.noteelus.feature.editor.drive

import androidx.compose.animation.core.FastOutSlowInEasing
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
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_exit_cancel
import com.melanoxy.noteelus.core.resources.drive_exit_quit_now
import com.melanoxy.noteelus.core.resources.drive_exit_sync_message
import com.melanoxy.noteelus.core.resources.drive_exit_sync_remaining
import com.melanoxy.noteelus.core.resources.drive_exit_sync_stage_files
import com.melanoxy.noteelus.core.resources.drive_exit_sync_stage_lan
import com.melanoxy.noteelus.core.resources.drive_exit_sync_stage_notes
import com.melanoxy.noteelus.core.resources.drive_exit_sync_stage_shared
import com.melanoxy.noteelus.core.resources.drive_exit_sync_title
import com.melanoxy.noteelus.core.resources.lan_exit_sync_title
import org.jetbrains.compose.resources.stringResource

private val HashMarkSize = 50.dp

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

        NoteeHashLoader(
            size = HashMarkSize,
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
