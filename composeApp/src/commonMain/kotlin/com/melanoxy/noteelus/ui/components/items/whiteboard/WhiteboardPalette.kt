package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.CoralOrangeColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.OceanTealColor
import com.melanoxy.noteelus.core.designsystem.theme.SteelBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor

/**
 * Adaptive semantic palette for Noteelus Whiteboard across Light, Dark (Graphite / Ink / Moka),
 * dynamic Space AccentColor, and PDF/JPG light exports.
 */
object WhiteboardPalette {

    fun canvasBackground(colors: NoteeColors): Color =
        if (colors.isDark) colors.windowBg else colors.cardBg

    fun gridDotColor(colors: NoteeColors): Color =
        if (colors.isDark) colors.textHint.copy(alpha = 0.42f) else colors.textHint.copy(alpha = 0.48f)

    fun gridLineColor(colors: NoteeColors): Color =
        if (colors.isDark) colors.border.copy(alpha = 0.45f) else colors.dividerSoft.copy(alpha = 0.55f)

    fun strokeColor(color: BoardColor, colors: NoteeColors): Color = when (color) {
        BoardColor.NONE -> Color.Transparent
        BoardColor.DEFAULT -> colors.text
        BoardColor.ACCENT -> colors.accent
        BoardColor.CORAL -> CoralOrangeColor
        BoardColor.BLUE -> if (colors.isDark) Color(0xFF70A4DE) else SteelBlueColor
        BoardColor.GREEN -> if (colors.isDark) Color(0xFF7AD080) else Color(0xFF4CA853)
        BoardColor.VIOLET -> if (colors.isDark) Color(0xFFB3A4F5) else Color(0xFF8C78E0)
        BoardColor.GOLD -> if (colors.isDark) Color(0xFFFFC566) else Color(0xFFD99220)
        BoardColor.RED -> if (colors.isDark) Color(0xFFE86C68) else Color(0xFFD64540)
        BoardColor.TEAL -> if (colors.isDark) Color(0xFF54BCC8) else OceanTealColor
        BoardColor.GRAY -> colors.textMuted
        is BoardColor.Custom -> parseHexColor(color.hex) ?: colors.accent
    }

    fun fillColor(color: BoardColor, style: BoardFillStyle, colors: NoteeColors): Color {
        if (color == BoardColor.NONE || style == BoardFillStyle.NONE) return Color.Transparent
        val base = when (color) {
            BoardColor.DEFAULT -> if (colors.isDark) Color(0xFF3A3D45) else Color(0xFFE7EAEF)
            else -> strokeColor(color, colors)
        }
        return when (style) {
            BoardFillStyle.NONE -> Color.Transparent
            BoardFillStyle.TINT -> if (color == BoardColor.DEFAULT) {
                if (colors.isDark) colors.cardBg else Color(0xFFF6F7F9)
            } else {
                lerp(canvasBackground(colors), base, if (colors.isDark) 0.22f else 0.16f)
            }
            BoardFillStyle.SOLID -> if (color == BoardColor.DEFAULT) {
                if (colors.isDark) Color(0xFF3E424B) else Color(0xFF2F3238)
            } else {
                base
            }
        }
    }

    fun shapeTextColor(
        textColor: BoardColor,
        fillColor: BoardColor,
        fillStyle: BoardFillStyle,
        colors: NoteeColors,
    ): Color {
        if (fillStyle == BoardFillStyle.SOLID && fillColor != BoardColor.NONE && textColor == BoardColor.DEFAULT) {
            return Color.White
        }
        return if (textColor == BoardColor.DEFAULT || textColor == BoardColor.NONE) {
            colors.text
        } else {
            strokeColor(textColor, colors)
        }
    }

    fun stickyBackground(color: BoardColor, colors: NoteeColors): Color {
        val base = when (color) {
            BoardColor.DEFAULT, BoardColor.NONE -> AmberGoldColor
            else -> strokeColor(color, colors)
        }
        return if (colors.isDark) {
            lerp(colors.cardBg, base, 0.26f)
        } else {
            lerp(Color.White, base, 0.24f)
        }
    }

    fun stickyBorder(color: BoardColor, colors: NoteeColors): Color {
        val base = when (color) {
            BoardColor.DEFAULT, BoardColor.NONE -> AmberGoldColor
            else -> strokeColor(color, colors)
        }
        return base.copy(alpha = if (colors.isDark) 0.48f else 0.45f)
    }

    fun stickyTextColor(colors: NoteeColors): Color = colors.text

    fun frameBackground(color: BoardColor, colors: NoteeColors): Color = when (color) {
        BoardColor.DEFAULT, BoardColor.NONE -> {
            if (colors.isDark) colors.cardBg.copy(alpha = 0.42f) else Color(0xFFF5F6F8).copy(alpha = 0.72f)
        }
        else -> strokeColor(color, colors).copy(alpha = if (colors.isDark) 0.08f else 0.07f)
    }

    fun frameBorder(color: BoardColor, colors: NoteeColors): Color = when (color) {
        BoardColor.DEFAULT, BoardColor.NONE -> colors.border
        else -> strokeColor(color, colors).copy(alpha = 0.45f)
    }

    fun frameTitleBg(color: BoardColor, colors: NoteeColors): Color = when (color) {
        BoardColor.DEFAULT, BoardColor.NONE -> if (colors.isDark) colors.menuBg else Color.White
        else -> lerp(canvasBackground(colors), strokeColor(color, colors), if (colors.isDark) 0.28f else 0.18f)
    }

    fun swatchColor(color: BoardColor, colors: NoteeColors): Color = when (color) {
        BoardColor.NONE -> Color.Transparent
        BoardColor.DEFAULT -> colors.text
        BoardColor.ACCENT -> colors.accent
        BoardColor.CORAL -> CoralOrangeColor
        BoardColor.BLUE -> SteelBlueColor
        BoardColor.GREEN -> ForestGreenColor
        BoardColor.VIOLET -> Color(0xFF9B8BF0)
        BoardColor.GOLD -> AmberGoldColor
        BoardColor.RED -> Color(0xFFE0524D)
        BoardColor.TEAL -> OceanTealColor
        BoardColor.GRAY -> Color(0xFF8C929B)
        is BoardColor.Custom -> parseHexColor(color.hex) ?: colors.accent
    }
}
