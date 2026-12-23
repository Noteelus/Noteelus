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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.common.PlatformCategory
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NoteIconCategory
import com.melanoxy.noteelus.core.database.model.noteIconOf
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.ui.components.fileTree.matchesExplorerQuery
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultMaterialScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.VerticalScrollbar
import com.melanoxy.noteelus.core.designsystem.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteIconCategoryLabelResource
import com.melanoxy.noteelus.core.designsystem.icons.noteIconLabelResource
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.note_icon_picker_apply
import com.melanoxy.noteelus.core.resources.note_icon_picker_clear_search
import com.melanoxy.noteelus.core.resources.note_icon_picker_empty
import com.melanoxy.noteelus.core.resources.note_icon_picker_notes_count
import com.melanoxy.noteelus.core.resources.note_icon_picker_reset
import com.melanoxy.noteelus.core.resources.note_icon_picker_search
import com.melanoxy.noteelus.core.resources.note_icon_picker_title
import com.melanoxy.noteelus.core.resources.note_icon_picker_title_multiple
import org.jetbrains.compose.resources.stringResource

data class NoteIconPickerUiState(
    val noteIds: List<Long>,
    val previewTitle: String?,
    val noteCount: Int,
    val initialIcon: String?,
)

@Composable
fun NoteIconPickerDialog(
    state: NoteIconPickerUiState,
    onApply: (icon: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedIcon by remember(state) { mutableStateOf(noteIconOf(state.initialIcon)) }
    var searchQuery by remember(state) { mutableStateOf("") }

    val colors = Notee.colors
    val isTouch = getPlatform().platformCategory == PlatformCategory.MOBILE

    NoteeDialogBox(
        topCenterImageVector = noteIconVector(selectedIcon),
        headerIconTint = if (selectedIcon != null) colors.accent else colors.textMuted,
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
        onConfirmation = { onApply(selectedIcon?.wireValue) },
        additionalButtonTextResourceId = if (selectedIcon != null) {
            Res.string.note_icon_picker_reset
        } else {
            null
        },
        onAdditionalButtonClicked = {
            selectedIcon = null
        },
        sideBySideAdditionalButton = true,
        maxWidth = 456.dp,
        additionalContent = {
            NoteIconPickerContent(
                previewTitle = state.previewTitle,
                noteCount = state.noteCount,
                selectedIcon = selectedIcon,
                isTouch = isTouch,
                onSelectIcon = { selectedIcon = it },
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
            )
        },
    )
}

@Composable
internal fun NoteIconPickerContent(
    previewTitle: String?,
    noteCount: Int,
    selectedIcon: NoteIcon?,
    isTouch: Boolean,
    onSelectIcon: (NoteIcon?) -> Unit,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    gridMaxHeight: Dp? = if (isTouch) 340.dp else 308.dp,
    showPreviewRow: Boolean = true,
    includeDefaultIcon: Boolean = true,
) {
    val colors = Notee.colors
    val columns = if (isTouch) 6 else 8
    val tileSize = if (isTouch) 44.dp else 40.dp
    val tileGap = 6.dp
    val gridWidth = tileSize * columns + tileGap * (columns - 1)
    val iconSize = if (isTouch) 20.dp else 18.dp

    // Resolve all localized category & icon labels once per composition for accent-insensitive search.
    val categoryLabels = NoteIconCategory.entries.associateWith { category ->
        stringResource(noteIconCategoryLabelResource(category))
    }
    val allEntries: List<Pair<NoteIcon?, String>> =
        (if (includeDefaultIcon) listOf(null) + NoteIcon.entries else NoteIcon.entries).map { icon ->
            icon to stringResource(noteIconLabelResource(icon))
        }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showPreviewRow) {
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
                    tint = colors.textMuted,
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
        }

        // Compact filter bar (no autofocus so mobile keyboards do not obscure the grid on open)
        val clearSearchLabel = stringResource(Res.string.note_icon_picker_clear_search)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.insetBg)
                .border(0.5.dp, colors.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = NoteeIconPack.Search,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.note_icon_picker_search),
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.textFaded,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = NoteeStyle().copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.text,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { testTag = "note_icon_picker_search" },
                )
            }
            if (searchQuery.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics {
                            contentDescription = clearSearchLabel
                            testTag = "note_icon_picker_clear_search"
                        }
                        .clickable(role = Role.Button) { onSearchQueryChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteeIconPack.X,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }

        val gridSections: @Composable () -> Unit = {
            val trimmedQuery = searchQuery.trim()
            if (trimmedQuery.isEmpty()) {
                NoteIconCategory.entries.forEach { category ->
                    val sectionIcons: List<NoteIcon?> = if (includeDefaultIcon && category == NoteIconCategory.General) {
                        listOf(null) + NoteIcon.entries.filter { it.category == category }
                    } else {
                        NoteIcon.entries.filter { it.category == category }
                    }
                    Column(
                        modifier = Modifier.width(gridWidth),
                        verticalArrangement = Arrangement.spacedBy(tileGap),
                    ) {
                        Text(
                            text = categoryLabels.getValue(category),
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textMuted,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NoteIconRows(
                            icons = sectionIcons,
                            columns = columns,
                            tileSize = tileSize,
                            tileGap = tileGap,
                            iconSize = iconSize,
                            selectedIcon = selectedIcon,
                            onSelectIcon = onSelectIcon,
                        )
                    }
                }
            } else {
                val filtered = allEntries
                    .filter { (icon, label) ->
                        val cat = icon?.category ?: NoteIconCategory.General
                        val catLabel = categoryLabels.getValue(cat)
                        matchesExplorerQuery(label, trimmedQuery) ||
                            matchesExplorerQuery(catLabel, trimmedQuery) ||
                            (icon != null && matchesExplorerQuery(icon.wireValue.replace('_', ' '), trimmedQuery))
                    }
                    .map { it.first }
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.note_icon_picker_empty),
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.textFaded,
                            ),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.width(gridWidth),
                        verticalArrangement = Arrangement.spacedBy(tileGap),
                    ) {
                        NoteIconRows(
                            icons = filtered,
                            columns = columns,
                            tileSize = tileSize,
                            tileGap = tileGap,
                            iconSize = iconSize,
                            selectedIcon = selectedIcon,
                            onSelectIcon = onSelectIcon,
                        )
                    }
                }
            }
        }

        if (gridMaxHeight != null) {
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(gridMaxHeight),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(end = if (isTouch) 0.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    gridSections()
                }
                if (!isTouch) {
                    VerticalScrollbar(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight(),
                        adapter = rememberScrollbarAdapter(scrollState),
                        style = DefaultMaterialScrollbarStyle(),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                gridSections()
            }
        }
    }
}

@Composable
private fun NoteIconRows(
    icons: List<NoteIcon?>,
    columns: Int,
    tileSize: Dp,
    tileGap: Dp,
    iconSize: Dp,
    selectedIcon: NoteIcon?,
    onSelectIcon: (NoteIcon?) -> Unit,
) {
    val colors = Notee.colors
    icons.chunked(columns).forEach { rowIcons ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(tileGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            rowIcons.forEach { icon ->
                val isLit = icon == selectedIcon
                val labelResource = noteIconLabelResource(icon)
                val label = stringResource(labelResource)
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val tileTint = if (isLit) colors.accent else colors.textMuted
                val tileBg = when {
                    isLit -> colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.12f)
                    hovered -> colors.menuLit
                    else -> colors.insetBg
                }
                val tileBorder = when {
                    isLit -> colors.accent.copy(alpha = 0.75f)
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
