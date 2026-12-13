package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal val GraphCardRadius = 14.dp

@Immutable
private data class GraphPlotKey(
    val graphType: String,
    val graphItems: List<NoteeGraphItem>,
    val xLabels: List<String>?,
    val sliceColors: List<Color>,
    val height: Int,
)

// Holds discrete hover targets read ONLY during the draw phase (never in composition) alongside
// plain non-State references to the latest prepared plot geometry for zero-allocation hit-testing.
@Stable
private class GraphInteractionState {
    var hoveredXValue by mutableStateOf<Double?>(null)
    var hoveredPointerSlice by mutableStateOf<Int?>(null)
    var hoveredLegendIndex by mutableStateOf<Int?>(null)

    var cartesianPlot: PreparedCartesianPlot? = null
    var donutPlot: PreparedDonutPlot? = null
}

// Tracks rapid consecutive rebuilds (window resize, height-slider drag, rapid typing in split view)
// so steady graphs cache immediately for 120fps scroll/hover while interactive drags never churn bitmaps.
@Stable
private class GraphCacheThrottle {
    var lastBuildMark: TimeMark? = null

    fun shouldCacheImmediately(): Boolean {
        val prev = lastBuildMark
        val now = TimeSource.Monotonic.markNow()
        lastBuildMark = now
        return prev == null || prev.elapsedNow() > 250.milliseconds
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteeGraph(
    modifier: Modifier = Modifier,
    noteeGraphUiState: NoteeGraphUiState,
) {
    // Generous cache so axis ticks, wrapped labels, and tooltip entries never thrash on hover
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    val palette = rememberGraphPalette()
    val fontFamily = NoteeFontFamily()
    val forPdf = LocalDrawsPdf.current
    val forExport = forPdf || LocalPictureLoads.current != null
    val fontFeatures = if (forPdf) "liga 0, clig 0, calt 0" else "tnum"

    val plotKey = remember(
        noteeGraphUiState.graphType,
        noteeGraphUiState.graphItems,
        noteeGraphUiState.xLabels,
        noteeGraphUiState.sliceColors,
        noteeGraphUiState.height,
    ) {
        GraphPlotKey(
            graphType = noteeGraphUiState.graphType,
            graphItems = noteeGraphUiState.graphItems,
            xLabels = noteeGraphUiState.xLabels,
            sliceColors = noteeGraphUiState.sliceColors,
            height = noteeGraphUiState.height,
        )
    }

    val isPie = plotKey.graphType == "pie"
    val donutArcs = remember(plotKey) {
        if (isPie) {
            val slices = plotKey.graphItems.firstOrNull()?.yValues.orEmpty()
            buildDonutSlices(slices, plotKey.sliceColors, plotKey.xLabels)
        } else {
            emptyList()
        }
    }
    val primaryColor = if (isPie) {
        donutArcs.firstOrNull()?.color ?: Notee.colors.accent
    } else {
        plotKey.graphItems.firstOrNull()?.color ?: Notee.colors.accent
    }

    val interactionState = remember(plotKey) { GraphInteractionState() }
    val cacheThrottle = remember { GraphCacheThrottle() }

    val cardModifier = remember(palette, primaryColor) {
        Modifier.drawWithCache {
            val radiusPx = GraphCardRadius.toPx()
            val cr = CornerRadius(radiusPx, radiusPx)
            val borderStrokePx = 1.dp.toPx()

            // Exterior bottom-edge shadow arcs (strictly outside the card so translucent light-mode
            // surfaces stay pure without any expensive ClipOp.Difference path clip)
            val shadowPath1 = buildCardBottomShadowPath(size.width, size.height, radiusPx, 1.dp.toPx())
            val shadowPath2 = buildCardBottomShadowPath(size.width, size.height, radiusPx, 2.dp.toPx())
            val shadowStroke1 = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)
            val shadowStroke2 = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            val shadowColor1 = palette.cardAmbientShadow
            val shadowColor2 = palette.cardAmbientShadow.copy(alpha = palette.cardAmbientShadow.alpha * 0.45f)

            val bgBrush = Brush.verticalGradient(
                colors = listOf(palette.cardTopBg, palette.cardBottomBg),
                startY = 0f,
                endY = size.height.coerceAtLeast(1f),
            )

            val bloomRadius = minOf(maxOf(size.width * 0.36f, 140.dp.toPx()), 240.dp.toPx())
            val bloomCenter = Offset(size.width * 0.14f, 0f)
            val bloomBrush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = if (palette.isDark) 0.085f else 0.035f),
                    Color.Transparent,
                ),
                center = bloomCenter,
                radius = bloomRadius,
            )
            // Bound bloom fill tightly to the quadrant where alpha > 0 while preserving top corners
            val bloomSize = Size(
                minOf(size.width, bloomCenter.x + bloomRadius),
                minOf(size.height, bloomRadius),
            )

            val highlightY = 0.75.dp.toPx()
            val highlightStart = Offset(radiusPx * 0.75f, highlightY)
            val highlightEnd = Offset((size.width - radiusPx * 0.75f).coerceAtLeast(radiusPx * 0.75f), highlightY)
            val highlightStrokeWidth = 1.dp.toPx()

            val borderBrush = Brush.verticalGradient(
                colors = listOf(palette.cardBorderTop, palette.cardBorderBottom),
                startY = 0f,
                endY = size.height.coerceAtLeast(1f),
            )
            val borderTopLeft = Offset(borderStrokePx / 2f, borderStrokePx / 2f)
            val borderSize = Size(
                (size.width - borderStrokePx).coerceAtLeast(0f),
                (size.height - borderStrokePx).coerceAtLeast(0f),
            )
            val borderCr = CornerRadius((radiusPx - borderStrokePx / 2f).coerceAtLeast(0f))
            val borderStroke = Stroke(width = borderStrokePx)

            onDrawBehind {
                drawPath(path = shadowPath2, color = shadowColor2, style = shadowStroke2)
                drawPath(path = shadowPath1, color = shadowColor1, style = shadowStroke1)
                drawRoundRect(brush = bgBrush, size = size, cornerRadius = cr)
                drawRoundRect(brush = bloomBrush, size = bloomSize, cornerRadius = cr)
                if (highlightEnd.x > highlightStart.x) {
                    drawLine(
                        color = palette.cardInnerHighlight,
                        start = highlightStart,
                        end = highlightEnd,
                        strokeWidth = highlightStrokeWidth,
                    )
                }
                drawRoundRect(
                    brush = borderBrush,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCr,
                    style = borderStroke,
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(cardModifier)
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

        if (isPie) {
            if (donutArcs.isNotEmpty()) {
                DonutGraphCanvas(
                    plotKey = plotKey,
                    arcs = donutArcs,
                    palette = palette,
                    textMeasurer = textMeasurer,
                    fontFamily = fontFamily,
                    fontFeatures = fontFeatures,
                    forExport = forExport,
                    interactionState = interactionState,
                    cacheThrottle = cacheThrottle,
                )
            }
        } else if (plotKey.graphItems.isNotEmpty()) {
            CartesianGraphCanvas(
                plotKey = plotKey,
                palette = palette,
                textMeasurer = textMeasurer,
                fontFamily = fontFamily,
                fontFeatures = fontFeatures,
                forExport = forExport,
                interactionState = interactionState,
                cacheThrottle = cacheThrottle,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        // Legend micro-pills: series for line/bar, positive slices (+ share %) for pie/donut
        val legendEntries = remember(plotKey, donutArcs) {
            if (isPie) {
                donutArcs.map { arc ->
                    GraphLegendEntry(
                        index = arc.sourceIndex,
                        color = arc.color,
                        label = arc.label,
                        badge = formatGraphPercent(arc.share),
                    )
                }
            } else {
                plotKey.graphItems.mapIndexed { index, item ->
                    GraphLegendEntry(
                        index = index,
                        color = item.color,
                        label = item.label,
                        badge = null,
                    )
                }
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
                        interactionState = interactionState,
                    )
                }
            }
        }
    }
}

@Composable
private fun DonutGraphCanvas(
    plotKey: GraphPlotKey,
    arcs: List<DonutSliceArc>,
    palette: NoteeGraphPalette,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
    forExport: Boolean,
    interactionState: GraphInteractionState,
    cacheThrottle: GraphCacheThrottle,
) {
    val hoverModifier = if (forExport) {
        Modifier
    } else {
        Modifier.pointerInput(plotKey, interactionState) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move -> {
                            val pos = event.changes.firstOrNull()?.position
                            interactionState.hoveredPointerSlice = if (pos != null) {
                                interactionState.donutPlot?.hitTestSlice(pos)
                            } else {
                                null
                            }
                        }
                        PointerEventType.Exit -> {
                            interactionState.hoveredPointerSlice = null
                        }
                    }
                }
            }
        }
    }

    val drawModifier = remember(arcs, palette, textMeasurer, fontFamily, fontFeatures, forExport, interactionState, cacheThrottle) {
        Modifier.drawWithCache {
            val prepared = prepareDonutPlot(
                canvasWidth = size.width,
                canvasHeight = size.height,
                arcs = arcs,
                palette = palette,
                density = this,
                textMeasurer = textMeasurer,
                fontFamily = fontFamily,
                fontFeatures = fontFeatures,
                allowImmediateCache = cacheThrottle.shouldCacheImmediately(),
            )
            interactionState.donutPlot = prepared
            onDrawBehind {
                val activeSlice = interactionState.hoveredLegendIndex ?: interactionState.hoveredPointerSlice
                drawPreparedDonutPlot(
                    prepared = prepared,
                    hoveredSliceIndex = activeSlice,
                    forExport = forExport,
                    textMeasurer = textMeasurer,
                    fontFamily = fontFamily,
                    fontFeatures = fontFeatures,
                )
            }
        }
    }

    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(plotKey.height.dp)
            .padding(vertical = 4.dp, horizontal = 8.dp)
            .then(hoverModifier)
            .then(drawModifier),
    )
}

@Composable
private fun CartesianGraphCanvas(
    plotKey: GraphPlotKey,
    palette: NoteeGraphPalette,
    textMeasurer: TextMeasurer,
    fontFamily: FontFamily,
    fontFeatures: String?,
    forExport: Boolean,
    interactionState: GraphInteractionState,
    cacheThrottle: GraphCacheThrottle,
    modifier: Modifier = Modifier,
) {
    val hoverModifier = if (forExport) {
        Modifier
    } else {
        Modifier.pointerInput(plotKey, interactionState) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move -> {
                            val pos = event.changes.firstOrNull()?.position
                            interactionState.hoveredXValue = if (pos != null) {
                                interactionState.cartesianPlot?.hitTestX(pos)
                            } else {
                                null
                            }
                        }
                        PointerEventType.Exit -> {
                            interactionState.hoveredXValue = null
                        }
                    }
                }
            }
        }
    }

    val drawModifier = remember(plotKey, palette, textMeasurer, fontFamily, fontFeatures, forExport, interactionState, cacheThrottle) {
        Modifier.drawWithCache {
            val prepared = prepareCartesianPlot(
                canvasWidth = size.width,
                canvasHeight = size.height,
                heightDp = plotKey.height.toFloat(),
                isBar = plotKey.graphType == "bar",
                graphItems = plotKey.graphItems,
                xLabelsOverride = plotKey.xLabels,
                palette = palette,
                density = this,
                textMeasurer = textMeasurer,
                fontFamily = fontFamily,
                fontFeatures = fontFeatures,
                allowImmediateCache = cacheThrottle.shouldCacheImmediately(),
            )
            interactionState.cartesianPlot = prepared
            onDrawBehind {
                drawPreparedCartesianPlot(
                    prepared = prepared,
                    hoveredXValue = interactionState.hoveredXValue,
                    hoveredSeriesIndex = interactionState.hoveredLegendIndex,
                    forExport = forExport,
                    textMeasurer = textMeasurer,
                    fontFamily = fontFamily,
                    fontFeatures = fontFeatures,
                )
            }
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(plotKey.height.dp)
            .clipToBounds()
            .then(hoverModifier)
            .then(drawModifier),
    )
}

@Immutable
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
    interactionState: GraphInteractionState,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    if (interactive) {
        LaunchedEffect(isHovered, entry.index, interactionState) {
            if (isHovered) {
                interactionState.hoveredLegendIndex = entry.index
            } else if (interactionState.hoveredLegendIndex == entry.index) {
                interactionState.hoveredLegendIndex = null
            }
        }
    }
    val bgState = animateColorAsState(
        if (isHovered) palette.legendPillHoverBg else palette.legendPillBg,
    )
    val borderColorState = animateColorAsState(
        if (isHovered) entry.color.copy(alpha = 0.45f) else palette.legendPillBorder,
    )
    val swatchBrush = remember(entry.color) {
        Brush.verticalGradient(
            colors = listOf(entry.color.lighten(0.12f), entry.color, entry.color.darken(0.08f)),
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .drawBehind {
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = bgState.value, cornerRadius = radius)
                val stroke = 0.75.dp.toPx()
                drawRoundRect(
                    color = borderColorState.value,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((size.height / 2f - stroke / 2f).coerceAtLeast(0f)),
                    style = Stroke(width = stroke),
                )
            }
            .then(if (interactive) Modifier.hoverable(interaction) else Modifier)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        // Luminous dot swatch with delicate top highlight
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(swatchBrush),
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
