package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.feature.capture.data.AnnotationBackgroundPreset
import com.melanoxy.noteelus.feature.capture.data.AnnotationBackgroundSpec
import com.melanoxy.noteelus.feature.capture.data.BackgroundAspectRatio
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotationRenderer
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private val presetThumbCache = ConcurrentHashMap<AnnotationBackgroundPreset, ImageBitmap>()

@Composable
internal fun AnnotationBackgroundPanel(
    spec: AnnotationBackgroundSpec,
    onSpecChange: (AnnotationBackgroundSpec) -> Unit,
    onPickCustomImage: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val presets = AnnotationBackgroundPreset.entries

    Column(
        modifier = modifier
            .width(248.dp)
            .clip(shape)
            .background(Notee.colors.insetBg)
            .border(1.dp, Notee.colors.borderSoft, shape)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Arrière-plan",
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (spec.isEnabled) {
                    Text(
                        text = "Réinit.",
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.accent,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .clickable {
                                onSpecChange(
                                    AnnotationBackgroundSpec(
                                        preset = spec.preset,
                                        customImageBytes = spec.customImageBytes,
                                    )
                                )
                            }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose)
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "✕",
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    )
                }
            }
        }

        // 4-column preset thumbnail grid (12 items = 3 tidy rows)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            presets.chunked(4).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    rowPresets.forEach { preset ->
                        BackgroundPresetTile(
                            preset = preset,
                            selected = spec.preset == preset,
                            customBytes = if (preset == AnnotationBackgroundPreset.CUSTOM) spec.customImageBytes else null,
                            onClick = {
                                if (preset == AnnotationBackgroundPreset.CUSTOM) {
                                    onPickCustomImage()
                                } else {
                                    onSpecChange(spec.copy(preset = preset))
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - rowPresets.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Aspect ratio selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Format",
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.textMuted,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BackgroundAspectRatio.entries.forEach { ratio ->
                    val selected = spec.aspectRatio == ratio
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.cardBg
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (selected) Notee.colors.accent.copy(alpha = 0.6f) else Notee.colors.borderSoft,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .testTag("bg_ratio_${ratio.name}")
                            .clickable(enabled = spec.isEnabled) {
                                onSpecChange(spec.copy(aspectRatio = ratio))
                            }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .alpha(if (spec.isEnabled) 1f else 0.45f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ratio.label,
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Notee.colors.accent else Notee.colors.text,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Notee.colors.borderSoft),
        )

        // Effect sliders
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (spec.isEnabled) 1f else 0.45f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            AnnotationEffectSlider(
                label = "Marge",
                value = spec.padding,
                enabled = spec.isEnabled,
                testTag = "bg_slider_padding",
                onValueChange = { onSpecChange(spec.copy(padding = it)) },
            )
            AnnotationEffectSlider(
                label = "Arrondi",
                value = spec.cornerRadius,
                enabled = spec.isEnabled,
                testTag = "bg_slider_radius",
                onValueChange = { onSpecChange(spec.copy(cornerRadius = it)) },
            )
            AnnotationEffectSlider(
                label = "Ombre",
                value = spec.shadow,
                enabled = spec.isEnabled,
                testTag = "bg_slider_shadow",
                onValueChange = { onSpecChange(spec.copy(shadow = it)) },
            )
            AnnotationEffectSlider(
                label = "Flou du fond",
                value = spec.blur,
                enabled = spec.isEnabled,
                testTag = "bg_slider_blur",
                onValueChange = { onSpecChange(spec.copy(blur = it)) },
            )
            AnnotationEffectSlider(
                label = "Cadre verre",
                value = spec.inset,
                enabled = spec.isEnabled,
                testTag = "bg_slider_inset",
                onValueChange = { onSpecChange(spec.copy(inset = it)) },
            )
        }
    }
}

@Composable
private fun BackgroundPresetTile(
    preset: AnnotationBackgroundPreset,
    selected: Boolean,
    customBytes: ByteArray?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    val shape = RoundedCornerShape(7.dp)

    val thumbnailBitmap by produceState<ImageBitmap?>(
        initialValue = presetThumbCache[preset],
        key1 = preset,
        key2 = customBytes,
    ) {
        if (preset == AnnotationBackgroundPreset.CUSTOM) {
            value = customBytes?.let { bytes ->
                withContext(Dispatchers.Default) {
                    ScreenshotAnnotationRenderer.decodeSkiaImage(bytes, maxWidthPx = 160)?.use { img ->
                        img.toComposeImageBitmap()
                    }
                }
            }
        } else if (preset.resourceFileName != null) {
            val cached = presetThumbCache[preset]
            if (cached != null) {
                value = cached
            } else {
                val loaded = withContext(Dispatchers.Default) {
                    ScreenshotAnnotationRenderer.loadPresetBackgroundBytes(preset)?.let { bytes ->
                        ScreenshotAnnotationRenderer.decodeSkiaImage(bytes, maxWidthPx = 160)?.use { img ->
                            img.toComposeImageBitmap()
                        }
                    }
                }
                if (loaded != null) {
                    presetThumbCache[preset] = loaded
                }
                value = loaded
            }
        } else {
            value = null
        }
    }

    val borderColor = when {
        selected -> Notee.colors.accent
        isHovered -> Notee.colors.text.copy(alpha = 0.35f)
        else -> Notee.colors.borderSoft
    }

    NoteeTooltip(labelResourceId = null, label = preset.labelFr, modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(shape)
                .background(Notee.colors.cardBg)
                .border(if (selected) 2.dp else 0.75.dp, borderColor, shape)
                .hoverable(hover)
                .testTag("bg_preset_${preset.name}")
                .clickable(onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            when {
                preset == AnnotationBackgroundPreset.NONE -> {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 1.4.dp.toPx()
                        drawLine(
                            color = Color(0xFF94A3B8),
                            start = Offset(size.width * 0.28f, size.height * 0.72f),
                            end = Offset(size.width * 0.72f, size.height * 0.28f),
                            strokeWidth = stroke,
                        )
                    }
                }
                thumbnailBitmap != null -> {
                    Image(
                        bitmap = thumbnailBitmap!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                preset.isGradient -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(preset.gradientStartArgb),
                                        Color(preset.gradientMidArgb.takeIf { it != 0 } ?: preset.gradientStartArgb),
                                        Color(preset.gradientEndArgb),
                                    ),
                                ),
                            ),
                    )
                }
                preset == AnnotationBackgroundPreset.CUSTOM -> {
                    Icon(
                        imageVector = CapturePopoverIcons.AnnotateAddCapture,
                        contentDescription = null,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnotationEffectSlider(
    label: String,
    value: Float,
    enabled: Boolean,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    val clamped = value.coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val activeTrack = Notee.colors.accent
    val inactiveTrack = Notee.colors.border.copy(alpha = 0.85f)
    val thumbFill = Color.White
    val thumbBorder = if (Notee.colors.isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.16f)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
            )
            Text(
                text = "${(clamped * 100f).roundToInt()}%",
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    color = Notee.colors.textMuted,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .testTag(testTag)
                .then(
                    if (enabled) {
                        Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .pointerInput(Unit) {
                                detectTapGestures { pos ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    latestOnChange((pos.x / w).coerceIn(0f, 1f))
                                }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    latestOnChange((change.position.x / w).coerceIn(0f, 1f))
                                }
                            }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 4.dp.toPx()
                val cy = size.height * 0.5f
                val r = 6.5.dp.toPx()
                val usableW = (size.width - r * 2f).coerceAtLeast(1f)
                val thumbX = r + usableW * clamped

                drawRoundRect(
                    color = inactiveTrack,
                    topLeft = Offset(0f, cy - trackH * 0.5f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
                )
                drawRoundRect(
                    color = activeTrack,
                    topLeft = Offset(0f, cy - trackH * 0.5f),
                    size = Size(thumbX.coerceAtLeast(trackH), trackH),
                    cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.16f),
                    radius = r + 0.6.dp.toPx(),
                    center = Offset(thumbX, cy + 0.8.dp.toPx()),
                )
                drawCircle(
                    color = thumbFill,
                    radius = r,
                    center = Offset(thumbX, cy),
                )
                drawCircle(
                    color = thumbBorder,
                    radius = r,
                    center = Offset(thumbX, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(0.75.dp.toPx()),
                )
            }
        }
    }
}
