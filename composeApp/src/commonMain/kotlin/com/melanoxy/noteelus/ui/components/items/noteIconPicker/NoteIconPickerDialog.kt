package com.melanoxy.noteelus.ui.components.items.noteIconPicker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.noteIconColorOf
import com.melanoxy.noteelus.data.local.domain.model.noteIconOf
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.noteIconLabelResource
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.note_icon_picker_apply
import noteelus.composeapp.generated.resources.note_icon_picker_color_default
import noteelus.composeapp.generated.resources.note_icon_picker_notes_count
import noteelus.composeapp.generated.resources.note_icon_picker_reset
import noteelus.composeapp.generated.resources.note_icon_picker_title
import noteelus.composeapp.generated.resources.note_icon_picker_title_multiple
import noteelus.composeapp.generated.resources.settings_accent_blue
import noteelus.composeapp.generated.resources.settings_accent_coral
import noteelus.composeapp.generated.resources.settings_accent_gold
import noteelus.composeapp.generated.resources.settings_accent_green
import noteelus.composeapp.generated.resources.settings_accent_violet
import org.jetbrains.compose.resources.stringResource

data class NoteIconPickerUiState(
    val noteIds: List<Long>,
    val previewTitle: String?,
    val noteCount: Int,
    val initialIcon: String?,
    val initialColor: String?,
)

@Composable
fun NoteIconPickerDialog(
    state: NoteIconPickerUiState,
    onApply: (icon: String?, color: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedIcon by remember(state) { mutableStateOf(noteIconOf(state.initialIcon)) }
    var selectedColor by remember(state) { mutableStateOf(noteIconColorOf(state.initialColor)) }

    val colors = Notee.colors
    val previewTint = selectedColor?.let(::accentColorOf) ?: colors.textMuted
    val isTouch = getPlatform().platformCategory == PlatformCategory.MOBILE

    NoteeDialogBox(
        topCenterImageVector = noteIconVector(selectedIcon),
        headerIconTint = previewTint,
        dialogTitleResourceId = if (state.noteCount > 1) {
            Res.string.note_icon_picker_title_multiple
        } else {
            Res.string.note_icon_picker_title
        },
        dialogTitleArgument = if (state.noteCount > 1) state.noteCount.toString() else null,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.note_icon_picker_apply,
        onConfirmation = { onApply(selectedIcon?.wireValue, selectedColor?.name) },
        additionalButtonTextResourceId = if (selectedIcon != null || selectedColor != null) {
            Res.string.note_icon_picker_reset
        } else {
            null
        },
        onAdditionalButtonClicked = {
            selectedIcon = null
            selectedColor = null
        },
        sideBySideAdditionalButton = true,
        maxWidth = 360.dp,
        additionalContent = {
            NoteIconPickerContent(
                previewTitle = state.previewTitle,
                noteCount = state.noteCount,
                selectedIcon = selectedIcon,
                selectedColor = selectedColor,
                isTouch = isTouch,
                onSelectIcon = { selectedIcon = it },
                onSelectColor = { selectedColor = it },
            )
        },
    )
}

@Composable
internal fun NoteIconPickerContent(
    previewTitle: String?,
    noteCount: Int,
    selectedIcon: NoteIcon?,
    selectedColor: AccentColor?,
    isTouch: Boolean,
    onSelectIcon: (NoteIcon?) -> Unit,
    onSelectColor: (AccentColor?) -> Unit,
) {
    val colors = Notee.colors
    val previewTint = selectedColor?.let(::accentColorOf) ?: colors.textMuted

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live explorer-row preview pill
        val previewLabel = if (noteCount > 1) {
            stringResource(Res.string.note_icon_picker_notes_count, noteCount)
        } else {
            previewTitle?.ifBlank { null } ?: stringResource(Res.string.file_name_untitled)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.insetBg)
                .border(0.5.dp, colors.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = noteIconVector(selectedIcon),
                contentDescription = null,
                tint = previewTint,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = previewLabel,
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Color tint swatches: Default + 5 app accent colors
        val colorChoices: List<Pair<AccentColor?, String>> = listOf(
            null to stringResource(Res.string.note_icon_picker_color_default),
            AccentColor.Coral to stringResource(Res.string.settings_accent_coral),
            AccentColor.Blue to stringResource(Res.string.settings_accent_blue),
            AccentColor.Green to stringResource(Res.string.settings_accent_green),
            AccentColor.Violet to stringResource(Res.string.settings_accent_violet),
            AccentColor.Gold to stringResource(Res.string.settings_accent_gold),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (isTouch) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            colorChoices.forEach { (accent, label) ->
                val isLit = accent == selectedColor
                val swatchColor = accent?.let(::accentColorOf) ?: colors.textMuted
                val ringColor = when {
                    isLit && accent != null -> swatchColor
                    isLit -> colors.text
                    else -> Color.Transparent
                }
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val displayRing = if (isLit) ringColor else if (hovered) swatchColor.copy(alpha = 0.45f) else Color.Transparent
                Box(
                    modifier = Modifier
                        .size(if (isTouch) 30.dp else 24.dp)
                        .border(1.5.dp, displayRing, CircleShape)
                        .padding(3.5.dp)
                        .clip(CircleShape)
                        .background(if (accent != null) swatchColor else colors.insetBg)
                        .then(
                            if (accent == null) Modifier.border(1.dp, colors.textMuted.copy(alpha = 0.65f), CircleShape)
                            else Modifier
                        )
                        .hoverable(interaction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics {
                            selected = isLit
                            contentDescription = label
                            testTag = "note_icon_color_${accent?.name ?: "default"}"
                        }
                        .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                            onSelectColor(accent)
                        },
                )
            }
        }

        // 5x5 Icon grid: Default page icon + 24 curated Tabler outline icons
        val allIcons: List<NoteIcon?> = listOf(null) + NoteIcon.entries
        val tileSize = if (isTouch) 48.dp else 44.dp
        val iconSize = if (isTouch) 21.dp else 19.dp
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            allIcons.chunked(5).forEach { rowIcons ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowIcons.forEach { icon ->
                        val isLit = icon == selectedIcon
                        val labelResource = noteIconLabelResource(icon)
                        val label = stringResource(labelResource)
                        val interaction = remember { MutableInteractionSource() }
                        val hovered by interaction.collectIsHoveredAsState()
                        val tileTint = selectedColor?.let(::accentColorOf) ?: if (isLit) colors.accent else colors.textMuted
                        val tileBg = when {
                            isLit -> (selectedColor?.let(::accentColorOf) ?: colors.accent).copy(alpha = if (colors.isDark) 0.20f else 0.12f)
                            hovered -> colors.menuLit
                            else -> colors.insetBg
                        }
                        val tileBorder = when {
                            isLit -> (selectedColor?.let(::accentColorOf) ?: colors.accent).copy(alpha = 0.75f)
                            hovered -> colors.border
                            else -> Color.Transparent
                        }
                        NoteeTooltip(labelResourceId = labelResource) {
                            Box(
                                modifier = Modifier
                                    .size(tileSize)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tileBg)
                                    .border(1.dp, tileBorder, RoundedCornerShape(8.dp))
                                    .hoverable(interaction)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics {
                                        selected = isLit
                                        contentDescription = label
                                        testTag = "note_icon_option_${icon?.wireValue ?: "default"}"
                                    }
                                    .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                                        onSelectIcon(icon)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = noteIconVector(icon),
                                    contentDescription = null,
                                    tint = tileTint,
                                    modifier = Modifier.size(iconSize),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
