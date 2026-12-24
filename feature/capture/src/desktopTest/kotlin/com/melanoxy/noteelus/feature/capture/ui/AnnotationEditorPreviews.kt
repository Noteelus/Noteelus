package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.feature.capture.data.AnnotationBackgroundPreset
import com.melanoxy.noteelus.feature.capture.data.AnnotationBackgroundSpec
import com.melanoxy.noteelus.feature.capture.data.AnnotationStrokeSize
import com.melanoxy.noteelus.feature.capture.data.AnnotationTool
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotation
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotationRenderer
import com.melanoxy.noteelus.feature.capture.data.computeAnnotationBackgroundLayout
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import org.jetbrains.skia.Image as SkiaImage
import kotlin.math.min
import kotlin.math.roundToInt

// Renders the editor layouts for ScreenshotAnnotationRendererTest
@Composable
internal fun AnnotationBackgroundEditorPreview(
    cardPngBytes: ByteArray,
    annotations: List<ScreenshotAnnotation>,
    spec: AnnotationBackgroundSpec,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val baseBmp = remember(cardPngBytes) {
        runCatching { SkiaImage.makeFromEncoded(cardPngBytes).use { it.toComposeImageBitmap() } }.getOrNull()
    }
    val bgImg = remember(spec.preset, spec.customImageBytes) {
        val bytes = when (spec.preset) {
            AnnotationBackgroundPreset.CUSTOM -> spec.customImageBytes
            else -> ScreenshotAnnotationRenderer.loadPresetBackgroundBytes(spec.preset)
        }
        bytes?.let { ScreenshotAnnotationRenderer.decodeSkiaImage(it, maxWidthPx = 640) }
    }
    DisposableEffect(bgImg) {
        onDispose { bgImg?.close() }
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.borderSoft, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnnotationEditorToolbar(
            activeTool = AnnotationTool.ARROW,
            onSelectTool = {},
            activeStrokeSize = AnnotationStrokeSize.MEDIUM,
            onSelectStrokeSize = {},
            activeColorArgb = 0xFFFF2D6F.toInt(),
            onSelectColor = {},
            canUndo = true,
            canRedo = false,
            onAddScreenshot = {},
            onUndo = {},
            onRedo = {},
            onCrop = {},
            isBackgroundPanelOpen = true,
            hasActiveBackground = spec.isEnabled,
            onToggleBackgroundPanel = {},
        )
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Notee.colors.insetBg)
                    .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(10.dp)),
            ) {
                val bmp = baseBmp
                if (bmp != null) {
                    val density = LocalDensity.current.density
                    val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val baseW = bmp.width.coerceAtLeast(1).toFloat()
                    val baseH = bmp.height.coerceAtLeast(1).toFloat()
                    val baseMinDim = min(baseW, baseH)
                    val fg = computeForegroundBounds(baseW, baseH, annotations)
                    val bgLayout = computeAnnotationBackgroundLayout(fg.width, fg.height, spec)
                    val world = computeMontageWorldBounds(baseW, baseH, annotations, extraWorkspaceMargin = false, backgroundSpec = spec)
                    val scale = min(boxW / world.width, boxH / world.height)
                    val originX = (boxW - world.width * scale) * 0.5f - world.minX * scale
                    val originY = (boxH - world.height * scale) * 0.5f - world.minY * scale
                    fun normToScreen(nx: Float, ny: Float) = Offset(originX + nx * baseW * scale, originY + ny * baseH * scale)

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            val sc = canvas.skiaCanvas
                            ScreenshotAnnotationRenderer.drawBackgroundLayer(
                                canvas = sc,
                                rect = org.jetbrains.skia.Rect.makeXYWH(
                                    originX + (fg.minX - bgLayout.contentLeft) * scale,
                                    originY + (fg.minY - bgLayout.contentTop) * scale,
                                    bgLayout.canvasW * scale,
                                    bgLayout.canvasH * scale,
                                ),
                                spec = spec,
                                sourceImage = bgImg,
                                blurSigmaPx = bgLayout.blurSigmaPx * scale,
                            )
                            ScreenshotAnnotationRenderer.drawCardFrameAndShadow(
                                canvas = sc,
                                contentRect = org.jetbrains.skia.Rect.makeXYWH(
                                    originX + fg.minX * scale,
                                    originY + fg.minY * scale,
                                    fg.width * scale,
                                    fg.height * scale,
                                ),
                                cornerRadiusPx = bgLayout.cornerRadiusPx * scale,
                                insetPx = bgLayout.insetPx * scale,
                                shadowStrength = bgLayout.shadowStrength,
                            )
                        }
                    }
                    val baseTL = normToScreen(0f, 0f)
                    val cornerDp = (bgLayout.cornerRadiusPx * scale / density).dp
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(baseTL.x.roundToInt(), baseTL.y.roundToInt()) }
                            .size((baseW * scale / density).dp, (baseH * scale / density).dp)
                            .clip(RoundedCornerShape(cornerDp)),
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        annotations.forEach { ann ->
                            drawPreviewAnnotation(
                                ann = ann,
                                isSelected = true,
                                density = density,
                                baseW = baseW,
                                baseH = baseH,
                                baseMinDim = baseMinDim,
                                scale = scale,
                                originX = originX,
                                originY = originY,
                            )
                        }
                    }
                    annotations.forEach { ann ->
                        AnnotationSelectionHandlesOverlay(ann, density, ::normToScreen)
                    }
                }
            }
            AnnotationBackgroundPanel(
                spec = spec,
                onSpecChange = {},
                onPickCustomImage = {},
                onClose = {},
                modifier = Modifier.fillMaxHeight(),
            )
        }
    }
}

@Composable
internal fun AnnotationLiveEditPreviewCanvas(
    annotations: List<ScreenshotAnnotation>,
    selectedIds: Set<Long>,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current.density
        val baseW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val baseH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val baseMinDim = min(baseW, baseH)
        fun normToScreen(nx: Float, ny: Float) = Offset(nx * baseW, ny * baseH)

        Canvas(modifier = Modifier.fillMaxSize()) {
            for (ann in annotations) {
                drawPreviewAnnotation(
                    ann = ann,
                    isSelected = ann.id in selectedIds,
                    density = density,
                    baseW = baseW,
                    baseH = baseH,
                    baseMinDim = baseMinDim,
                    scale = 1f,
                    originX = 0f,
                    originY = 0f,
                )
            }
        }
        for (ann in annotations) {
            if (ann.id in selectedIds) {
                AnnotationSelectionHandlesOverlay(ann = ann, density = density, normToScreen = ::normToScreen)
            }
        }
    }
}
