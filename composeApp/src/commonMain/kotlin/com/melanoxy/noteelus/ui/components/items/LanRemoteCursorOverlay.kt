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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.OceanTealColor
import com.melanoxy.noteelus.ui.theme.RoyalPurpleColor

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

internal class RemoteCursorLabelCache(private val textMeasurer: TextMeasurer) {
    private val cache = HashMap<String, TextLayoutResult>()

    fun measure(deviceName: String): TextLayoutResult {
        val display = deviceName.trim().ifEmpty { "LAN" }.let { raw ->
            if (raw.length > 18) raw.take(17) + "…" else raw
        }
        return cache.getOrPut(display) {
            textMeasurer.measure(
                text = AnnotatedString(display),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 12.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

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
    labelCache: RemoteCursorLabelCache,
    xOffset: Float = 0f,
    minCaretHeightPx: Float = 16.dp.toPx(),
) {
    if (cursors.isEmpty()) return
    val maxLen = layout?.layoutInput?.text?.length ?: 0
    val caretWidth = 2.dp.toPx()
    val caretRadius = 1.dp.toPx()
    val padH = 5.dp.toPx()
    val padV = 1.5.dp.toPx()
    val pillRadius = 4.dp.toPx()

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

        val label = labelCache.measure(cursor.deviceName)
        val pillW = label.size.width + padH * 2f
        val pillH = label.size.height + padV * 2f
        val aboveTop = caretTop - pillH + 1.dp.toPx()
        val rawPillTop = if (aboveTop >= 0f) aboveTop else caretTop
        val rawPillLeft = if (aboveTop >= 0f) caretX - caretWidth / 2f else caretX + 2.dp.toPx()
        val maxLeft = (size.width - pillW).coerceAtLeast(0f)
        val pillLeft = rawPillLeft.coerceIn(0f, maxLeft)

        drawRoundRect(
            color = cursor.color,
            topLeft = Offset(pillLeft, rawPillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillRadius, pillRadius),
        )
        drawText(
            textLayoutResult = label,
            topLeft = Offset(pillLeft + padH, rawPillTop + padV),
        )
    }
}

internal class PaneRemoteCursors(val labelCache: RemoteCursorLabelCache) {
    var cursors by mutableStateOf<List<LanRemoteCursor>>(emptyList())
}

internal val LocalPaneRemoteCursors = staticCompositionLocalOf<PaneRemoteCursors?> { null }
