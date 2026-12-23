package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong

// Visual palette for a minimalist graph canvas, derived from the active Noteelus theme (Light,
// Graphite, Ink, Moka).
@Immutable
internal data class NoteeGraphPalette(
    val isDark: Boolean,
    val gridLine: Color,
    val baseline: Color,
    val tickMark: Color,
    val axisLabel: Color,
    val hoverBand: Color,
    val crosshair: Color,
    val nodeCenterBg: Color,
    val legendHoverBg: Color,
    val tooltipBg: Color,
    val tooltipBorder: Color,
    val tooltipTitle: Color,
    val tooltipValue: Color,
    val tooltipMuted: Color,
)

@Composable
internal fun rememberGraphPalette(): NoteeGraphPalette {
    val colors = Notee.colors
    return remember(colors) {
        if (colors.isDark) {
            NoteeGraphPalette(
                isDark = true,
                gridLine = Color.White.copy(alpha = 0.06f),
                baseline = Color.White.copy(alpha = 0.15f),
                tickMark = Color.White.copy(alpha = 0.14f),
                axisLabel = colors.textMuted,
                hoverBand = Color.White.copy(alpha = 0.04f),
                crosshair = Color.White.copy(alpha = 0.22f),
                nodeCenterBg = colors.cardBg,
                legendHoverBg = Color.White.copy(alpha = 0.07f),
                tooltipBg = colors.menuBg.copy(alpha = 0.96f),
                tooltipBorder = Color.White.copy(alpha = 0.09f),
                tooltipTitle = colors.textMuted,
                tooltipValue = colors.text,
                tooltipMuted = colors.textMuted,
            )
        } else {
            NoteeGraphPalette(
                isDark = false,
                gridLine = Color(0xFF0F172A).copy(alpha = 0.055f),
                baseline = Color(0xFF0F172A).copy(alpha = 0.14f),
                tickMark = Color(0xFF0F172A).copy(alpha = 0.13f),
                // Refined slate-charcoal (R=0.29, G=0.32, B=0.37) — softer than pure black, crisp contrast
                axisLabel = Color(0xFF4B525E),
                hoverBand = Color(0xFF0F172A).copy(alpha = 0.03f),
                crosshair = Color(0xFF0F172A).copy(alpha = 0.18f),
                nodeCenterBg = Color.White,
                legendHoverBg = Color(0xFF0F172A).copy(alpha = 0.05f),
                tooltipBg = Color.White.copy(alpha = 0.97f),
                tooltipBorder = Color(0xFF0F172A).copy(alpha = 0.08f),
                tooltipTitle = Color(0xFF64748B),
                tooltipValue = Color(0xFF1E293B),
                tooltipMuted = Color(0xFF64748B),
            )
        }
    }
}

// Clean human-friendly number formatting for tooltips and the donut center summary: drops trailing
// ".0", adds thin spaces every 3 digits for readability (1 693), and falls back cleanly on extremes
internal fun formatGraphNumber(value: Double): String {
    if (!value.isFinite()) return "—"
    if (value == 0.0) return "0"
    val absVal = abs(value)
    if (absVal >= 1e12 || (absVal > 0 && absVal < 1e-4)) {
        return graphTickLabel(value, absVal / 100.0)
    }
    val roundedInt = round(value)
    if (abs(value - roundedInt) < 1e-6 && absVal < 1e12) {
        return formatGroupedInteger(roundedInt.roundToLong())
    }
    val decimals = when {
        absVal >= 100 -> 1
        absVal >= 1 -> 2
        else -> (2 - floor(log10(absVal)).toInt()).coerceIn(2, 4)
    }
    val scale = 10.0.pow(decimals)
    val scaled = round(value * scale)
    val sign = if (scaled < 0) "-" else ""
    val absScaled = abs(scaled).roundToLong()
    val intPart = absScaled / scale.roundToLong()
    val fracRaw = (absScaled % scale.roundToLong()).toString().padStart(decimals, '0').trimEnd('0')
    val intFormatted = formatGroupedInteger(intPart)
    return if (fracRaw.isEmpty()) "$sign$intFormatted" else "$sign$intFormatted.$fracRaw"
}

private fun formatGroupedInteger(value: Long): String {
    val sign = if (value < 0) "-" else ""
    val digits = abs(value).toString()
    if (digits.length <= 3) return "$sign$digits"
    val out = StringBuilder(digits.length + digits.length / 3 + 1)
    out.append(sign)
    val mod = digits.length % 3
    digits.forEachIndexed { i, ch ->
        if (i > 0 && (i - mod) % 3 == 0) out.append('\u2009')
        out.append(ch)
    }
    return out.toString()
}

// Formats a share percentage for donut labels and tooltips (e.g. "42%" or "<1%" for tiny slices)
internal fun formatGraphPercent(share: Double): String {
    val pct = share * 100.0
    if (!pct.isFinite() || pct <= 0.0) return "0%"
    if (pct < 1.0) return "<1%"
    val rounded = round(pct * 10.0) / 10.0
    return if (abs(rounded - round(rounded)) < 0.05 || rounded >= 10.0) {
        "${round(rounded).toInt()}%"
    } else {
        "$rounded%"
    }
}
