package com.melanoxy.noteelus.ui.components.items

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.OceanTealColor
import com.melanoxy.noteelus.core.designsystem.theme.RoyalPurpleColor

private val LAN_PEER_COLORS = listOf(
    ElectricBlueColor,
    Color(0xFF00B87A),
    RoyalPurpleColor,
    Color(0xFFE64980),
    OceanTealColor,
    Color(0xFFE69100),
)

internal fun lanPeerColor(colorIndex: Int): Color =
    LAN_PEER_COLORS[(colorIndex and Int.MAX_VALUE) % LAN_PEER_COLORS.size]

internal data class DrawnRemoteCursor(
    val deviceId: String,
    val deviceName: String,
    val color: Color,
    val caretOffset: Int?,
    val selectionRange: TextRange?,
)

internal fun DrawScope.drawRemoteCursorSelections(
    layout: TextLayoutResult,
    cursors: List<DrawnRemoteCursor>,
    xOffset: Float = 0f,
) {
    if (cursors.isEmpty()) return
    val maxLen = layout.layoutInput.text.length
    for (cursor in cursors) {
        val range = cursor.selectionRange ?: continue
        val start = range.min.coerceIn(0, maxLen)
        val end = range.max.coerceIn(start, maxLen)
        if (start >= end) continue
        withTransform({
            if (xOffset != 0f) translate(left = xOffset)
        }) {
            drawPath(layout.getPathForRange(start, end), cursor.color.copy(alpha = 0.22f))
        }
    }
}

internal fun DrawScope.drawRemoteCursorCarets(
    layout: TextLayoutResult?,
    cursors: List<DrawnRemoteCursor>,
    xOffset: Float = 0f,
    minCaretHeightPx: Float = 16.dp.toPx(),
) {
    if (cursors.isEmpty()) return
    val maxLen = layout?.layoutInput?.text?.length ?: 0
    val caretWidth = 2.dp.toPx()
    val caretRadius = 1.dp.toPx()
    val dotRadius = 2.dp.toPx()

    for (cursor in cursors) {
        val caret = cursor.caretOffset ?: continue
        val rect = layout?.getCursorRect(caret.coerceIn(0, maxLen))
            ?: Rect(0f, 0f, 0f, minOf(size.height.takeIf { it > 0f } ?: minCaretHeightPx, minCaretHeightPx).coerceAtLeast(minCaretHeightPx))
        val caretX = xOffset + rect.left
        val caretTop = rect.top
        val caretHeight = rect.height.coerceAtLeast(minCaretHeightPx)

        drawRoundRect(
            color = cursor.color,
            topLeft = Offset(caretX - caretWidth / 2f, caretTop),
            size = Size(caretWidth, caretHeight),
            cornerRadius = CornerRadius(caretRadius, caretRadius),
        )
        drawCircle(
            color = cursor.color,
            radius = dotRadius,
            center = Offset(caretX, caretTop),
        )
    }
}

internal class PaneRemoteCursors {
    var cursors by mutableStateOf<List<LanRemoteCursor>>(emptyList())
}

internal val LocalPaneRemoteCursors = staticCompositionLocalOf<PaneRemoteCursors?> { null }
