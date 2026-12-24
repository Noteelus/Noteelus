package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NoteeEditorTableRowVisual
import com.melanoxy.noteelus.core.notee.NoteeEditorTableVisual
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.feature.pane.tint

// Draws subtle table grid chrome in the raw editor's background layer: header fill, zebra striping
// on uncoloured rows, pastel `{bg=...}` cell fills, soft horizontal hairlines, checkbox pill
// backdrops for `[ ]` / `[x]`, and an active-cell outline around the caret's cell.
internal fun DrawScope.drawEditorTableVisuals(
    layout: TextLayoutResult,
    shown: NoteeShownText?,
    tables: List<NoteeEditorTableVisual>,
    xStart: Float,
    scrollTopPx: Float,
    viewportHeightPx: Float,
    caretOffset: Int?,
    isDark: Boolean,
    onBackgroundColor: Color,
    accentColor: Color,
    checkboxCheckedColor: Color,
) {
    if (tables.isEmpty() || layout.lineCount == 0) return
    val maxShown = layout.layoutInput.text.length
    fun toShown(offset: Int): Int = (shown?.toShown(offset) ?: offset).coerceIn(0, maxShown)

    val visTop = (scrollTopPx - 40f).coerceAtLeast(0f)
    val visBottom = if (viewportHeightPx > 0f) scrollTopPx + viewportHeightPx + 40f else Float.MAX_VALUE

    val headerBg = onBackgroundColor.copy(alpha = if (isDark) 0.06f else 0.04f)
    val zebraBg = onBackgroundColor.copy(alpha = if (isDark) 0.03f else 0.025f)
    val rowRuleColor = onBackgroundColor.copy(alpha = if (isDark) 0.09f else 0.07f)
    val headerRuleColor = onBackgroundColor.copy(alpha = if (isDark) 0.16f else 0.13f)
    val tintAlpha = if (isDark) 0.26f else 0.16f
    val activeCellFill = accentColor.copy(alpha = if (isDark) 0.09f else 0.05f)
    val activeCellStroke = accentColor.copy(alpha = 0.72f)
    val ruleStroke = 0.75.dp.toPx()
    val headerCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    val activeCellCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    val activeCellStrokeWidth = 1.25.dp.toPx()
    val checkboxCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    val checkboxHPad = 1.5.dp.toPx()
    val checkboxVInset = 2.dp.toPx()
    val checkboxStroke = 1.dp.toPx()
    val checkboxCheckedFill = checkboxCheckedColor.copy(alpha = if (isDark) 0.24f else 0.16f)
    val checkboxCheckedBorder = checkboxCheckedColor.copy(alpha = 0.45f)
    val checkboxUncheckedBorder = onBackgroundColor.copy(alpha = if (isDark) 0.20f else 0.15f)

    for (table in tables) {
        val firstLine = layout.getLineForOffset(toShown(table.start))
        val lastLine = layout.getLineForOffset(toShown(table.end))
        if (layout.getLineBottom(lastLine) < visTop || layout.getLineTop(firstLine) > visBottom) continue

        val rows = table.rows
        if (rows.isEmpty()) continue
        val visStartLine = layout.getLineForVerticalPosition(visTop)
        var startRowIdx = (visStartLine - firstLine).coerceIn(0, rows.lastIndex)
        while (startRowIdx > 0 && layout.getLineBottom(layout.getLineForOffset(toShown(rows[startRowIdx - 1].lineStart))) >= visTop) {
            startRowIdx--
        }
        for (rowIdx in startRowIdx..rows.lastIndex) {
            val row = rows[rowIdx]
            if (row.cells.isEmpty()) continue
            val line = layout.getLineForOffset(toShown(row.lineStart))
            val rowTop = layout.getLineTop(line)
            val rowBottom = layout.getLineBottom(line)
            if (rowBottom < visTop) continue
            if (rowTop > visBottom) break

            val rowH = rowBottom - rowTop
            val tableLeft = xStart + layout.getLineLeft(line)
            val tableRight = xStart + layout.getLineRight(line)
            val tableW = (tableRight - tableLeft).coerceAtLeast(0f)

            if (row.isHeader && tableW > 0f) {
                drawRoundRect(
                    color = headerBg,
                    topLeft = Offset(tableLeft, rowTop),
                    size = Size(tableW, rowH),
                    cornerRadius = headerCorner,
                )
            }

            if (!row.isDelimiter) {
                val isZebraRow = !row.isHeader && row.bodyRowIndex % 2 == 1
                for (cell in row.cells) {
                    val bounds = cellHorizontalBounds(layout, shown, cell.start, cell.end, xStart, tableLeft, tableRight) ?: continue
                    val cellLeft = bounds.first
                    val cellRight = bounds.second
                    val cellW = cellRight - cellLeft

                    val bg = cell.background
                    if (bg != null) {
                        drawRect(
                            color = bg.tint().copy(alpha = tintAlpha),
                            topLeft = Offset(cellLeft, rowTop),
                            size = Size(cellW, rowH),
                        )
                    } else if (isZebraRow) {
                        drawRect(
                            color = zebraBg,
                            topLeft = Offset(cellLeft, rowTop),
                            size = Size(cellW, rowH),
                        )
                    }

                    val checked = cell.checkbox
                    if (checked != null && cell.checkboxStart >= 0 &&
                        shown?.isHidden(cell.checkboxStart) != true &&
                        shown?.isHidden(cell.checkboxStart + 2) != true
                    ) {
                        val cbLeftIdx = toShown(cell.checkboxStart).coerceIn(0, (maxShown - 1).coerceAtLeast(0))
                        val cbRightIdx = toShown(cell.checkboxStart + 2).coerceIn(0, (maxShown - 1).coerceAtLeast(0))
                        if (cbLeftIdx < maxShown && cbRightIdx < maxShown) {
                            val boxLeft = (xStart + layout.getBoundingBox(cbLeftIdx).left - checkboxHPad).coerceAtLeast(cellLeft)
                            val boxRight = (xStart + layout.getBoundingBox(cbRightIdx).right + checkboxHPad).coerceAtMost(cellRight)
                            val boxTop = rowTop + checkboxVInset
                            val boxBottom = (rowBottom - checkboxVInset).coerceAtLeast(boxTop + 1f)
                            if (boxRight > boxLeft + 1f) {
                                val boxTopLeft = Offset(boxLeft, boxTop)
                                val boxSize = Size(boxRight - boxLeft, boxBottom - boxTop)
                                if (checked) {
                                    drawRoundRect(checkboxCheckedFill, boxTopLeft, boxSize, checkboxCorner)
                                    drawRoundRect(checkboxCheckedBorder, boxTopLeft, boxSize, checkboxCorner, style = Stroke(checkboxStroke))
                                } else {
                                    drawRoundRect(checkboxUncheckedBorder, boxTopLeft, boxSize, checkboxCorner, style = Stroke(checkboxStroke))
                                }
                            }
                        }
                    }

                    if (caretOffset != null && caretOffset in cell.start..cell.end) {
                        if (cell.background == null) {
                            drawRect(
                                color = activeCellFill,
                                topLeft = Offset(cellLeft, rowTop),
                                size = Size(cellW, rowH),
                            )
                        }
                        drawRoundRect(
                            color = activeCellStroke,
                            topLeft = Offset(cellLeft + 0.5f, rowTop + 0.5f),
                            size = Size((cellW - 1f).coerceAtLeast(1f), (rowH - 1f).coerceAtLeast(1f)),
                            cornerRadius = activeCellCorner,
                            style = Stroke(width = activeCellStrokeWidth),
                        )
                    }
                }
            }

            if (tableW > 0f) {
                if (row.isDelimiter) {
                    drawLine(
                        color = headerRuleColor,
                        start = Offset(tableLeft, rowBottom),
                        end = Offset(tableRight, rowBottom),
                        strokeWidth = ruleStroke,
                    )
                } else if (!row.isHeader) {
                    drawLine(
                        color = rowRuleColor,
                        start = Offset(tableLeft, rowBottom),
                        end = Offset(tableRight, rowBottom),
                        strokeWidth = ruleStroke,
                    )
                }
            }
        }
    }
}

private fun cellHorizontalBounds(
    layout: TextLayoutResult,
    shown: NoteeShownText?,
    cellStart: Int,
    cellEnd: Int,
    xStart: Float,
    tableLeft: Float,
    tableRight: Float,
): Pair<Float, Float>? {
    val maxLen = layout.layoutInput.text.length
    if (maxLen == 0) return null
    val openPipe = cellStart - 1
    val closePipe = cellEnd
    val openHidden = shown?.isHidden(openPipe) == true
    val closeHidden = shown?.isHidden(closePipe) == true
    if (openHidden && closeHidden) {
        val sOpen = (shown.toShown(openPipe)).coerceIn(0, maxLen)
        val sClose = (shown.toShown(closePipe)).coerceIn(0, maxLen)
        if (sOpen == sClose) return null
    }
    val left = if (openHidden) {
        tableLeft
    } else {
        val idx = (shown?.toShown(openPipe) ?: openPipe).coerceIn(0, maxLen - 1)
        xStart + layout.getBoundingBox(idx).right
    }
    val right = if (closeHidden) {
        tableRight
    } else {
        val idx = (shown?.toShown(closePipe) ?: closePipe).coerceIn(0, maxLen - 1)
        xStart + layout.getBoundingBox(idx).left
    }
    return if (right > left + 0.5f) left to right else null
}

private data class StickyTableHeaderState(
    val headerRow: NoteeEditorTableRowVisual,
    val headerLine: Int,
    val headerTop: Float,
    val headerHeight: Float,
    val lastRowBottom: Float,
    val tableLeftOffset: Float,
    val tableRightOffset: Float,
    val headerText: AnnotatedString,
    val headerLineNumber: Int,
)

// Renders a pinned copy of the active tall table's header line inside the scroll container,
// positioned with graphicsLayer so pointer/wheel scrolling passes directly to the editor below.
@Composable
internal fun EditorTableStickyHeader(
    layoutPairState: State<Pair<TextLayoutResult, NoteeShownText?>?>,
    tables: List<NoteeEditorTableVisual>,
    scrollState: ScrollState,
    noteLineStarts: List<Int>,
    showLineNumbers: Boolean,
    linePadding: Dp,
    editorStyle: TextStyle,
    editorBackground: Color,
    onBackgroundColor: Color,
    lineNumberColor: Color,
    isDark: Boolean,
) {
    val active by remember(layoutPairState, tables, scrollState, noteLineStarts) {
        derivedStateOf {
            val pair = layoutPairState.value ?: return@derivedStateOf null
            val layout = pair.first
            val shown = pair.second
            if (layout.lineCount == 0 || tables.isEmpty()) return@derivedStateOf null
            val maxLen = layout.layoutInput.text.length
            fun toShown(offset: Int): Int = (shown?.toShown(offset) ?: offset).coerceIn(0, maxLen)
            val scrollY = scrollState.value.toFloat()
            for (table in tables) {
                if (table.rows.size < 4) continue
                val headerRow = table.rows.firstOrNull { it.isHeader } ?: continue
                val headerLine = layout.getLineForOffset(toShown(headerRow.lineStart))
                val headerTop = layout.getLineTop(headerLine)
                val headerBottom = layout.getLineBottom(headerLine)
                val headerHeight = headerBottom - headerTop
                if (headerHeight <= 0f) continue
                val lastLine = layout.getLineForOffset(toShown(table.rows.last().lineStart))
                val lastRowBottom = layout.getLineBottom(lastLine)
                if (scrollY > headerTop && scrollY < lastRowBottom - headerHeight * 0.25f) {
                    val lineStart = layout.getLineStart(headerLine)
                    val lineEnd = layout.getLineEnd(headerLine, visibleEnd = true).coerceIn(lineStart, maxLen)
                    val headerText = layout.layoutInput.text.subSequence(lineStart, lineEnd)
                    val search = noteLineStarts.binarySearch(headerLine)
                    val lineNum = (if (search >= 0) search else -search - 2).coerceAtLeast(0) + 1
                    return@derivedStateOf StickyTableHeaderState(
                        headerRow = headerRow,
                        headerLine = headerLine,
                        headerTop = headerTop,
                        headerHeight = headerHeight,
                        lastRowBottom = lastRowBottom,
                        tableLeftOffset = layout.getLineLeft(headerLine),
                        tableRightOffset = layout.getLineRight(headerLine),
                        headerText = headerText,
                        headerLineNumber = lineNum,
                    )
                }
            }
            null
        }
    }

    val sticky = active ?: return
    val density = LocalDensity.current
    val headerBg = onBackgroundColor.copy(alpha = if (isDark) 0.06f else 0.04f)
    val backdrop = editorBackground.copy(alpha = 0.96f)
    val borderColor = onBackgroundColor.copy(alpha = if (isDark) 0.16f else 0.12f)
    val tintAlpha = if (isDark) 0.26f else 0.16f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(with(density) { sticky.headerHeight.toDp() })
            .graphicsLayer {
                translationY = minOf(scrollState.value.toFloat(), sticky.lastRowBottom - sticky.headerHeight)
            }
            .drawBehind {
                val pair = layoutPairState.value ?: return@drawBehind
                val currentLayout = pair.first
                val currentShown = pair.second
                val xStart = linePadding.toPx()
                val tableLeft = xStart + sticky.tableLeftOffset
                val tableRight = xStart + sticky.tableRightOffset
                val tableW = (tableRight - tableLeft).coerceAtLeast(0f)

                drawRect(color = backdrop)
                if (tableW > 0f) {
                    drawRect(
                        color = headerBg,
                        topLeft = Offset(tableLeft, 0f),
                        size = Size(tableW, size.height),
                    )
                }
                for (cell in sticky.headerRow.cells) {
                    val bg = cell.background ?: continue
                    val bounds = cellHorizontalBounds(currentLayout, currentShown, cell.start, cell.end, xStart, tableLeft, tableRight) ?: continue
                    drawRect(
                        color = bg.tint().copy(alpha = tintAlpha),
                        topLeft = Offset(bounds.first, 0f),
                        size = Size(bounds.second - bounds.first, size.height),
                    )
                }
                drawLine(
                    color = borderColor,
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }
            .testTag("editor_table_sticky_header"),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (showLineNumbers) {
            Text(
                text = " ${sticky.headerLineNumber}",
                color = lineNumberColor,
                style = editorStyle,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .wrapContentWidth(Alignment.Start, unbounded = true),
            )
        }
        Text(
            text = sticky.headerText,
            style = editorStyle,
            softWrap = false,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = linePadding),
        )
    }
}
