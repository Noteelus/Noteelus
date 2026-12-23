package com.melanoxy.noteelus.core.designsystem.colorPicker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.argbToHex
import com.melanoxy.noteelus.core.designsystem.theme.argbToHsv
import com.melanoxy.noteelus.core.designsystem.theme.hexToArgb
import com.melanoxy.noteelus.core.designsystem.theme.hsvToArgb
import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.designsystem.theme.swatchBorderColor
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.color_add_custom
import com.melanoxy.noteelus.core.resources.color_custom_confirm
import com.melanoxy.noteelus.core.resources.color_custom_remove
import org.jetbrains.compose.resources.stringResource

/**
 * Compact `+` swatch button shown at the end of color palettes to create a new saved custom color.
 */
@Composable
fun NoteeAddColorDot(
    size: Dp = 22.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.color_add_custom)
    val plusColor = Notee.colors.textMuted
    val borderColor = Notee.colors.border
    val bgColor = Notee.colors.insetBg
    NoteeTooltip(labelResourceId = Res.string.color_add_custom) {
        Box(
            modifier = modifier
                .size(size)
                .padding(3.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.dp, borderColor, CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = label }
                .testTag("custom_color_add_dot")
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(3.5.dp)) {
                val stroke = 1.4.dp.toPx()
                val midX = this.size.width / 2f
                val midY = this.size.height / 2f
                drawLine(plusColor, Offset(midX, 0f), Offset(midX, this.size.height), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(plusColor, Offset(0f, midY), Offset(this.size.width, midY), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * Floating popup wrapper for [NoteeCustomColorPickerCard] anchored to a swatch row trigger.
 */
@Composable
fun NoteeColorPickerPopup(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Popup(
        alignment = Alignment.TopStart,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Box(modifier = Modifier.padding(6.dp)) {
            content()
        }
    }
}

/**
 * Shared HSV + hex custom color picker card used across settings, explorer menus, spaces,
 * agenda magnets, Notee text/tables/graphs/maps, and the whiteboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteeCustomColorPickerCard(
    initialHex: String? = null,
    savedColors: List<String> = emptyList(),
    onSelectSaved: ((String) -> Unit)? = null,
    onRemoveSaved: ((String) -> Unit)? = null,
    onColorPreview: ((String) -> Unit)? = null,
    onConfirm: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val initialArgb = remember(initialHex) { hexToArgb(initialHex) ?: 0xFFFF876F.toInt() }
    val initHsv = remember(initialArgb) { argbToHsv(initialArgb) }
    var hue by remember(initialArgb) { mutableStateOf(initHsv.first) }
    var sat by remember(initialArgb) { mutableStateOf(initHsv.second) }
    var value by remember(initialArgb) { mutableStateOf(initHsv.third) }
    var hexText by remember(initialArgb) { mutableStateOf(argbToHex(initialArgb)) }

    val currentArgb = hsvToArgb(hue, sat, value)
    val currentHex = argbToHex(currentArgb)
    val shape = RoundedCornerShape(10.dp)
    val removeLabel = stringResource(Res.string.color_custom_remove)

    fun updateFromHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val argb = hsvToArgb(hue, sat, value)
        val hex = argbToHex(argb)
        hexText = hex
        onColorPreview?.invoke(hex)
    }

    Column(
        modifier = modifier
            .width(204.dp)
            .shadow(if (Notee.colors.isDark) 10.dp else 6.dp, shape)
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.75.dp, Notee.colors.menuBorder, shape)
            .padding(10.dp)
            .testTag("notee_custom_color_picker"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 2D Saturation x Value square
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(7.dp))
                .border(0.5.dp, Notee.colors.borderSoft, RoundedCornerShape(7.dp))
                .pointerInput(hue) {
                    detectTapGestures { pos ->
                        val s = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = 1f - (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        updateFromHsv(hue, s, v)
                    }
                }
                .pointerInput(hue) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val s = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        updateFromHsv(hue, s, v)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseHue = Color(hsvToArgb(hue, 1f, 1f))
                drawRect(brush = Brush.horizontalGradient(listOf(Color.White, baseHue)))
                drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val r = 6.dp.toPx()
                val pad = 7.dp.toPx()
                val cx = (sat * size.width).coerceIn(pad, (size.width - pad).coerceAtLeast(pad))
                val cy = ((1f - value) * size.height).coerceIn(pad, (size.height - pad).coerceAtLeast(pad))
                drawCircle(Color.White, radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.45f), radius = r + 1.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
            }
        }

        // Rainbow Hue bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(CircleShape)
                .border(0.5.dp, Notee.colors.borderSoft, CircleShape)
                .pointerInput(sat, value) {
                    detectTapGestures { pos ->
                        val h = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * 360f
                        updateFromHsv(h, sat, value)
                    }
                }
                .pointerInput(sat, value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val h = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * 360f
                        updateFromHsv(h, sat, value)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF0000),
                            Color(0xFFFFFF00),
                            Color(0xFF00FF00),
                            Color(0xFF00FFFF),
                            Color(0xFF0000FF),
                            Color(0xFFFF00FF),
                            Color(0xFFFF0000),
                        ),
                    ),
                )
                val cx = (hue / 360f * size.width).coerceIn(7.dp.toPx(), (size.width - 7.dp.toPx()).coerceAtLeast(7.dp.toPx()))
                drawCircle(Color.White, radius = 5.5.dp.toPx(), center = Offset(cx, size.height / 2f), style = Stroke(2.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.4f), radius = 6.5.dp.toPx(), center = Offset(cx, size.height / 2f), style = Stroke(0.75.dp.toPx()))
            }
        }

        // Preview dot + Hex input + OK button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(currentArgb))
                    .border(0.75.dp, swatchBorderColor(currentArgb), CircleShape),
            )
            BasicTextField(
                value = hexText,
                onValueChange = { typed ->
                    val filtered = typed.uppercase().filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
                    hexText = filtered
                    hexToArgb(filtered)?.let { argb ->
                        val hsv = argbToHsv(argb)
                        hue = hsv.first
                        sat = hsv.second
                        value = hsv.third
                        onColorPreview?.invoke(argbToHex(argb))
                    }
                },
                singleLine = true,
                textStyle = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.75.dp, Notee.colors.border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp)
                    .testTag("custom_color_hex_input"),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                    .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("custom_color_confirm")
                    .clickable(role = Role.Button) {
                        val confirmed = normalizeHexColor(hexText) ?: currentHex
                        onConfirm(confirmed)
                    }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.color_custom_confirm),
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.accent,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Saved custom colors strip with optional quick-remove badges
        if (savedColors.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Notee.colors.borderSoft),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                savedColors.forEach { hex ->
                    val swatch = parseHexColor(hex) ?: return@forEach
                    val argb = hexToArgb(hex) ?: return@forEach
                    Box(modifier = Modifier.size(22.dp)) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.Center)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(0.75.dp, swatchBorderColor(argb), CircleShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) {
                                    onSelectSaved?.invoke(hex) ?: run {
                                        val hsv = argbToHsv(argb)
                                        hue = hsv.first
                                        sat = hsv.second
                                        value = hsv.third
                                        hexText = hex
                                        onColorPreview?.invoke(hex)
                                    }
                                },
                        )
                        if (onRemoveSaved != null) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(Notee.colors.menuBg)
                                    .border(0.5.dp, Notee.colors.border, CircleShape)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = removeLabel }
                                    .clickable(role = Role.Button) { onRemoveSaved(hex) },
                                contentAlignment = Alignment.Center,
                            ) {
                                val crossColor = Notee.colors.textMuted
                                Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                                    val s = 1.dp.toPx()
                                    drawLine(crossColor, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = s, cap = StrokeCap.Round)
                                    drawLine(crossColor, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = s, cap = StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
