package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteeGraph(
    modifier: Modifier = Modifier,
    noteeGraphUiState: NoteeGraphUiState,
) {
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier.fillMaxWidth()
    ) {

        Text(
            text = noteeGraphUiState.title,
            style = NoteeStyle().copy(
                fontSize = BigTextSize,
                lineHeight = BigTextSize * 1.2
            ),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        // Why a part of the graph is not drawn, one chip each
        noteeGraphUiState.chips.forEach { chip ->
            Text(
                text = stringResource(chip.text, *chip.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = PhoenixRedColor,
                    fontSize = SmallTextSize,
                    fontWeight = FontWeight.Normal
                ),
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .padding(top = MediumPadding)
                    .background(PhoenixRedColor.copy(alpha = 0.08f), RoundedCornerShape(CornerShapeInSize))
                    .padding(horizontal = MediumPadding, vertical = MediumPadding / 2)
            )
        }

        val isPie = noteeGraphUiState.graphType == "pie"
        val isBar = noteeGraphUiState.graphType == "bar"
        // A pie is drawn from its first item alone
        val slices = if (isPie) noteeGraphUiState.graphItems.firstOrNull()?.yValues.orEmpty() else emptyList()

        if (isPie) {
            if (slices.isNotEmpty())
                Canvas(modifier = Modifier.fillMaxWidth().height(noteeGraphUiState.height.dp).padding(MediumPadding)) {
                    drawPie(slices, noteeGraphUiState.sliceColors)
                }
        } else if(noteeGraphUiState.graphItems.isNotEmpty()) {
            val gridColor = Notee.colors.chartGrid
            val labelColor = Notee.colors.chartLabel
            Canvas(
                // A label too wide for its room is cut at the edge of the graph
                modifier = Modifier.fillMaxWidth()
                    .height(noteeGraphUiState.height.dp)
                    .align(Alignment.CenterHorizontally)
                    .clipToBounds()
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val basePadding = 40f

                // Calculate nice grid intervals, from the values of all the series. Points that each
                // have a label get a tick each
                // Bars stand on 0, which the axis then holds
                val yAxis = graphAxis(
                    noteeGraphUiState.graphItems.flatMap { item -> item.yValues } + if (isBar) listOf(0.0) else emptyList(),
                    maxTicks = graphTicksFor(noteeGraphUiState.height.toFloat()),
                )
                val xAxis = (noteeGraphUiState.xLabels?.let { graphLabelAxis(it.size) }
                    ?: graphAxis(noteeGraphUiState.graphItems.flatMap { item -> item.xValues }))
                    .let { axis -> if (isBar) axis.withRoomForBars() else axis }

                // Calculate maximum label widths
                val xUnitLabel = noteeGraphUiState.graphItems.firstOrNull()?.xUnitLabel ?: ""
                val yUnitLabel = noteeGraphUiState.graphItems.firstOrNull()?.yUnitLabel ?: ""
                val xLabels = noteeGraphUiState.xLabels
                    ?: xAxis.ticks.map { x -> "${graphTickLabel(x, xAxis.step)}$xUnitLabel" }

                var maxYLabelWidth = 0f
                yAxis.ticks.forEach { y ->
                    val yLabel = textMeasurer.measure(
                        text = "${graphTickLabel(y, yAxis.step)}$yUnitLabel",
                        style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Right)
                    )
                    maxYLabelWidth = maxOf(maxYLabelWidth, yLabel.size.width.toFloat())
                }

                var maxXLabelHeight = 0f
                var maxXLabelWidth = 0f
                xLabels.forEach { label ->
                    val xLabel = textMeasurer.measure(
                        text = label,
                        style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center)
                    )
                    maxXLabelHeight = maxOf(maxXLabelHeight, xLabel.size.height.toFloat())
                    maxXLabelWidth = maxOf(maxXLabelWidth, xLabel.size.width.toFloat())
                }

                // Calculate dynamic padding with better centering
                val (leftPadding, rightPadding) = graphLabelRoom(
                    width = canvasWidth,
                    left = maxYLabelWidth + basePadding * 1.5f,
                    // Keeping some right padding for visual balance, and room for half the last x label
                    right = maxOf(basePadding, maxXLabelWidth / 2)
                )
                val topPadding = basePadding / 2  // Reduced top padding for better vertical balance

                // Calculate scales with dynamic padding
                val xScale = (canvasWidth - (leftPadding + rightPadding)) / (xAxis.end - xAxis.start)
                val tickGap = (xAxis.step * xScale).toFloat()

                // Labels of the x axis too wide for their ticks are written on fewer of them, with
                // half a line of space between two...
                var xLabelEvery = graphLabelEvery(
                    tickGap = tickGap,
                    labelWidth = maxXLabelWidth + maxXLabelHeight / 2
                )
                // ... except the few categories of a graph: each keeps its label, on two lines and
                // in smaller letters when its words fit, slanted on one line when a word does not:
                // a word is never broken in two
                var xLabelWidth: Float? = null
                var xLabelSize = 12.sp
                var isXLabelSlanted = false
                if (xLabelEvery > 1 && noteeGraphUiState.xLabels != null && xLabels.size <= MAX_WRAPPED_LABELS) {
                    xLabelEvery = 1
                    val room = tickGap * 0.92f
                    fun longestWord(size: TextUnit) = xLabels.flatMap { it.split(' ') }.maxOfOrNull { word ->
                        textMeasurer.measure(word, TextStyle(fontSize = size)).size.width
                    } ?: 0
                    when {
                        longestWord(12.sp) <= room -> xLabelWidth = room
                        longestWord(10.sp) <= room -> { xLabelWidth = room; xLabelSize = 10.sp }
                        else -> { isXLabelSlanted = true; xLabelWidth = SLANTED_LABEL_LENGTH.dp.toPx(); xLabelSize = 10.sp }
                    }
                    maxXLabelHeight = xLabels.maxOf { label ->
                        val measured = textMeasurer.measureXLabel(label, xLabelWidth, xLabelSize, isXLabelSlanted).size
                        if (isXLabelSlanted) measured.width * SLANT_SIN + measured.height * SLANT_COS else measured.height.toFloat()
                    }
                }
                val bottomPadding = maxXLabelHeight + basePadding
                val yScale = (canvasHeight - (topPadding + bottomPadding)) / (yAxis.end - yAxis.start)

                // Draw grid lines with dynamic padding
                drawGridLines(
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    basePadding = basePadding,
                    leftPadding = leftPadding,
                    rightPadding = rightPadding,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    xAxis = xAxis,
                    yAxis = yAxis,
                    xScale = xScale,
                    yScale = yScale,
                    xLabelEvery = xLabelEvery,
                    xLabelWidth = xLabelWidth,
                    xLabelSize = xLabelSize,
                    isXLabelSlanted = isXLabelSlanted,
                    textMeasurer = textMeasurer,
                    xLabels = xLabels,
                    yUnitLabel = yUnitLabel,
                    gridColor = gridColor,
                    labelColor = labelColor
                )

                // Draw data lines with adjusted padding
                noteeGraphUiState.graphItems.forEachIndexed { rank, item ->
                    if (isBar) {
                        // The bars of a group stand side by side, in 80% of the step between two labels
                        val barWidth = (BAR_GROUP_WIDTH * xScale / noteeGraphUiState.graphItems.size).toFloat()
                        val zero = (canvasHeight - (bottomPadding + (0 - yAxis.start) * yScale)).toFloat()
                        graphPoints(item.xValues, item.yValues).forEach { (x, y) ->
                            val top = (canvasHeight - (bottomPadding + (y - yAxis.start) * yScale)).toFloat()
                            drawRect(
                                color = item.color,
                                topLeft = Offset(
                                    x = (leftPadding + (x - xAxis.start) * xScale - BAR_GROUP_WIDTH * xScale / 2).toFloat() + rank * barWidth,
                                    y = minOf(top, zero)
                                ),
                                size = Size(barWidth, abs(top - zero))
                            )
                        }
                        return@forEachIndexed
                    }
                    val points = graphPoints(item.xValues, item.yValues).map { (x, y) ->
                        Offset(
                            x = (leftPadding + (x - xAxis.start) * xScale).toFloat(),
                            y = (canvasHeight - (bottomPadding + (y - yAxis.start) * yScale)).toFloat()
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
        }

        // Legend: a colour for each series, or for each slice of a pie
        val legend = if (isPie) slices.mapIndexedNotNull { index, slice ->
            if (slice > 0) noteeGraphUiState.sliceColors.getOrNull(index)?.let { it to noteeGraphUiState.xLabels?.getOrNull(index).orEmpty() } else null
        } else noteeGraphUiState.graphItems.map { item -> item.color to item.label }
        // Entries that do not fit on one line go to the next, whole: a narrow pane squeezed the last
        // one into a column of letters
        // Colours that name nothing say nothing: no legend then
        if (legend.any { (_, label) -> label.isNotEmpty() }) FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            legend.forEach { (color, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Box(
                        modifier = Modifier.size(16.dp).background(
                            color = color,
                            shape = RoundedCornerShape(4.dp)
                        )
                    )
                    // A series of no name shows its colour alone
                    if (label.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = label,
                            style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                        )
                    }
                }
            }
        }
    }
}

// The slices of a pie, clockwise from the top, each as wide as its share of the numbers above 0.
// A number that is no more than 0 gets no slice
private fun DrawScope.drawPie(slices: List<Double>, colors: List<Color>) {
    val total = slices.filter { it > 0 }.sum()
    if (!(total > 0) || !total.isFinite()) return
    val diameter = minOf(size.width, size.height)
    val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
    var start = -90f
    slices.forEachIndexed { index, slice ->
        if (slice <= 0) return@forEachIndexed
        val sweep = (slice / total * 360).toFloat()
        drawArc(
            color = colors.getOrElse(index) { Color.Gray },
            startAngle = start,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = Size(diameter, diameter)
        )
        start += sweep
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
    xAxis: GraphAxis,
    yAxis: GraphAxis,
    xScale: Double,
    yScale: Double,
    xLabelEvery: Int,
    xLabelWidth: Float?,
    xLabelSize: TextUnit,
    isXLabelSlanted: Boolean,
    textMeasurer: TextMeasurer,
    xLabels: List<String>,
    yUnitLabel: String,
    gridColor: Color,
    labelColor: Color,
) {
    // Vertical grid lines
    xAxis.ticks.forEachIndexed { index, x ->
        val xPos = (leftPadding + (x - xAxis.start) * xScale).toFloat()

        drawLine(
            color = gridColor,
            start = Offset(xPos, topPadding),
            end = Offset(xPos, canvasHeight - bottomPadding),
            strokeWidth = 1f
        )

        // X-axis labels, on the ticks they have room for
        if (index % xLabelEvery != 0) return@forEachIndexed
        val xLabel = textMeasurer.measureXLabel(xLabels.getOrElse(index) { "" }, xLabelWidth, xLabelSize, isXLabelSlanted)
        if (isXLabelSlanted) {
            // Its end at the tick, the label runs down to the left
            val top = canvasHeight - bottomPadding + 10
            rotate(-SLANT_DEGREES, pivot = Offset(xPos, top)) {
                drawText(
                    textLayoutResult = xLabel,
                    color = labelColor,
                    topLeft = Offset(xPos - xLabel.size.width, top - xLabel.size.height / 2),
                )
            }
            return@forEachIndexed
        }
        drawText(
            textLayoutResult = xLabel,
            color = labelColor,
            topLeft = Offset(
                xPos - xLabel.size.width / 2,
                canvasHeight - bottomPadding + 10
            )
        )
    }

    // Horizontal grid lines
    yAxis.ticks.forEach { y ->
        val yPos = (canvasHeight - (bottomPadding + (y - yAxis.start) * yScale)).toFloat()
        drawLine(
            color = gridColor,
            start = Offset(leftPadding, yPos),
            end = Offset(canvasWidth - rightPadding, yPos),
            strokeWidth = 1f
        )

        // Y-axis labels. One too wide for the room left of the plot ends with … rather than lose
        // its first digits at the edge
        val yLabel = textMeasurer.measure(
            text = "${graphTickLabel(y, yAxis.step)}$yUnitLabel",
            style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Right),
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = (leftPadding - basePadding / 2).toInt().coerceAtLeast(0))
        )
        drawText(
            textLayoutResult = yLabel,
            color = labelColor,
            topLeft = Offset(
                leftPadding - yLabel.size.width - basePadding/2,
                yPos - yLabel.size.height / 2
            )
        )
    }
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

// The width of a group of bars, in steps between two labels
internal const val BAR_GROUP_WIDTH = 0.8


// How many categories a graph writes each of on two lines rather than dropping some
private const val MAX_WRAPPED_LABELS = 8

// A slanted label: how steep, and how long at most before it ends with …
private const val SLANT_DEGREES = 40f
private const val SLANTED_LABEL_LENGTH = 72
private val SLANT_SIN = kotlin.math.sin(SLANT_DEGREES * kotlin.math.PI.toFloat() / 180f)
private val SLANT_COS = kotlin.math.cos(SLANT_DEGREES * kotlin.math.PI.toFloat() / 180f)

// A label of the x axis: on one line, or, in a room of this width, on two at most, or slanted on
// one, cut with … after
private fun TextMeasurer.measureXLabel(text: String, width: Float?, size: TextUnit, isSlanted: Boolean = false): TextLayoutResult =
    if (width == null) {
        measure(text = text, style = TextStyle(fontSize = size, textAlign = TextAlign.Center))
    } else {
        measure(
            text = text,
            style = TextStyle(fontSize = size, textAlign = TextAlign.Center),
            overflow = TextOverflow.Ellipsis,
            maxLines = if (isSlanted) 1 else 2,
            softWrap = !isSlanted,
            constraints = Constraints(maxWidth = width.toInt()),
        )
    }
