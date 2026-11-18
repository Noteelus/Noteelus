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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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

private val SpinnerSize = 22.dp
private val SpinnerStroke = 2.2.dp

// Minimalist full-window veil shown when closing waits on Google Drive: whitens in the light theme,
// darkens in a dark theme, with the explanation and action centered and a discrete sync spinner in
// the bottom-right corner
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
                .widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(Res.string.drive_exit_sync_title),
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

        CornerSyncSpinner(
            accent = colors.accent,
            isDark = colors.isDark,
            masterAlpha = enterAlpha,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(end = 26.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun CornerSyncSpinner(
    accent: Color,
    isDark: Boolean,
    masterAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition()
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_050, easing = LinearEasing)),
    )
    val sweep by infinite.animateFloat(
        initialValue = 65f,
        targetValue = 235f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    )
    val trackAlpha = (if (isDark) 0.24f else 0.20f) * masterAlpha

    Canvas(modifier.size(SpinnerSize)) {
        val strokePx = SpinnerStroke.toPx()
        val diameter = (size.minDimension - strokePx).coerceAtLeast(1f)
        val topLeft = Offset((size.width - diameter) * 0.5f, (size.height - diameter) * 0.5f)
        val arcSize = Size(diameter, diameter)
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

        drawArc(
            color = accent.copy(alpha = trackAlpha.coerceIn(0f, 1f)),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
        drawArc(
            color = accent.copy(alpha = masterAlpha.coerceIn(0f, 1f)),
            startAngle = rotation - 90f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
    }
}
