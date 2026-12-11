package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.RRect

/**
 * Outer transparent window inset reserved around floating capture windows so
 * Gaussian drop shadows fade cleanly to 0% alpha without clipping at window edges.
 */
internal val CaptureWindowShadowPadding = PaddingValues(
    start = 24.dp,
    top = 18.dp,
    end = 24.dp,
    bottom = 30.dp,
)

internal val CaptureWindowShadowWidthExtra = 48.dp
internal val CaptureWindowShadowHeightExtra = 48.dp

/**
 * Renders a layered macOS-style soft drop shadow (diffuse ambient + subtle contact shadow)
 * inside the transparent host window without Compose's clipped elevation ring.
 */
internal fun Modifier.captureWindowShadow(
    cornerRadius: Dp,
    isDark: Boolean,
    ambientAlphaLight: Float = 0.11f,
    ambientAlphaDark: Float = 0.34f,
    contactAlphaLight: Float = 0.07f,
    contactAlphaDark: Float = 0.22f,
    ambientSigma: Dp = 9.dp,
    ambientOffsetY: Dp = 6.dp,
    contactSigma: Dp = 3.dp,
    contactOffsetY: Dp = 2.dp,
): Modifier = drawBehind {
    val radiusPx = cornerRadius.toPx()
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@drawBehind

    val ambientColor = Color.Black.copy(alpha = if (isDark) ambientAlphaDark else ambientAlphaLight).toArgb()
    val contactColor = Color.Black.copy(alpha = if (isDark) contactAlphaDark else contactAlphaLight).toArgb()
    val ambSigmaPx = ambientSigma.toPx().coerceAtLeast(0.5f)
    val ambDyPx = ambientOffsetY.toPx()
    val cntSigmaPx = contactSigma.toPx().coerceAtLeast(0.5f)
    val cntDyPx = contactOffsetY.toPx()

    drawIntoCanvas { canvas ->
        val skiaCanvas = canvas.skiaCanvas
        val rect = RRect.makeXYWH(0f, ambDyPx, w, h, radiusPx)
        SkiaPaint().use { ambientPaint ->
            ambientPaint.isAntiAlias = true
            ambientPaint.color = ambientColor
            ambientPaint.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, ambSigmaPx)
            skiaCanvas.drawRRect(rect, ambientPaint)
        }
        SkiaPaint().use { contactPaint ->
            contactPaint.isAntiAlias = true
            contactPaint.color = contactColor
            contactPaint.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, cntSigmaPx)
            skiaCanvas.drawRRect(RRect.makeXYWH(0f, cntDyPx, w, h, radiusPx), contactPaint)
        }
    }
}
