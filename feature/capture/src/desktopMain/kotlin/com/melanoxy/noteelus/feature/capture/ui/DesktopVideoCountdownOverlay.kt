package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.feature.capture.data.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val VIDEO_COUNTDOWN_WINDOW_TITLE = "Noteelus Compte à rebours"

data class VideoCountdownState(
    val selection: RegionSelectionResult,
    val remainingSeconds: Int,
    val totalSeconds: Int = 3,
    val stepDurationMs: Long = 1_000L,
    val isFinalizingStart: Boolean = false,
)

internal fun computeCountdownWindowPosition(
    selection: RegionSelectionResult,
    windowWidth: Int,
    windowHeight: Int,
    margin: Int = 16,
): Pair<Int, Int> {
    val bounds = selection.displayBounds
    val centeredX = (selection.x + selection.width / 2.0 - windowWidth / 2.0).roundToInt()
    val centeredY = (selection.y + selection.height / 2.0 - windowHeight / 2.0).roundToInt()

    val minX = bounds.x + margin
    val maxX = bounds.x + bounds.width - windowWidth - margin
    val clampedX = if (maxX >= minX) {
        centeredX.coerceIn(minX, maxX)
    } else {
        bounds.x + (bounds.width - windowWidth) / 2
    }

    val minY = bounds.y + margin
    val maxY = bounds.y + bounds.height - windowHeight - margin
    val clampedY = if (maxY >= minY) {
        centeredY.coerceIn(minY, maxY)
    } else {
        bounds.y + (bounds.height - windowHeight) / 2
    }

    return clampedX to clampedY
}

@Composable
internal fun DesktopVideoCountdownOverlay(
    state: VideoCountdownState?,
    appearance: UserPreferencesEntity,
    onCancel: () -> Unit,
    onConfigureWindow: () -> Unit = {},
) {
    if (state == null) return

    val windowWidth = 164
    val windowHeight = 164
    val pos = remember(state.selection) {
        val (x, y) = computeCountdownWindowPosition(state.selection, windowWidth, windowHeight)
        WindowPosition(x.dp, y.dp)
    }
    val winState = rememberWindowState(position = pos, size = DpSize(windowWidth.dp, windowHeight.dp))
    val currentOnCancel by rememberUpdatedState(onCancel)

    DisposableEffect(Unit) {
        val stopEsc = DesktopGlobalHotkeyRegistry.registerEscapeKeyListener {
            currentOnCancel()
        }
        onDispose { stopEsc() }
    }

    Window(
        onCloseRequest = onCancel,
        visible = true,
        title = VIDEO_COUNTDOWN_WINDOW_TITLE,
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = winState,
    ) {
        LaunchedEffect(window) {
            onConfigureWindow()
            delay(50L)
            onConfigureWindow()
        }

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val ringProgress = remember { Animatable(1f) }
            val numberScale = remember { Animatable(1f) }

            LaunchedEffect(state.remainingSeconds, state.isFinalizingStart) {
                if (!state.isFinalizingStart) {
                    val stepMs = state.stepDurationMs.coerceAtLeast(100L).toInt()
                    launch {
                        ringProgress.snapTo(1f)
                        ringProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = stepMs, easing = LinearEasing),
                        )
                    }
                    launch {
                        numberScale.snapTo(1.18f)
                        numberScale.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }

            val infiniteTransition = rememberInfiniteTransition()
            val finalizingAngle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            )
            val finalizingPulse by infiniteTransition.animateFloat(
                initialValue = 0.55f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xE016181D))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        val strokeWidth = 4.dp.toPx()
                        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        drawArc(
                            color = Color.White.copy(alpha = 0.14f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke,
                        )
                        if (state.isFinalizingStart) {
                            drawArc(
                                color = Color(0xFFEB3B34),
                                startAngle = finalizingAngle - 90f,
                                sweepAngle = 110f,
                                useCenter = false,
                                style = stroke,
                            )
                        } else {
                            drawArc(
                                color = Color(0xFFEB3B34),
                                startAngle = -90f,
                                sweepAngle = 360f * ringProgress.value,
                                useCenter = false,
                                style = stroke,
                            )
                        }
                    }

                    if (state.isFinalizingStart) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .graphicsLayer { alpha = finalizingPulse }
                                    .clip(CircleShape)
                                    .background(Color(0xFFEB3B34)),
                            )
                            Text(
                                text = "REC",
                                style = NoteeStyle().copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                ),
                            )
                        }
                    } else {
                        Text(
                            text = "${state.remainingSeconds.coerceAtLeast(1)}",
                            modifier = Modifier.graphicsLayer {
                                scaleX = numberScale.value
                                scaleY = numberScale.value
                            },
                            style = NoteeStyle().copy(
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xD616181D))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onCancel,
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Échap · Annuler",
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.88f),
                        ),
                    )
                }
            }
        }
    }
}
