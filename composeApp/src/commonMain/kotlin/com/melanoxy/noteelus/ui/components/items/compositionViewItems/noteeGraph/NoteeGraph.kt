package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

internal val GraphCardRadius = 14.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteeGraph(
    modifier: Modifier = Modifier,
    noteeGraphUiState: NoteeGraphUiState,
) {
    val textMeasurer = rememberTextMeasurer()
    val palette = rememberGraphPalette()
    val fontFamily = NoteeFontFamily()
    val forPdf = LocalDrawsPdf.current
    val forExport = forPdf || LocalPictureLoads.current != null
    val fontFeatures = if (forPdf) "liga 0, clig 0, calt 0" else "tnum"
    val density = LocalDensity.current

    val isPie = noteeGraphUiState.graphType == "pie"
    val isBar = noteeGraphUiState.graphType == "bar"
    val slices = if (isPie) noteeGraphUiState.graphItems.firstOrNull()?.yValues.orEmpty() else emptyList()
    val donutArcs = remember(isPie, slices, noteeGraphUiState.sliceColors, noteeGraphUiState.xLabels) {
        if (isPie) buildDonutSlices(slices, noteeGraphUiState.sliceColors, noteeGraphUiState.xLabels) else emptyList()
    }
    val primaryColor = if (isPie) {
        donutArcs.firstOrNull()?.color ?: Notee.colors.accent
    } else {
        noteeGraphUiState.graphItems.firstOrNull()?.color ?: Notee.colors.accent
    }

    var pointerOffset by remember(noteeGraphUiState) { mutableStateOf<Offset?>(null) }
    var hoveredLegendIndex by remember(noteeGraphUiState) { mutableStateOf<Int?>(null) }
    var canvasSizePx by remember { mutableStateOf(IntSize.Zero) }

    // Keep last computed Cartesian geometry so pointer moves snap to exact plotted X values
    var plotGeometry by remember(noteeGraphUiState) { mutableStateOf<CartesianPlotGeometry?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val radiusPx = GraphCardRadius.toPx()
                val cr = CornerRadius(radiusPx, radiusPx)
                val cardRect = RoundRect(Rect(Offset.Zero, size), cr)
                val cardPath = Path().apply { addRoundRect(cardRect) }

                // Subtle 2-layer exterior ambient shadow (clipped OUTSIDE cardPath so it never tints
                // the translucent card interior)
                clipPath(cardPath, clipOp = ClipOp.Difference) {
                    drawRoundRect(
                        color = palette.cardAmbientShadow.copy(alpha = palette.cardAmbientShadow.alpha * 0.45f),
                        topLeft = Offset(0f, 2.dp.toPx()),
                        size = size,
                        cornerRadius = cr,
                    )
                    drawRoundRect(
                        color = palette.cardAmbientShadow,
                        topLeft = Offset(0f, 1.dp.toPx()),
                        size = size,
                        cornerRadius = cr,
                    )
                }

                // Top-lit card surface gradient + soft primary accent corner bloom
                drawPath(
                    path = cardPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.cardTopBg, palette.cardBottomBg),
                        startY = 0f,
                        endY = size.height.coerceAtLeast(1f),
                    ),
                )
                clipPath(cardPath) {
                    val bloomRadius = maxOf(size.width * 0.55f, 160.dp.toPx())
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = if (palette.isDark) 0.08f else 0.032f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.14f, 0f),
                            radius = bloomRadius,
                        ),
                        radius = bloomRadius,
                        center = Offset(size.width * 0.14f, 0f),
                    )
                    // Delicate top inner highlight bevel
                    drawLine(
                        color = palette.cardInnerHighlight,
                        start = Offset(radiusPx * 0.6f, 0.75.dp.toPx()),
                        end = Offset(size.width - radiusPx * 0.6f, 0.75.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Crisp top-lit hairline border
                val borderStroke = 1.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.cardBorderTop, palette.cardBorderBottom),
                        startY = 0f,
                        endY = size.height.coerceAtLeast(1f),
                    ),
                    topLeft = Offset(borderStroke / 2f, borderStroke / 2f),
                    size = Size(
                        (size.width - borderStroke).coerceAtLeast(0f),
                        (size.height - borderStroke).coerceAtLeast(0f),
                    ),
                    cornerRadius = CornerRadius((radiusPx - borderStroke / 2f).coerceAtLeast(0f)),
                    style = Stroke(width = borderStroke),
                )
            }
            .padding(top = 12.dp, bottom = 10.dp),
    ) {
        if (noteeGraphUiState.title.isNotEmpty()) {
            Text(
                text = noteeGraphUiState.title,
                style = NoteeStyle().copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp,
                    letterSpacing = (-0.2).sp,
                    color = Notee.colors.text,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 2.dp),
            )
        }

        // Why a part of the graph is not drawn, one refined chip each
        noteeGraphUiState.chips.forEach { chip ->
            Text(
                text = stringResource(chip.text, *chip.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = PhoenixRedColor,
                    fontSize = SmallTextSize,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp)
                    .background(
                        PhoenixRedColor.copy(alpha = if (palette.isDark) 0.16f else 0.08f),
                        RoundedCornerShape(8.dp),
                    )
                    .border(
                        width = 0.75.dp,
                        color = PhoenixRedColor.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // Passive pointer hover tracking (never consumes clicks, long-presses, or scroll)
        val hoverModifier = if (forExport) {
            Modifier
        } else {
            Modifier.pointerInput(noteeGraphUiState) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                pointerOffset = event.changes.firstOrNull()?.position
                            }
                            PointerEventType.Exit -> {
                                pointerOffset = null
                            }
                        }
                    }
                }
            }
        }

        if (isPie) {
            if (donutArcs.isNotEmpty()) {
                val hoverPopPx = with(density) { 6.dp.toPx() }
                val pointerSlice = pointerOffset?.let { pos ->
                    if (canvasSizePx.width > 0 && canvasSizePx.height > 0) {
                        hitTestDonutSlice(
                            pointer = pos,
                            canvasSize = Size(canvasSizePx.width.toFloat(), canvasSizePx.height.toFloat()),
                            arcs = donutArcs,
                            hoverPopPx = hoverPopPx,
                        )
                    } else null
                }
                val activeSlice = hoveredLegendIndex ?: pointerSlice

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(noteeGraphUiState.height.dp)
                        .padding(vertical = 4.dp, horizontal = 8.dp)
                        .onSizeChanged { canvasSizePx = it }
                        .then(hoverModifier),
                ) {
                    drawSculptedDonut(
                        arcs = donutArcs,
                        palette = palette,
                        textMeasurer = textMeasurer,
                        fontFamily = fontFamily,
                        fontFeatures = fontFeatures,
                        hoveredSliceIndex = activeSlice,
                    )
                }
            }
        } else if (noteeGraphUiState.graphItems.isNotEmpty()) {
            // Resolve hovered X value from pointer position
            val hoveredXValue = remember(pointerOffset, plotGeometry, noteeGraphUiState.graphItems) {
                val ptr = pointerOffset ?: return@remember null
                val geom = plotGeometry ?: return@remember null
                val plotRight = canvasSizePx.width - geom.rightPadding
                val plotBottom = canvasSizePx.height - geom.bottomPadding
                if (ptr.x < geom.leftPadding - 16f || ptr.x > plotRight + 16f ||
                    ptr.y < geom.topPadding - 16f || ptr.y > plotBottom + 16f
                ) {
                    return@remember null
                }
                val allXs = noteeGraphUiState.graphItems
                    .flatMap { item -> graphPoints(item.xValues, item.yValues).map { it.first } }
                    .distinct()
                allXs.minByOrNull { x -> abs(geom.xToPx(x) - ptr.x) }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(noteeGraphUiState.height.dp)
                    .align(Alignment.CenterHorizontally)
                    .clipToBounds()
                    .onSizeChanged { canvasSizePx = it }
                    .then(hoverModifier),
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height

                val yAxis = graphAxis(
                    noteeGraphUiState.graphItems.flatMap { it.yValues } + if (isBar) listOf(0.0) else emptyList(),
                    maxTicks = graphTicksFor(noteeGraphUiState.height.toFloat()),
                )
                val xAxis = (noteeGraphUiState.xLabels?.let { graphLabelAxis(it.size) }
                    ?: graphAxis(noteeGraphUiState.graphItems.flatMap { it.xValues }))
                    .let { axis -> if (isBar) axis.withRoomForBars() else axis }

                val xUnitLabel = noteeGraphUiState.graphItems.firstOrNull()?.xUnitLabel ?: ""
                val yUnitLabel = noteeGraphUiState.graphItems.firstOrNull()?.yUnitLabel ?: ""
                val xLabels = noteeGraphUiState.xLabels
                    ?: xAxis.ticks.map { x -> "${graphTickLabel(x, xAxis.step)}$xUnitLabel" }

                val yMeasureStyle = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Right,
                    fontFeatureSettings = fontFeatures,
                )
                var maxYLabelWidth = 0f
                yAxis.ticks.forEach { y ->
                    val yLabel = textMeasurer.measure(
                        text = "${graphTickLabel(y, yAxis.step)}$yUnitLabel",
                        style = yMeasureStyle,
                    )
                    maxYLabelWidth = maxOf(maxYLabelWidth, yLabel.size.width.toFloat())
                }

                val xMeasureStyle = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = fontFeatures,
                )
                var maxXLabelHeight = 0f
                var maxXLabelWidth = 0f
                xLabels.forEach { label ->
                    val xLabel = textMeasurer.measure(text = label, style = xMeasureStyle)
                    maxXLabelHeight = maxOf(maxXLabelHeight, xLabel.size.height.toFloat())
                    maxXLabelWidth = maxOf(maxXLabelWidth, xLabel.size.width.toFloat())
                }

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
                if (xLabelEvery > 1 && noteeGraphUiState.xLabels != null && xLabels.size <= MAX_WRAPPED_LABELS) {
                    xLabelEvery = 1
                    val room = tickGap * 0.92f
                    fun longestWord(size: TextUnit) = xLabels.flatMap { it.split(' ') }.maxOfOrNull { word ->
                        textMeasurer.measure(
                            word,
                            TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = size),
                        ).size.width
                    } ?: 0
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
                    if (isXLabelSlanted) {
                        val firstMeasured = xLabels.firstOrNull()?.let { first ->
                            textMeasurer.measureGraphXLabel(first, xLabelWidth, xLabelSize, true, fontFamily, fontFeatures).size
                        }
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
                    maxXLabelHeight = xLabels.maxOf { label ->
                        val measured = textMeasurer.measureGraphXLabel(
                            text = label,
                            width = xLabelWidth,
                            size = xLabelSize,
                            isSlanted = isXLabelSlanted,
                            fontFamily = fontFamily,
                            fontFeatures = fontFeatures,
                        ).size
                        if (isXLabelSlanted) measured.width * SLANT_SIN + measured.height * SLANT_COS else measured.height.toFloat()
                    }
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
                plotGeometry = geom

                drawGraphGrid(
                    geometry = geom,
                    isBar = isBar,
                    textMeasurer = textMeasurer,
                    palette = palette,
                    fontFamily = fontFamily,
                    fontFeatures = fontFeatures,
                )

                if (isBar) {
                    drawSculptedBars(
                        items = noteeGraphUiState.graphItems,
                        geometry = geom,
                        palette = palette,
                        hoveredCategoryX = hoveredXValue,
                        hoveredSeriesIndex = hoveredLegendIndex,
                    )
                } else {
                    drawLuminousLines(
                        items = noteeGraphUiState.graphItems,
                        geometry = geom,
                        palette = palette,
                        hoveredXValue = hoveredXValue,
                        hoveredSeriesIndex = hoveredLegendIndex,
                    )
                }

                // Floating frosted tooltip for active hovered point/group
                if (hoveredXValue != null && !forExport) {
                    val xTol = maxOf(xAxis.step * 1e-3, (xAxis.end - xAxis.start) * 1e-4)
                    val matchedEntries = noteeGraphUiState.graphItems.mapNotNull { item ->
                        val point = graphPoints(item.xValues, item.yValues)
                            .firstOrNull { (px, _) -> abs(px - hoveredXValue) <= xTol }
                            ?: return@mapNotNull null
                        val valText = "${formatGraphNumber(point.second)}${item.yUnitLabel}"
                        Triple(item.color, item.label, valText)
                    }
                    if (matchedEntries.isNotEmpty()) {
                        val headerText = noteeGraphUiState.xLabels?.getOrNull(hoveredXValue.toInt())
                            ?: "${formatGraphNumber(hoveredXValue)}$xUnitLabel"
                        val anchorX = geom.xToPx(hoveredXValue)
                        val avgY = noteeGraphUiState.graphItems.mapNotNull { item ->
                            graphPoints(item.xValues, item.yValues)
                                .firstOrNull { (px, _) -> abs(px - hoveredXValue) <= xTol }
                                ?.let { (_, py) -> geom.yToPx(py, canvasHeight) }
                        }.average().toFloat()
                        drawHoverTooltip(
                            header = headerText,
                            entries = matchedEntries,
                            anchorX = anchorX,
                            anchorY = if (avgY.isFinite()) avgY else canvasHeight / 2f,
                            palette = palette,
                            textMeasurer = textMeasurer,
                            fontFamily = fontFamily,
                            fontFeatures = fontFeatures,
                        )
                    }
                }
            }
        }

        // Legend micro-pills: series for line/bar, positive slices (+ share %) for pie/donut
        val legendEntries: List<GraphLegendEntry> = if (isPie) {
            donutArcs.map { arc ->
                GraphLegendEntry(
                    index = arc.sourceIndex,
                    color = arc.color,
                    label = arc.label,
                    badge = formatGraphPercent(arc.share),
                )
            }
        } else {
            noteeGraphUiState.graphItems.mapIndexed { index, item ->
                GraphLegendEntry(
                    index = index,
                    color = item.color,
                    label = item.label,
                    badge = null,
                )
            }
        }

        if (legendEntries.any { it.label.isNotEmpty() }) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                legendEntries.forEach { entry ->
                    GraphLegendPill(
                        entry = entry,
                        palette = palette,
                        interactive = !forExport,
                        isHighlighted = hoveredLegendIndex == entry.index,
                        onHoverChange = { hovered ->
                            hoveredLegendIndex = if (hovered) entry.index else if (hoveredLegendIndex == entry.index) null else hoveredLegendIndex
                        },
                    )
                }
            }
        }
    }
}

private data class GraphLegendEntry(
    val index: Int,
    val color: Color,
    val label: String,
    val badge: String?,
)

@Composable
private fun GraphLegendPill(
    entry: GraphLegendEntry,
    palette: NoteeGraphPalette,
    interactive: Boolean,
    isHighlighted: Boolean,
    onHoverChange: (Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    if (interactive) {
        androidx.compose.runtime.LaunchedEffect(isHovered) {
            onHoverChange(isHovered)
        }
    }
    val bg by animateColorAsState(
        if (isHighlighted || isHovered) palette.legendPillHoverBg else palette.legendPillBg,
    )
    val borderColor by animateColorAsState(
        if (isHighlighted || isHovered) entry.color.copy(alpha = 0.45f) else palette.legendPillBorder,
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, borderColor, CircleShape)
            .then(if (interactive) Modifier.hoverable(interaction) else Modifier)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        // Luminous dot swatch with delicate top highlight
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(entry.color.lighten(0.12f), entry.color, entry.color.darken(0.08f)),
                    ),
                ),
        )
        if (entry.label.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = entry.label,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.badge != null && entry.label.isNotEmpty()) {
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = entry.badge,
                style = NoteeStyle().copy(
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.textMuted,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

// The width of a group of bars, in steps between two labels
internal const val BAR_GROUP_WIDTH = 0.8

// How many categories a graph writes each of on two lines rather than dropping some
private const val MAX_WRAPPED_LABELS = 8
