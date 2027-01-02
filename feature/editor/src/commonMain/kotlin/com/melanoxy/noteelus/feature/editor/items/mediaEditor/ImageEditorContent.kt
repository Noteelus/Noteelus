package com.melanoxy.noteelus.feature.editor.items.mediaEditor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.melanoxy.noteelus.core.designsystem.icons.FlipHorizontalIcon
import com.melanoxy.noteelus.core.designsystem.icons.FlipVerticalIcon
import com.melanoxy.noteelus.core.designsystem.icons.MagicEraserIcon
import com.melanoxy.noteelus.core.designsystem.icons.RotateLeftIcon
import com.melanoxy.noteelus.core.designsystem.icons.RotateRightIcon
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser_apply
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser_brush
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser_clear
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser_hint
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser_running
import com.melanoxy.noteelus.core.resources.local_ai_magic_eraser_undo
import com.melanoxy.noteelus.data.localai.InpaintBrushStroke
import com.melanoxy.noteelus.data.localai.InpaintStrokePoint
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.feature.shell.localai.LocalAiSetupBanner
import com.melanoxy.noteelus.core.platform.CropAspectPreset
import com.melanoxy.noteelus.core.platform.ImageEditSpec
import com.melanoxy.noteelus.core.platform.ImagePreviewData
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.quiet
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.words
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_media_editor_crop_frame
import com.melanoxy.noteelus.core.resources.media_editor_flip_horizontal
import com.melanoxy.noteelus.core.resources.media_editor_flip_vertical
import com.melanoxy.noteelus.core.resources.media_editor_gif_static_note
import com.melanoxy.noteelus.core.resources.media_editor_ratio_free
import com.melanoxy.noteelus.core.resources.media_editor_ratio_original
import com.melanoxy.noteelus.core.resources.media_editor_rotate_left
import com.melanoxy.noteelus.core.resources.media_editor_rotate_right
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val MIN_EDITOR_CROP_SHARE = 0.08f
private const val EDITOR_KEY_STEP = 0.01f
private val MinEditorCropSide = 28.dp

private enum class ImageCropHold(
    val left: Boolean = false,
    val top: Boolean = false,
    val right: Boolean = false,
    val bottom: Boolean = false,
) {
    TopStart(left = true, top = true),
    Top(top = true),
    TopEnd(top = true, right = true),
    End(right = true),
    BottomEnd(right = true, bottom = true),
    Bottom(bottom = true),
    BottomStart(left = true, bottom = true),
    Start(left = true),
    Frame,
}

private val ImageCropHold.place: Offset
    get() = Offset(
        x = when {
            left -> 0f
            right -> 1f
            else -> 0.5f
        },
        y = when {
            top -> 0f
            bottom -> 1f
            else -> 0.5f
        },
    )

@Composable
internal fun ImageEditorContent(
    preview: ImagePreviewData,
    originalName: String,
    spec: ImageEditSpec,
    selectedPreset: CropAspectPreset,
    isTouch: Boolean,
    isNarrow: Boolean,
    onSpecChange: (ImageEditSpec) -> Unit,
    onPresetChange: (CropAspectPreset) -> Unit,
    isMagicEraserActive: Boolean = false,
    onToggleMagicEraser: (() -> Unit)? = null,
    eraserStrokes: List<InpaintBrushStroke> = emptyList(),
    eraserBrushRadiusNorm: Float = 0.035f,
    onBrushRadiusChange: (Float) -> Unit = {},
    onAddEraserStroke: (InpaintBrushStroke) -> Unit = {},
    onClearEraserStrokes: () -> Unit = {},
    onApplyMagicEraser: () -> Unit = {},
    onUndoMagicEraser: () -> Unit = {},
    canUndoMagicEraser: Boolean = false,
    isMagicEraserRunning: Boolean = false,
    magicEraserError: String? = null,
    modifier: Modifier = Modifier,
) {
    val localAiStatus by LocalAiBridge.statusFlow.collectAsState()
    val (dispPixW, dispPixH) = spec.displayDimensions(preview.sourceWidth, preview.sourceHeight)
    val displayRatio = (dispPixW.toFloat() / dispPixH.toFloat()).coerceAtLeast(0.05f)
    val targetAspect = selectedPreset.aspectRatio(displayRatio)
    val latestSpec by rememberUpdatedState(spec)
    val latestTargetAspect by rememberUpdatedState(targetAspect)
    val latestDisplayRatio by rememberUpdatedState(displayRatio)
    val density = LocalDensity.current
    val cropA11y = stringResource(Res.string.a11y_media_editor_crop_frame)
    val minSidePx = with(density) { MinEditorCropSide.toPx() }
    var stageShownSize by remember { mutableStateOf(Size.Zero) }

    Column(modifier = modifier) {
        // Preview & Crop Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(Notee.colors.insetBg)
                .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(CornerShapeInSize))
                .padding(if (isTouch) 24.dp else 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            val availW = maxWidth.coerceAtLeast(60.dp)
            val availH = maxHeight.coerceAtLeast(60.dp)
            val availRatio = availW.value / availH.value
            val fittedW = if (availRatio > displayRatio) availH * displayRatio else availW
            val fittedH = if (availRatio > displayRatio) availH else availW / displayRatio
            val swapsAxes = spec.normalizedRotation == 90 || spec.normalizedRotation == 270
            val unrotW = if (swapsAxes) fittedH else fittedW
            val unrotH = if (swapsAxes) fittedW else fittedH

            Box(
                modifier = Modifier
                    .size(fittedW, fittedH)
                    .onSizeChanged { stageShownSize = it.toSize() }
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.R -> {
                                onSpecChange(latestSpec.rotatedClockwise())
                                true
                            }
                            Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> {
                                val next = handleCropKey(
                                    key = event.key,
                                    isShift = event.isShiftPressed,
                                    spec = latestSpec,
                                    shown = stageShownSize,
                                    minSidePx = minSidePx,
                                    targetAspect = latestTargetAspect,
                                    displayRatio = latestDisplayRatio,
                                )
                                if (next != latestSpec) onSpecChange(next)
                                true
                            }
                            else -> false
                        }
                    }
                    .semantics { contentDescription = cropA11y },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .graphicsLayer {
                            scaleX = if (spec.flipHorizontal) -1f else 1f
                            scaleY = if (spec.flipVertical) -1f else 1f
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = preview.bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .requiredSize(unrotW, unrotH)
                            .graphicsLayer {
                                rotationZ = spec.normalizedRotation.toFloat()
                            },
                    )
                }

                if (isMagicEraserActive) {
                    MagicEraserOverlay(
                        strokes = eraserStrokes,
                        brushRadiusNorm = eraserBrushRadiusNorm,
                        spec = spec,
                        enabled = !isMagicEraserRunning && localAiStatus.isLamaReady,
                        onAddStroke = onAddEraserStroke,
                    )
                } else {
                    ImageCropFrame(
                        crop = spec.crop,
                        isTouch = isTouch,
                        minSidePx = minSidePx,
                        onCropDrag = { hold, startCrop, delta, box ->
                            val updated = dragEditorCrop(
                                start = startCrop,
                                hold = hold,
                                delta = delta,
                                box = box,
                                minSidePx = minSidePx,
                                targetAspect = latestTargetAspect,
                                displayRatio = latestDisplayRatio,
                            )
                            onSpecChange(latestSpec.copy(crop = updated))
                        },
                    )
                }
            }
        }

        if (isMagicEraserActive) {
            Spacer(Modifier.height(10.dp))
            MagicEraserControlsBar(
                isLamaReady = localAiStatus.isLamaReady,
                hasStrokes = eraserStrokes.isNotEmpty(),
                brushRadiusNorm = eraserBrushRadiusNorm,
                onBrushRadiusChange = onBrushRadiusChange,
                onClear = onClearEraserStrokes,
                onApply = onApplyMagicEraser,
                onUndo = onUndoMagicEraser,
                canUndo = canUndoMagicEraser,
                isRunning = isMagicEraserRunning,
                error = magicEraserError,
            )
            if (!localAiStatus.isLamaReady) {
                Spacer(Modifier.height(6.dp))
                LocalAiSetupBanner(status = localAiStatus, requireLama = true)
            }
        }

        // Aspect Ratio & Transform Controls
        Spacer(Modifier.height(12.dp))
        val presetRow: @Composable (Modifier) -> Unit = { mod ->
            val scroll = rememberScrollState()
            Row(
                modifier = mod.horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CropAspectPreset.entries.forEach { preset ->
                    AspectPresetChip(
                        preset = preset,
                        isSelected = preset == selectedPreset,
                        onClick = {
                            onPresetChange(preset)
                            if (preset != CropAspectPreset.Free) {
                                onSpecChange(spec.withAspectPreset(preset, displayRatio))
                            }
                        },
                    )
                }
            }
        }
        val transformRow: @Composable () -> Unit = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransformButton(
                    icon = RotateLeftIcon,
                    label = stringResource(Res.string.media_editor_rotate_left),
                    onClick = { onSpecChange(spec.rotatedCounterClockwise()) },
                )
                TransformButton(
                    icon = RotateRightIcon,
                    label = stringResource(Res.string.media_editor_rotate_right),
                    onClick = { onSpecChange(spec.rotatedClockwise()) },
                )
                TransformButton(
                    icon = FlipHorizontalIcon,
                    label = stringResource(Res.string.media_editor_flip_horizontal),
                    isActive = spec.flipHorizontal,
                    onClick = { onSpecChange(spec.flippedHorizontally()) },
                )
                TransformButton(
                    icon = FlipVerticalIcon,
                    label = stringResource(Res.string.media_editor_flip_vertical),
                    isActive = spec.flipVertical,
                    onClick = { onSpecChange(spec.flippedVertically()) },
                )
                if (onToggleMagicEraser != null && localAiStatus.isDesktopSupported) {
                    Spacer(Modifier.width(4.dp))
                    TransformButton(
                        icon = MagicEraserIcon,
                        label = stringResource(Res.string.local_ai_magic_eraser),
                        isActive = isMagicEraserActive,
                        onClick = onToggleMagicEraser,
                    )
                }
            }
        }
        if (isNarrow) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presetRow(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    transformRow()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                presetRow(Modifier.weight(1f).padding(end = 10.dp))
                transformRow()
            }
        }

        if (originalName.endsWith(".gif", ignoreCase = true) && !spec.isIdentity) {
            Text(
                text = stringResource(Res.string.media_editor_gif_static_note),
                style = quiet(12.sp),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ImageCropFrame(
    crop: NoteePictureCrop,
    isTouch: Boolean,
    minSidePx: Float,
    onCropDrag: (hold: ImageCropHold, startCrop: NoteePictureCrop, delta: Offset, box: Size) -> Unit,
) {
    val density = LocalDensity.current
    val hitRadius = with(density) { (if (isTouch) 24.dp else 14.dp).toPx() }
    val handleSize = if (isTouch) 22.dp else 14.dp
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
    val line = Notee.colors.onAccent
    val lit = Notee.colors.accent
    var size by remember { mutableStateOf(Size.Zero) }
    var held by remember { mutableStateOf<ImageCropHold?>(null) }
    val currentCrop by rememberUpdatedState(crop)
    val currentOnDrag by rememberUpdatedState(onCropDrag)

    val reach = hitRadius.roundToInt()
    val pad = Offset(reach.toFloat(), reach.toFloat())

    Box(
        Modifier
            .matchParentSize()
            .onSizeChanged { size = it.toSize() }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth + 2 * reach, constraints.maxHeight + 2 * reach)
                )
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-reach, -reach) }
            }
            .pointerInput(isTouch, minSidePx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val box = Size(this.size.width - 2f * reach, this.size.height - 2f * reach)
                    val start = currentCrop
                    val hold = holdAt(down.position - pad, start, box, hitRadius) ?: return@awaitEachGesture
                    val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        ?: return@awaitEachGesture
                    held = hold
                    try {
                        currentOnDrag(hold, start, moved.position - down.position, box)
                        drag(moved.id) { change ->
                            change.consume()
                            currentOnDrag(hold, start, change.position - down.position, box)
                        }
                    } finally {
                        held = null
                    }
                }
            }
    ) {
        Canvas(Modifier.matchParentSize().padding(with(density) { reach.toDp() })) {
            val frame = Rect(
                left = crop.left * this.size.width,
                top = crop.top * this.size.height,
                right = (crop.left + crop.width) * this.size.width,
                bottom = (crop.top + crop.height) * this.size.height,
            )
            clipRect(frame.left, frame.top, frame.right, frame.bottom, clipOp = ClipOp.Difference) {
                drawRect(scrim)
            }
            val stroke = 1.5.dp.toPx()
            drawRect(
                color = if (held == null) line else lit,
                topLeft = frame.topLeft,
                size = frame.size,
                style = Stroke(stroke),
            )
            if (held != null) {
                for (third in 1..2) {
                    val x = frame.left + frame.width * third / 3f
                    val y = frame.top + frame.height * third / 3f
                    drawLine(line.copy(alpha = 0.6f), Offset(x, frame.top), Offset(x, frame.bottom), 1.dp.toPx())
                    drawLine(line.copy(alpha = 0.6f), Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
                }
            }
        }

        val half = with(density) { handleSize.toPx() / 2f }
        ImageCropHold.entries.filter { it != ImageCropHold.Frame }.forEach { hold ->
            val place = hold.place
            val isHandleLit = held == hold || held == ImageCropHold.Frame
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            ((crop.left + crop.width * place.x) * size.width - half).roundToInt() + reach,
                            ((crop.top + crop.height * place.y) * size.height - half).roundToInt() + reach,
                        )
                    }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .notSystemGestures(outset = with(density) { (hitRadius - half).toDp() })
            ) {
                val fill by animateColorAsState(
                    if (isHandleLit) Notee.colors.accent else Notee.colors.dialogBg,
                    tween(120),
                )
                val dot by animateColorAsState(
                    if (isHandleLit) Notee.colors.onAccent else Notee.colors.text,
                    tween(120),
                )
                Box(
                    modifier = Modifier
                        .size(handleSize)
                        .shadow(2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(fill)
                        .border(1.dp, if (isHandleLit) Notee.colors.accent else Notee.colors.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(if (isTouch) 7.dp else 5.dp).background(dot, CircleShape))
                }
            }
        }
    }
}

private fun holdAt(at: Offset, crop: NoteePictureCrop, box: Size, hitRadius: Float): ImageCropHold? {
    val handles = ImageCropHold.entries.filter { it != ImageCropHold.Frame }.map { hold ->
        val centre = Offset(
            x = (crop.left + crop.width * hold.place.x) * box.width,
            y = (crop.top + crop.height * hold.place.y) * box.height,
        )
        hold to (centre - at).getDistance()
    }
    handles.filter { it.second <= hitRadius }.minByOrNull { it.second }?.let { return it.first }
    val inside = at.x >= crop.left * box.width &&
        at.x <= (crop.left + crop.width) * box.width &&
        at.y >= crop.top * box.height &&
        at.y <= (crop.top + crop.height) * box.height
    return if (inside) ImageCropHold.Frame else null
}

private fun dragEditorCrop(
    start: NoteePictureCrop,
    hold: ImageCropHold,
    delta: Offset,
    box: Size,
    minSidePx: Float,
    targetAspect: Float?,
    displayRatio: Float,
): NoteePictureCrop {
    if (box.width <= 0f || box.height <= 0f) return start
    val dx = delta.x / box.width
    val dy = delta.y / box.height
    if (hold == ImageCropHold.Frame) {
        return start.copy(
            left = (start.left + dx).coerceIn(0f, 1f - start.width),
            top = (start.top + dy).coerceIn(0f, 1f - start.height),
        )
    }
    val minW = minShareOf(box.width, minSidePx)
    val minH = minShareOf(box.height, minSidePx)
    val normRatio = targetAspect?.let { (it / displayRatio).coerceAtLeast(0.05f) }
    if (normRatio == null) {
        return edged(
            crop = start,
            minWidth = minW,
            minHeight = minH,
            left = if (hold.left) start.left + dx else null,
            top = if (hold.top) start.top + dy else null,
            right = if (hold.right) start.left + start.width + dx else null,
            bottom = if (hold.bottom) start.top + start.height + dy else null,
        )
    }

    // Locked aspect ratio resizing
    val startRight = start.left + start.width
    val startBottom = start.top + start.height
    val maxWidthForMinH = 1f
    val minWForAspect = maxOf(minW, minH * normRatio).coerceAtMost(maxWidthForMinH)
    val minHForAspect = (minWForAspect / normRatio).coerceAtLeast(minH)

    var newW: Float
    var newH: Float
    if (hold.left || hold.right) {
        val rawW = if (hold.left) start.width - dx else start.width + dx
        newW = rawW.coerceAtLeast(minWForAspect)
        newH = newW / normRatio
    } else {
        val rawH = if (hold.top) start.height - dy else start.height + dy
        newH = rawH.coerceAtLeast(minHForAspect)
        newW = newH * normRatio
    }

    val anchorX = when {
        hold.left -> startRight
        hold.right -> start.left
        else -> start.left + start.width * 0.5f
    }
    val anchorY = when {
        hold.top -> startBottom
        hold.bottom -> start.top
        else -> start.top + start.height * 0.5f
    }

    val maxAvailW = when {
        hold.left -> anchorX
        hold.right -> 1f - anchorX
        else -> minOf(anchorX, 1f - anchorX) * 2f
    }.coerceAtLeast(minWForAspect)
    val maxAvailH = when {
        hold.top -> anchorY
        hold.bottom -> 1f - anchorY
        else -> minOf(anchorY, 1f - anchorY) * 2f
    }.coerceAtLeast(minHForAspect)

    if (newW > maxAvailW) {
        newW = maxAvailW
        newH = newW / normRatio
    }
    if (newH > maxAvailH) {
        newH = maxAvailH
        newW = newH * normRatio
    }

    val newLeft = when {
        hold.left -> (anchorX - newW).coerceIn(0f, 1f - newW)
        hold.right -> anchorX.coerceIn(0f, 1f - newW)
        else -> (anchorX - newW * 0.5f).coerceIn(0f, 1f - newW)
    }
    val newTop = when {
        hold.top -> (anchorY - newH).coerceIn(0f, 1f - newH)
        hold.bottom -> anchorY.coerceIn(0f, 1f - newH)
        else -> (anchorY - newH * 0.5f).coerceIn(0f, 1f - newH)
    }
    return NoteePictureCrop(newLeft, newTop, newW, newH)
}

private fun minShareOf(side: Float, minSidePx: Float): Float =
    if (side <= 0f) MIN_EDITOR_CROP_SHARE else maxOf(MIN_EDITOR_CROP_SHARE, minSidePx / side).coerceAtMost(1f)

private fun edged(
    crop: NoteePictureCrop,
    minWidth: Float,
    minHeight: Float,
    left: Float?,
    top: Float?,
    right: Float?,
    bottom: Float?,
): NoteePictureCrop {
    val oldRight = crop.left + crop.width
    val oldBottom = crop.top + crop.height
    val newLeft = left?.coerceIn(0f, (oldRight - minWidth).coerceAtLeast(0f)) ?: crop.left
    val newTop = top?.coerceIn(0f, (oldBottom - minHeight).coerceAtLeast(0f)) ?: crop.top
    val newRight = right?.coerceIn((crop.left + minWidth).coerceAtMost(1f), 1f) ?: oldRight
    val newBottom = bottom?.coerceIn((crop.top + minHeight).coerceAtMost(1f), 1f) ?: oldBottom
    return NoteePictureCrop(newLeft, newTop, newRight - newLeft, newBottom - newTop)
}

private fun handleCropKey(
    key: Key,
    isShift: Boolean,
    spec: ImageEditSpec,
    shown: Size,
    minSidePx: Float,
    targetAspect: Float?,
    displayRatio: Float,
): ImageEditSpec {
    val stepX = when (key) {
        Key.DirectionRight -> EDITOR_KEY_STEP
        Key.DirectionLeft -> -EDITOR_KEY_STEP
        else -> 0f
    }
    val stepY = when (key) {
        Key.DirectionDown -> EDITOR_KEY_STEP
        Key.DirectionUp -> -EDITOR_KEY_STEP
        else -> 0f
    }
    val box = if (shown.width > 0f && shown.height > 0f) shown else Size(1f, 1f)
    val hold = if (isShift) ImageCropHold.BottomEnd else ImageCropHold.Frame
    val delta = Offset(stepX * box.width, stepY * box.height)
    val nextCrop = dragEditorCrop(spec.crop, hold, delta, box, minSidePx, targetAspect, displayRatio)
    return spec.copy(crop = nextCrop)
}

@Composable
private fun AspectPresetChip(
    preset: CropAspectPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val label = when (preset) {
        CropAspectPreset.Free -> stringResource(Res.string.media_editor_ratio_free)
        CropAspectPreset.Original -> stringResource(Res.string.media_editor_ratio_original)
        CropAspectPreset.Square -> "1:1"
        CropAspectPreset.Landscape16x9 -> "16:9"
        CropAspectPreset.Landscape4x3 -> "4:3"
        CropAspectPreset.Landscape3x2 -> "3:2"
    }
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isPressed by interaction.collectIsPressedAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val background by animateColorAsState(
        when {
            isSelected -> colors.accent.copy(alpha = if (isPressed) 0.24f else if (isHovered) 0.2f else 0.14f).compositeOver(colors.dialogBg)
            isPressed -> colors.selectedBg.compositeOver(rest)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    val outline = if (isSelected) colors.accent.copy(alpha = 0.6f) else colors.dividerSoft
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, outline, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { selected = isSelected }
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            maxLines = 1,
            style = words(
                size = 12.5.sp,
                weight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) colors.textDefault else colors.textFaded,
            ),
        )
    }
}

@Composable
private fun TransformButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(
        when {
            isActive -> colors.accent.copy(alpha = 0.16f).compositeOver(colors.dialogBg)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    NoteeTooltip(labelResourceId = null, label = label) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, if (isActive) colors.accent.copy(alpha = 0.6f) else colors.dividerSoft, shape)
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = label }
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) colors.accent else colors.icon,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Converts a normalized display point `(dx, dy)` into the underlying unrotated, unflipped source
 * image coordinates so LaMa inpaints the exact region the user painted.
 */
internal fun displayToSourceNorm(dx: Float, dy: Float, spec: ImageEditSpec): InpaintStrokePoint {
    var x = if (spec.flipHorizontal) 1f - dx else dx
    var y = if (spec.flipVertical) 1f - dy else dy
    val (sx, sy) = when (spec.normalizedRotation) {
        90 -> y to (1f - x)
        180 -> (1f - x) to (1f - y)
        270 -> (1f - y) to x
        else -> x to y
    }
    return InpaintStrokePoint(sx.coerceIn(0f, 1f), sy.coerceIn(0f, 1f))
}

internal fun sourceToDisplayNorm(pt: InpaintStrokePoint, spec: ImageEditSpec): Offset {
    val (rx, ry) = when (spec.normalizedRotation) {
        90 -> (1f - pt.yNorm) to pt.xNorm
        180 -> (1f - pt.xNorm) to (1f - pt.yNorm)
        270 -> pt.yNorm to (1f - pt.xNorm)
        else -> pt.xNorm to pt.yNorm
    }
    val x = if (spec.flipHorizontal) 1f - rx else rx
    val y = if (spec.flipVertical) 1f - ry else ry
    return Offset(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.MagicEraserOverlay(
    strokes: List<InpaintBrushStroke>,
    brushRadiusNorm: Float,
    spec: ImageEditSpec,
    enabled: Boolean,
    onAddStroke: (InpaintBrushStroke) -> Unit,
) {
    val livePoints = remember { mutableStateListOf<InpaintStrokePoint>() }
    val currentRadius by rememberUpdatedState(brushRadiusNorm)
    val currentSpec by rememberUpdatedState(spec)
    val currentOnAdd by rememberUpdatedState(onAddStroke)
    val maskColor = Color(0xFFE11D48).copy(alpha = 0.45f)

    Canvas(
        modifier = Modifier
            .matchParentSize()
            .then(
                if (enabled) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Crosshair)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                livePoints.clear()
                                livePoints += displayToSourceNorm(down.position.x / w, down.position.y / h, currentSpec)
                                down.consume()
                                try {
                                    drag(down.id) { change ->
                                        change.consume()
                                        livePoints += displayToSourceNorm(change.position.x / w, change.position.y / h, currentSpec)
                                    }
                                } finally {
                                    if (livePoints.isNotEmpty()) {
                                        currentOnAdd(InpaintBrushStroke(livePoints.toList(), currentRadius))
                                        livePoints.clear()
                                    }
                                }
                            }
                        }
                } else Modifier,
            ),
    ) {
        val baseDim = maxOf(size.width, size.height)
        fun drawBrushStroke(pts: List<InpaintStrokePoint>, radiusNorm: Float) {
            if (pts.isEmpty()) return
            val strokePx = (radiusNorm * baseDim * 2f).coerceAtLeast(6f)
            val mapped = pts.map { pt ->
                val d = sourceToDisplayNorm(pt, spec)
                Offset(d.x * size.width, d.y * size.height)
            }
            if (mapped.size == 1) {
                drawCircle(color = maskColor, radius = strokePx / 2f, center = mapped[0])
            } else {
                val path = Path().apply {
                    moveTo(mapped[0].x, mapped[0].y)
                    for (i in 1 until mapped.size) lineTo(mapped[i].x, mapped[i].y)
                }
                drawPath(
                    path = path,
                    color = maskColor,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        for (s in strokes) drawBrushStroke(s.points, s.radiusNorm)
        if (livePoints.isNotEmpty()) drawBrushStroke(livePoints, brushRadiusNorm)
    }
}

@Composable
private fun MagicEraserControlsBar(
    isLamaReady: Boolean,
    hasStrokes: Boolean,
    brushRadiusNorm: Float,
    onBrushRadiusChange: (Float) -> Unit,
    onClear: () -> Unit,
    onApply: () -> Unit,
    onUndo: () -> Unit,
    canUndo: Boolean,
    isRunning: Boolean,
    error: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(CornerShapeInSize))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (isRunning) stringResource(Res.string.local_ai_magic_eraser_running)
                else stringResource(Res.string.local_ai_magic_eraser_hint),
                style = quiet(12.sp),
                modifier = Modifier.weight(1f),
            )
            if (isRunning) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Notee.colors.accent)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.local_ai_magic_eraser_brush),
                style = words(12.sp, FontWeight.Medium, Notee.colors.textDefault),
            )
            Slider(
                value = brushRadiusNorm,
                onValueChange = onBrushRadiusChange,
                valueRange = 0.012f..0.085f,
                enabled = isLamaReady && !isRunning,
                modifier = Modifier.width(120.dp),
            )
            Spacer(Modifier.weight(1f))
            if (canUndo) {
                OutlinedButton(
                    onClick = onUndo,
                    enabled = !isRunning,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_magic_eraser_undo), style = words(12.sp, FontWeight.Medium, Notee.colors.textDefault))
                }
            }
            if (hasStrokes) {
                OutlinedButton(
                    onClick = onClear,
                    enabled = !isRunning,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(Res.string.local_ai_magic_eraser_clear), style = words(12.sp, FontWeight.Medium, Notee.colors.textDefault))
                }
            }
            Button(
                onClick = onApply,
                enabled = isLamaReady && hasStrokes && !isRunning,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Notee.colors.accent,
                    contentColor = Notee.colors.onAccent,
                ),
            ) {
                Text(
                    text = stringResource(Res.string.local_ai_magic_eraser_apply),
                    style = words(12.sp, FontWeight.SemiBold, Notee.colors.onAccent),
                )
            }
        }
        if (!error.isNullOrBlank()) {
            Text(text = error, style = words(11.5.sp, FontWeight.Normal, Notee.colors.error))
        }
    }
}
