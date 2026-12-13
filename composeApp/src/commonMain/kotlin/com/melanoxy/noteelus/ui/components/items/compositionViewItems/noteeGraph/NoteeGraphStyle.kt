package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.ui.theme.Notee
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong

// Visual palette for a graph card and its canvas, derived from the active Noteelus theme (Light,
// Graphite, Ink, Moka). Light mode keeps translucent surface/border tints so the card harmonises
// over any paper surface (note pane, PDF export, transparent preview scenes) while giving tactile
// top-lit depth.
@Immutable
internal data class NoteeGraphPalette(
    val isDark: Boolean,
    val cardTopBg: Color,
    val cardBottomBg: Color,
    val cardBorderTop: Color,
    val cardBorderBottom: Color,
    val cardInnerHighlight: Color,
    val cardAmbientShadow: Color,
    val gridLine: Color,
    val baseline: Color,
    val tickMark: Color,
    val axisLabel: Color,
    val hoverBand: Color,
    val crosshair: Color,
    val nodeCenterBg: Color,
    val sliceSeparator: Color,
    val donutShadow: Color,
    val donutInnerRing: Color,
    val legendPillBg: Color,
    val legendPillBorder: Color,
    val legendPillHoverBg: Color,
    val tooltipBg: Color,
    val tooltipBorder: Color,
    val tooltipShadow: Color,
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
                cardTopBg = Color.White.copy(alpha = 0.052f),
                cardBottomBg = Color.White.copy(alpha = 0.016f),
                cardBorderTop = Color.White.copy(alpha = 0.14f),
                cardBorderBottom = Color.White.copy(alpha = 0.055f),
                cardInnerHighlight = Color.White.copy(alpha = 0.09f),
                cardAmbientShadow = Color.Black.copy(alpha = 0.24f),
                gridLine = Color.White.copy(alpha = 0.085f),
                baseline = Color.White.copy(alpha = 0.22f),
                tickMark = Color.White.copy(alpha = 0.20f),
                axisLabel = colors.textMuted,
                hoverBand = Color.White.copy(alpha = 0.05f),
                crosshair = Color.White.copy(alpha = 0.28f),
                nodeCenterBg = colors.cardBg,
                sliceSeparator = colors.cardBg,
                donutShadow = Color.Black.copy(alpha = 0.20f),
                donutInnerRing = Color.White.copy(alpha = 0.09f),
                legendPillBg = Color.White.copy(alpha = 0.055f),
                legendPillBorder = Color.White.copy(alpha = 0.09f),
                legendPillHoverBg = Color.White.copy(alpha = 0.11f),
                tooltipBg = colors.menuBg.copy(alpha = 0.96f),
                tooltipBorder = Color.White.copy(alpha = 0.14f),
                tooltipShadow = Color.Black.copy(alpha = 0.36f),
                tooltipTitle = colors.textMuted,
                tooltipValue = colors.text,
                tooltipMuted = colors.textMuted,
            )
        } else {
            NoteeGraphPalette(
                isDark = false,
                // Crisp airy alabaster surface wash over white paper (keeps light mode bright & pure)
                cardTopBg = Color(0xFF64748B).copy(alpha = 0.006f),
                cardBottomBg = Color(0xFF64748B).copy(alpha = 0.028f),
                cardBorderTop = Color(0xFF0F172A).copy(alpha = 0.09f),
                cardBorderBottom = Color(0xFF0F172A).copy(alpha = 0.13f),
                cardInnerHighlight = Color.White.copy(alpha = 0.90f),
                cardAmbientShadow = Color(0xFF0F172A).copy(alpha = 0.065f),
                gridLine = Color(0xFF0F172A).copy(alpha = 0.075f),
                baseline = Color(0xFF0F172A).copy(alpha = 0.18f),
                tickMark = Color(0xFF0F172A).copy(alpha = 0.16f),
                // Refined slate-charcoal (R=0.29, G=0.32, B=0.37) — softer than pure black, crisp contrast
                axisLabel = Color(0xFF4B525E),
                hoverBand = Color(0xFF0F172A).copy(alpha = 0.035f),
                crosshair = Color(0xFF0F172A).copy(alpha = 0.24f),
                nodeCenterBg = Color.White,
                sliceSeparator = Color.White,
                donutShadow = Color(0xFF0F172A).copy(alpha = 0.075f),
                donutInnerRing = Color(0xFF0F172A).copy(alpha = 0.065f),
                legendPillBg = Color(0xFF0F172A).copy(alpha = 0.032f),
                legendPillBorder = Color(0xFF0F172A).copy(alpha = 0.075f),
                legendPillHoverBg = Color(0xFF0F172A).copy(alpha = 0.07f),
                tooltipBg = Color.White.copy(alpha = 0.97f),
                tooltipBorder = Color(0xFF0F172A).copy(alpha = 0.11f),
                tooltipShadow = Color(0xFF0F172A).copy(alpha = 0.12f),
                tooltipTitle = Color(0xFF64748B),
                tooltipValue = Color(0xFF1E293B),
                tooltipMuted = Color(0xFF64748B),
            )
        }
    }
}

// Mixes this colour toward white by [fraction] (0..1) while preserving alpha
internal fun Color.lighten(fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = red + (1f - red) * t,
        green = green + (1f - green) * t,
        blue = blue + (1f - blue) * t,
        alpha = alpha,
    )
}

// Mixes this colour toward deep slate-black by [fraction] (0..1) while preserving alpha
internal fun Color.darken(fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = red * (1f - t),
        green = green * (1f - t),
        blue = blue * (1f - t),
        alpha = alpha,
    )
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
