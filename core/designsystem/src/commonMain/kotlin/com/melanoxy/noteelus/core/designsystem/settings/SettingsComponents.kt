package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeAddColorDot
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeColorPickerPopup
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeCustomColorPickerCard
import com.melanoxy.noteelus.core.designsystem.theme.LocalCustomColorPalette
import com.melanoxy.noteelus.core.designsystem.theme.colorToHex
import com.melanoxy.noteelus.core.designsystem.theme.hexToArgb
import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.designsystem.theme.swatchBorderColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuItem
import com.melanoxy.noteelus.core.designsystem.utils.clickable
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.database.model.PaneFont
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.settings_search_clear_a11y

// Réglages drawn as grouped cards: small grey headings, cards with a hairline between their rows,
// and compact controls in the accent. Narrow enough for the Mac's left panel

private val CardShape = RoundedCornerShape(10.dp)
private val NestedCardShape = RoundedCornerShape(8.dp)
private val RowPadding = 12.dp

internal val LocalInsideSettingsGroup = staticCompositionLocalOf { false }

@Composable
fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp, color = Notee.colors.textMuted),
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
fun SettingsSubGroupHeader(title: String, first: Boolean = false) {
    Text(
        text = title.uppercase(),
        style = NoteeStyle().copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.65.sp,
            color = Notee.colors.textMuted.copy(alpha = if (Notee.colors.isDark) 0.8f else 0.85f),
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 6.dp, top = if (first) 2.dp else 12.dp, bottom = 4.dp),
    )
}

data class FontChoiceOption(
    val shortLabel: String,
    val fullName: String,
    val fontFamily: FontFamily,
    val sampleWeight: FontWeight = FontWeight.SemiBold,
)

@Composable
fun SettingsFontPicker(
    options: List<FontChoiceOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selectedIndex
            val cardShape = RoundedCornerShape(8.dp)
            val borderColor = if (isSelected) Notee.colors.accent else Notee.colors.cardBorder.copy(alpha = 0.85f)
            val bgColor = if (isSelected) Notee.colors.selectedBg else Notee.colors.insetBg
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(if (isSelected) Modifier.shadow(1.dp, cardShape) else Modifier)
                    .clip(cardShape)
                    .background(bgColor)
                    .border(if (isSelected) 1.25.dp else 0.5.dp, borderColor, cardShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics {
                        selected = isSelected
                        contentDescription = option.fullName
                    }
                    .clickable(role = Role.Button) { onSelect(index) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Aa",
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle(font = PaneFont.Inter).copy(
                        fontFamily = option.fontFamily,
                        fontSize = 17.sp,
                        lineHeight = 21.sp,
                        fontWeight = option.sampleWeight,
                        color = if (isSelected) Notee.colors.text else Notee.colors.textMuted,
                    ),
                )
                Text(
                    text = option.shortLabel,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle(font = PaneFont.Inter).copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) Notee.colors.text else Notee.colors.textMuted,
                    ),
                )
            }
        }
    }
}

/**
 * Grouped card container for collapsible Réglages sections with an optional uppercase eyebrow
 * label, giving the settings sidebar crisp architectural hierarchy and surface weight.
 */
@Composable
fun SettingsGroupCard(
    label: String? = null,
    inSidePanel: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isDark = Notee.colors.isDark
    val surfaceColor = if (inSidePanel && isDark) Notee.colors.menuBg else Notee.colors.cardBg
    val borderColor = if (inSidePanel && isDark) Notee.colors.border.copy(alpha = 0.72f) else Notee.colors.cardBorder
    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label.uppercase(),
                style = NoteeStyle().copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.75.sp,
                    color = Notee.colors.textMuted.copy(alpha = if (isDark) 0.85f else 0.9f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp, bottom = 5.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(surfaceColor)
                .border(1.dp, borderColor, CardShape),
            content = content,
        )
    }
}

/**
 * Collapsible section row inside a [SettingsGroupCard]: displays a sharp monochrome 26dp icon
 * tile, title, optional 1-line subtitle, status dot / mono tag, and trailing chevron. When
 * expanded, child [SettingsCard] blocks render as recessed inset trays so borders never double up.
 */
@Composable
fun CollapsibleSettingsSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    summary: String? = null,
    badgeDotColor: Color? = null,
    showDivider: Boolean = true,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val chevronRotation by animateFloatAsState(if (expanded) 90f else 0f)
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val isDark = Notee.colors.isDark
    val headerBg by animateColorAsState(
        when {
            highlighted -> Notee.colors.accent.copy(alpha = if (isDark) 0.13f else 0.09f)
            hovered -> Notee.colors.menuLit
            else -> Color.Transparent
        }
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .hoverable(interactionSource)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                val tileShape = RoundedCornerShape(6.dp)
                val tileBg = if (isDark) Notee.colors.cardBg else Notee.colors.windowBg
                val tileBorder = when {
                    highlighted -> Notee.colors.accent
                    expanded || hovered -> Notee.colors.border
                    isDark -> Notee.colors.border.copy(alpha = 0.7f)
                    else -> Notee.colors.cardBorder
                }
                val glyphTint = when {
                    highlighted -> Notee.colors.accent
                    expanded || hovered -> Notee.colors.text
                    else -> Notee.colors.icon.copy(alpha = if (isDark) 0.88f else 0.82f)
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(tileShape)
                        .background(tileBg)
                        .border(0.75.dp, tileBorder, tileShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = glyphTint,
                        modifier = Modifier.size(14.5.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (expanded) FontWeight.SemiBold else FontWeight.Medium,
                        color = Notee.colors.text,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = Notee.colors.textMuted,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (badgeDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(badgeDotColor),
                )
            }
            if (!summary.isNullOrBlank()) {
                val pillShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(if (isDark) Notee.colors.cardBg else Notee.colors.windowBg)
                        .border(0.5.dp, if (isDark) Notee.colors.border.copy(alpha = 0.7f) else Notee.colors.cardBorder, pillShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = summary,
                        style = EditorStyle().copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = SettingsSectionIcons.ChevronRight,
                contentDescription = null,
                tint = when {
                    expanded || hovered -> Notee.colors.textMuted
                    else -> Notee.colors.textMuted.copy(alpha = 0.55f)
                },
                modifier = Modifier.size(13.dp).rotate(chevronRotation),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            CompositionLocalProvider(LocalInsideSettingsGroup provides true) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 10.dp)
                ) {
                    content()
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Notee.colors.divider.copy(alpha = if (isDark) 0.65f else 0.8f),
                modifier = Modifier.padding(start = if (icon != null && !expanded) 46.dp else 10.dp, end = 10.dp),
            )
        }
    }
}

// A card of rows; a null row is skipped, so a row can depend on the platform
@Composable
fun SettingsCard(vararg rows: (@Composable () -> Unit)?) {
    val insideGroup = LocalInsideSettingsGroup.current
    val shape = if (insideGroup) NestedCardShape else CardShape
    val bgColor = if (insideGroup) {
        if (Notee.colors.isDark) Notee.colors.cardBg else Notee.colors.windowBg
    } else {
        Notee.colors.cardBg
    }
    val borderWidth = if (insideGroup) 0.5.dp else 1.dp
    val borderColor = if (insideGroup) {
        if (Notee.colors.isDark) Notee.colors.border.copy(alpha = 0.45f)
        else Notee.colors.cardBorder.copy(alpha = 0.85f)
    } else {
        Notee.colors.cardBorder
    }
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(borderWidth, borderColor, shape)
    ) {
        rows.filterNotNull().forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border, modifier = Modifier.padding(start = RowPadding))
            row()
        }
    }
}

// One row: its label and what it says under it, its control at the right, and what goes under
// the whole row (a choice, a slider) when the control does not fit beside the label
@Composable
fun SettingsRow(
    label: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    labelColor: Color = Notee.colors.text,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    // A button that would squeeze the description into a few lines goes under it on a narrow row
    trailingGoesUnderWhenNarrow: Boolean = false,
) {
    // Measured only for the rows that ask: a row that measures its width in a subcomposition is
    // not on the screen at the first frame
    if (trailingGoesUnderWhenNarrow && trailing != null) {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            SettingsRowContent(label, description, labelColor, trailing, below, underneath = maxWidth < NarrowRow)
        }
    } else {
        Box(modifier.fillMaxWidth()) {
            SettingsRowContent(label, description, labelColor, trailing, below, underneath = false)
        }
    }
}

@Composable
private fun SettingsRowContent(
    label: String,
    description: String?,
    labelColor: Color,
    trailing: (@Composable () -> Unit)?,
    below: (@Composable () -> Unit)?,
    underneath: Boolean,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = RowPadding, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = labelColor))
                if (description != null) {
                    Text(
                        description,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (trailing != null && !underneath) {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
        }
        if (trailing != null && underneath) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.align(Alignment.End)) { trailing() }
        }
        if (below != null) {
            Spacer(Modifier.height(8.dp))
            below()
        }
    }
}

private val NarrowRow = 380.dp

// A row with a switch: the whole row switches it, as a click on its label does
@Composable
fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String? = null) {
    SettingsRow(
        label = label,
        description = description,
        modifier = Modifier
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .pointerHoverIcon(PointerIcon.Hand),
        trailing = { SettingsSwitch(checked) },
    )
}

// Drawn only: the row it sits in takes the click
@Composable
fun SettingsSwitch(checked: Boolean) {
    val thumbOffset by animateDpAsState(if (checked) 16.dp else 2.dp)
    Box(
        Modifier.size(width = 34.dp, height = 20.dp)
            .clip(CircleShape)
            .background(if (checked) Notee.colors.accent else Notee.colors.textHint.copy(alpha = 0.55f))
    ) {
        Box(
            Modifier.offset(x = thumbOffset, y = 2.dp).size(16.dp)
                .shadow(1.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

// A few named choices side by side, the one in use raised; each may carry a colour dot. They share
// the whole width, as in Réglages, or with fillsWidth = false each takes the width of its word, as
// the yes/no field of a note does
@Composable
fun SettingsSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    dots: List<Color>? = null,
    fillsWidth: Boolean = true,
    // Sharing the whole width, each option's share of it: a longer word gets more, as « À la
    // fermeture » beside « 1 min ». Equal shares when null
    weights: List<Float>? = null,
) {
    Row(
        (if (fillsWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.cardBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isLit = index == selectedIndex
            Row(
                (if (fillsWidth) Modifier.weight(weights?.getOrNull(index) ?: 1f) else Modifier)
                    .then(if (isLit) Modifier.shadow(0.5.dp, RoundedCornerShape(6.dp)) else Modifier)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isLit) Notee.colors.selectedBg else Color.Transparent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { selected = isLit }
                    .clickable(role = Role.Button) { onSelect(index) }
                    .padding(vertical = 5.dp, horizontal = if (fillsWidth) 4.dp else 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dots?.getOrNull(index)?.let { color ->
                    Box(Modifier.size(10.dp).background(color, CircleShape).border(0.5.dp, Notee.colors.border, CircleShape))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = option,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = if (isLit) FontWeight.Medium else FontWeight.Normal,
                        color = if (isLit) Notee.colors.text else Notee.colors.textMuted,
                    ),
                )
            }
        }
    }
}

private val DropdownInlineGap = 10.dp
private val DropdownStackedGap = 8.dp
private val DropdownMinInlineRowWidthWithDescription = 460.dp
private val DropdownMinInlineTextWidthWithDescription = 260.dp

@Composable
fun SettingsDropdownRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    description: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.getOrElse(selectedIndex) { options.firstOrNull().orEmpty() }
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.DropdownList) { expanded = true }
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = RowPadding, vertical = 10.dp),
        content = {
            Column {
                Text(label, style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text))
                if (description != null) {
                    Text(
                        description,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Box(propagateMinConstraints = true) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedLabel,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 6.dp),
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.text,
                        ),
                    )
                    Text(
                        text = "▾",
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    )
                }
                NoteeDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    options.forEachIndexed { index, option ->
                        NoteeMenuItem(
                            label = option,
                            isChecked = index == selectedIndex,
                            reservesIcon = true,
                            onClick = {
                                expanded = false
                                onSelect(index)
                            },
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val textMeasurable = measurables[0]
        val triggerMeasurable = measurables[1]
        val inlineGapPx = DropdownInlineGap.roundToPx()
        val stackedGapPx = DropdownStackedGap.roundToPx()

        if (!constraints.hasBoundedWidth) {
            val triggerPlaceable = triggerMeasurable.measure(Constraints(minWidth = 0))
            val textPlaceable = textMeasurable.measure(Constraints(minWidth = 0))
            val width = textPlaceable.width + inlineGapPx + triggerPlaceable.width
            val height = maxOf(textPlaceable.height, triggerPlaceable.height)
            return@Layout layout(width, height) {
                textPlaceable.placeRelative(0, (height - textPlaceable.height) / 2)
                triggerPlaceable.placeRelative(width - triggerPlaceable.width, (height - triggerPlaceable.height) / 2)
            }
        }

        val maxWidth = constraints.maxWidth
        val textNaturalWidth = textMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val triggerNaturalWidth = triggerMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val placeInline = if (description == null) {
            textNaturalWidth + inlineGapPx + triggerNaturalWidth <= maxWidth
        } else {
            val remainingForText = maxWidth - triggerNaturalWidth - inlineGapPx
            maxWidth >= DropdownMinInlineRowWidthWithDescription.roundToPx() &&
                remainingForText >= DropdownMinInlineTextWidthWithDescription.roundToPx() &&
                triggerNaturalWidth <= (maxWidth * 0.4f).toInt()
        }

        if (placeInline) {
            val triggerPlaceable = triggerMeasurable.measure(
                Constraints(minWidth = 0, maxWidth = (maxWidth - inlineGapPx).coerceAtLeast(0))
            )
            val textPlaceable = textMeasurable.measure(
                Constraints(minWidth = 0, maxWidth = (maxWidth - triggerPlaceable.width - inlineGapPx).coerceAtLeast(0))
            )
            val height = maxOf(textPlaceable.height, triggerPlaceable.height)
            layout(maxWidth, height) {
                textPlaceable.placeRelative(0, (height - textPlaceable.height) / 2)
                triggerPlaceable.placeRelative(maxWidth - triggerPlaceable.width, (height - triggerPlaceable.height) / 2)
            }
        } else {
            val textPlaceable = textMeasurable.measure(Constraints(minWidth = 0, maxWidth = maxWidth))
            val triggerPlaceable = triggerMeasurable.measure(Constraints(minWidth = maxWidth, maxWidth = maxWidth))
            val height = textPlaceable.height + stackedGapPx + triggerPlaceable.height
            layout(maxWidth, height) {
                textPlaceable.placeRelative(0, 0)
                triggerPlaceable.placeRelative(0, textPlaceable.height + stackedGapPx)
            }
        }
    }
}

// A thin track in the accent and a white knob. onValueChangeFinished comes when a drag ends
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChangeFinished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit,
) {
    val colors = SliderDefaults.colors(
        activeTrackColor = Notee.colors.accent,
        inactiveTrackColor = Notee.colors.textHint.copy(alpha = 0.4f),
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = range,
        colors = colors,
        modifier = Modifier.fillMaxWidth().height(22.dp),
        thumb = {
            Box(Modifier.size(16.dp).shadow(1.5.dp, CircleShape).background(Color.White, CircleShape))
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                modifier = Modifier.height(4.dp),
                colors = colors,
                drawStopIndicator = null,
                thumbTrackGapSize = 0.dp,
            )
        },
    )
}

// The accents as dots, the one in use ringed in its own colour. When onSelectCustomHex is provided,
// saved custom colors from LocalCustomColorPalette and a `+` button to create new ones are shown.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAccentDots(
    swatches: List<Pair<Color, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    selectedCustomHex: String? = null,
    onSelectCustomHex: ((String) -> Unit)? = null,
) {
    val palette = LocalCustomColorPalette.current
    var showPicker by remember { mutableStateOf(false) }
    val normalizedSelected = remember(selectedCustomHex) { normalizeHexColor(selectedCustomHex) }
    val builtInHexes = remember(swatches) { swatches.map { colorToHex(it.first) }.toSet() }
    val extraHexes = if (onSelectCustomHex == null) {
        emptyList()
    } else {
        buildList {
            palette.colors.forEach { if (it !in builtInHexes) add(it) }
            if (normalizedSelected != null && normalizedSelected !in builtInHexes && normalizedSelected !in this) {
                add(normalizedSelected)
            }
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        swatches.forEachIndexed { index, (color, name) ->
            val isLit = normalizedSelected == null && index == selectedIndex
            Box(
                Modifier.size(22.dp)
                    .border(1.5.dp, if (isLit) color else Color.Transparent, CircleShape)
                    .padding(3.5.dp)
                    .clip(CircleShape)
                    .background(color)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { selected = isLit; contentDescription = name }
                    .clickable(role = Role.Button) { onSelect(index) }
            )
        }
        if (onSelectCustomHex != null) {
            extraHexes.forEach { hex ->
                val color = parseHexColor(hex) ?: return@forEach
                val argb = hexToArgb(hex) ?: return@forEach
                val isLit = normalizedSelected == hex
                Box(
                    Modifier.size(22.dp)
                        .border(1.5.dp, if (isLit) color else Color.Transparent, CircleShape)
                        .padding(3.5.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(0.75.dp, swatchBorderColor(argb), CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .pointerInput(hex) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        event.changes.forEach { it.consume() }
                                        palette.removeColor(hex)
                                    }
                                }
                            }
                        }
                        .semantics { selected = isLit; contentDescription = hex }
                        .clickable(role = Role.Button) { onSelectCustomHex(hex) }
                )
            }
            Box {
                NoteeAddColorDot(
                    size = 22.dp,
                    onClick = { showPicker = !showPicker },
                )
                if (showPicker) {
                    NoteeColorPickerPopup(onDismiss = { showPicker = false }) {
                        NoteeCustomColorPickerCard(
                            initialHex = normalizedSelected,
                            savedColors = palette.colors,
                            onSelectSaved = { hex ->
                                showPicker = false
                                onSelectCustomHex(hex)
                            },
                            onRemoveSaved = palette.removeColor,
                            onConfirm = { hex ->
                                val saved = palette.addColor(hex) ?: hex
                                showPicker = false
                                onSelectCustomHex(saved)
                            },
                            onCancel = { showPicker = false },
                        )
                    }
                }
            }
        }
    }
}

// A text that acts, in the accent: « Exporter… », « Choisir… »
@Composable
fun SettingsAction(text: String, color: Color = Notee.colors.accent, onClick: () -> Unit) {
    Text(
        text = text,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = color),
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

internal val SettingsStatusGreen = Color(0xFF2E9E5B)
internal val SettingsStatusAmber = Color(0xFFD98A2B)
internal val SettingsStatusRed = Color(0xFFD94A4A)

internal data class SettingsInsetGroupColors(
    val bg: Color,
    val border: Color,
    val divider: Color,
    val badgeBg: Color,
)

@Composable
internal fun rememberSettingsInsetGroupColors(): SettingsInsetGroupColors {
    val isDark = Notee.colors.isDark
    return SettingsInsetGroupColors(
        bg = if (isDark) Notee.colors.windowBg.copy(alpha = 0.78f).compositeOver(Notee.colors.cardBg) else Color(0xFFE7EAEE),
        border = if (isDark) Notee.colors.cardBorder else Color(0xFFD5DAE2),
        divider = if (isDark) Notee.colors.divider else Color(0xFFD9DDE4),
        badgeBg = if (isDark) Notee.colors.insetBg else Color(0xFFE5E8ED),
    )
}

@Composable
internal fun SettingsFilterInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    inputTestTag: String? = null,
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.insetBg)
            .border(0.75.dp, Notee.colors.cardBorder, shape)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = Notee.colors.textHint,
            modifier = Modifier.size(13.5.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = if (inputTestTag != null) Modifier.fillMaxWidth().testTag(inputTestTag) else Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            NoteeIconButton(
                icon = NoteeIconPack.X,
                onClick = { onValueChange("") },
                tooltip = Res.string.settings_search_clear_a11y,
                size = 18.dp,
                iconSize = 12.dp,
                tint = Notee.colors.textMuted,
            )
        }
    }
}

@Composable
internal fun SettingsEmptyNoticeCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(0.75.dp, Notee.colors.cardBorder, shape)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
        )
    }
}

@Composable
internal fun SettingsStatusPill(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    fontSize: TextUnit = 10.5.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    padding: PaddingValues = PaddingValues(horizontal = 6.dp, vertical = 1.dp),
    borderColor: Color? = null,
    borderWidth: Dp = 0.5.dp,
    dotColor: Color? = null,
    dotSize: Dp = 7.dp,
    dotSpacing: Dp = 6.dp,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Row(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .then(if (borderColor != null) Modifier.border(borderWidth, borderColor, shape) else Modifier)
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (dotColor != null) Arrangement.spacedBy(dotSpacing) else Arrangement.Start,
    ) {
        if (dotColor != null) {
            Box(Modifier.size(dotSize).clip(CircleShape).background(dotColor))
        }
        Text(
            text = text,
            maxLines = 1,
            softWrap = softWrap,
            overflow = overflow,
            style = NoteeStyle().copy(fontSize = fontSize, fontWeight = fontWeight, color = textColor),
        )
    }
}
