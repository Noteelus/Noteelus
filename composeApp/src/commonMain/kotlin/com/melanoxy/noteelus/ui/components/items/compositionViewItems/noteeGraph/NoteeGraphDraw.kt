package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Snapshot of the computed plot coordinates used both for drawing and for pointer hit-testing
internal data class CartesianPlotGeometry(
    val leftPadding: Float,
    val rightPadding: Float,
    val topPadding: Float,
    val bottomPadding: Float,
    val xAxis: GraphAxis,
    val yAxis: GraphAxis,
    val xScale: Double,
    val yScale: Double,
    val baselineY: Float,
    val xLabels: List<String>,
    val yUnitLabel: String,
    val xUnitLabel: String,
    val xLabelEvery: Int,
    val xLabelWidth: Float?,
    val xLabelSize: TextUnit,
    val isXLabelSlanted: Boolean,
) {
    fun xToPx(x: Double): Float = (leftPadding + (x - xAxis.start) * xScale).toFloat()
    fun yToPx(y: Double, canvasHeight: Float): Float = (canvasHeight - (bottomPadding + (y - yAxis.start) * yScale)).toFloat()
}

// Describes one active slice in a donut chart for both drawing and hit-testing
internal data class DonutSliceArc(
    val sourceIndex: Int,
    val value: Double,
    val share: Double,
    val color: Color,
    val label: String,
    val startAngle: Float,
    val sweepAngle: Float,
)

// Builds a Fritsch-Carlson monotone cubic Hermite spline passing through every point without
// overshooting local extrema. Falls back cleanly to straight segments if x is not strictly increasing.
internal fun buildMonotoneCubicPath(points: List<Offset>): Path {
    val path = Path()
    val n = points.size
    if (n == 0) return path
    path.moveTo(points[0].x, points[0].y)
    if (n == 1) return path
    if (n == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }
    val strictlyIncreasing = (0 until n - 1).all { i -> points[i + 1].x > points[i].x + 1e-3f }
    if (!strictlyIncreasing) {
        for (i in 1 until n) path.lineTo(points[i].x, points[i].y)
        return path
    }

    val dx = FloatArray(n - 1) { i -> points[i + 1].x - points[i].x }
    val slope = FloatArray(n - 1) { i -> (points[i + 1].y - points[i].y) / dx[i] }
    val tangent = FloatArray(n)
    tangent[0] = slope[0]
    tangent[n - 1] = slope[n - 2]

    for (i in 1 until n - 1) {
        val prev = slope[i - 1]
        val next = slope[i]
        if (prev * next <= 0f) {
            tangent[i] = 0f
        } else {
            val w1 = 2f * dx[i] + dx[i - 1]
            val w2 = dx[i] + 2f * dx[i - 1]
            tangent[i] = (w1 + w2) / (w1 / prev + w2 / next)
        }
    }

    for (i in 0 until n - 1) {
        val d = slope[i]
        if (abs(d) < 1e-6f) {
            tangent[i] = 0f
            tangent[i + 1] = 0f
        } else {
            val a = tangent[i] / d
            val b = tangent[i + 1] / d
            val magSq = a * a + b * b
            if (magSq > 9f) {
                val tau = 3f / sqrt(magSq)
                tangent[i] = tau * a * d
                tangent[i + 1] = tau * b * d
            }
        }
    }

    for (i in 0 until n - 1) {
        val step = dx[i] / 3f
        val p0 = points[i]
        val p1 = points[i + 1]
        path.cubicTo(
            p0.x + step,
            p0.y + tangent[i] * step,
            p1.x - step,
            p1.y - tangent[i + 1] * step,
            p1.x,
            p1.y,
        )
    }
    return path
}

// Clean horizontal dashed guide lines, solid zero/baseline axis, crisp bottom tick notches,
// and tabular Inter axis labels (no heavy wireframe cage)
internal fun DrawScope.drawGraphGrid(
    geometry: CartesianPlotGeometry,
    isBar: Boolean,
    textMeasurer: TextMeasurer,
    palette: NoteeGraphPalette,
    fontFamily: FontFamily,
    fontFeatures: String?,
) {
    val plotLeft = geometry.leftPadding
    val plotRight = size.width - geometry.rightPadding
    val plotBottom = size.height - geometry.bottomPadding
    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
    val zeroInRange = 0.0 >= geometry.yAxis.start - geometry.yAxis.step * 1e-4 &&
        0.0 <= geometry.yAxis.end + geometry.yAxis.step * 1e-4

    // Horizontal guide lines + Y labels
    geometry.yAxis.ticks.forEachIndexed { idx, y ->
        val yPos = geometry.yToPx(y, size.height)
        val isBaseline = if (zeroInRange) abs(y) <= geometry.yAxis.step * 1e-4 else idx == 0

        drawLine(
            color = if (isBaseline) palette.baseline else palette.gridLine,
            start = Offset(plotLeft, yPos),
            end = Offset(plotRight, yPos),
            strokeWidth = if (isBaseline) 1.25.dp.toPx() else 1.dp.toPx(),
            pathEffect = if (isBaseline) null else dashEffect,
        )

        val labelLeftMargin = 10.dp.toPx()
        val yLabelGap = 10.dp.toPx()
        val yLabel = textMeasurer.measure(
            text = "${graphTickLabel(y, geometry.yAxis.step)}${geometry.yUnitLabel}",
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                textAlign = TextAlign.Right,
                fontFeatureSettings = fontFeatures,
            ),
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = (plotLeft - yLabelGap - labelLeftMargin).toInt().coerceAtLeast(0)),
        )
        drawText(
            textLayoutResult = yLabel,
            color = palette.axisLabel,
            topLeft = Offset(
                (plotLeft - yLabel.size.width - yLabelGap).coerceAtLeast(labelLeftMargin),
                yPos - yLabel.size.height / 2f,
            ),
        )
    }

    // If zero falls strictly between ticks, still anchor bars/curves with a crisp zero line
    if (zeroInRange && geometry.yAxis.ticks.none { abs(it) <= geometry.yAxis.step * 1e-4 }) {
        val zeroY = geometry.yToPx(0.0, size.height)
        drawLine(
            color = palette.baseline,
            start = Offset(plotLeft, zeroY),
            end = Offset(plotRight, zeroY),
            strokeWidth = 1.25.dp.toPx(),
        )
    }

    // Subtle bottom tick notches (line charts only — bars visually anchor their own categories) + X labels
    val tickLength = 4.dp.toPx()
    val labelTop = plotBottom + 8.dp.toPx()
    geometry.xAxis.ticks.forEachIndexed { index, x ->
        val xPos = geometry.xToPx(x)
        if (index % geometry.xLabelEvery != 0) return@forEachIndexed

        if (!isBar) {
            drawLine(
                color = palette.tickMark,
                start = Offset(xPos, plotBottom),
                end = Offset(xPos, plotBottom + tickLength),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        val labelText = geometry.xLabels.getOrElse(index) { "" }
        if (labelText.isEmpty()) return@forEachIndexed
        val xLabel = textMeasurer.measureGraphXLabel(
            text = labelText,
            width = geometry.xLabelWidth,
            size = geometry.xLabelSize,
            isSlanted = geometry.isXLabelSlanted,
            fontFamily = fontFamily,
            fontFeatures = fontFeatures,
        )
        if (geometry.isXLabelSlanted) {
            rotate(-SLANT_DEGREES, pivot = Offset(xPos, labelTop)) {
                drawText(
                    textLayoutResult = xLabel,
                    color = palette.axisLabel,
                    topLeft = Offset(xPos - xLabel.size.width, labelTop - xLabel.size.height / 2f),
                )
            }
        } else {
            drawText(
                textLayoutResult = xLabel,
                color = palette.axisLabel,
                topLeft = Offset(xPos - xLabel.size.width / 2f, labelTop),
            )
        }
    }
}

// Sculpted multi-series bars: rounded leading corners, inter-bar gaps, soft colored drop shadow /
// glow, refined 3-stop vertical gradient, and clipped specular bevel rim
internal fun DrawScope.drawSculptedBars(
    items: List<NoteeGraphItem>,
    geometry: CartesianPlotGeometry,
    palette: NoteeGraphPalette,
    hoveredCategoryX: Double?,
    hoveredSeriesIndex: Int?,
) {
    val seriesCount = items.size.coerceAtLeast(1)
    val zeroY = geometry.yToPx(0.0, size.height)
    val groupAvailWidth = (BAR_GROUP_WIDTH * geometry.xScale).toFloat().coerceAtLeast(2f)
    val rawSlot = groupAvailWidth / seriesCount
    val barGap = if (seriesCount > 1) minOf(4.dp.toPx(), rawSlot * 0.18f) else 0f
    val maxBarWidth = 52.dp.toPx()
    val barWidth = (rawSlot - barGap).coerceIn(2f, maxBarWidth)
    val actualGroupWidth = seriesCount * barWidth + (seriesCount - 1) * barGap

    // Soft hover spotlight column behind the hovered category
    if (hoveredCategoryX != null) {
        val cx = geometry.xToPx(hoveredCategoryX)
        val bandPad = minOf(10.dp.toPx(), (geometry.xScale.toFloat() - actualGroupWidth).coerceAtLeast(0f) * 0.35f)
        val bandWidth = actualGroupWidth + bandPad * 2f
        drawRoundRect(
            color = palette.hoverBand,
            topLeft = Offset(cx - bandWidth / 2f, geometry.topPadding - 4.dp.toPx()),
            size = Size(bandWidth, (size.height - geometry.bottomPadding - geometry.topPadding + 4.dp.toPx()).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
    }

    items.forEachIndexed { rank, item ->
        val seriesDimmed = hoveredSeriesIndex != null && hoveredSeriesIndex != rank
        graphPoints(item.xValues, item.yValues).forEach { (x, y) ->
            val topY = geometry.yToPx(y, size.height)
            val barHeight = abs(topY - zeroY)
            if (barHeight < 0.5f) return@forEach

            val isPositive = topY <= zeroY
            val barTop = minOf(topY, zeroY)
            val barBottom = maxOf(topY, zeroY)
            val cx = geometry.xToPx(x)
            val barLeft = cx - actualGroupWidth / 2f + rank * (barWidth + barGap)

            val isHoveredCat = hoveredCategoryX != null && abs(x - hoveredCategoryX) <= geometry.xAxis.step * 0.25
            val isHoveredBar = (isHoveredCat && !seriesDimmed) || hoveredSeriesIndex == rank
            val alpha = when {
                seriesDimmed -> 0.28f
                hoveredCategoryX != null && !isHoveredCat -> 0.58f
                else -> 1f
            }

            val corner = minOf(7.dp.toPx(), barWidth * 0.36f, barHeight * 0.48f).coerceAtLeast(0f)
            val topCorner = if (isPositive) CornerRadius(corner, corner) else CornerRadius.Zero
            val bottomCorner = if (isPositive) CornerRadius.Zero else CornerRadius(corner, corner)
            val roundRect = RoundRect(
                left = barLeft,
                top = barTop,
                right = barLeft + barWidth,
                bottom = barBottom,
                topLeftCornerRadius = topCorner,
                topRightCornerRadius = topCorner,
                bottomRightCornerRadius = bottomCorner,
                bottomLeftCornerRadius = bottomCorner,
            )
            val barPath = Path().apply { addRoundRect(roundRect) }

            // 1. Feathered ambient glow (dark) / subtle soft elevation (light), strictly flush at zero
            if (barHeight > 3.dp.toPx()) {
                val layers = if (palette.isDark) {
                    listOf(
                        Triple(1.2.dp.toPx(), 0.14f, 0f),
                        Triple(2.8.dp.toPx(), 0.06f, 0f),
                    )
                } else {
                    listOf(
                        Triple(0.8.dp.toPx(), 0.07f, 1.dp.toPx()),
                        Triple(2.0.dp.toPx(), 0.035f, 2.dp.toPx()),
                    )
                }
                layers.forEach { (spread, baseAlpha, yShift) ->
                    val boost = if (isHoveredBar) 1.45f else 1f
                    val shadowRect = RoundRect(
                        left = barLeft - spread,
                        top = if (isPositive) barTop + (if (palette.isDark) -spread * 0.5f else yShift) else barTop,
                        right = barLeft + barWidth + spread,
                        bottom = if (isPositive) barBottom else barBottom + (if (palette.isDark) spread * 0.5f else yShift),
                        topLeftCornerRadius = if (isPositive) CornerRadius(corner + spread * 0.5f) else CornerRadius.Zero,
                        topRightCornerRadius = if (isPositive) CornerRadius(corner + spread * 0.5f) else CornerRadius.Zero,
                        bottomRightCornerRadius = if (isPositive) CornerRadius.Zero else CornerRadius(corner + spread * 0.5f),
                        bottomLeftCornerRadius = if (isPositive) CornerRadius.Zero else CornerRadius(corner + spread * 0.5f),
                    )
                    drawPath(
                        path = Path().apply { addRoundRect(shadowRect) },
                        color = item.color.copy(alpha = (baseAlpha * boost * alpha).coerceAtMost(0.45f)),
                    )
                }
            }

            // 2. Sculpted 3-stop vertical gradient (subtle enough to stay completely true to the series colour)
            val leadTint = item.color.lighten(if (isHoveredBar) 0.12f else 0.075f).copy(alpha = alpha)
            val midColor = item.color.copy(alpha = alpha)
            val baseShade = item.color.darken(0.085f).copy(alpha = alpha)
            val fillColors = if (isPositive) listOf(leadTint, midColor, baseShade) else listOf(baseShade, midColor, leadTint)
            drawPath(
                path = barPath,
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(0f to fillColors[0], 0.45f to fillColors[1], 1f to fillColors[2]),
                    startY = barTop,
                    endY = barBottom.coerceAtLeast(barTop + 1f),
                ),
            )

            // 3. Clipped inner specular sheen + bevel contour
            if (barHeight > 4.dp.toPx() && barWidth > 4.dp.toPx()) {
                clipPath(barPath) {
                    val sheenHeight = minOf(18.dp.toPx(), barHeight * 0.45f)
                    if (isPositive) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = (if (palette.isDark) 0.20f else 0.28f) * alpha), Color.Transparent),
                                startY = barTop,
                                endY = barTop + sheenHeight,
                            ),
                            topLeft = Offset(barLeft, barTop),
                            size = Size(barWidth, sheenHeight),
                        )
                    } else {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = (if (palette.isDark) 0.18f else 0.24f) * alpha)),
                                startY = barBottom - sheenHeight,
                                endY = barBottom,
                            ),
                            topLeft = Offset(barLeft, barBottom - sheenHeight),
                            size = Size(barWidth, sheenHeight),
                        )
                    }
                    val rimTop = Color.White.copy(alpha = (if (palette.isDark) 0.34f else 0.46f) * alpha)
                    val rimBottom = Color.Black.copy(alpha = (if (palette.isDark) 0.16f else 0.10f) * alpha)
                    drawPath(
                        path = barPath,
                        brush = Brush.verticalGradient(
                            colors = if (isPositive) listOf(rimTop, rimBottom) else listOf(rimBottom, rimTop),
                            startY = barTop,
                            endY = barBottom.coerceAtLeast(barTop + 1f),
                        ),
                        style = Stroke(width = 1.15.dp.toPx()),
                    )
                }
            }
        }
    }
}

// Smooth monotone line curves with layered vertical area wash, soft floating ribbon glow,
// ringed jewel markers, and active hover spotlight
internal fun DrawScope.drawLuminousLines(
    items: List<NoteeGraphItem>,
    geometry: CartesianPlotGeometry,
    palette: NoteeGraphPalette,
    hoveredXValue: Double?,
    hoveredSeriesIndex: Int?,
) {
    val plotTop = geometry.topPadding
    val plotBottom = size.height - geometry.bottomPadding
    val baselineY = geometry.baselineY.coerceIn(plotTop, plotBottom)
    val multiSeries = items.size > 1

    // Vertical dashed hover guide behind the curves
    if (hoveredXValue != null) {
        val hx = geometry.xToPx(hoveredXValue)
        drawLine(
            color = palette.crosshair,
            start = Offset(hx, plotTop),
            end = Offset(hx, plotBottom),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f),
        )
    }

    // Pass 1: Soft translucent area washes under all curves (drawn first so lines stay crisp on top)
    items.forEachIndexed { rank, item ->
        val rawPoints = graphPoints(item.xValues, item.yValues)
        if (rawPoints.size < 2) return@forEachIndexed
        val points = rawPoints.map { (x, y) -> Offset(geometry.xToPx(x), geometry.yToPx(y, size.height)) }
        val seriesAlpha = when {
            hoveredSeriesIndex == null -> 1f
            hoveredSeriesIndex == rank -> 1f
            else -> 0.22f
        }
        val smoothPath = buildMonotoneCubicPath(points)
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        val areaPath = Path().apply {
            addPath(smoothPath)
            lineTo(points.last().x, baselineY)
            lineTo(points.first().x, baselineY)
            close()
        }
        val topAlpha = when {
            multiSeries && palette.isDark -> 0.17f
            multiSeries -> 0.12f
            palette.isDark -> 0.28f
            else -> 0.20f
        } * seriesAlpha

        val gradTop = minOf(minY, baselineY)
        val gradBottom = maxOf(maxY, baselineY).coerceAtLeast(gradTop + 1f)
        val colors = if (minY <= baselineY) {
            listOf(item.color.copy(alpha = topAlpha), item.color.copy(alpha = topAlpha * 0.28f), item.color.copy(alpha = 0f))
        } else {
            listOf(item.color.copy(alpha = 0f), item.color.copy(alpha = topAlpha * 0.28f), item.color.copy(alpha = topAlpha))
        }
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(0f to colors[0], 0.62f to colors[1], 1f to colors[2]),
                startY = gradTop,
                endY = gradBottom,
            ),
        )
    }

    // Pass 2: Floating glow/shadow + crisp curves + ringed jewel markers
    items.forEachIndexed { rank, item ->
        val rawPoints = graphPoints(item.xValues, item.yValues)
        if (rawPoints.isEmpty()) return@forEachIndexed
        val points = rawPoints.map { (x, y) -> Offset(geometry.xToPx(x), geometry.yToPx(y, size.height)) }
        val isEmphasized = hoveredSeriesIndex == rank
        val seriesAlpha = when {
            hoveredSeriesIndex == null -> 1f
            isEmphasized -> 1f
            else -> 0.26f
        }

        if (points.size >= 2) {
            val smoothPath = buildMonotoneCubicPath(points)

            // Soft floating ribbon glow (dark) / shadow (light)
            val glowOffsetY = if (palette.isDark) 0f else 2.2.dp.toPx()
            translate(top = glowOffsetY) {
                drawPath(
                    path = smoothPath,
                    color = item.color.copy(alpha = (if (palette.isDark) 0.24f else 0.15f) * seriesAlpha),
                    style = Stroke(
                        width = (if (isEmphasized) 8.dp else 6.5.dp).toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Main luminous curve
            drawPath(
                path = smoothPath,
                color = item.color.copy(alpha = seriesAlpha),
                style = Stroke(
                    width = (if (isEmphasized) 3.dp else 2.5.dp).toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        // Data point markers: ringed jewels when comfortably spaced, always shown on active hover
        val avgGap = if (points.size >= 2) {
            abs(points.last().x - points.first().x) / (points.size - 1)
        } else Float.MAX_VALUE
        val showRestingNodes = points.size == 1 || (points.size <= 24 && avgGap >= 18.dp.toPx())

        rawPoints.forEachIndexed { i, (x, _) ->
            val point = points[i]
            val isHoveredPoint = hoveredXValue != null && abs(x - hoveredXValue) <= maxOf(geometry.xAxis.step * 1e-3, (geometry.xAxis.end - geometry.xAxis.start) * 1e-4)
            if (isHoveredPoint && (hoveredSeriesIndex == null || hoveredSeriesIndex == rank)) {
                // Luminous active gem
                drawCircle(color = item.color.copy(alpha = 0.24f), radius = 10.dp.toPx(), center = point)
                drawCircle(color = palette.nodeCenterBg, radius = 5.8.dp.toPx(), center = point)
                drawCircle(color = item.color, radius = 4.dp.toPx(), center = point)
            } else if (showRestingNodes) {
                // Refined ringed jewel
                drawCircle(color = item.color.copy(alpha = 0.16f * seriesAlpha), radius = 5.8.dp.toPx(), center = point)
                drawCircle(color = palette.nodeCenterBg, radius = 3.6.dp.toPx(), center = point)
                drawCircle(
                    color = item.color.copy(alpha = seriesAlpha),
                    radius = 3.6.dp.toPx(),
                    center = point,
                    style = Stroke(width = 2.1.dp.toPx()),
                )
            }
        }
    }
}

// Computes the annular slice arcs clockwise from the top (-90°), skipping <= 0 or non-finite values
internal fun buildDonutSlices(
    slices: List<Double>,
    colors: List<Color>,
    labels: List<String>?,
): List<DonutSliceArc> {
    val positive = slices.mapIndexedNotNull { index, value ->
        if (value > 0.0 && value.isFinite()) index to value else null
    }
    val total = positive.sumOf { it.second }
    if (!(total > 0.0) || !total.isFinite()) return emptyList()
    var cursor = -90f
    return positive.map { (index, value) ->
        val share = value / total
        val sweep = (share * 360.0).toFloat()
        val arc = DonutSliceArc(
            sourceIndex = index,
            value = value,
            share = share,
            color = colors.getOrElse(index) { Color.Gray },
            label = labels?.getOrNull(index).orEmpty(),
            startAngle = cursor,
            sweepAngle = sweep,
        )
        cursor += sweep
        arc
    }
}

// Hit-tests a pointer position against the rendered donut ring, returning the slice's sourceIndex
internal fun hitTestDonutSlice(
    pointer: Offset,
    canvasSize: Size,
    arcs: List<DonutSliceArc>,
    hoverPopPx: Float,
): Int? {
    if (arcs.isEmpty()) return null
    val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
    val outerRadius = (min(canvasSize.width, canvasSize.height) / 2f - hoverPopPx).coerceAtLeast(12f)
    val innerRadius = outerRadius * DONUT_INNER_RATIO
    val dx = pointer.x - center.x
    val dy = pointer.y - center.y
    val dist = hypot(dx, dy)
    if (dist < innerRadius * 0.9f || dist > outerRadius + hoverPopPx) return null
    var angle = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
    // Normalize into [-90, 270) to match clockwise start at -90°
    while (angle < -90f) angle += 360f
    while (angle >= 270f) angle -= 360f
    return arcs.firstOrNull { angle >= it.startAngle && angle <= it.startAngle + it.sweepAngle }?.sourceIndex
}

// Sculpted dimensional donut with feathered drop shadow, crisp separated annular sectors,
// radial + diagonal lighting sheen, delicate inner watch-bezel ring, hover slice lift, and center readout
internal fun DrawScope.drawSculptedDonut(
    arcs: List<DonutSliceArc>,
    palette: NoteeGraphPalette,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
    hoveredSliceIndex: Int?,
) {
    if (arcs.isEmpty()) return
    val total = arcs.sumOf { it.value }
    val hoverPop = 6.dp.toPx()
    val outerRadius = (min(size.width, size.height) / 2f - hoverPop).coerceAtLeast(12f)
    val innerRadius = outerRadius * DONUT_INNER_RATIO
    val ringThickness = outerRadius - innerRadius
    val midRadius = (outerRadius + innerRadius) / 2f
    val center = Offset(size.width / 2f, size.height / 2f)

    // 1. Soft downward ambient shadow beneath the donut (purely downward, never framing the top edge)
    val shadowSteps = listOf(
        Triple(2.5.dp.toPx(), 0f, 0.50f),
        Triple(5.dp.toPx(), 1.5.dp.toPx(), 0.30f),
        Triple(8.dp.toPx(), 3.dp.toPx(), 0.14f),
    )
    shadowSteps.forEach { (yShift, spread, weight) ->
        drawCircle(
            color = palette.donutShadow.copy(alpha = palette.donutShadow.alpha * weight),
            radius = midRadius,
            center = Offset(center.x, center.y + yShift),
            style = Stroke(width = (ringThickness - 1.dp.toPx() + spread).coerceAtLeast(2f)),
        )
    }

    // 2. Subtle inner watch-bezel hairline inside the donut hole
    if (innerRadius > 16.dp.toPx()) {
        drawCircle(
            color = palette.donutInnerRing,
            radius = innerRadius - 4.5.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )
    }

    // 3. Individual sculpted annular sectors
    val minSweep = arcs.minOf { it.sweepAngle }
    val gapAngle = if (arcs.size > 1) {
        val targetDeg = (2.4.dp.toPx() / midRadius * (180.0 / PI)).toFloat()
        minOf(targetDeg, 2.6f, minSweep * 0.28f)
    } else 0f

    arcs.forEach { arc ->
        val isHovered = hoveredSliceIndex == arc.sourceIndex
        val sliceAlpha = if (hoveredSliceIndex != null && !isHovered) 0.62f else 1f
        val midAngleRad = ((arc.startAngle + arc.sweepAngle / 2f) * PI / 180.0).toFloat()
        val lift = if (isHovered) hoverPop * 0.85f else 0f
        val offsetX = cos(midAngleRad) * lift
        val offsetY = sin(midAngleRad) * lift

        val sliceCenter = Offset(center.x + offsetX, center.y + offsetY)
        val slicePath = buildAnnularSectorPath(
            center = sliceCenter,
            innerRadius = innerRadius,
            outerRadius = outerRadius + if (isHovered) 1.5.dp.toPx() else 0f,
            startAngle = arc.startAngle + gapAngle / 2f,
            sweepAngle = (arc.sweepAngle - gapAngle).coerceAtLeast(0.5f),
            isFullCircle = arcs.size == 1 && arc.sweepAngle >= 359.5f,
        )

        // Luminous hover halo behind lifted slice
        if (isHovered) {
            drawPath(
                path = slicePath,
                color = arc.color.copy(alpha = if (palette.isDark) 0.30f else 0.22f),
                style = Stroke(width = 7.dp.toPx(), join = StrokeJoin.Round),
            )
        }

        // Radial dimensional gradient: deeper inner ring -> vibrant core -> luminous outer bevel
        val innerStop = (innerRadius / outerRadius).coerceIn(0.1f, 0.9f)
        val midStop = (innerStop + 1f) / 2f
        val innerShade = arc.color.darken(0.06f).copy(alpha = sliceAlpha)
        val coreColor = arc.color.copy(alpha = sliceAlpha)
        val outerTint = arc.color.lighten(if (isHovered) 0.10f else 0.055f).copy(alpha = sliceAlpha)
        drawPath(
            path = slicePath,
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to innerShade,
                    innerStop to innerShade,
                    midStop to coreColor,
                    0.96f to outerTint,
                    1f to coreColor,
                ),
                center = sliceCenter,
                radius = (outerRadius + 2.dp.toPx()).coerceAtLeast(1f),
            ),
        )

        // Soft top-left directional specular sheen + crisp beveled rim
        clipPath(slicePath) {
            drawRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = (if (palette.isDark) 0.11f else 0.075f) * sliceAlpha),
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = (if (palette.isDark) 0.10f else 0.045f) * sliceAlpha),
                    ),
                    start = Offset(sliceCenter.x - outerRadius, sliceCenter.y - outerRadius),
                    end = Offset(sliceCenter.x + outerRadius, sliceCenter.y + outerRadius),
                ),
                topLeft = Offset(sliceCenter.x - outerRadius - 2f, sliceCenter.y - outerRadius - 2f),
                size = Size((outerRadius + 2f) * 2f, (outerRadius + 2f) * 2f),
            )
            drawPath(
                path = slicePath,
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = (if (palette.isDark) 0.30f else 0.44f) * sliceAlpha),
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = (if (palette.isDark) 0.08f else 0.05f) * sliceAlpha),
                    ),
                    start = Offset(sliceCenter.x - outerRadius, sliceCenter.y - outerRadius),
                    end = Offset(sliceCenter.x + outerRadius, sliceCenter.y + outerRadius),
                ),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }

    // 4. Center summary readout inside the donut hole
    if (innerRadius >= 34.dp.toPx()) {
        val maxTextWidth = (innerRadius * 1.54f).toInt().coerceAtLeast(1)
        val hoveredArc = hoveredSliceIndex?.let { idx -> arcs.firstOrNull { it.sourceIndex == idx } }
        if (hoveredArc != null) {
            val pctSize = if (innerRadius >= 56.dp.toPx()) 20.sp else 15.sp
            val pctLayout = textMeasurer.measure(
                text = formatGraphPercent(hoveredArc.share),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = pctSize,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = fontFeatures,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxTextWidth),
            )
            val valLayout = textMeasurer.measure(
                text = formatGraphNumber(hoveredArc.value),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (innerRadius >= 56.dp.toPx()) 12.sp else 10.sp,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = fontFeatures,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxTextWidth),
            )
            val labelLayout = hoveredArc.label.takeIf { it.isNotEmpty() && innerRadius >= 52.dp.toPx() }?.let { lbl ->
                textMeasurer.measure(
                    text = lbl,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxTextWidth),
                )
            }
            val gap1 = 2.dp.toPx()
            val gap2 = if (labelLayout != null) 2.dp.toPx() else 0f
            val totalH = pctLayout.size.height + gap1 + valLayout.size.height + gap2 + (labelLayout?.size?.height ?: 0)
            var y = center.y - totalH / 2f
            drawText(
                textLayoutResult = pctLayout,
                color = hoveredArc.color,
                topLeft = Offset(center.x - pctLayout.size.width / 2f, y),
            )
            y += pctLayout.size.height + gap1
            drawText(
                textLayoutResult = valLayout,
                color = palette.tooltipValue,
                topLeft = Offset(center.x - valLayout.size.width / 2f, y),
            )
            if (labelLayout != null) {
                y += valLayout.size.height + gap2
                drawText(
                    textLayoutResult = labelLayout,
                    color = palette.tooltipMuted,
                    topLeft = Offset(center.x - labelLayout.size.width / 2f, y),
                )
            }
        } else {
            val totalText = formatGraphNumber(total)
            val baseSize = when {
                innerRadius < 46.dp.toPx() -> 13.sp
                totalText.length > 7 -> 14.sp
                totalText.length > 5 -> 16.sp
                else -> 19.sp
            }
            val totalLayout = textMeasurer.measure(
                text = totalText,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = baseSize,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = fontFeatures,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxTextWidth),
            )
            val accentW = minOf(22.dp.toPx(), innerRadius * 0.45f)
            val accentH = 2.5.dp.toPx()
            val gap = 6.dp.toPx()
            val totalH = totalLayout.size.height + gap + accentH
            val topY = center.y - totalH / 2f
            drawText(
                textLayoutResult = totalLayout,
                color = palette.tooltipValue,
                topLeft = Offset(center.x - totalLayout.size.width / 2f, topY),
            )
            drawRoundRect(
                color = arcs.first().color.copy(alpha = 0.55f),
                topLeft = Offset(center.x - accentW / 2f, topY + totalLayout.size.height + gap),
                size = Size(accentW, accentH),
                cornerRadius = CornerRadius(accentH / 2f),
            )
        }
    }
}

private fun buildAnnularSectorPath(
    center: Offset,
    innerRadius: Float,
    outerRadius: Float,
    startAngle: Float,
    sweepAngle: Float,
    isFullCircle: Boolean,
): Path {
    val outerRect = Rect(
        left = center.x - outerRadius,
        top = center.y - outerRadius,
        right = center.x + outerRadius,
        bottom = center.y + outerRadius,
    )
    val innerRect = Rect(
        left = center.x - innerRadius,
        top = center.y - innerRadius,
        right = center.x + innerRadius,
        bottom = center.y + innerRadius,
    )
    if (isFullCircle) {
        return Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(outerRect)
            addOval(innerRect)
        }
    }
    val endAngle = startAngle + sweepAngle
    val endRad = (endAngle * PI / 180.0).toFloat()
    return Path().apply {
        arcTo(outerRect, startAngle, sweepAngle, forceMoveTo = true)
        lineTo(center.x + cos(endRad) * innerRadius, center.y + sin(endRad) * innerRadius)
        arcTo(innerRect, endAngle, -sweepAngle, forceMoveTo = false)
        close()
    }
}

// Floating frosted tooltip rendered directly on the canvas for hovered line/bar points
internal fun DrawScope.drawHoverTooltip(
    header: String,
    entries: List<Triple<Color, String, String>>,
    anchorX: Float,
    anchorY: Float,
    palette: NoteeGraphPalette,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
) {
    if (entries.isEmpty()) return
    val padH = 10.dp.toPx()
    val padV = 8.dp.toPx()
    val rowGap = 4.dp.toPx()
    val dotSize = 7.dp.toPx()
    val dotGap = 6.dp.toPx()
    val colGap = 12.dp.toPx()
    val maxCardW = (size.width * 0.62f).coerceAtLeast(110.dp.toPx())

    val headerLayout = header.takeIf { it.isNotEmpty() }?.let {
        textMeasurer.measure(
            text = it,
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                fontFeatureSettings = fontFeatures,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = (maxCardW - padH * 2f).toInt().coerceAtLeast(1)),
        )
    }

    val measuredRows = entries.map { (color, name, value) ->
        val nameLayout = name.takeIf { it.isNotEmpty() }?.let {
            textMeasurer.measure(
                text = it,
                style = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = (maxCardW * 0.55f).toInt().coerceAtLeast(1)),
            )
        }
        val valLayout = textMeasurer.measure(
            text = value,
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                fontFeatureSettings = fontFeatures,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = (maxCardW * 0.55f).toInt().coerceAtLeast(1)),
        )
        Triple(color, nameLayout, valLayout)
    }

    val contentW = maxOf(
        headerLayout?.size?.width?.toFloat() ?: 0f,
        measuredRows.maxOf { (_, n, v) ->
            dotSize + dotGap + (n?.size?.width?.toFloat()?.plus(colGap) ?: 0f) + v.size.width.toFloat()
        },
    )
    val cardW = (contentW + padH * 2f).coerceAtMost(maxCardW)
    val headerBlockH = headerLayout?.let { it.size.height + 5.dp.toPx() } ?: 0f
    val rowsBlockH = measuredRows.sumOf { (_, n, v) -> maxOf(n?.size?.height ?: 0, v.size.height) } +
        rowGap * (measuredRows.size - 1).coerceAtLeast(0)
    val cardH = padV * 2f + headerBlockH + rowsBlockH

    // Place right of anchor when room allows, else flip left; clamp cleanly inside canvas
    val margin = 8.dp.toPx()
    val offset = 12.dp.toPx()
    val rawLeft = if (anchorX + offset + cardW <= size.width - margin) anchorX + offset else anchorX - offset - cardW
    val left = rawLeft.coerceIn(margin, (size.width - cardW - margin).coerceAtLeast(margin))
    val top = (anchorY - cardH / 2f).coerceIn(margin, (size.height - cardH - margin).coerceAtLeast(margin))
    val radius = CornerRadius(10.dp.toPx())

    // Layered drop shadow
    drawRoundRect(
        color = palette.tooltipShadow.copy(alpha = palette.tooltipShadow.alpha * 0.5f),
        topLeft = Offset(left, top + 4.dp.toPx()),
        size = Size(cardW, cardH),
        cornerRadius = radius,
    )
    drawRoundRect(
        color = palette.tooltipShadow,
        topLeft = Offset(left, top + 2.dp.toPx()),
        size = Size(cardW, cardH),
        cornerRadius = radius,
    )
    // Frosted card surface + crisp hairline border
    drawRoundRect(
        color = palette.tooltipBg,
        topLeft = Offset(left, top),
        size = Size(cardW, cardH),
        cornerRadius = radius,
    )
    drawRoundRect(
        color = palette.tooltipBorder,
        topLeft = Offset(left + 0.5.dp.toPx(), top + 0.5.dp.toPx()),
        size = Size((cardW - 1.dp.toPx()).coerceAtLeast(0f), (cardH - 1.dp.toPx()).coerceAtLeast(0f)),
        cornerRadius = CornerRadius(9.5.dp.toPx()),
        style = Stroke(width = 1.dp.toPx()),
    )

    var y = top + padV
    if (headerLayout != null) {
        drawText(
            textLayoutResult = headerLayout,
            color = palette.tooltipTitle,
            topLeft = Offset(left + padH, y),
        )
        y += headerLayout.size.height + 5.dp.toPx()
    }
    measuredRows.forEach { (color, nameLayout, valLayout) ->
        val rowH = maxOf(nameLayout?.size?.height ?: 0, valLayout.size.height).toFloat()
        val dotCenter = Offset(left + padH + dotSize / 2f, y + rowH / 2f)
        drawCircle(color = color.copy(alpha = 0.22f), radius = dotSize * 0.72f, center = dotCenter)
        drawCircle(color = color, radius = dotSize / 2f, center = dotCenter)
        if (nameLayout != null) {
            drawText(
                textLayoutResult = nameLayout,
                color = palette.tooltipMuted,
                topLeft = Offset(left + padH + dotSize + dotGap, y + (rowH - nameLayout.size.height) / 2f),
            )
        }
        drawText(
            textLayoutResult = valLayout,
            color = palette.tooltipValue,
            topLeft = Offset(left + cardW - padH - valLayout.size.width, y + (rowH - valLayout.size.height) / 2f),
        )
        y += rowH + rowGap
    }
}

// Measures an X-axis label in Inter Medium: on one line, wrapped up to two lines, or slanted on one
internal fun TextMeasurer.measureGraphXLabel(
    text: String,
    width: Float?,
    size: TextUnit,
    isSlanted: Boolean = false,
    fontFamily: FontFamily,
    fontFeatures: String?,
): TextLayoutResult {
    val style = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = size,
        textAlign = TextAlign.Center,
        fontFeatureSettings = fontFeatures,
    )
    return if (width == null) {
        measure(text = text, style = style)
    } else {
        val maxWidth = width.toInt().coerceAtLeast(1)
        val initial = measure(
            text = text,
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = if (isSlanted) 1 else 2,
            softWrap = !isSlanted,
            constraints = Constraints(maxWidth = maxWidth),
        )
        if (isSlanted || initial.lineCount < 2 || ' ' !in text) return initial
        // Balance two-line category labels so a short word or digit never sits orphaned on line 2
        val balanced = text.indices.filter { text[it] == ' ' }.mapNotNull { idx ->
            val candidate = text.substring(0, idx) + "\n" + text.substring(idx + 1)
            val measured = measure(
                text = candidate,
                style = style,
                overflow = TextOverflow.Ellipsis,
                maxLines = 2,
                softWrap = true,
                constraints = Constraints(maxWidth = maxWidth),
            )
            if (measured.lineCount == 2 && !measured.isLineEllipsized(0) && !measured.isLineEllipsized(1)) {
                val w0 = measured.getLineRight(0) - measured.getLineLeft(0)
                val w1 = measured.getLineRight(1) - measured.getLineLeft(1)
                measured to abs(w0 - w1)
            } else null
        }.minByOrNull { it.second }?.first
        balanced ?: initial
    }
}

internal const val DONUT_INNER_RATIO = 0.54f
internal const val SLANT_DEGREES = 40f
internal const val SLANTED_LABEL_LENGTH = 72
internal val SLANT_SIN = sin(SLANT_DEGREES * PI.toFloat() / 180f)
internal val SLANT_COS = cos(SLANT_DEGREES * PI.toFloat() / 180f)
