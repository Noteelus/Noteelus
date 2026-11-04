package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.SpaceBetween
import androidx.compose.foundation.layout.Arrangement.SpaceEvenly
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp


@Composable
fun VerticalGrid(
    modifier: Modifier = Modifier,
    columns: Int,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    minSize: Dp = 24.dp,
    gridLineColor: Color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f),
    gridLineThickness: Dp = 1.dp,
    gridPadding: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    var rowCount by remember { mutableStateOf(0) }
    var columnWidths by remember { mutableStateOf(listOf<Float>()) }
    var columnPositions by remember { mutableStateOf(listOf<Float>()) }

    Box(modifier = modifier) {
        Layout(
            content = content
        ) { measurables, constraints ->
            val rows = (measurables.size + columns - 1) / columns
            rowCount = rows

            val gridLineWidthPx = gridLineThickness.roundToPx()
            val paddingPx = gridPadding.roundToPx()

            // Calculate item width based on arrangement. With less room than the padding and the
            // lines need, as in the drawer of a phone on its side with the keyboard up, the items
            // shrink to nothing: a negative size would crash the app
            val itemWidth = when (horizontalArrangement) {
                Arrangement.SpaceEvenly, Arrangement.SpaceBetween ->
                    (constraints.maxWidth - paddingPx * 2) / columns
                else -> maxOf((constraints.maxWidth - paddingPx * 2) / columns, minSize.roundToPx())
            }.coerceAtLeast(0)

            val itemHeight = if (rows > 0) {
                ((constraints.maxHeight - (rows - 1) * gridLineWidthPx - paddingPx * 2) / rows).coerceAtLeast(0)
            } else 0

            val totalWidth = when (horizontalArrangement) {
                Arrangement.SpaceEvenly, Arrangement.SpaceBetween -> constraints.maxWidth
                else -> minOf(columns * itemWidth + paddingPx * 2, constraints.maxWidth)
            }

            val placeables = measurables.map { measurable ->
                measurable.measure(
                    Constraints(
                        maxWidth = itemWidth,
                        maxHeight = itemHeight,
                        minWidth = 0,
                        minHeight = 0
                    )
                )
            }

            val totalHeight = rows * itemHeight + (rows - 1) * gridLineWidthPx + paddingPx * 2

            // Calculate horizontal spacing
            val horizontalSpacing = when (horizontalArrangement) {
                Arrangement.SpaceBetween ->
                    if (columns > 1) (constraints.maxWidth - columns * itemWidth) / (columns - 1)
                    else 0
                Arrangement.SpaceEvenly ->
                    if (columns > 0) (constraints.maxWidth - columns * itemWidth) / (columns + 1)
                    else 0
                else -> 0
            }

            // Store column widths and positions for the Canvas
            val positions = mutableListOf<Float>()
            var xPos = paddingPx.toFloat()

            if (horizontalArrangement == Arrangement.SpaceEvenly) {
                xPos += horizontalSpacing
            }

            repeat(columns) {
                positions.add(xPos)
                xPos += itemWidth + horizontalSpacing
            }

            columnPositions = positions
            columnWidths = List(columns) { itemWidth.toFloat() }

            layout(totalWidth, totalHeight) {
                var xPosition = paddingPx
                var yPosition = paddingPx

                if (horizontalArrangement == Arrangement.SpaceEvenly) {
                    xPosition += horizontalSpacing.toInt()
                }

                placeables.forEachIndexed { index, placeable ->
                    val itemX = xPosition + (itemWidth - placeable.width) / 2
                    val itemY = yPosition + (itemHeight - placeable.height) / 2

                    placeable.placeRelative(itemX, itemY)

                    xPosition += itemWidth + horizontalSpacing.toInt()

                    if ((index + 1) % columns == 0) {
                        xPosition = if (horizontalArrangement == Arrangement.SpaceEvenly) {
                            paddingPx + horizontalSpacing.toInt()
                        } else {
                            paddingPx
                        }
                        yPosition += itemHeight + gridLineWidthPx
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier.matchParentSize()
        ) {
            val gridLineWidthPx = gridLineThickness.toPx()
            val paddingPx = gridPadding.toPx()
            val rowHeight = (size.height - paddingPx * 2) / rowCount

            // Draw horizontal lines between rows
            for (i in 1 until rowCount) {
                val y = paddingPx + i * rowHeight
                drawLine(
                    color = gridLineColor,
                    start = Offset(paddingPx, y),
                    end = Offset(size.width - paddingPx, y),
                    strokeWidth = gridLineWidthPx
                )
            }

            // Draw vertical lines between columns
            columnPositions.drop(1).forEach { x ->
                drawLine(
                    color = gridLineColor,
                    start = Offset(x - gridLineWidthPx / 2, paddingPx),
                    end = Offset(x - gridLineWidthPx / 2, size.height - paddingPx),
                    strokeWidth = gridLineWidthPx
                )
            }
        }
    }
}