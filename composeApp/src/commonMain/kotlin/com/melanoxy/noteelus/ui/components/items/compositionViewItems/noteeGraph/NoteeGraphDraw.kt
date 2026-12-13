package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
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

internal class PreparedYTick(
    val yPos: Float,
    val isBaseline: Boolean,
    val layout: TextLayoutResult,
    val labelTopLeft: Offset,
)

internal class PreparedXTick(
    val xPos: Float,
    val layout: TextLayoutResult?,
    val labelTopLeft: Offset,
    val isSlanted: Boolean,
    val pivot: Offset,
)

internal class PreparedSeriesRaw(
    val color: Color,
    val label: String,
    val yUnitLabel: String,
    val xs: DoubleArray,
    val ys: DoubleArray,
    val isSortedByX: Boolean,
) {
    fun findYForX(targetX: Double, tol: Double): Double? {
        val n = xs.size
        if (n == 0) return null
        if (isSortedByX) {
            var lo = 0
            var hi = n - 1
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (xs[mid] < targetX - tol) lo = mid + 1 else hi = mid
            }
            if (abs(xs[lo] - targetX) <= tol) return ys[lo]
            if (lo > 0 && abs(xs[lo - 1] - targetX) <= tol) return ys[lo - 1]
            return null
        }
        for (i in 0 until n) {
            if (abs(xs[i] - targetX) <= tol) return ys[i]
        }
        return null
    }
}

internal class PreparedBar(
    val x: Double,
    val seriesIndex: Int,
    val barPath: Path,
    val shadowPath: Path?,
    val shadowColor: Color,
    val fillBrush: Brush,
    val rimPath: Path?,
    val rimBrush: Brush?,
)

internal class PreparedBarsData(
    val bars: List<PreparedBar>,
    val bandWidth: Float,
    val bandTop: Float,
    val bandHeight: Float,
    val bandCorner: CornerRadius,
    val rimStroke: Stroke,
    val hoverCatTolerance: Double,
)

internal class PreparedLineSeries(
    val seriesIndex: Int,
    val color: Color,
    val rawXs: DoubleArray,
    val screenPoints: List<Offset>,
    val curvePath: Path?,
    val areaPath: Path?,
    val areaBrush: Brush?,
    val glowOffsetY: Float,
    val glowColor: Color,
    val showRestingNodes: Boolean,
)

internal class PreparedTooltip(
    val cardLeft: Float,
    val cardTop: Float,
    val cardWidth: Float,
    val cardHeight: Float,
    val headerLayout: TextLayoutResult?,
    val headerPos: Offset,
    val rows: List<PreparedTooltipRow>,
)

internal class PreparedTooltipRow(
    val color: Color,
    val dotCenter: Offset,
    val nameLayout: TextLayoutResult?,
    val namePos: Offset,
    val valueLayout: TextLayoutResult,
    val valuePos: Offset,
)

// All pre-measured layouts, Paths, Brushes, and hit-test structures for one Cartesian graph at one
// size. Built inside drawWithCache so scroll and hover frames perform zero text measurement and
// zero Path/Brush/clipPath churn.
internal class PreparedCartesianPlot(
    val isBar: Boolean,
    val geometry: CartesianPlotGeometry,
    val canvasWidth: Float,
    val canvasHeight: Float,
    val plotLeft: Float,
    val plotRight: Float,
    val plotTop: Float,
    val plotBottom: Float,
    val yTicks: List<PreparedYTick>,
    val extraZeroLineY: Float?,
    val xTicks: List<PreparedXTick>,
    val tickLength: Float,
    val gridDashEffect: PathEffect,
    val crosshairDashEffect: PathEffect,
    val baselineStrokeWidth: Float,
    val gridStrokeWidth: Float,
    val xTolerance: Double,
    val xLabelsOverride: List<String>?,
    val sortedUniqueXs: DoubleArray,
    val seriesRaw: List<PreparedSeriesRaw>,
    val preparedBars: PreparedBarsData?,
    val preparedLines: List<PreparedLineSeries>,
    val glowStrokeNormal: Stroke,
    val glowStrokeEmphasized: Stroke,
    val lineStrokeNormal: Stroke,
    val lineStrokeEmphasized: Stroke,
    val nodeStroke: Stroke,
    val restingHaloRadius: Float,
    val restingNodeRadius: Float,
    val hoverHaloRadius: Float,
    val hoverRingRadius: Float,
    val hoverCoreRadius: Float,
    val palette: NoteeGraphPalette,
    private val allowImmediateCache: Boolean = true,
) {
    // Backing store populated immediately on steady load so every scroll & line-hover frame blits
    // in a single GPU copy, while live resize / height-slider drags skip bitmap churn.
    private var directRenderCount = 0
    private var cachedRestingBitmap: ImageBitmap? = null

    // 1-entry layout cache for the active hover tooltip
    private var cachedTooltipX: Double = Double.NaN
    private var cachedTooltip: PreparedTooltip? = null

    fun hitTestX(pointer: Offset): Double? {
        if (sortedUniqueXs.isEmpty()) return null
        if (pointer.x < plotLeft - 16f || pointer.x > plotRight + 16f ||
            pointer.y < plotTop - 16f || pointer.y > plotBottom + 16f
        ) {
            return null
        }
        val targetX = geometry.xAxis.start + (pointer.x - geometry.leftPadding) / geometry.xScale
        var lo = 0
        var hi = sortedUniqueXs.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sortedUniqueXs[mid] < targetX) lo = mid + 1 else hi = mid
        }
        var bestIdx = lo
        if (lo > 0) {
            val prevDist = abs(sortedUniqueXs[lo - 1] - targetX)
            val currDist = abs(sortedUniqueXs[lo] - targetX)
            if (prevDist < currDist) bestIdx = lo - 1
        }
        return sortedUniqueXs[bestIdx]
    }

    fun getOrBuildRestingBitmap(scope: DrawScope): ImageBitmap? {
        cachedRestingBitmap?.let { return it }
        if (!allowImmediateCache && directRenderCount == 0) {
            directRenderCount = 1
            return null
        }
        val w = ceil(canvasWidth).toInt()
        val h = ceil(canvasHeight).toInt()
        if (w !in 1..MAX_CACHED_BITMAP_DIM || h !in 1..MAX_CACHED_BITMAP_DIM) return null
        val bmp = ImageBitmap(w, h, ImageBitmapConfig.Argb8888)
        CanvasDrawScope().draw(
            density = scope,
            layoutDirection = scope.layoutDirection,
            canvas = Canvas(bmp),
            size = Size(canvasWidth, canvasHeight),
        ) {
            drawPreparedGrid(this@PreparedCartesianPlot)
            if (isBar) {
                drawPreparedBars(this@PreparedCartesianPlot, hoveredCategoryX = null, hoveredSeriesIndex = null)
            } else {
                drawPreparedLinesBase(this@PreparedCartesianPlot, hoveredSeriesIndex = null)
            }
        }
        cachedRestingBitmap = bmp
        return bmp
    }

    fun getOrBuildTooltip(
        hoveredX: Double,
        density: Density,
        textMeasurer: TextMeasurer,
        fontFamily: FontFamily,
        fontFeatures: String?,
    ): PreparedTooltip? {
        if (cachedTooltipX == hoveredX) return cachedTooltip
        val built = buildPreparedTooltip(
            prepared = this,
            hoveredX = hoveredX,
            density = density,
            textMeasurer = textMeasurer,
            fontFamily = fontFamily,
            fontFeatures = fontFeatures,
        )
        cachedTooltipX = hoveredX
        cachedTooltip = built
        return built
    }
}

internal class PreparedDonutSlice(
    val arc: DonutSliceArc,
    val liftOffset: Offset,
    val liftScale: Float,
    val slicePath: Path,
    val rimPath: Path?,
    val radialBrush: Brush,
    val sheenBrush: Brush,
    val rimBrush: Brush,
    val hoverHaloColor: Color,
)

internal class PreparedDonutReadout(
    val pctLayout: TextLayoutResult,
    val pctPos: Offset,
    val pctColor: Color,
    val valLayout: TextLayoutResult,
    val valPos: Offset,
    val labelLayout: TextLayoutResult?,
    val labelPos: Offset,
)

internal class PreparedDonutPlot(
    val arcs: List<DonutSliceArc>,
    val canvasWidth: Float,
    val canvasHeight: Float,
    val center: Offset,
    val outerRadius: Float,
    val innerRadius: Float,
    val midRadius: Float,
    val hoverPopPx: Float,
    val shadowColors: List<Color>,
    val shadowCenters: List<Offset>,
    val shadowStrokes: List<Stroke>,
    val showInnerRing: Boolean,
    val innerRingRadius: Float,
    val innerRingStroke: Stroke,
    val hoverHaloStroke: Stroke,
    val rimStroke: Stroke,
    val slices: List<PreparedDonutSlice>,
    val defaultTotalLayout: TextLayoutResult?,
    val defaultTotalPos: Offset,
    val defaultAccentTopLeft: Offset,
    val defaultAccentSize: Size,
    val defaultAccentCorner: CornerRadius,
    val defaultAccentColor: Color,
    val canShowCenterReadout: Boolean,
    val maxCenterTextWidth: Int,
    val palette: NoteeGraphPalette,
    private val allowImmediateCache: Boolean = true,
) {
    private var directRenderCount = 0
    private var cachedRestingBitmap: ImageBitmap? = null

    private var cachedHoverSliceIndex: Int? = null
    private var cachedHoverReadout: PreparedDonutReadout? = null

    fun hitTestSlice(pointer: Offset): Int? {
        if (arcs.isEmpty()) return null
        val dx = pointer.x - center.x
        val dy = pointer.y - center.y
        val dist = hypot(dx, dy)
        if (dist < innerRadius * 0.9f || dist > outerRadius + hoverPopPx) return null
        var angle = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
        while (angle < -90f) angle += 360f
        while (angle >= 270f) angle -= 360f
        return arcs.firstOrNull { angle >= it.startAngle && angle <= it.startAngle + it.sweepAngle }?.sourceIndex
    }

    fun getOrBuildRestingBitmap(scope: DrawScope): ImageBitmap? {
        cachedRestingBitmap?.let { return it }
        if (!allowImmediateCache && directRenderCount == 0) {
            directRenderCount = 1
            return null
        }
        val w = ceil(canvasWidth).toInt()
        val h = ceil(canvasHeight).toInt()
        if (w !in 1..MAX_CACHED_BITMAP_DIM || h !in 1..MAX_CACHED_BITMAP_DIM) return null
        val bmp = ImageBitmap(w, h, ImageBitmapConfig.Argb8888)
        CanvasDrawScope().draw(
            density = scope,
            layoutDirection = scope.layoutDirection,
            canvas = Canvas(bmp),
            size = Size(canvasWidth, canvasHeight),
        ) {
            drawPreparedDonutVector(
                prepared = this@PreparedDonutPlot,
                hoveredSliceIndex = null,
                textMeasurer = null,
                fontFamily = null,
                fontFeatures = null,
            )
        }
        cachedRestingBitmap = bmp
        return bmp
    }

    fun getOrBuildHoverReadout(
        hoveredArc: DonutSliceArc,
        density: Density,
        textMeasurer: TextMeasurer,
        fontFamily: FontFamily,
        fontFeatures: String?,
    ): PreparedDonutReadout {
        if (cachedHoverSliceIndex == hoveredArc.sourceIndex) {
            cachedHoverReadout?.let { return it }
        }
        val built = with(density) {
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
                constraints = Constraints(maxWidth = maxCenterTextWidth),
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
                constraints = Constraints(maxWidth = maxCenterTextWidth),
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
                    constraints = Constraints(maxWidth = maxCenterTextWidth),
                )
            }
            val gap1 = 2.dp.toPx()
            val gap2 = if (labelLayout != null) 2.dp.toPx() else 0f
            val totalH = pctLayout.size.height + gap1 + valLayout.size.height + gap2 + (labelLayout?.size?.height ?: 0)
            var y = center.y - totalH / 2f
            val pctPos = Offset(center.x - pctLayout.size.width / 2f, y)
            y += pctLayout.size.height + gap1
            val valPos = Offset(center.x - valLayout.size.width / 2f, y)
            val labelPos = if (labelLayout != null) {
                y += valLayout.size.height + gap2
                Offset(center.x - labelLayout.size.width / 2f, y)
            } else {
                Offset.Zero
            }
            PreparedDonutReadout(
                pctLayout = pctLayout,
                pctPos = pctPos,
                pctColor = hoveredArc.color,
                valLayout = valLayout,
                valPos = valPos,
                labelLayout = labelLayout,
                labelPos = labelPos,
            )
        }
        cachedHoverSliceIndex = hoveredArc.sourceIndex
        cachedHoverReadout = built
        return built
    }
}

// Builds a Fritsch-Carlson monotone cubic Hermite spline passing through every point without
// overshooting local extrema. Falls back cleanly to straight segments for dense series or non-monotonic X.
internal fun buildMonotoneCubicPath(points: List<Offset>, minCubicSpacingPx: Float = 0f): Path {
    val path = Path()
    val n = points.size
    if (n == 0) return path
    path.moveTo(points[0].x, points[0].y)
    if (n == 1) return path
    val avgSpan = abs(points[n - 1].x - points[0].x) / (n - 1).coerceAtLeast(1)
    if (n == 2 || n > MAX_CUBIC_POINTS || (minCubicSpacingPx > 0f && avgSpan < minCubicSpacingPx)) {
        for (i in 1 until n) path.lineTo(points[i].x, points[i].y)
        return path
    }
    var strictlyIncreasing = true
    for (i in 0 until n - 1) {
        if (points[i + 1].x <= points[i].x + 1e-3f) {
            strictlyIncreasing = false
            break
        }
    }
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

// Prepares all Cartesian plot geometry, pre-measured axis labels, bar/line Paths & Brushes, and
// hit-test tables once inside drawWithCache.
internal fun prepareCartesianPlot(
    canvasWidth: Float,
    canvasHeight: Float,
    heightDp: Float,
    isBar: Boolean,
    graphItems: List<NoteeGraphItem>,
    xLabelsOverride: List<String>?,
    palette: NoteeGraphPalette,
    density: Density,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
    allowImmediateCache: Boolean = true,
): PreparedCartesianPlot = with(density) {
    val allYValues = ArrayList<Double>(graphItems.sumOf { it.yValues.size } + if (isBar) 1 else 0)
    graphItems.forEach { allYValues.addAll(it.yValues) }
    if (isBar) allYValues.add(0.0)
    val yAxis = graphAxis(allYValues, maxTicks = graphTicksFor(heightDp))

    val xAxis = (xLabelsOverride?.let { graphLabelAxis(it.size) }
        ?: graphAxis(graphItems.flatMap { it.xValues }))
        .let { axis -> if (isBar) axis.withRoomForBars() else axis }

    val xUnitLabel = graphItems.firstOrNull()?.xUnitLabel ?: ""
    val yUnitLabel = graphItems.firstOrNull()?.yUnitLabel ?: ""
    val xLabels = xLabelsOverride
        ?: xAxis.ticks.map { x -> "${graphTickLabel(x, xAxis.step)}$xUnitLabel" }

    val yMeasureStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        textAlign = TextAlign.Right,
        fontFeatureSettings = fontFeatures,
    )
    val yRawTexts = yAxis.ticks.map { y -> "${graphTickLabel(y, yAxis.step)}$yUnitLabel" }
    val initialYLayouts = yRawTexts.map { txt -> textMeasurer.measure(text = txt, style = yMeasureStyle) }
    val maxYLabelWidth = initialYLayouts.maxOfOrNull { it.size.width.toFloat() } ?: 0f

    val xMeasureStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        fontFeatureSettings = fontFeatures,
    )
    val initialXLayouts = xLabels.map { label ->
        if (label.isEmpty()) null else textMeasurer.measure(text = label, style = xMeasureStyle)
    }
    var maxXLabelHeight = initialXLayouts.maxOfOrNull { it?.size?.height?.toFloat() ?: 0f } ?: 0f
    val maxXLabelWidth = initialXLayouts.maxOfOrNull { it?.size?.width?.toFloat() ?: 0f } ?: 0f

    val (initialLeftPadding, initialRightPadding) = graphLabelRoom(
        width = canvasWidth,
        left = maxYLabelWidth + 24.dp.toPx(),
        right = maxOf(18.dp.toPx(), maxXLabelWidth / 2f + 12.dp.toPx()),
    )
    var leftPadding = initialLeftPadding
    val rightPadding = initialRightPadding
    val topPadding = 16.dp.toPx()

    var xScale = (canvasWidth - (leftPadding + rightPadding)) / (xAxis.end - xAxis.start)
    val tickGap = (xAxis.step * xScale).toFloat()

    var xLabelEvery = graphLabelEvery(
        tickGap = tickGap,
        labelWidth = maxXLabelWidth + maxXLabelHeight / 2f,
    )
    var xLabelWidth: Float? = null
    var xLabelSize: TextUnit = 11.sp
    var isXLabelSlanted = false
    var finalXLayouts: List<TextLayoutResult?> = initialXLayouts

    if (xLabelEvery > 1 && xLabelsOverride != null && xLabels.size <= MAX_WRAPPED_LABELS) {
        xLabelEvery = 1
        val room = tickGap * 0.92f
        val distinctWords = xLabels.flatMap { it.split(' ') }.distinct()
        fun longestWord(size: TextUnit): Int {
            val wordStyle = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = size)
            return distinctWords.maxOfOrNull { word -> textMeasurer.measure(word, wordStyle).size.width } ?: 0
        }
        when {
            longestWord(11.sp) <= room -> xLabelWidth = room
            longestWord(9.5.sp) <= room -> {
                xLabelWidth = room
                xLabelSize = 9.5.sp
            }
            else -> {
                isXLabelSlanted = true
                xLabelWidth = SLANTED_LABEL_LENGTH.dp.toPx()
                xLabelSize = 9.5.sp
            }
        }
        finalXLayouts = xLabels.map { label ->
            if (label.isEmpty()) null else textMeasurer.measureGraphXLabel(
                text = label,
                width = xLabelWidth,
                size = xLabelSize,
                isSlanted = isXLabelSlanted,
                fontFamily = fontFamily,
                fontFeatures = fontFeatures,
            )
        }
        if (isXLabelSlanted) {
            val firstMeasured = finalXLayouts.firstOrNull()?.size
            val slantedLeftNeed = ((firstMeasured?.width ?: 0) * SLANT_COS) + 12.dp.toPx()
            val (slantedLeft, _) = graphLabelRoom(
                width = canvasWidth,
                left = maxOf(leftPadding, slantedLeftNeed),
                right = rightPadding,
            )
            if (slantedLeft > leftPadding) {
                leftPadding = slantedLeft
                xScale = (canvasWidth - (leftPadding + rightPadding)) / (xAxis.end - xAxis.start)
            }
        }
        maxXLabelHeight = finalXLayouts.maxOfOrNull { measured ->
            if (measured == null) 0f
            else if (isXLabelSlanted) measured.size.width * SLANT_SIN + measured.size.height * SLANT_COS
            else measured.size.height.toFloat()
        } ?: 0f
    }

    val bottomPadding = maxXLabelHeight + 22.dp.toPx()
    val yScale = (canvasHeight - (topPadding + bottomPadding)) / (yAxis.end - yAxis.start)
    val zeroInRange = 0.0 >= yAxis.start && 0.0 <= yAxis.end
    val baselineY = if (zeroInRange) {
        (canvasHeight - (bottomPadding + (0.0 - yAxis.start) * yScale)).toFloat()
    } else {
        canvasHeight - bottomPadding
    }

    val geom = CartesianPlotGeometry(
        leftPadding = leftPadding,
        rightPadding = rightPadding,
        topPadding = topPadding,
        bottomPadding = bottomPadding,
        xAxis = xAxis,
        yAxis = yAxis,
        xScale = xScale,
        yScale = yScale,
        baselineY = baselineY,
        xLabels = xLabels,
        yUnitLabel = yUnitLabel,
        xUnitLabel = xUnitLabel,
        xLabelEvery = xLabelEvery,
        xLabelWidth = xLabelWidth,
        xLabelSize = xLabelSize,
        isXLabelSlanted = isXLabelSlanted,
    )

    val plotLeft = leftPadding
    val plotRight = canvasWidth - rightPadding
    val plotTop = topPadding
    val plotBottom = canvasHeight - bottomPadding

    // Pre-position Y tick labels (reuse initial layout unless it overflows the constrained column)
    val labelLeftMargin = 10.dp.toPx()
    val yLabelGap = 10.dp.toPx()
    val maxYAvailWidth = (plotLeft - yLabelGap - labelLeftMargin).toInt().coerceAtLeast(0)
    val yZeroInRange = 0.0 >= yAxis.start - yAxis.step * 1e-4 && 0.0 <= yAxis.end + yAxis.step * 1e-4
    val yTicks = yAxis.ticks.mapIndexed { idx, y ->
        val yPos = geom.yToPx(y, canvasHeight)
        val isBaseline = if (yZeroInRange) abs(y) <= yAxis.step * 1e-4 else idx == 0
        val unconstrained = initialYLayouts[idx]
        val finalLayout = if (unconstrained.size.width <= maxYAvailWidth) {
            unconstrained
        } else {
            textMeasurer.measure(
                text = yRawTexts[idx],
                style = yMeasureStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = maxYAvailWidth),
            )
        }
        PreparedYTick(
            yPos = yPos,
            isBaseline = isBaseline,
            layout = finalLayout,
            labelTopLeft = Offset(
                (plotLeft - finalLayout.size.width - yLabelGap).coerceAtLeast(labelLeftMargin),
                yPos - finalLayout.size.height / 2f,
            ),
        )
    }
    val extraZeroLineY = if (yZeroInRange && yAxis.ticks.none { abs(it) <= yAxis.step * 1e-4 }) {
        geom.yToPx(0.0, canvasHeight)
    } else null

    // Pre-position visible X ticks & labels
    val labelTop = plotBottom + 8.dp.toPx()
    val xTicks = ArrayList<PreparedXTick>()
    xAxis.ticks.forEachIndexed { index, x ->
        if (index % xLabelEvery != 0) return@forEachIndexed
        val xPos = geom.xToPx(x)
        val layout = finalXLayouts.getOrNull(index)
        val topLeft = if (layout == null) {
            Offset.Zero
        } else if (isXLabelSlanted) {
            Offset(xPos - layout.size.width, labelTop - layout.size.height / 2f)
        } else {
            Offset(xPos - layout.size.width / 2f, labelTop)
        }
        xTicks += PreparedXTick(
            xPos = xPos,
            layout = layout,
            labelTopLeft = topLeft,
            isSlanted = isXLabelSlanted,
            pivot = Offset(xPos, labelTop),
        )
    }

    // Extract filtered series points ONCE (reused for hit-testing, tooltips, bars, and lines)
    val uniqueXSet = HashSet<Double>()
    val seriesRaw = graphItems.map { item ->
        val pts = graphPoints(item.xValues, item.yValues)
        val n = pts.size
        val xs = DoubleArray(n)
        val ys = DoubleArray(n)
        var sorted = true
        for (i in 0 until n) {
            val px = pts[i].first
            xs[i] = px
            ys[i] = pts[i].second
            uniqueXSet.add(px)
            if (i > 0 && px < xs[i - 1]) sorted = false
        }
        PreparedSeriesRaw(
            color = item.color,
            label = item.label,
            yUnitLabel = item.yUnitLabel,
            xs = xs,
            ys = ys,
            isSortedByX = sorted,
        )
    }
    val sortedUniqueXs = uniqueXSet.toDoubleArray().apply { sort() }
    val xTolerance = maxOf(xAxis.step * 1e-3, (xAxis.end - xAxis.start) * 1e-4)

    // Pre-build bars OR lines (Paths + Brushes + Strokes built once, zero clipPath per item!)
    val preparedBars = if (isBar) {
        buildPreparedBars(
            seriesRaw = seriesRaw,
            geometry = geom,
            canvasHeight = canvasHeight,
            palette = palette,
            density = density,
        )
    } else null

    val preparedLines = if (!isBar) {
        buildPreparedLines(
            seriesRaw = seriesRaw,
            geometry = geom,
            canvasHeight = canvasHeight,
            plotTop = plotTop,
            plotBottom = plotBottom,
            palette = palette,
            density = density,
        )
    } else emptyList()

    val maxPointsInSeries = seriesRaw.maxOfOrNull { it.xs.size } ?: 0
    val glowJoin = if (maxPointsInSeries > 100) StrokeJoin.Bevel else StrokeJoin.Round

    return PreparedCartesianPlot(
        isBar = isBar,
        geometry = geom,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        plotLeft = plotLeft,
        plotRight = plotRight,
        plotTop = plotTop,
        plotBottom = plotBottom,
        yTicks = yTicks,
        extraZeroLineY = extraZeroLineY,
        xTicks = xTicks,
        tickLength = 4.dp.toPx(),
        gridDashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f),
        crosshairDashEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f),
        baselineStrokeWidth = 1.25.dp.toPx(),
        gridStrokeWidth = 1.dp.toPx(),
        xTolerance = xTolerance,
        xLabelsOverride = xLabelsOverride,
        sortedUniqueXs = sortedUniqueXs,
        seriesRaw = seriesRaw,
        preparedBars = preparedBars,
        preparedLines = preparedLines,
        glowStrokeNormal = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round, join = glowJoin),
        glowStrokeEmphasized = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = glowJoin),
        lineStrokeNormal = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        lineStrokeEmphasized = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        nodeStroke = Stroke(width = 2.1.dp.toPx()),
        restingHaloRadius = 5.8.dp.toPx(),
        restingNodeRadius = 3.6.dp.toPx(),
        hoverHaloRadius = 10.dp.toPx(),
        hoverRingRadius = 5.8.dp.toPx(),
        hoverCoreRadius = 4.dp.toPx(),
        palette = palette,
        allowImmediateCache = allowImmediateCache,
    )
}

private fun buildPreparedBars(
    seriesRaw: List<PreparedSeriesRaw>,
    geometry: CartesianPlotGeometry,
    canvasHeight: Float,
    palette: NoteeGraphPalette,
    density: Density,
): PreparedBarsData = with(density) {
    val seriesCount = seriesRaw.size.coerceAtLeast(1)
    val zeroY = geometry.yToPx(0.0, canvasHeight)
    val groupAvailWidth = (BAR_GROUP_WIDTH * geometry.xScale).toFloat().coerceAtLeast(2f)
    val rawSlot = groupAvailWidth / seriesCount
    val barGap = if (seriesCount > 1) minOf(4.dp.toPx(), rawSlot * 0.18f) else 0f
    val maxBarWidth = 52.dp.toPx()
    val barWidth = (rawSlot - barGap).coerceIn(2f, maxBarWidth)
    val actualGroupWidth = seriesCount * barWidth + (seriesCount - 1) * barGap

    val bandPad = minOf(10.dp.toPx(), (geometry.xScale.toFloat() - actualGroupWidth).coerceAtLeast(0f) * 0.35f)
    val bandWidth = actualGroupWidth + bandPad * 2f
    val bandTop = geometry.topPadding - 4.dp.toPx()
    val bandHeight = (canvasHeight - geometry.bottomPadding - geometry.topPadding + 4.dp.toPx()).coerceAtLeast(0f)
    val bandCorner = CornerRadius(8.dp.toPx())

    val maxCorner = 7.dp.toPx()
    val minShadowHeight = 4.dp.toPx()
    val minShadowWidth = 7.dp.toPx()
    val minRimDim = 10.dp.toPx()
    val sheenPx = 15.dp.toPx()
    val rimStrokeWidth = 1.dp.toPx()
    val rimInset = rimStrokeWidth * 0.55f
    val spread = if (palette.isDark) 2.2.dp.toPx() else 1.5.dp.toPx()
    val yShift = if (palette.isDark) 0f else 1.8.dp.toPx()
    val shadowBaseAlpha = if (palette.isDark) 0.16f else 0.085f
    val rimTopColor = Color.White.copy(alpha = if (palette.isDark) 0.30f else 0.42f)
    val rimBottomColor = Color.Black.copy(alpha = if (palette.isDark) 0.10f else 0.04f)

    val bars = ArrayList<PreparedBar>()
    seriesRaw.forEachIndexed { rank, series ->
        val leadTint = series.color.lighten(if (palette.isDark) 0.18f else 0.22f)
        val upperTint = series.color.lighten(0.055f)
        val midColor = series.color
        val baseShade = series.color.darken(0.065f)
        val shadowColor = series.color.copy(alpha = shadowBaseAlpha)

        for (i in series.xs.indices) {
            val x = series.xs[i]
            val y = series.ys[i]
            val topY = geometry.yToPx(y, canvasHeight)
            val barHeight = abs(topY - zeroY)
            if (barHeight < 0.5f) continue

            val isPositive = topY <= zeroY
            val barTop = minOf(topY, zeroY)
            val barBottom = maxOf(topY, zeroY)
            val cx = geometry.xToPx(x)
            val barLeft = cx - actualGroupWidth / 2f + rank * (barWidth + barGap)
            val barRight = barLeft + barWidth

            val corner = minOf(maxCorner, barWidth * 0.36f, barHeight * 0.48f).coerceAtLeast(0f)
            val topCorner = if (isPositive) CornerRadius(corner, corner) else CornerRadius.Zero
            val bottomCorner = if (isPositive) CornerRadius.Zero else CornerRadius(corner, corner)
            val barPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = barLeft,
                        top = barTop,
                        right = barRight,
                        bottom = barBottom,
                        topLeftCornerRadius = topCorner,
                        topRightCornerRadius = topCorner,
                        bottomRightCornerRadius = bottomCorner,
                        bottomLeftCornerRadius = bottomCorner,
                    )
                )
            }

            // Single refined ambient glow (dark) / soft elevation (light), strictly flush at zero
            val shadowPath = if (barHeight > minShadowHeight && barWidth >= minShadowWidth) {
                val shadowCorner = CornerRadius(corner + spread * 0.45f)
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = barLeft - spread,
                            top = if (isPositive) barTop + (if (palette.isDark) -spread * 0.45f else yShift) else barTop,
                            right = barRight + spread,
                            bottom = if (isPositive) barBottom else barBottom + (if (palette.isDark) spread * 0.45f else yShift),
                            topLeftCornerRadius = if (isPositive) shadowCorner else CornerRadius.Zero,
                            topRightCornerRadius = if (isPositive) shadowCorner else CornerRadius.Zero,
                            bottomRightCornerRadius = if (isPositive) CornerRadius.Zero else shadowCorner,
                            bottomLeftCornerRadius = if (isPositive) CornerRadius.Zero else shadowCorner,
                        )
                    )
                }
            } else null

            // Sculpted 4-stop vertical gradient with top specular sheen folded right in (no clipPath needed!)
            val sheenStop = minOf(0.26f, sheenPx / barHeight.coerceAtLeast(1f)).coerceIn(0.05f, 0.35f)
            val fillBrush = if (isPositive) {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to leadTint,
                        sheenStop to upperTint,
                        0.52f to midColor,
                        1f to baseShade,
                    ),
                    startY = barTop,
                    endY = barBottom.coerceAtLeast(barTop + 1f),
                )
            } else {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to baseShade,
                        0.48f to midColor,
                        (1f - sheenStop) to upperTint,
                        1f to leadTint,
                    ),
                    startY = barTop,
                    endY = barBottom.coerceAtLeast(barTop + 1f),
                )
            }

            // Inset bevel rim strictly inside the bar (zero clipPath!)
            val hasRim = barHeight >= minRimDim && barWidth >= minRimDim
            val rimPath = if (hasRim) {
                val insetCorner = (corner - rimInset).coerceAtLeast(0f)
                val insetTopC = if (isPositive) CornerRadius(insetCorner, insetCorner) else CornerRadius.Zero
                val insetBotC = if (isPositive) CornerRadius.Zero else CornerRadius(insetCorner, insetCorner)
                Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = barLeft + rimInset,
                            top = barTop + rimInset,
                            right = barRight - rimInset,
                            bottom = barBottom - rimInset,
                            topLeftCornerRadius = insetTopC,
                            topRightCornerRadius = insetTopC,
                            bottomRightCornerRadius = insetBotC,
                            bottomLeftCornerRadius = insetBotC,
                        )
                    )
                }
            } else null
            val rimBrush = if (hasRim) {
                Brush.verticalGradient(
                    colors = if (isPositive) listOf(rimTopColor, rimBottomColor) else listOf(rimBottomColor, rimTopColor),
                    startY = barTop,
                    endY = barBottom.coerceAtLeast(barTop + 1f),
                )
            } else null

            bars += PreparedBar(
                x = x,
                seriesIndex = rank,
                barPath = barPath,
                shadowPath = shadowPath,
                shadowColor = shadowColor,
                fillBrush = fillBrush,
                rimPath = rimPath,
                rimBrush = rimBrush,
            )
        }
    }

    PreparedBarsData(
        bars = bars,
        bandWidth = bandWidth,
        bandTop = bandTop,
        bandHeight = bandHeight,
        bandCorner = bandCorner,
        rimStroke = Stroke(width = rimStrokeWidth),
        hoverCatTolerance = geometry.xAxis.step * 0.25,
    )
}

private fun buildPreparedLines(
    seriesRaw: List<PreparedSeriesRaw>,
    geometry: CartesianPlotGeometry,
    canvasHeight: Float,
    plotTop: Float,
    plotBottom: Float,
    palette: NoteeGraphPalette,
    density: Density,
): List<PreparedLineSeries> = with(density) {
    val baselineY = geometry.baselineY.coerceIn(plotTop, plotBottom)
    val multiSeries = seriesRaw.size > 1
    val glowOffsetY = if (palette.isDark) 0f else 2.2.dp.toPx()
    val glowAlpha = if (palette.isDark) 0.24f else 0.15f
    val minRestingGap = 18.dp.toPx()
    val minCubicSpacing = 6.dp.toPx()

    seriesRaw.mapIndexed { rank, series ->
        val n = series.xs.size
        val points = List(n) { i -> Offset(geometry.xToPx(series.xs[i]), geometry.yToPx(series.ys[i], canvasHeight)) }
        val curvePath = if (n >= 2) buildMonotoneCubicPath(points, minCubicSpacing) else null
        var areaPath: Path? = null
        var areaBrush: Brush? = null
        if (curvePath != null) {
            var minY = points[0].y
            var maxY = points[0].y
            for (i in 1 until n) {
                val py = points[i].y
                if (py < minY) minY = py
                if (py > maxY) maxY = py
            }
            areaPath = Path().apply {
                addPath(curvePath)
                lineTo(points.last().x, baselineY)
                lineTo(points.first().x, baselineY)
                close()
            }
            val topAlpha = when {
                multiSeries && palette.isDark -> 0.17f
                multiSeries -> 0.12f
                palette.isDark -> 0.28f
                else -> 0.20f
            }
            val gradTop = minOf(minY, baselineY)
            val gradBottom = maxOf(maxY, baselineY).coerceAtLeast(gradTop + 1f)
            val colors = if (minY <= baselineY) {
                listOf(series.color.copy(alpha = topAlpha), series.color.copy(alpha = topAlpha * 0.28f), series.color.copy(alpha = 0f))
            } else {
                listOf(series.color.copy(alpha = 0f), series.color.copy(alpha = topAlpha * 0.28f), series.color.copy(alpha = topAlpha))
            }
            areaBrush = Brush.verticalGradient(
                colorStops = arrayOf(0f to colors[0], 0.62f to colors[1], 1f to colors[2]),
                startY = gradTop,
                endY = gradBottom,
            )
        }
        val avgGap = if (n >= 2) abs(points.last().x - points.first().x) / (n - 1) else Float.MAX_VALUE
        val showRestingNodes = n == 1 || (n <= 24 && avgGap >= minRestingGap)

        PreparedLineSeries(
            seriesIndex = rank,
            color = series.color,
            rawXs = series.xs,
            screenPoints = points,
            curvePath = curvePath,
            areaPath = areaPath,
            areaBrush = areaBrush,
            glowOffsetY = glowOffsetY,
            glowColor = series.color.copy(alpha = glowAlpha),
            showRestingNodes = showRestingNodes,
        )
    }
}

// Renders a prepared Cartesian plot with lazy resting ImageBitmap caching for scroll & line hover,
// falling back to fast zero-allocation vector drawing for exports, first frame, and bar/legend hover.
internal fun DrawScope.drawPreparedCartesianPlot(
    prepared: PreparedCartesianPlot,
    hoveredXValue: Double?,
    hoveredSeriesIndex: Int?,
    forExport: Boolean,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
) {
    val canUseRestingBitmap = !forExport && hoveredSeriesIndex == null && (!prepared.isBar || hoveredXValue == null)
    if (canUseRestingBitmap) {
        val cachedBmp = prepared.getOrBuildRestingBitmap(this)
        if (cachedBmp != null) {
            drawImage(cachedBmp)
        } else {
            drawPreparedGrid(prepared)
            if (prepared.isBar) {
                drawPreparedBars(prepared, hoveredCategoryX = null, hoveredSeriesIndex = null)
            } else {
                drawPreparedLinesBase(prepared, hoveredSeriesIndex = null)
            }
        }
    } else {
        drawPreparedGrid(prepared)
        if (prepared.isBar) {
            drawPreparedBars(prepared, hoveredCategoryX = hoveredXValue, hoveredSeriesIndex = hoveredSeriesIndex)
        } else {
            drawPreparedLinesBase(prepared, hoveredSeriesIndex = hoveredSeriesIndex)
        }
    }

    // Active line hover crosshair + luminous point gems (drawn directly over the resting bitmap!)
    if (!prepared.isBar && hoveredXValue != null && !forExport) {
        drawPreparedLineHoverOverlay(
            prepared = prepared,
            hoveredXValue = hoveredXValue,
            hoveredSeriesIndex = hoveredSeriesIndex,
        )
    }

    // Floating frosted tooltip for active hovered point/group
    if (hoveredXValue != null && !forExport) {
        val tooltip = prepared.getOrBuildTooltip(
            hoveredX = hoveredXValue,
            density = this,
            textMeasurer = textMeasurer,
            fontFamily = fontFamily,
            fontFeatures = fontFeatures,
        )
        if (tooltip != null) {
            drawPreparedTooltip(tooltip, prepared.palette)
        }
    }
}

private fun DrawScope.drawPreparedGrid(prepared: PreparedCartesianPlot) {
    val palette = prepared.palette
    val plotLeft = prepared.plotLeft
    val plotRight = prepared.plotRight
    val plotBottom = prepared.plotBottom

    prepared.yTicks.forEach { tick ->
        drawLine(
            color = if (tick.isBaseline) palette.baseline else palette.gridLine,
            start = Offset(plotLeft, tick.yPos),
            end = Offset(plotRight, tick.yPos),
            strokeWidth = if (tick.isBaseline) prepared.baselineStrokeWidth else prepared.gridStrokeWidth,
            pathEffect = if (tick.isBaseline) null else prepared.gridDashEffect,
        )
        drawText(
            textLayoutResult = tick.layout,
            color = palette.axisLabel,
            topLeft = tick.labelTopLeft,
        )
    }

    prepared.extraZeroLineY?.let { zeroY ->
        drawLine(
            color = palette.baseline,
            start = Offset(plotLeft, zeroY),
            end = Offset(plotRight, zeroY),
            strokeWidth = prepared.baselineStrokeWidth,
        )
    }

    val tickLen = prepared.tickLength
    prepared.xTicks.forEach { tick ->
        if (!prepared.isBar) {
            drawLine(
                color = palette.tickMark,
                start = Offset(tick.xPos, plotBottom),
                end = Offset(tick.xPos, plotBottom + tickLen),
                strokeWidth = prepared.gridStrokeWidth,
                cap = StrokeCap.Round,
            )
        }
        val layout = tick.layout ?: return@forEach
        if (tick.isSlanted) {
            rotate(-SLANT_DEGREES, pivot = tick.pivot) {
                drawText(
                    textLayoutResult = layout,
                    color = palette.axisLabel,
                    topLeft = tick.labelTopLeft,
                )
            }
        } else {
            drawText(
                textLayoutResult = layout,
                color = palette.axisLabel,
                topLeft = tick.labelTopLeft,
            )
        }
    }
}

private fun DrawScope.drawPreparedBars(
    prepared: PreparedCartesianPlot,
    hoveredCategoryX: Double?,
    hoveredSeriesIndex: Int?,
) {
    val barsData = prepared.preparedBars ?: return
    val palette = prepared.palette

    // Soft hover spotlight column behind the hovered category
    if (hoveredCategoryX != null) {
        val cx = prepared.geometry.xToPx(hoveredCategoryX)
        drawRoundRect(
            color = palette.hoverBand,
            topLeft = Offset(cx - barsData.bandWidth / 2f, barsData.bandTop),
            size = Size(barsData.bandWidth, barsData.bandHeight),
            cornerRadius = barsData.bandCorner,
        )
    }

    val hasHover = hoveredCategoryX != null || hoveredSeriesIndex != null
    val tol = barsData.hoverCatTolerance
    barsData.bars.forEach { bar ->
        var alpha = 1f
        var isHoveredBar = false
        if (hasHover) {
            val seriesDimmed = hoveredSeriesIndex != null && hoveredSeriesIndex != bar.seriesIndex
            val isHoveredCat = hoveredCategoryX != null && abs(bar.x - hoveredCategoryX) <= tol
            isHoveredBar = (isHoveredCat && !seriesDimmed) || hoveredSeriesIndex == bar.seriesIndex
            alpha = when {
                seriesDimmed -> 0.28f
                hoveredCategoryX != null && !isHoveredCat -> 0.58f
                else -> 1f
            }
        }

        // 1. Soft ambient glow / elevation
        bar.shadowPath?.let { sPath ->
            val shadowAlpha = if (isHoveredBar) (alpha * 1.45f).coerceAtMost(1f) else alpha
            drawPath(path = sPath, color = bar.shadowColor, alpha = shadowAlpha)
        }

        // 2. Sculpted 4-stop vertical gradient (with top specular sheen baked in)
        drawPath(path = bar.barPath, brush = bar.fillBrush, alpha = alpha)

        // Subtle luminous lift on active hovered bar without reallocating its gradient
        if (isHoveredBar) {
            drawPath(path = bar.barPath, color = Color.White, alpha = 0.08f * alpha)
        }

        // 3. Inset bevel contour (no clipPath!)
        val rimPath = bar.rimPath
        val rimBrush = bar.rimBrush
        if (rimPath != null && rimBrush != null) {
            drawPath(path = rimPath, brush = rimBrush, alpha = alpha, style = barsData.rimStroke)
        }
    }
}

private fun DrawScope.drawPreparedLinesBase(
    prepared: PreparedCartesianPlot,
    hoveredSeriesIndex: Int?,
) {
    val palette = prepared.palette

    // Pass 1: Soft translucent area washes under all curves
    prepared.preparedLines.forEach { series ->
        val areaPath = series.areaPath ?: return@forEach
        val areaBrush = series.areaBrush ?: return@forEach
        val seriesAlpha = when {
            hoveredSeriesIndex == null -> 1f
            hoveredSeriesIndex == series.seriesIndex -> 1f
            else -> 0.22f
        }
        drawPath(path = areaPath, brush = areaBrush, alpha = seriesAlpha)
    }

    // Pass 2: Floating glow/shadow + crisp curves + resting ringed jewel markers
    prepared.preparedLines.forEach { series ->
        val isEmphasized = hoveredSeriesIndex == series.seriesIndex
        val seriesAlpha = when {
            hoveredSeriesIndex == null -> 1f
            isEmphasized -> 1f
            else -> 0.26f
        }

        val curvePath = series.curvePath
        if (curvePath != null) {
            val glowStroke = if (isEmphasized) prepared.glowStrokeEmphasized else prepared.glowStrokeNormal
            if (series.glowOffsetY != 0f) {
                translate(top = series.glowOffsetY) {
                    drawPath(path = curvePath, color = series.glowColor, alpha = seriesAlpha, style = glowStroke)
                }
            } else {
                drawPath(path = curvePath, color = series.glowColor, alpha = seriesAlpha, style = glowStroke)
            }

            val lineStroke = if (isEmphasized) prepared.lineStrokeEmphasized else prepared.lineStrokeNormal
            drawPath(path = curvePath, color = series.color, alpha = seriesAlpha, style = lineStroke)
        }

        if (series.showRestingNodes) {
            val haloColor = series.color.copy(alpha = 0.16f * seriesAlpha)
            val ringColor = series.color.copy(alpha = seriesAlpha)
            series.screenPoints.forEach { point ->
                drawCircle(color = haloColor, radius = prepared.restingHaloRadius, center = point)
                drawCircle(color = palette.nodeCenterBg, radius = prepared.restingNodeRadius, center = point)
                drawCircle(color = ringColor, radius = prepared.restingNodeRadius, center = point, style = prepared.nodeStroke)
            }
        }
    }
}

private fun DrawScope.drawPreparedLineHoverOverlay(
    prepared: PreparedCartesianPlot,
    hoveredXValue: Double,
    hoveredSeriesIndex: Int?,
) {
    val palette = prepared.palette
    val hx = prepared.geometry.xToPx(hoveredXValue)
    drawLine(
        color = palette.crosshair,
        start = Offset(hx, prepared.plotTop),
        end = Offset(hx, prepared.plotBottom),
        strokeWidth = prepared.gridStrokeWidth,
        pathEffect = prepared.crosshairDashEffect,
    )

    val tol = prepared.xTolerance
    prepared.preparedLines.forEach { series ->
        if (hoveredSeriesIndex != null && hoveredSeriesIndex != series.seriesIndex) return@forEach
        val xs = series.rawXs
        for (i in xs.indices) {
            if (abs(xs[i] - hoveredXValue) <= tol) {
                val point = series.screenPoints[i]
                drawCircle(color = series.color.copy(alpha = 0.24f), radius = prepared.hoverHaloRadius, center = point)
                drawCircle(color = palette.nodeCenterBg, radius = prepared.hoverRingRadius, center = point)
                drawCircle(color = series.color, radius = prepared.hoverCoreRadius, center = point)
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

// Precomputes all donut slice Paths, Brushes, shadow geometry, and default center readout once in drawWithCache.
internal fun prepareDonutPlot(
    canvasWidth: Float,
    canvasHeight: Float,
    arcs: List<DonutSliceArc>,
    palette: NoteeGraphPalette,
    density: Density,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
    allowImmediateCache: Boolean = true,
): PreparedDonutPlot = with(density) {
    val total = arcs.sumOf { it.value }
    val hoverPop = 6.dp.toPx()
    val outerRadius = (min(canvasWidth, canvasHeight) / 2f - hoverPop).coerceAtLeast(12f)
    val innerRadius = outerRadius * DONUT_INNER_RATIO
    val ringThickness = outerRadius - innerRadius
    val midRadius = (outerRadius + innerRadius) / 2f
    val center = Offset(canvasWidth / 2f, canvasHeight / 2f)

    // 1. Precomputed downward ambient shadow rings
    val shadowSpecs = listOf(
        Triple(2.5.dp.toPx(), 0f, 0.50f),
        Triple(5.dp.toPx(), 1.5.dp.toPx(), 0.30f),
        Triple(8.dp.toPx(), 3.dp.toPx(), 0.14f),
    )
    val shadowColors = shadowSpecs.map { (_, _, w) -> palette.donutShadow.copy(alpha = palette.donutShadow.alpha * w) }
    val shadowCenters = shadowSpecs.map { (yShift, _, _) -> Offset(center.x, center.y + yShift) }
    val shadowStrokes = shadowSpecs.map { (_, spread, _) -> Stroke(width = (ringThickness - 1.dp.toPx() + spread).coerceAtLeast(2f)) }

    // 2. Precomputed annular sectors + brushes (zero clipPath!)
    val minSweep = arcs.minOfOrNull { it.sweepAngle } ?: 0f
    val gapAngle = if (arcs.size > 1) {
        val targetDeg = (2.4.dp.toPx() / midRadius * (180.0 / PI)).toFloat()
        minOf(targetDeg, 2.6f, minSweep * 0.28f)
    } else 0f

    val innerStop = (innerRadius / outerRadius).coerceIn(0.1f, 0.9f)
    val midStop = (innerStop + 1f) / 2f
    val radialRadius = (outerRadius + 2.dp.toPx()).coerceAtLeast(1f)
    val rimStrokeWidth = 1.dp.toPx()
    val rimInset = rimStrokeWidth * 0.5f
    val liftDist = hoverPop * 0.85f
    val liftScale = (outerRadius + 1.5.dp.toPx()) / outerRadius

    val diagStart = Offset(center.x - outerRadius, center.y - outerRadius)
    val diagEnd = Offset(center.x + outerRadius, center.y + outerRadius)
    val sharedSheenBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = if (palette.isDark) 0.11f else 0.075f),
            0.45f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (palette.isDark) 0.10f else 0.045f),
        ),
        start = diagStart,
        end = diagEnd,
    )
    val sharedRimBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = if (palette.isDark) 0.30f else 0.44f),
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (palette.isDark) 0.08f else 0.05f),
        ),
        start = diagStart,
        end = diagEnd,
    )

    val preparedSlices = arcs.map { arc ->
        val midAngleRad = ((arc.startAngle + arc.sweepAngle / 2f) * PI / 180.0).toFloat()
        val isFullCircle = arcs.size == 1 && arc.sweepAngle >= 359.5f
        val sliceStart = arc.startAngle + gapAngle / 2f
        val sliceSweep = (arc.sweepAngle - gapAngle).coerceAtLeast(0.5f)

        val slicePath = buildAnnularSectorPath(
            center = center,
            innerRadius = innerRadius,
            outerRadius = outerRadius,
            startAngle = sliceStart,
            sweepAngle = sliceSweep,
            isFullCircle = isFullCircle,
        )

        // Inset bevel rim stays 100% strictly inside the slice without needing clipPath(slicePath)
        val rimPath = if (ringThickness > 4.dp.toPx()) {
            val insetAngle = if (isFullCircle) 0f else ((rimInset / midRadius) * (180.0 / PI)).toFloat()
            val insetSweep = (sliceSweep - insetAngle * 2f).coerceAtLeast(0.4f)
            buildAnnularSectorPath(
                center = center,
                innerRadius = innerRadius + rimInset,
                outerRadius = outerRadius - rimInset,
                startAngle = sliceStart + insetAngle,
                sweepAngle = insetSweep,
                isFullCircle = isFullCircle,
            )
        } else null

        val innerShade = arc.color.darken(0.06f)
        val coreColor = arc.color
        val outerTint = arc.color.lighten(0.06f)
        val radialBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to innerShade,
                innerStop to innerShade,
                midStop to coreColor,
                0.96f to outerTint,
                1f to coreColor,
            ),
            center = center,
            radius = radialRadius,
        )

        PreparedDonutSlice(
            arc = arc,
            liftOffset = Offset(cos(midAngleRad) * liftDist, sin(midAngleRad) * liftDist),
            liftScale = liftScale,
            slicePath = slicePath,
            rimPath = rimPath,
            radialBrush = radialBrush,
            sheenBrush = sharedSheenBrush,
            rimBrush = sharedRimBrush,
            hoverHaloColor = arc.color.copy(alpha = if (palette.isDark) 0.30f else 0.22f),
        )
    }

    // 3. Pre-measure resting center total readout
    val canShowCenter = innerRadius >= 34.dp.toPx() && arcs.isNotEmpty()
    val maxTextWidth = (innerRadius * 1.54f).toInt().coerceAtLeast(1)
    var defaultTotalLayout: TextLayoutResult? = null
    var defaultTotalPos = Offset.Zero
    var defaultAccentTopLeft = Offset.Zero
    var defaultAccentSize = Size.Zero
    var defaultAccentCorner = CornerRadius.Zero
    val defaultAccentColor = arcs.firstOrNull()?.color?.copy(alpha = 0.55f) ?: Color.Transparent
    if (canShowCenter) {
        val totalText = formatGraphNumber(total)
        val baseSize = when {
            innerRadius < 46.dp.toPx() -> 13.sp
            totalText.length > 7 -> 14.sp
            totalText.length > 5 -> 16.sp
            else -> 19.sp
        }
        val layout = textMeasurer.measure(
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
        val totalH = layout.size.height + gap + accentH
        val topY = center.y - totalH / 2f
        defaultTotalLayout = layout
        defaultTotalPos = Offset(center.x - layout.size.width / 2f, topY)
        defaultAccentTopLeft = Offset(center.x - accentW / 2f, topY + layout.size.height + gap)
        defaultAccentSize = Size(accentW, accentH)
        defaultAccentCorner = CornerRadius(accentH / 2f)
    }

    PreparedDonutPlot(
        arcs = arcs,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        center = center,
        outerRadius = outerRadius,
        innerRadius = innerRadius,
        midRadius = midRadius,
        hoverPopPx = hoverPop,
        shadowColors = shadowColors,
        shadowCenters = shadowCenters,
        shadowStrokes = shadowStrokes,
        showInnerRing = innerRadius > 16.dp.toPx(),
        innerRingRadius = innerRadius - 4.5.dp.toPx(),
        innerRingStroke = Stroke(width = 1.dp.toPx()),
        hoverHaloStroke = Stroke(width = 7.dp.toPx(), join = StrokeJoin.Round),
        rimStroke = Stroke(width = rimStrokeWidth),
        slices = preparedSlices,
        defaultTotalLayout = defaultTotalLayout,
        defaultTotalPos = defaultTotalPos,
        defaultAccentTopLeft = defaultAccentTopLeft,
        defaultAccentSize = defaultAccentSize,
        defaultAccentCorner = defaultAccentCorner,
        defaultAccentColor = defaultAccentColor,
        canShowCenterReadout = canShowCenter,
        maxCenterTextWidth = maxTextWidth,
        palette = palette,
        allowImmediateCache = allowImmediateCache,
    )
}

internal fun DrawScope.drawPreparedDonutPlot(
    prepared: PreparedDonutPlot,
    hoveredSliceIndex: Int?,
    forExport: Boolean,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
) {
    if (prepared.slices.isEmpty()) return
    if (!forExport && hoveredSliceIndex == null) {
        val cachedBmp = prepared.getOrBuildRestingBitmap(this)
        if (cachedBmp != null) {
            drawImage(cachedBmp)
            return
        }
    }
    drawPreparedDonutVector(
        prepared = prepared,
        hoveredSliceIndex = hoveredSliceIndex,
        textMeasurer = textMeasurer,
        fontFamily = fontFamily,
        fontFeatures = fontFeatures,
    )
}

private fun DrawScope.drawPreparedDonutVector(
    prepared: PreparedDonutPlot,
    hoveredSliceIndex: Int?,
    textMeasurer: TextMeasurer?,
    fontFamily: FontFamily?,
    fontFeatures: String?,
) {
    val palette = prepared.palette

    // 1. Soft downward ambient shadow beneath the donut
    for (i in prepared.shadowColors.indices) {
        drawCircle(
            color = prepared.shadowColors[i],
            radius = prepared.midRadius,
            center = prepared.shadowCenters[i],
            style = prepared.shadowStrokes[i],
        )
    }

    // 2. Subtle inner watch-bezel hairline inside the donut hole
    if (prepared.showInnerRing) {
        drawCircle(
            color = palette.donutInnerRing,
            radius = prepared.innerRingRadius,
            center = prepared.center,
            style = prepared.innerRingStroke,
        )
    }

    // 3. Pre-built sculpted annular sectors (zero Path/Brush allocations, zero clipPath!)
    prepared.slices.forEach { slice ->
        val isHovered = hoveredSliceIndex == slice.arc.sourceIndex
        val sliceAlpha = if (hoveredSliceIndex != null && !isHovered) 0.62f else 1f
        if (isHovered) {
            translate(left = slice.liftOffset.x, top = slice.liftOffset.y) {
                scale(scale = slice.liftScale, pivot = prepared.center) {
                    drawPath(path = slice.slicePath, color = slice.hoverHaloColor, style = prepared.hoverHaloStroke)
                    drawPath(path = slice.slicePath, brush = slice.radialBrush, alpha = sliceAlpha)
                    drawPath(path = slice.slicePath, color = Color.White, alpha = 0.05f)
                    drawPath(path = slice.slicePath, brush = slice.sheenBrush, alpha = sliceAlpha)
                    slice.rimPath?.let { rp ->
                        drawPath(path = rp, brush = slice.rimBrush, alpha = sliceAlpha, style = prepared.rimStroke)
                    }
                }
            }
        } else {
            drawPath(path = slice.slicePath, brush = slice.radialBrush, alpha = sliceAlpha)
            drawPath(path = slice.slicePath, brush = slice.sheenBrush, alpha = sliceAlpha)
            slice.rimPath?.let { rp ->
                drawPath(path = rp, brush = slice.rimBrush, alpha = sliceAlpha, style = prepared.rimStroke)
            }
        }
    }

    // 4. Center summary readout inside the donut hole
    if (prepared.canShowCenterReadout) {
        val hoveredArc = hoveredSliceIndex?.let { idx -> prepared.arcs.firstOrNull { it.sourceIndex == idx } }
        if (hoveredArc != null && textMeasurer != null && fontFamily != null) {
            val readout = prepared.getOrBuildHoverReadout(
                hoveredArc = hoveredArc,
                density = this,
                textMeasurer = textMeasurer,
                fontFamily = fontFamily,
                fontFeatures = fontFeatures,
            )
            drawText(textLayoutResult = readout.pctLayout, color = readout.pctColor, topLeft = readout.pctPos)
            drawText(textLayoutResult = readout.valLayout, color = palette.tooltipValue, topLeft = readout.valPos)
            readout.labelLayout?.let { lbl ->
                drawText(textLayoutResult = lbl, color = palette.tooltipMuted, topLeft = readout.labelPos)
            }
        } else {
            prepared.defaultTotalLayout?.let { layout ->
                drawText(textLayoutResult = layout, color = palette.tooltipValue, topLeft = prepared.defaultTotalPos)
                drawRoundRect(
                    color = prepared.defaultAccentColor,
                    topLeft = prepared.defaultAccentTopLeft,
                    size = prepared.defaultAccentSize,
                    cornerRadius = prepared.defaultAccentCorner,
                )
            }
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

private fun buildPreparedTooltip(
    prepared: PreparedCartesianPlot,
    hoveredX: Double,
    density: Density,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
): PreparedTooltip? = with(density) {
    val tol = prepared.xTolerance
    val entries = ArrayList<Triple<Color, String, String>>(prepared.seriesRaw.size)
    var ySum = 0.0
    var yCount = 0
    prepared.seriesRaw.forEach { series ->
        val yVal = series.findYForX(hoveredX, tol) ?: return@forEach
        entries += Triple(series.color, series.label, "${formatGraphNumber(yVal)}${series.yUnitLabel}")
        ySum += prepared.geometry.yToPx(yVal, prepared.canvasHeight)
        yCount++
    }
    if (entries.isEmpty()) return null

    val header = prepared.xLabelsOverride?.getOrNull(hoveredX.toInt())
        ?: "${formatGraphNumber(hoveredX)}${prepared.geometry.xUnitLabel}"
    val anchorX = prepared.geometry.xToPx(hoveredX)
    val avgY = if (yCount > 0) (ySum / yCount).toFloat() else prepared.canvasHeight / 2f
    val anchorY = if (avgY.isFinite()) avgY else prepared.canvasHeight / 2f

    val padH = 10.dp.toPx()
    val padV = 8.dp.toPx()
    val rowGap = 4.dp.toPx()
    val dotSize = 7.dp.toPx()
    val dotGap = 6.dp.toPx()
    val colGap = 12.dp.toPx()
    val maxCardW = (prepared.canvasWidth * 0.62f).coerceAtLeast(110.dp.toPx())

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

    val nameStyle = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp)
    val valStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp,
        fontFeatureSettings = fontFeatures,
    )
    val rowMaxW = (maxCardW * 0.55f).toInt().coerceAtLeast(1)
    val measuredRows = entries.map { (color, name, value) ->
        val nameLayout = name.takeIf { it.isNotEmpty() }?.let {
            textMeasurer.measure(
                text = it,
                style = nameStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = rowMaxW),
            )
        }
        val valLayout = textMeasurer.measure(
            text = value,
            style = valStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = rowMaxW),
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

    val margin = 8.dp.toPx()
    val offset = 12.dp.toPx()
    val rawLeft = if (anchorX + offset + cardW <= prepared.canvasWidth - margin) anchorX + offset else anchorX - offset - cardW
    val left = rawLeft.coerceIn(margin, (prepared.canvasWidth - cardW - margin).coerceAtLeast(margin))
    val top = (anchorY - cardH / 2f).coerceIn(margin, (prepared.canvasHeight - cardH - margin).coerceAtLeast(margin))

    var y = top + padV
    val headerPos = Offset(left + padH, y)
    if (headerLayout != null) {
        y += headerLayout.size.height + 5.dp.toPx()
    }
    val preparedRows = measuredRows.map { (color, nameLayout, valLayout) ->
        val rowH = maxOf(nameLayout?.size?.height ?: 0, valLayout.size.height).toFloat()
        val row = PreparedTooltipRow(
            color = color,
            dotCenter = Offset(left + padH + dotSize / 2f, y + rowH / 2f),
            nameLayout = nameLayout,
            namePos = Offset(left + padH + dotSize + dotGap, y + (rowH - (nameLayout?.size?.height ?: 0)) / 2f),
            valueLayout = valLayout,
            valuePos = Offset(left + cardW - padH - valLayout.size.width, y + (rowH - valLayout.size.height) / 2f),
        )
        y += rowH + rowGap
        row
    }

    PreparedTooltip(
        cardLeft = left,
        cardTop = top,
        cardWidth = cardW,
        cardHeight = cardH,
        headerLayout = headerLayout,
        headerPos = headerPos,
        rows = preparedRows,
    )
}

private fun DrawScope.drawPreparedTooltip(
    tooltip: PreparedTooltip,
    palette: NoteeGraphPalette,
) {
    val left = tooltip.cardLeft
    val top = tooltip.cardTop
    val cardW = tooltip.cardWidth
    val cardH = tooltip.cardHeight
    val radius = CornerRadius(10.dp.toPx())
    val dotSize = 7.dp.toPx()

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

    tooltip.headerLayout?.let { hdr ->
        drawText(textLayoutResult = hdr, color = palette.tooltipTitle, topLeft = tooltip.headerPos)
    }
    tooltip.rows.forEach { row ->
        drawCircle(color = row.color.copy(alpha = 0.22f), radius = dotSize * 0.72f, center = row.dotCenter)
        drawCircle(color = row.color, radius = dotSize / 2f, center = row.dotCenter)
        row.nameLayout?.let { nm ->
            drawText(textLayoutResult = nm, color = palette.tooltipMuted, topLeft = row.namePos)
        }
        drawText(textLayoutResult = row.valueLayout, color = palette.tooltipValue, topLeft = row.valuePos)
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

// Builds a bottom-edge arc contour (bottom-left corner -> bottom edge -> bottom-right corner)
// shifted downward by [yShift] so exterior card shadows never enter the translucent card interior
// and never require an expensive ClipOp.Difference clipPath.
internal fun buildCardBottomShadowPath(width: Float, height: Float, radius: Float, yShift: Float): Path {
    val r = radius.coerceAtMost(minOf(width, height) / 2f).coerceAtLeast(0f)
    return Path().apply {
        if (r > 0.5f) {
            arcTo(
                rect = Rect(0f, height - 2f * r + yShift, 2f * r, height + yShift),
                startAngleDegrees = 140f,
                sweepAngleDegrees = -50f,
                forceMoveTo = true,
            )
            lineTo(width - r, height + yShift)
            arcTo(
                rect = Rect(width - 2f * r, height - 2f * r + yShift, width, height + yShift),
                startAngleDegrees = 90f,
                sweepAngleDegrees = -50f,
                forceMoveTo = false,
            )
        } else {
            moveTo(0f, height + yShift)
            lineTo(width, height + yShift)
        }
    }
}

internal const val DONUT_INNER_RATIO = 0.54f
internal const val SLANT_DEGREES = 40f
internal const val SLANTED_LABEL_LENGTH = 72
internal val SLANT_SIN = sin(SLANT_DEGREES * PI.toFloat() / 180f)
internal val SLANT_COS = cos(SLANT_DEGREES * PI.toFloat() / 180f)
private const val MAX_WRAPPED_LABELS = 8
private const val MAX_CUBIC_POINTS = 80
private const val MAX_CACHED_BITMAP_DIM = 4096
