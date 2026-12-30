package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// The four strokes of branding/hashnotee.svg on its 24x24 grid, ordered in a continuous clockwise loop:
// top bar (left -> right), right slant (top -> bottom), bottom bar (right -> left), left slant (bottom -> top)
private val HASH_BARS = arrayOf(
    floatArrayOf(5f, 9f, 19f, 9f),
    floatArrayOf(17f, 4f, 13f, 20f),
    floatArrayOf(19f, 15f, 5f, 15f),
    floatArrayOf(7f, 20f, 11f, 4f),
)

/**
 * Noteelus's signature animated `#` logo mark loader with a continuous clockwise trace wave and
 * electric-blue offset shadow (pass `shadowColor = Color.Transparent` for compact monochrome
 * button spinners).
 */
@Composable
fun NoteeHashLoader(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    accent: Color = Notee.colors.accent,
    shadowColor: Color = ElectricBlueColor,
    isDark: Boolean = Notee.colors.isDark,
    masterAlpha: Float = 1f,
) {
    val infinite = rememberInfiniteTransition()
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = HASH_BARS.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_500, easing = LinearEasing)),
    )
    val baseAlpha = (if (isDark) 0.24f else 0.20f) * masterAlpha
    val shadowScale = if (isDark) 0.52f else 0.42f

    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 24f
        val strokePx = 2.4f * unit
        val shadowOffset = Offset(1.1f * unit, 1.2f * unit)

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

        if (shadowColor != Color.Transparent) {
            forEachTracedSegment(phase, unit, masterAlpha) { start, end, segAlpha ->
                drawLine(
                    color = shadowColor.copy(alpha = (segAlpha * shadowScale).coerceIn(0f, 1f)),
                    start = start + shadowOffset,
                    end = end + shadowOffset,
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
        }

        forEachTracedSegment(phase, unit, masterAlpha) { start, end, segAlpha ->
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

/** The piece of each bar the trace wave is over at [phase], with its strength. */
private inline fun forEachTracedSegment(
    phase: Float,
    unit: Float,
    masterAlpha: Float,
    draw: (start: Offset, end: Offset, segAlpha: Float) -> Unit,
) {
    val count = HASH_BARS.size.toFloat()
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

        draw(start, end, segAlpha)
    }
}

private fun smoothStep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}
