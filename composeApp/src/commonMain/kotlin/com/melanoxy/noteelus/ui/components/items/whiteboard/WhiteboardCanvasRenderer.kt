package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.notee.whiteboard.AlignmentGuide
import com.melanoxy.noteelus.core.notee.whiteboard.BoardArrowHead
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBounds
import com.melanoxy.noteelus.core.notee.whiteboard.BoardCamera
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorRouting
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFontStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardPoint
import com.melanoxy.noteelus.core.notee.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextAlign
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class WhiteboardNoteCardDisplay(
    val noteUuid: String,
    val noteId: Long? = null,
    val title: String,
    val excerpt: String,
    val iconRaw: String? = null,
    val containerColor: ContainerColor? = null,
    val isLocked: Boolean = false,
    val isMissing: Boolean = false,
)

data class LaserSample(
    val point: BoardPoint,
    val timestampMs: Long,
)

data class WhiteboardRenderOverlay(
    val selectedIds: Set<String> = emptySet(),
    val hoveredElementId: String? = null,
    val editingTextElementId: String? = null,
    val activeGuides: List<AlignmentGuide> = emptyList(),
    val marqueeWorldRect: BoardBounds? = null,
    val previewElement: BoardElement? = null,
    val snapAnchorPoint: BoardPoint? = null,
    val eraserCursorWorld: BoardPoint? = null,
    val eraserRadiusWorld: Float = 14f,
    val laserTrail: List<LaserSample> = emptyList(),
    val laserNowMs: Long = 0L,
    val highlightedSearchElementId: String? = null,
    val showBackdrop: Boolean = true,
    val isPdfExport: Boolean = false,
)

data class WhiteboardRenderAssets(
    val imagesByStoredName: Map<String, ImageBitmap> = emptyMap(),
    val noteCardsByUuid: Map<String, WhiteboardNoteCardDisplay> = emptyMap(),
    val noteIconPainter: (String?) -> VectorPainter? = { null },
    val lockPainter: VectorPainter? = null,
    val lockedCardLabel: String = "Locked",
    val missingImageLabel: String = "Image",
    val untitledNoteLabel: String = "Untitled",
    val untitledFrameLabel: String = "Frame",
)

fun cameraToFitBounds(
    bounds: BoardBounds?,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    paddingPx: Float = 32f,
    minZoom: Float = 0.15f,
    maxZoom: Float = 2.0f,
): BoardCamera {
    if (bounds == null || viewportWidthPx <= 1f || viewportHeightPx <= 1f) {
        return BoardCamera(panX = viewportWidthPx * 0.5f, panY = viewportHeightPx * 0.5f, zoom = 1f)
    }
    val contentW = bounds.width.coerceAtLeast(48f)
    val contentH = bounds.height.coerceAtLeast(48f)
    val availW = (viewportWidthPx - 2f * paddingPx).coerceAtLeast(32f)
    val availH = (viewportHeightPx - 2f * paddingPx).coerceAtLeast(32f)
    val zoom = min(availW / contentW, availH / contentH).coerceIn(minZoom, maxZoom)
    val panX = viewportWidthPx * 0.5f - bounds.centerX * zoom
    val panY = viewportHeightPx * 0.5f - bounds.centerY * zoom
    return BoardCamera(panX = panX, panY = panY, zoom = zoom)
}

fun screenToWorld(screen: Offset, camera: BoardCamera): BoardPoint =
    BoardPoint(
        x = (screen.x - camera.panX) / camera.zoom,
        y = (screen.y - camera.panY) / camera.zoom,
    )

fun worldToScreen(world: BoardPoint, camera: BoardCamera): Offset =
    Offset(
        x = world.x * camera.zoom + camera.panX,
        y = world.y * camera.zoom + camera.panY,
    )

/** The lookups and draw order [drawWhiteboardDocument] derives from the elements. */
class WhiteboardElementIndex(elements: List<BoardElement>) {
    val byId: Map<String, BoardElement> = elements.associateBy { it.id }
    val sortedFrames: List<BoardElement.Frame> = elements.filterIsInstance<BoardElement.Frame>().sortedBy { it.zIndex }
    val sortedNonFrames: List<BoardElement> = elements.filter { it !is BoardElement.Frame }.sortedBy { it.zIndex }
}

/** Keeps the last index, rebuilt as soon as the element list or the preview element is another instance. */
class WhiteboardElementIndexCache {
    private var elements: List<BoardElement>? = null
    private var preview: BoardElement? = null
    private var index: WhiteboardElementIndex? = null

    fun indexFor(elements: List<BoardElement>, preview: BoardElement?): WhiteboardElementIndex {
        index?.let { if (this.elements === elements && this.preview === preview) return it }
        val built = WhiteboardElementIndex(if (preview != null) elements + preview else elements)
        this.elements = elements
        this.preview = preview
        index = built
        return built
    }
}

fun DrawScope.drawWhiteboardDocument(
    doc: WhiteboardDocument,
    camera: BoardCamera,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    monoFontFamily: FontFamily,
    assets: WhiteboardRenderAssets = WhiteboardRenderAssets(),
    overlay: WhiteboardRenderOverlay = WhiteboardRenderOverlay(),
    indexCache: WhiteboardElementIndexCache = WhiteboardElementIndexCache(),
) {
    val bg = WhiteboardPalette.canvasBackground(colors)
    drawRect(color = bg, size = size)

    if (overlay.showBackdrop && !overlay.isPdfExport) {
        drawBackdrop(doc.backdrop, doc.gridSize, camera, colors)
    }

    val index = indexCache.indexFor(doc.elements, overlay.previewElement)
    val byId = index.byId
    val sortedFrames = index.sortedFrames
    val sortedNonFrames = index.sortedNonFrames

    withTransform({
        translate(left = camera.panX, top = camera.panY)
        scale(scaleX = camera.zoom, scaleY = camera.zoom, pivot = Offset.Zero)
    }) {
        // 1. Frames at the bottom layer
        for (frame in sortedFrames) {
            drawFrameElement(
                frame = frame,
                colors = colors,
                textMeasurer = textMeasurer,
                sansFontFamily = sansFontFamily,
                hideText = overlay.editingTextElementId == frame.id,
                untitledLabel = assets.untitledFrameLabel,
            )
        }

        // 2. All other elements ordered by zIndex
        for (el in sortedNonFrames) {
            val hideText = overlay.editingTextElementId == el.id
            when (el) {
                is BoardElement.Shape -> drawShapeElement(el, colors, textMeasurer, sansFontFamily, monoFontFamily, hideText)
                is BoardElement.StickyNote -> drawStickyElement(el, colors, textMeasurer, sansFontFamily, hideText)
                is BoardElement.TextBlock -> drawTextElement(el, colors, textMeasurer, sansFontFamily, monoFontFamily, hideText)
                is BoardElement.ImageElement -> drawImageElement(el, colors, textMeasurer, sansFontFamily, assets)
                is BoardElement.NoteCard -> drawNoteCardElement(el, colors, textMeasurer, sansFontFamily, assets)
                is BoardElement.Freehand -> drawFreehandElement(el, colors)
                is BoardElement.Connector -> drawConnectorElement(el, byId, colors, textMeasurer, sansFontFamily, hideText)
                is BoardElement.Frame -> Unit
            }
        }

        if (!overlay.isPdfExport) {
            // 3. Search highlight halo
            overlay.highlightedSearchElementId?.let { targetId ->
                byId[targetId]?.let { el ->
                    val b = WhiteboardGeometry.boundsOf(el, byId).expanded(8f / camera.zoom)
                    drawRoundRect(
                        color = colors.accent.copy(alpha = 0.22f),
                        topLeft = Offset(b.left, b.top),
                        size = Size(b.width, b.height),
                        cornerRadius = CornerRadius(12f / camera.zoom),
                    )
                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(b.left, b.top),
                        size = Size(b.width, b.height),
                        cornerRadius = CornerRadius(12f / camera.zoom),
                        style = Stroke(width = 2.5f / camera.zoom),
                    )
                }
            }

            // 4. Hover ring
            overlay.hoveredElementId?.takeIf { it !in overlay.selectedIds }?.let { hovId ->
                byId[hovId]?.let { el ->
                    val b = WhiteboardGeometry.boundsOf(el, byId).expanded(3f / camera.zoom)
                    drawRect(
                        color = colors.accent.copy(alpha = 0.45f),
                        topLeft = Offset(b.left, b.top),
                        size = Size(b.width, b.height),
                        style = Stroke(width = 1.2f / camera.zoom),
                    )
                }
            }

            // 5. Smart alignment guides
            for (guide in overlay.activeGuides) {
                if (guide.isVertical) {
                    drawLine(
                        color = colors.accent,
                        start = Offset(guide.coordinate, guide.spanStart),
                        end = Offset(guide.coordinate, guide.spanEnd),
                        strokeWidth = 1.2f / camera.zoom,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f / camera.zoom, 4f / camera.zoom)),
                    )
                } else {
                    drawLine(
                        color = colors.accent,
                        start = Offset(guide.spanStart, guide.coordinate),
                        end = Offset(guide.spanEnd, guide.coordinate),
                        strokeWidth = 1.2f / camera.zoom,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f / camera.zoom, 4f / camera.zoom)),
                    )
                }
            }

            // 6. Connector snap target dot
            overlay.snapAnchorPoint?.let { pt ->
                drawCircle(
                    color = colors.accent.copy(alpha = 0.25f),
                    radius = 11f / camera.zoom,
                    center = Offset(pt.x, pt.y),
                )
                drawCircle(
                    color = colors.accent,
                    radius = 5f / camera.zoom,
                    center = Offset(pt.x, pt.y),
                )
            }

            // 7. Selection chrome (bounds, 8 resize handles, rotation handle)
            drawSelectionOverlay(
                selectedIds = overlay.selectedIds,
                byId = byId,
                zoom = camera.zoom,
                colors = colors,
            )

            // 8. Marquee selection rectangle
            overlay.marqueeWorldRect?.let { rect ->
                drawRect(
                    color = colors.accent.copy(alpha = 0.12f),
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                )
                drawRect(
                    color = colors.accent,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    style = Stroke(width = 1.3f / camera.zoom),
                )
            }

            // 9. Eraser cursor
            overlay.eraserCursorWorld?.let { pos ->
                drawCircle(
                    color = colors.textMuted.copy(alpha = 0.2f),
                    radius = overlay.eraserRadiusWorld,
                    center = Offset(pos.x, pos.y),
                )
                drawCircle(
                    color = colors.textMuted.copy(alpha = 0.7f),
                    radius = overlay.eraserRadiusWorld,
                    center = Offset(pos.x, pos.y),
                    style = Stroke(width = 1.2f / camera.zoom),
                )
            }

            // 10. Ephemeral Laser Pointer trail
            drawLaserTrail(overlay.laserTrail, overlay.laserNowMs, camera.zoom, colors.accent)
        }
    }
}

private fun DrawScope.drawBackdrop(
    backdrop: BoardBackdrop,
    gridSize: Float,
    camera: BoardCamera,
    colors: NoteeColors,
) {
    if (backdrop == BoardBackdrop.BLANK || gridSize <= 2f) return
    val worldStep = if (camera.zoom < 0.35f) gridSize * 2f else gridSize
    val topLeftWorld = screenToWorld(Offset.Zero, camera)
    val bottomRightWorld = screenToWorld(Offset(size.width, size.height), camera)
    val startX = floor(topLeftWorld.x / worldStep) * worldStep
    val endX = ceil(bottomRightWorld.x / worldStep) * worldStep
    val startY = floor(topLeftWorld.y / worldStep) * worldStep
    val endY = ceil(bottomRightWorld.y / worldStep) * worldStep

    // Cap iterations in extreme zoom-out cases
    val cols = ((endX - startX) / worldStep).toInt()
    val rows = ((endY - startY) / worldStep).toInt()
    if (cols * rows > 12_000) return

    when (backdrop) {
        BoardBackdrop.DOTS -> {
            val dotColor = WhiteboardPalette.gridDotColor(colors)
            val radius = (1.35f).coerceIn(1f, 2f)
            var x = startX
            while (x <= endX) {
                var y = startY
                while (y <= endY) {
                    val s = worldToScreen(BoardPoint(x, y), camera)
                    drawCircle(color = dotColor, radius = radius, center = s)
                    y += worldStep
                }
                x += worldStep
            }
        }
        BoardBackdrop.GRID -> {
            val lineColor = WhiteboardPalette.gridLineColor(colors)
            var x = startX
            while (x <= endX) {
                val sx = x * camera.zoom + camera.panX
                drawLine(color = lineColor, start = Offset(sx, 0f), end = Offset(sx, size.height), strokeWidth = 1f)
                x += worldStep
            }
            var y = startY
            while (y <= endY) {
                val sy = y * camera.zoom + camera.panY
                drawLine(color = lineColor, start = Offset(0f, sy), end = Offset(size.width, sy), strokeWidth = 1f)
                y += worldStep
            }
        }
        BoardBackdrop.BLANK -> Unit
    }
}

private fun DrawScope.drawFrameElement(
    frame: BoardElement.Frame,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    hideText: Boolean,
    untitledLabel: String,
) {
    val baseBg = WhiteboardPalette.frameBackground(frame.tintColor, colors)
    val bg = baseBg.copy(alpha = baseBg.alpha * frame.opacity)
    val baseBorder = WhiteboardPalette.frameBorder(frame.tintColor, colors)
    val border = baseBorder.copy(alpha = baseBorder.alpha * frame.opacity)
    val r = 14f
    drawRoundRect(
        color = bg,
        topLeft = Offset(frame.x, frame.y),
        size = Size(frame.width, frame.height),
        cornerRadius = CornerRadius(r),
    )
    drawRoundRect(
        color = border,
        topLeft = Offset(frame.x, frame.y),
        size = Size(frame.width, frame.height),
        cornerRadius = CornerRadius(r),
        style = Stroke(width = 1.5f),
    )
    if (!hideText) {
        val label = frame.title.ifBlank { untitledLabel }
        val style = TextStyle(
            fontFamily = sansFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textMuted,
        )
        val measured = textMeasurer.measure(
            text = label,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = (frame.width - 24f).roundToInt().coerceAtLeast(40)),
        )
        val pillW = measured.size.width + 16f
        val pillH = measured.size.height + 8f
        val pillTop = frame.y - pillH - 6f
        drawRoundRect(
            color = WhiteboardPalette.frameTitleBg(frame.tintColor, colors),
            topLeft = Offset(frame.x, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(8f),
        )
        drawRoundRect(
            color = border.copy(alpha = 0.55f),
            topLeft = Offset(frame.x, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(8f),
            style = Stroke(width = 1f),
        )
        drawText(measured, topLeft = Offset(frame.x + 8f, pillTop + 4f))
    }
}

private fun DrawScope.drawShapeElement(
    shape: BoardElement.Shape,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    monoFontFamily: FontFamily,
    hideText: Boolean,
) {
    val fill = WhiteboardPalette.fillColor(shape.fillColor, shape.fillStyle, colors)
        .let { if (it == Color.Transparent) it else it.copy(alpha = it.alpha * shape.opacity) }
    val stroke = WhiteboardPalette.strokeColor(shape.strokeColor, colors)
        .let { if (it == Color.Transparent) it else it.copy(alpha = it.alpha * shape.opacity) }
    val strokeEffect = strokePathEffect(shape.strokeStyle, shape.strokeWidth.px)
    val strokeStyle = Stroke(width = shape.strokeWidth.px, pathEffect = strokeEffect, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val cx = shape.x + shape.width * 0.5f
    val cy = shape.y + shape.height * 0.5f

    withTransform({
        if (shape.rotationDeg != 0f) rotate(shape.rotationDeg, pivot = Offset(cx, cy))
    }) {
        when (shape.kind) {
            BoardShapeKind.RECTANGLE -> {
                if (fill != Color.Transparent) {
                    drawRect(fill, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height))
                }
                if (stroke != Color.Transparent) {
                    drawRect(stroke, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height), style = strokeStyle)
                }
            }
            BoardShapeKind.ROUNDED_RECT -> {
                val r = min(shape.cornerRadius, min(shape.width, shape.height) * 0.45f)
                if (fill != Color.Transparent) {
                    drawRoundRect(fill, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height), cornerRadius = CornerRadius(r))
                }
                if (stroke != Color.Transparent) {
                    drawRoundRect(stroke, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height), cornerRadius = CornerRadius(r), style = strokeStyle)
                }
            }
            BoardShapeKind.PILL -> {
                val r = min(shape.width, shape.height) * 0.5f
                if (fill != Color.Transparent) {
                    drawRoundRect(fill, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height), cornerRadius = CornerRadius(r))
                }
                if (stroke != Color.Transparent) {
                    drawRoundRect(stroke, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height), cornerRadius = CornerRadius(r), style = strokeStyle)
                }
            }
            BoardShapeKind.ELLIPSE -> {
                if (fill != Color.Transparent) {
                    drawOval(fill, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height))
                }
                if (stroke != Color.Transparent) {
                    drawOval(stroke, topLeft = Offset(shape.x, shape.y), size = Size(shape.width, shape.height), style = strokeStyle)
                }
            }
            BoardShapeKind.DIAMOND -> {
                val path = Path().apply {
                    moveTo(cx, shape.y)
                    lineTo(shape.x + shape.width, cy)
                    lineTo(cx, shape.y + shape.height)
                    lineTo(shape.x, cy)
                    close()
                }
                if (fill != Color.Transparent) {
                    drawPath(path, color = fill, style = Fill)
                }
                if (stroke != Color.Transparent) {
                    drawPath(path, color = stroke, style = strokeStyle)
                }
            }
        }

        if (!hideText && shape.text.isNotBlank()) {
            val padX = if (shape.kind == BoardShapeKind.DIAMOND) shape.width * 0.22f else 14f
            val padY = if (shape.kind == BoardShapeKind.DIAMOND) shape.height * 0.2f else 10f
            val availW = (shape.width - 2f * padX).roundToInt().coerceAtLeast(12)
            val availH = (shape.height - 2f * padY).roundToInt().coerceAtLeast(12)
            val textColor = WhiteboardPalette.shapeTextColor(shape.textColor, shape.fillColor, shape.fillStyle, colors)
                .copy(alpha = shape.opacity)
            val font = if (shape.fontStyle == BoardFontStyle.MONO) monoFontFamily else sansFontFamily
            val measured = textMeasurer.measure(
                text = shape.text,
                style = TextStyle(
                    fontFamily = font,
                    fontSize = shape.textSize.sp.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    textAlign = toComposeTextAlign(shape.textAlign),
                    lineHeight = (shape.textSize.sp * 1.3f).sp,
                ),
                constraints = Constraints(maxWidth = availW, maxHeight = availH),
                overflow = TextOverflow.Ellipsis,
            )
            val textLeft = when (shape.textAlign) {
                BoardTextAlign.START -> shape.x + padX
                BoardTextAlign.CENTER -> cx - measured.size.width * 0.5f
                BoardTextAlign.END -> shape.x + shape.width - padX - measured.size.width
            }
            val textTop = cy - measured.size.height * 0.5f
            drawText(measured, topLeft = Offset(textLeft, textTop))
        }
    }
}

private fun DrawScope.drawStickyElement(
    sticky: BoardElement.StickyNote,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    hideText: Boolean,
) {
    val bg = WhiteboardPalette.stickyBackground(sticky.color, colors).copy(alpha = sticky.opacity)
    val border = WhiteboardPalette.stickyBorder(sticky.color, colors).copy(alpha = sticky.opacity)
    val cx = sticky.x + sticky.width * 0.5f
    val cy = sticky.y + sticky.height * 0.5f
    val r = 12f
    withTransform({
        if (sticky.rotationDeg != 0f) rotate(sticky.rotationDeg, pivot = Offset(cx, cy))
    }) {
        // Subtle editorial elevation drop shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = if (colors.isDark) 0.24f else 0.08f),
            topLeft = Offset(sticky.x + 1.5f, sticky.y + 4f),
            size = Size(sticky.width, sticky.height),
            cornerRadius = CornerRadius(r),
        )
        drawRoundRect(
            color = bg,
            topLeft = Offset(sticky.x, sticky.y),
            size = Size(sticky.width, sticky.height),
            cornerRadius = CornerRadius(r),
        )
        drawRoundRect(
            color = border,
            topLeft = Offset(sticky.x, sticky.y),
            size = Size(sticky.width, sticky.height),
            cornerRadius = CornerRadius(r),
            style = Stroke(width = 1.2f),
        )
        // Subtle top accent band
        drawLine(
            color = WhiteboardPalette.strokeColor(sticky.color, colors).copy(alpha = 0.55f * sticky.opacity),
            start = Offset(sticky.x + r, sticky.y + 1.5f),
            end = Offset(sticky.x + sticky.width - r, sticky.y + 1.5f),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round,
        )
        if (!hideText && sticky.text.isNotBlank()) {
            val pad = 16f
            val measured = textMeasurer.measure(
                text = sticky.text,
                style = TextStyle(
                    fontFamily = sansFontFamily,
                    fontSize = sticky.textSize.sp.sp,
                    fontWeight = FontWeight.Normal,
                    color = WhiteboardPalette.stickyTextColor(colors).copy(alpha = sticky.opacity),
                    lineHeight = (sticky.textSize.sp * 1.36f).sp,
                ),
                constraints = Constraints(
                    maxWidth = (sticky.width - 2f * pad).roundToInt().coerceAtLeast(16),
                    maxHeight = (sticky.height - 2f * pad).roundToInt().coerceAtLeast(16),
                ),
                overflow = TextOverflow.Ellipsis,
            )
            drawText(measured, topLeft = Offset(sticky.x + pad, sticky.y + pad))
        }
    }
}

private fun DrawScope.drawTextElement(
    textBlock: BoardElement.TextBlock,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    monoFontFamily: FontFamily,
    hideText: Boolean,
) {
    if (hideText || textBlock.text.isBlank()) return
    val cx = textBlock.x + textBlock.width * 0.5f
    val cy = textBlock.y + textBlock.height * 0.5f
    val color = WhiteboardPalette.strokeColor(
        if (textBlock.color == BoardColor.NONE) BoardColor.DEFAULT else textBlock.color,
        colors,
    ).copy(alpha = textBlock.opacity)
    val font = if (textBlock.fontStyle == BoardFontStyle.MONO) monoFontFamily else sansFontFamily
    withTransform({
        if (textBlock.rotationDeg != 0f) rotate(textBlock.rotationDeg, pivot = Offset(cx, cy))
    }) {
        val measured = textMeasurer.measure(
            text = textBlock.text,
            style = TextStyle(
                fontFamily = font,
                fontSize = textBlock.textSize.sp.sp,
                fontWeight = if (textBlock.bold) FontWeight.Bold else FontWeight.Medium,
                color = color,
                textAlign = toComposeTextAlign(textBlock.textAlign),
                lineHeight = (textBlock.textSize.sp * 1.32f).sp,
            ),
            constraints = Constraints(
                maxWidth = textBlock.width.roundToInt().coerceAtLeast(16),
                maxHeight = (textBlock.height + 24f).roundToInt().coerceAtLeast(16),
            ),
            overflow = TextOverflow.Ellipsis,
        )
        val x = when (textBlock.textAlign) {
            BoardTextAlign.START -> textBlock.x
            BoardTextAlign.CENTER -> cx - measured.size.width * 0.5f
            BoardTextAlign.END -> textBlock.x + textBlock.width - measured.size.width
        }
        drawText(measured, topLeft = Offset(x, textBlock.y))
    }
}

private fun DrawScope.drawImageElement(
    image: BoardElement.ImageElement,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    assets: WhiteboardRenderAssets,
) {
    val cx = image.x + image.width * 0.5f
    val cy = image.y + image.height * 0.5f
    val r = min(image.cornerRadius, min(image.width, image.height) * 0.45f)
    val bmp = assets.imagesByStoredName[image.storedName]
    withTransform({
        if (image.rotationDeg != 0f) rotate(image.rotationDeg, pivot = Offset(cx, cy))
    }) {
        val clip = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = image.x,
                    top = image.y,
                    right = image.x + image.width,
                    bottom = image.y + image.height,
                    cornerRadius = CornerRadius(r),
                )
            )
        }
        if (bmp != null) {
            clipPath(clip) {
                drawImage(
                    image = bmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bmp.width, bmp.height),
                    dstOffset = IntOffset(image.x.roundToInt(), image.y.roundToInt()),
                    dstSize = IntSize(image.width.roundToInt().coerceAtLeast(1), image.height.roundToInt().coerceAtLeast(1)),
                    alpha = image.opacity,
                )
            }
            drawRoundRect(
                color = colors.border.copy(alpha = 0.5f * image.opacity),
                topLeft = Offset(image.x, image.y),
                size = Size(image.width, image.height),
                cornerRadius = CornerRadius(r),
                style = Stroke(width = 1f),
            )
        } else {
            drawRoundRect(
                color = colors.insetBg,
                topLeft = Offset(image.x, image.y),
                size = Size(image.width, image.height),
                cornerRadius = CornerRadius(r),
            )
            drawRoundRect(
                color = colors.border,
                topLeft = Offset(image.x, image.y),
                size = Size(image.width, image.height),
                cornerRadius = CornerRadius(r),
                style = Stroke(width = 1.2f),
            )
            val label = image.caption.ifBlank { assets.missingImageLabel }
            val measured = textMeasurer.measure(
                text = label,
                style = TextStyle(fontFamily = sansFontFamily, fontSize = 12.sp, color = colors.textMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = (image.width - 16f).roundToInt().coerceAtLeast(24)),
            )
            drawText(measured, topLeft = Offset(cx - measured.size.width * 0.5f, cy - measured.size.height * 0.5f))
        }
    }
}

private fun DrawScope.drawNoteCardElement(
    card: BoardElement.NoteCard,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    assets: WhiteboardRenderAssets,
) {
    val meta = assets.noteCardsByUuid[card.noteUuid.lowercase()]
    val isLocked = meta?.isLocked == true
    val accentBar = meta?.containerColor?.let { containerSwatchOf(it) } ?: colors.accent
    val r = 12f

    // Subtle elevation
    drawRoundRect(
        color = Color.Black.copy(alpha = if (colors.isDark) 0.28f else 0.07f),
        topLeft = Offset(card.x + 1f, card.y + 3.5f),
        size = Size(card.width, card.height),
        cornerRadius = CornerRadius(r),
    )
    drawRoundRect(
        color = colors.cardBg.copy(alpha = card.opacity),
        topLeft = Offset(card.x, card.y),
        size = Size(card.width, card.height),
        cornerRadius = CornerRadius(r),
    )
    drawRoundRect(
        color = colors.border.copy(alpha = card.opacity),
        topLeft = Offset(card.x, card.y),
        size = Size(card.width, card.height),
        cornerRadius = CornerRadius(r),
        style = Stroke(width = 1.2f),
    )

    // Left container color stripe
    val barClip = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = card.x,
                top = card.y,
                right = card.x + card.width,
                bottom = card.y + card.height,
                cornerRadius = CornerRadius(r),
            )
        )
    }
    clipPath(barClip) {
        drawRect(
            color = accentBar.copy(alpha = card.opacity),
            topLeft = Offset(card.x, card.y),
            size = Size(4.5f, card.height),
        )
    }

    val contentLeft = card.x + 16f
    val contentTop = card.y + 14f
    val maxTextW = (card.width - 28f).roundToInt().coerceAtLeast(32)

    // Icon badge (18x18)
    val iconPainter = if (isLocked) assets.lockPainter else assets.noteIconPainter(meta?.iconRaw)
    val iconSize = 18f
    if (iconPainter != null) {
        withTransform({
            translate(left = contentLeft, top = contentTop + 1f)
        }) {
            with(iconPainter) {
                draw(
                    size = Size(iconSize, iconSize),
                    alpha = card.opacity,
                    colorFilter = ColorFilter.tint(accentBar),
                )
            }
        }
    } else {
        drawRoundRect(
            color = accentBar.copy(alpha = 0.2f),
            topLeft = Offset(contentLeft, contentTop + 2f),
            size = Size(iconSize, iconSize),
            cornerRadius = CornerRadius(4f),
        )
    }

    val titleText = (meta?.title ?: card.cachedTitle).ifBlank { assets.untitledNoteLabel }
    val titleMeasured = textMeasurer.measure(
        text = titleText,
        style = TextStyle(
            fontFamily = sansFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.text.copy(alpha = card.opacity),
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = (maxTextW - 26).coerceAtLeast(24)),
    )
    drawText(titleMeasured, topLeft = Offset(contentLeft + 26f, contentTop))

    val bodyText = if (isLocked) {
        assets.lockedCardLabel
    } else {
        (meta?.excerpt ?: card.cachedExcerpt).ifBlank { "" }
    }
    if (bodyText.isNotBlank()) {
        val bodyMeasured = textMeasurer.measure(
            text = bodyText,
            style = TextStyle(
                fontFamily = sansFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = colors.textMuted.copy(alpha = card.opacity),
                lineHeight = 16.5.sp,
            ),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(
                maxWidth = maxTextW,
                maxHeight = (card.height - 52f).roundToInt().coerceAtLeast(16),
            ),
        )
        drawText(bodyMeasured, topLeft = Offset(contentLeft, contentTop + 28f))
    }
}

private fun DrawScope.drawFreehandElement(
    freehand: BoardElement.Freehand,
    colors: NoteeColors,
) {
    val pts = freehand.points
    if (pts.isEmpty()) return
    val baseColor = WhiteboardPalette.strokeColor(
        if (freehand.strokeColor == BoardColor.NONE) BoardColor.DEFAULT else freehand.strokeColor,
        colors,
    )
    val alpha = freehand.opacity * (if (freehand.isHighlighter) 0.34f else 1f)
    val width = freehand.strokeWidth.freehandPx(freehand.isHighlighter)

    if (pts.size == 1) {
        drawCircle(
            color = baseColor.copy(alpha = alpha),
            radius = width * 0.5f,
            center = Offset(pts[0].x, pts[0].y),
        )
        return
    }

    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        if (pts.size == 2) {
            lineTo(pts[1].x, pts[1].y)
        } else {
            for (i in 1 until pts.lastIndex) {
                val midX = (pts[i].x + pts[i + 1].x) * 0.5f
                val midY = (pts[i].y + pts[i + 1].y) * 0.5f
                quadraticTo(pts[i].x, pts[i].y, midX, midY)
            }
            lineTo(pts.last().x, pts.last().y)
        }
    }
    drawPath(
        path = path,
        color = baseColor.copy(alpha = alpha),
        style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawConnectorElement(
    connector: BoardElement.Connector,
    byId: Map<String, BoardElement>,
    colors: NoteeColors,
    textMeasurer: TextMeasurer,
    sansFontFamily: FontFamily,
    hideText: Boolean,
) {
    val resolved = WhiteboardGeometry.resolveConnectorPath(connector, byId)
    val pts = resolved.points
    if (pts.size < 2) return
    val color = WhiteboardPalette.strokeColor(
        if (connector.strokeColor == BoardColor.NONE) BoardColor.DEFAULT else connector.strokeColor,
        colors,
    ).copy(alpha = connector.opacity)
    val width = connector.strokeWidth.px
    val effect = strokePathEffect(connector.strokeStyle, width)

    val path = Path()
    val curvedControlPoint = resolved.curvedControlPoint
    if (connector.routing == BoardConnectorRouting.CURVED && curvedControlPoint != null) {
        val cp = curvedControlPoint
        path.moveTo(pts.first().x, pts.first().y)
        path.quadraticTo(cp.x, cp.y, pts.last().x, pts.last().y)
    } else if (connector.routing == BoardConnectorRouting.ELBOW && pts.size > 2) {
        buildRoundedPolylinePath(path, pts, cornerRadius = 10f)
    } else {
        path.moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) {
            path.lineTo(pts[i].x, pts[i].y)
        }
    }

    val hasPointedFilledHead = connector.startHead == BoardArrowHead.FILLED ||
        connector.startHead == BoardArrowHead.DIAMOND ||
        connector.endHead == BoardArrowHead.FILLED ||
        connector.endHead == BoardArrowHead.DIAMOND
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = width,
            pathEffect = effect,
            cap = if (hasPointedFilledHead) StrokeCap.Butt else StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )

    drawArrowHead(pts.first(), resolved.startTangentAngleRad + PI.toFloat(), connector.startHead, color, width)
    drawArrowHead(pts.last(), resolved.endTangentAngleRad, connector.endHead, color, width)

    if (!hideText && connector.label.isNotBlank()) {
        val measured = textMeasurer.measure(
            text = connector.label,
            style = TextStyle(
                fontFamily = sansFontFamily,
                fontSize = connector.textSize.sp.sp,
                fontWeight = FontWeight.Medium,
                color = colors.text.copy(alpha = connector.opacity),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = 200),
        )
        val padH = 8f
        val padV = 4f
        val pillW = measured.size.width + 2f * padH
        val pillH = measured.size.height + 2f * padV
        val left = resolved.labelPoint.x - pillW * 0.5f
        val top = resolved.labelPoint.y - pillH * 0.5f
        drawRoundRect(
            color = WhiteboardPalette.canvasBackground(colors),
            topLeft = Offset(left, top),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(7f),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.25f),
            topLeft = Offset(left, top),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(7f),
            style = Stroke(width = 1f),
        )
        drawText(measured, topLeft = Offset(left + padH, top + padV))
    }
}

private fun buildRoundedPolylinePath(path: Path, pts: List<BoardPoint>, cornerRadius: Float) {
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.lastIndex) {
        val prev = pts[i - 1]
        val curr = pts[i]
        val next = pts[i + 1]
        val d1 = hypot(curr.x - prev.x, curr.y - prev.y)
        val d2 = hypot(next.x - curr.x, next.y - curr.y)
        val r = min(cornerRadius, min(d1, d2) * 0.45f)
        if (r < 1f) {
            path.lineTo(curr.x, curr.y)
        } else {
            val inX = curr.x - (curr.x - prev.x) / d1 * r
            val inY = curr.y - (curr.y - prev.y) / d1 * r
            val outX = curr.x + (next.x - curr.x) / d2 * r
            val outY = curr.y + (next.y - curr.y) / d2 * r
            path.lineTo(inX, inY)
            path.quadraticTo(curr.x, curr.y, outX, outY)
        }
    }
    path.lineTo(pts.last().x, pts.last().y)
}

private fun DrawScope.drawArrowHead(
    tip: BoardPoint,
    directionRad: Float,
    head: BoardArrowHead,
    color: Color,
    strokeWidth: Float,
) {
    if (head == BoardArrowHead.NONE) return
    val size = 8f + strokeWidth * 1.8f
    val spread = 0.45f
    when (head) {
        BoardArrowHead.OPEN -> {
            val p1 = Offset(
                tip.x - size * cos(directionRad - spread),
                tip.y - size * sin(directionRad - spread),
            )
            val p2 = Offset(
                tip.x - size * cos(directionRad + spread),
                tip.y - size * sin(directionRad + spread),
            )
            val path = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(tip.x, tip.y)
                lineTo(p2.x, p2.y)
            }
            drawPath(path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        BoardArrowHead.FILLED -> {
            val p1 = Offset(
                tip.x - size * cos(directionRad - spread),
                tip.y - size * sin(directionRad - spread),
            )
            val p2 = Offset(
                tip.x - size * cos(directionRad + spread),
                tip.y - size * sin(directionRad + spread),
            )
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(p1.x, p1.y)
                lineTo(p2.x, p2.y)
                close()
            }
            drawPath(path, color = color, style = Fill)
        }
        BoardArrowHead.DIAMOND -> {
            val half = size * 0.55f
            val back = Offset(tip.x - size * 1.15f * cos(directionRad), tip.y - size * 1.15f * sin(directionRad))
            val midX = (tip.x + back.x) * 0.5f
            val midY = (tip.y + back.y) * 0.5f
            val perpX = -sin(directionRad) * half
            val perpY = cos(directionRad) * half
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(midX + perpX, midY + perpY)
                lineTo(back.x, back.y)
                lineTo(midX - perpX, midY - perpY)
                close()
            }
            drawPath(path, color = color, style = Fill)
        }
        BoardArrowHead.DOT -> {
            drawCircle(color = color, radius = 3.2f + strokeWidth * 0.65f, center = Offset(tip.x, tip.y))
        }
        BoardArrowHead.NONE -> Unit
    }
}

private fun DrawScope.drawSelectionOverlay(
    selectedIds: Set<String>,
    byId: Map<String, BoardElement>,
    zoom: Float,
    colors: NoteeColors,
) {
    if (selectedIds.isEmpty()) return
    val selected = selectedIds.mapNotNull { byId[it] }
    if (selected.isEmpty()) return

    val strokeW = 1.4f / zoom
    val handleSize = 8f / zoom

    if (selected.size == 1) {
        val el = selected.first()
        val rawBox = WhiteboardGeometry.rawBoxOf(el)
        if (rawBox != null) {
            val rot = WhiteboardGeometry.rotationOf(el)
            val cx = rawBox.centerX
            val cy = rawBox.centerY
            withTransform({
                if (rot != 0f) rotate(rot, pivot = Offset(cx, cy))
            }) {
                drawRect(
                    color = colors.accent,
                    topLeft = Offset(rawBox.left, rawBox.top),
                    size = Size(rawBox.width, rawBox.height),
                    style = Stroke(width = strokeW),
                )
                if (!el.locked) {
                    // 8 resize handles
                    val handlePts = listOf(
                        Offset(rawBox.left, rawBox.top),
                        Offset(cx, rawBox.top),
                        Offset(rawBox.right, rawBox.top),
                        Offset(rawBox.right, cy),
                        Offset(rawBox.right, rawBox.bottom),
                        Offset(cx, rawBox.bottom),
                        Offset(rawBox.left, rawBox.bottom),
                        Offset(rawBox.left, cy),
                    )
                    for (hp in handlePts) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(hp.x - handleSize * 0.5f, hp.y - handleSize * 0.5f),
                            size = Size(handleSize, handleSize),
                            cornerRadius = CornerRadius(2f / zoom),
                        )
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset(hp.x - handleSize * 0.5f, hp.y - handleSize * 0.5f),
                            size = Size(handleSize, handleSize),
                            cornerRadius = CornerRadius(2f / zoom),
                            style = Stroke(width = strokeW),
                        )
                    }
                    // Rotation stem + handle for rotatable elements
                    if (el !is BoardElement.Frame && el !is BoardElement.NoteCard) {
                        val rotHandleY = rawBox.top - 24f / zoom
                        drawLine(
                            color = colors.accent,
                            start = Offset(cx, rawBox.top),
                            end = Offset(cx, rotHandleY),
                            strokeWidth = strokeW,
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 4.5f / zoom,
                            center = Offset(cx, rotHandleY),
                        )
                        drawCircle(
                            color = colors.accent,
                            radius = 4.5f / zoom,
                            center = Offset(cx, rotHandleY),
                            style = Stroke(width = strokeW),
                        )
                    }
                }
            }
            return
        }
        if (el is BoardElement.Connector) {
            val resolved = WhiteboardGeometry.resolveConnectorPath(el, byId)
            val s = resolved.points.first()
            val e = resolved.points.last()
            for (pt in listOf(s, e)) {
                drawCircle(color = Color.White, radius = 5.5f / zoom, center = Offset(pt.x, pt.y))
                drawCircle(color = colors.accent, radius = 5.5f / zoom, center = Offset(pt.x, pt.y), style = Stroke(width = strokeW))
            }
            return
        }
    }

    // Multi-selection or Freehand bounding box
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (el in selected) {
        val b = WhiteboardGeometry.boundsOf(el, byId)
        if (b.left < minX) minX = b.left
        if (b.top < minY) minY = b.top
        if (b.right > maxX) maxX = b.right
        if (b.bottom > maxY) maxY = b.bottom
    }
    if (minX.isFinite()) {
        val pad = 4f / zoom
        drawRect(
            color = colors.accent,
            topLeft = Offset(minX - pad, minY - pad),
            size = Size(maxX - minX + 2f * pad, maxY - minY + 2f * pad),
            style = Stroke(
                width = strokeW,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f / zoom, 4f / zoom)),
            ),
        )
    }
}

private fun DrawScope.drawLaserTrail(
    samples: List<LaserSample>,
    nowMs: Long,
    zoom: Float,
    accent: Color,
) {
    if (samples.isEmpty()) return
    val maxAge = 950L
    val live = samples.filter { nowMs - it.timestampMs <= maxAge }
    if (live.isEmpty()) return
    for (i in 1 until live.size) {
        val a = live[i - 1]
        val b = live[i]
        val age = (nowMs - b.timestampMs).coerceIn(0L, maxAge)
        val t = 1f - age / maxAge.toFloat()
        drawLine(
            color = accent.copy(alpha = t * 0.85f),
            start = Offset(a.point.x, a.point.y),
            end = Offset(b.point.x, b.point.y),
            strokeWidth = (2.5f + 4.5f * t) / zoom,
            cap = StrokeCap.Round,
        )
    }
    val head = live.last()
    val headAge = (nowMs - head.timestampMs).coerceIn(0L, maxAge)
    val headT = 1f - headAge / maxAge.toFloat()
    drawCircle(
        color = accent.copy(alpha = 0.28f * headT),
        radius = 10f / zoom,
        center = Offset(head.point.x, head.point.y),
    )
    drawCircle(
        color = accent.copy(alpha = headT),
        radius = 4f / zoom,
        center = Offset(head.point.x, head.point.y),
    )
}

private fun strokePathEffect(style: BoardStrokeStyle, widthPx: Float): PathEffect? = when (style) {
    BoardStrokeStyle.SOLID -> null
    BoardStrokeStyle.DASHED -> PathEffect.dashPathEffect(floatArrayOf(widthPx * 4.2f, widthPx * 2.8f))
    BoardStrokeStyle.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(widthPx * 0.9f, widthPx * 2.4f))
}

private fun toComposeTextAlign(align: BoardTextAlign): TextAlign = when (align) {
    BoardTextAlign.START -> TextAlign.Start
    BoardTextAlign.CENTER -> TextAlign.Center
    BoardTextAlign.END -> TextAlign.End
}
