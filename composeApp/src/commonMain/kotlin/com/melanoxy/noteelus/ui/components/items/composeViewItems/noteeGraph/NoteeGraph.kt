package com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeGraph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun NoteeGraph(
    modifier: Modifier = Modifier,
    noteeGraphUiState: NoteeGraphUiState,
) {
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier.fillMaxWidth()//.padding(DefaultPadding)
    ) {

        Text(
            text = noteeGraphUiState.title,
            style = NoteeStyle().copy(
                fontSize = BigTextSize
            ),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        if(noteeGraphUiState.graphItems.isNotEmpty())
            Canvas(
                modifier = Modifier.fillMaxWidth()
                    //.padding(horizontal = MediumPadding)
                    .height(300.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val basePadding = 40f

                // Find global min/max values
                val xMin = noteeGraphUiState.graphItems.minOf { item -> item.xValues.minOrNull() ?: 0f }
                val xMax = noteeGraphUiState.graphItems.maxOf { item -> item.xValues.maxOrNull() ?: 0f }
                val yMin = noteeGraphUiState.graphItems.minOf { item -> item.yValues.minOrNull() ?: 0f }
                val yMax = noteeGraphUiState.graphItems.maxOf { item -> item.yValues.maxOrNull() ?: 0f }

                // Calculate nice grid intervals
                val (yGridStart, yGridEnd, yGridStep) = calculateNiceScale(yMin, yMax)
                val (xGridStart, xGridEnd, xGridStep) = calculateNiceScale(xMin, xMax)

                // Calculate maximum label widths
                val xUnitLabel = noteeGraphUiState.graphItems.firstOrNull()?.xUnitLabel ?: ""
                val yUnitLabel = noteeGraphUiState.graphItems.firstOrNull()?.yUnitLabel ?: ""

                var maxYLabelWidth = 0f
                var y = yGridStart
                while (y <= yGridEnd) {
                    val yLabel = textMeasurer.measure(
                        text = "${(y * 10).roundToInt() / 10f}$yUnitLabel",
                        style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Right)
                    )
                    maxYLabelWidth = maxOf(maxYLabelWidth, yLabel.size.width.toFloat())
                    y += yGridStep
                }

                var maxXLabelHeight = 0f
                var x = xGridStart
                while (x <= xGridEnd) {
                    val xLabel = textMeasurer.measure(
                        text = "${(x * 10).roundToInt() / 10f}$xUnitLabel",
                        style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center)
                    )
                    maxXLabelHeight = maxOf(maxXLabelHeight, xLabel.size.height.toFloat())
                    x += xGridStep
                }

                // Calculate dynamic padding with better centering
                val leftPadding = maxYLabelWidth + basePadding * 1.5f
                val bottomPadding = maxXLabelHeight + basePadding
                val topPadding = basePadding / 2  // Reduced top padding for better vertical balance
                val rightPadding = basePadding  // Keeping some right padding for visual balance

                // Calculate scales with dynamic padding
                val xScale = (canvasWidth - (leftPadding + rightPadding)) / (xGridEnd - xGridStart)
                val yScale = (canvasHeight - (topPadding + bottomPadding)) / (yGridEnd - yGridStart)

                // Draw grid lines with dynamic padding
                drawGridLines(
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    basePadding = basePadding,
                    leftPadding = leftPadding,
                    rightPadding = rightPadding,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    xGridStart = xGridStart,
                    xGridEnd = xGridEnd,
                    xGridStep = xGridStep,
                    yGridStart = yGridStart,
                    yGridEnd = yGridEnd,
                    yGridStep = yGridStep,
                    xScale = xScale,
                    yScale = yScale,
                    textMeasurer = textMeasurer,
                    xUnitLabel = xUnitLabel,
                    yUnitLabel = yUnitLabel
                )

                // Draw data lines with adjusted padding
                noteeGraphUiState.graphItems.forEach { item ->
                    val points = item.xValues.zip(item.yValues).map { (x, y) ->
                        Offset(
                            x = leftPadding + (x - xGridStart) * xScale,
                            y = canvasHeight - (bottomPadding + (y - yGridStart) * yScale)
                        )
                    }

                    // Draw line
                    drawLines(points, item.color)

                    // Draw points
                    points.forEach { point ->
                        drawCircle(
                            color = item.color,
                            radius = 8f,
                            center = point
                        )
                    }
                }
            }

        // Legend
        Row(
            modifier = Modifier.fillMaxWidth()/*.padding(top = BigPadding * 2)*/,
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            noteeGraphUiState.graphItems.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Box(
                        modifier = Modifier.size(16.dp).background(
                            color = item.color,
                            shape = RoundedCornerShape(4.dp)
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = item.label,
                        style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawGridLines(
    canvasWidth: Float,
    canvasHeight: Float,
    basePadding: Float,
    leftPadding: Float,
    rightPadding: Float,
    topPadding: Float,
    bottomPadding: Float,
    xGridStart: Float,
    xGridEnd: Float,
    xGridStep: Float,
    yGridStart: Float,
    yGridEnd: Float,
    yGridStep: Float,
    xScale: Float,
    yScale: Float,
    textMeasurer: TextMeasurer,
    xUnitLabel: String,
    yUnitLabel: String
) {
    val gridColor = Color.LightGray

    // Vertical grid lines
    var x = xGridStart
    while (x <= xGridEnd) {
        val xPos = leftPadding + (x - xGridStart) * xScale

        drawLine(
            color = gridColor,
            start = Offset(xPos, topPadding),
            end = Offset(xPos, canvasHeight - bottomPadding),
            strokeWidth = 1f
        )

        // X-axis labels
        val xLabel = textMeasurer.measure(
            text = "${(x * 10).roundToInt() / 10f}$xUnitLabel",
            style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center)
        )
        drawText(
            textLayoutResult = xLabel,
            color = Color.Black,
            topLeft = Offset(
                xPos - xLabel.size.width / 2,
                canvasHeight - bottomPadding + 10
            )
        )

        x += xGridStep
    }

    // Horizontal grid lines
    var y = yGridStart
    while (y <= yGridEnd) {
        val yPos = canvasHeight - (bottomPadding + (y - yGridStart) * yScale)
        drawLine(
            color = gridColor,
            start = Offset(leftPadding, yPos),
            end = Offset(canvasWidth - rightPadding, yPos),
            strokeWidth = 1f
        )

        // Y-axis labels
        val yLabel = textMeasurer.measure(
            text = "${(y * 10).roundToInt() / 10f}$yUnitLabel",
            style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Right)
        )
        drawText(
            textLayoutResult = yLabel,
            color = Color.Black,
            topLeft = Offset(
                leftPadding - yLabel.size.width - basePadding/2,
                yPos - yLabel.size.height / 2
            )
        )

        y += yGridStep
    }
}

private fun calculateNiceScale(min: Float, max: Float): Triple<Float, Float, Float> {
    val range = niceNumber(max - min, false)
    val step = niceNumber(range / (MAX_TICKS - 1), true)
    val gridStart = floor(min / step) * step
    val gridEnd = ceil(max / step) * step
    return Triple(gridStart, gridEnd, step)
}

private fun niceNumber(range: Float, round: Boolean): Float {
    val exponent = floor(log10(range)).toInt()
    val fraction = range / (10.0f.pow(exponent))
    val niceFraction = if (round) {
        when {
            fraction < 1.5f -> 1f
            fraction < 3f -> 2f
            fraction < 7f -> 5f
            else -> 10f
        }
    } else {
        when {
            fraction <= 1f -> 1f
            fraction <= 2f -> 2f
            fraction <= 5f -> 5f
            else -> 10f
        }
    }
    return niceFraction * 10.0f.pow(exponent)
}

private fun DrawScope.drawLines(points: List<Offset>, color: Color) {
    val linePath = Path().apply {
        points.forEachIndexed { index, point ->
            if (index == 0) {
                moveTo(point.x, point.y)
            } else {
                lineTo(point.x, point.y)
            }
        }
    }

    drawPath(
        path = linePath,
        color = color,
        style = Stroke(
            width = 4f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private const val MAX_TICKS = 10