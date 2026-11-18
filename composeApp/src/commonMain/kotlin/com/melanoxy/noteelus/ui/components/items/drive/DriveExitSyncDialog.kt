package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min

private const val DOT_COUNT = 3
private val DotSize = 15.dp
private val DotStretch = 36.dp
private val DotGap = 13.dp
private val IndicatorWidth = DotSize * DOT_COUNT + DotStretch + DotGap * (DOT_COUNT - 1)

// Minimalist full-window veil shown when closing waits on Google Drive: whitens in the light theme,
// darkens in a dark theme, with a large morphing capsule animation dead-center and the explanation
// and escape action anchored cleanly near the bottom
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(veilBase.copy(alpha = veilAlpha))
            // Absorbs stray clicks on the veiled window while keeping Escape and the button active
            .pointerInput(Unit) {},
    ) {
        val isShortWindow = maxHeight < 360.dp
        val bottomInset = (maxHeight * 0.09f).coerceIn(28.dp, 72.dp)

        if (isShortWindow) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .safeDrawingPadding()
                    .padding(horizontal = 32.dp)
                    .widthIn(max = 380.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SyncCapsuleIndicator(
                    accent = colors.accent,
                    isDark = colors.isDark,
                    masterAlpha = enterAlpha,
                )
                Spacer(Modifier.height(20.dp))
                ExitSyncFooter(enterAlpha = enterAlpha, onQuitNow = onQuitNow)
            }
        } else {
            SyncCapsuleIndicator(
                accent = colors.accent,
                isDark = colors.isDark,
                masterAlpha = enterAlpha,
                modifier = Modifier.align(Alignment.Center),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(start = 32.dp, end = 32.dp, bottom = bottomInset)
                    .widthIn(max = 380.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ExitSyncFooter(enterAlpha = enterAlpha, onQuitNow = onQuitNow)
            }
        }
    }
}

@Composable
private fun ExitSyncFooter(
    enterAlpha: Float,
    onQuitNow: () -> Unit,
) {
    val colors = Notee.colors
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
    Spacer(Modifier.height(6.dp))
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
    Spacer(Modifier.height(18.dp))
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

// Three large minimalist capsules whose active pulse travels smoothly in a loop at constant total width
@Composable
private fun SyncCapsuleIndicator(
    accent: Color,
    isDark: Boolean,
    masterAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition()
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = DOT_COUNT.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_260, easing = LinearEasing)),
    )
    val inactiveAlpha = if (isDark) 0.28f else 0.24f

    Canvas(modifier.size(width = IndicatorWidth, height = DotSize)) {
        val baseW = DotSize.toPx()
        val extraW = DotStretch.toPx()
        val gap = DotGap.toPx()
        val h = size.height
        val radius = CornerRadius(h * 0.5f, h * 0.5f)

        var x = 0f
        for (i in 0 until DOT_COUNT) {
            val rawDist = abs(phase - i.toFloat())
            val cyclicDist = min(rawDist, DOT_COUNT.toFloat() - rawDist)
            val focus = if (cyclicDist >= 1f) {
                0f
            } else {
                ((cos(cyclicDist * PI) + 1.0) * 0.5).toFloat()
            }
            val w = baseW + extraW * focus
            val alpha = ((inactiveAlpha + (1f - inactiveAlpha) * focus) * masterAlpha).coerceIn(0f, 1f)
            drawRoundRect(
                color = accent.copy(alpha = alpha),
                topLeft = Offset(x, 0f),
                size = Size(w, h),
                cornerRadius = radius,
            )
            x += w + gap
        }
    }
}
