package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.database.model.keysName
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowsSort
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_search_clear
import com.melanoxy.noteelus.core.resources.explorer_favourites_only
import com.melanoxy.noteelus.core.resources.explorer_sort_by_date
import com.melanoxy.noteelus.core.resources.explorer_sort_by_name
import com.melanoxy.noteelus.core.resources.searchbar_search_hint
import org.jetbrains.compose.resources.stringResource

// Minimalist Piste C search + sort row: recessed Inter search bar with subtle Cmd+F / Ctrl+F hint,
// followed by calm 'Nom · Date' chips and a standalone favourites bookmark toggle.
@Composable
fun ExplorerSearchAndSortRow(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    sortMode: SortMode,
    onSortModeChange: (SortMode) -> Unit,
    favouritesOnly: Boolean,
    onToggleFavouritesOnly: () -> Unit,
    isTouch: Boolean,
    modifier: Modifier = Modifier,
) {
    val fontFamily = NoteeFontFamily()
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val searchTextStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = if (isTouch) 14.sp else 12.5.sp,
        fontWeight = FontWeight.Normal,
        color = colors.text,
    )
    val searchShape = if (isTouch) RoundedCornerShape(8.dp) else CircleShape

    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(if (isTouch) 38.dp else 30.dp)
                .clip(searchShape)
                .background(if (isTouch) colors.insetBg else colors.cardBg, searchShape)
                .border(
                    width = if (isFocused || !isTouch) 1.dp else 0.75.dp,
                    color = when {
                        isFocused -> colors.accent.copy(alpha = 0.65f)
                        !isTouch -> colors.cardBorder
                        else -> colors.border
                    },
                    shape = searchShape,
                )
                .padding(start = 10.dp, end = if (isTouch) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = NoteeIconPack.Search,
                contentDescription = stringResource(Res.string.searchbar_search_hint),
                tint = colors.textMuted,
                modifier = Modifier.size(if (isTouch) 16.dp else 13.5.dp),
            )

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { keyEvent ->
                            if (platformIsDesktop() &&
                                keyEvent.type == KeyEventType.KeyDown &&
                                keyEvent.key == Key.Escape &&
                                searchQuery.isNotEmpty()
                            ) {
                                onSearchQueryChange("")
                                true
                            } else {
                                false
                            }
                        },
                    singleLine = true,
                    textStyle = searchTextStyle,
                    cursorBrush = SolidColor(colors.accent),
                    interactionSource = interactionSource,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.searchbar_search_hint),
                                    color = colors.textHint,
                                    style = searchTextStyle,
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }

            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { onSearchQueryChange("") },
                    modifier = Modifier.size(20.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(Res.string.a11y_search_clear),
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else if (!isTouch) {
                val badgeShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = Modifier
                        .background(colors.cardBg, badgeShape)
                        .border(0.5.dp, colors.border, badgeShape)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = KeyShortcut.FIND.keysName(),
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textHint,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ExplorerSortChip(
                label = stringResource(Res.string.explorer_sort_by_name),
                isSelected = sortMode == SortMode.Name,
                isTouch = isTouch,
                onClick = { onSortModeChange(SortMode.Name) },
            )
            Text(
                text = "·",
                style = TextStyle(fontFamily = fontFamily, fontSize = 11.sp, color = colors.textHint),
            )
            ExplorerSortChip(
                label = stringResource(Res.string.explorer_sort_by_date),
                isSelected = sortMode == SortMode.Date,
                isTouch = isTouch,
                onClick = { onSortModeChange(SortMode.Date) },
            )

            val favLabel = stringResource(Res.string.explorer_favourites_only)
            val favInteraction = remember { MutableInteractionSource() }
            val favHovered by favInteraction.collectIsHoveredAsState()
            val favShape = RoundedCornerShape(6.dp)
            val favBg = when {
                favouritesOnly -> colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
                favHovered -> colors.menuLit
                else -> Color.Transparent
            }
            NoteeTooltip(labelResourceId = Res.string.explorer_favourites_only) {
                Box(
                    modifier = Modifier
                        .size(if (isTouch) 36.dp else 26.dp)
                        .clip(favShape)
                        .background(favBg)
                        .hoverable(favInteraction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics {
                            contentDescription = favLabel
                            selected = favouritesOnly
                            role = Role.Button
                        }
                        .clickable(
                            interactionSource = favInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onToggleFavouritesOnly,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (favouritesOnly) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                        contentDescription = null,
                        tint = if (favouritesOnly) colors.accent else colors.textMuted,
                        modifier = Modifier.size(if (isTouch) 16.dp else 13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerSortChip(
    label: String,
    isSelected: Boolean,
    isTouch: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val fontFamily = NoteeFontFamily()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(5.dp)
    val bg = when {
        isSelected -> colors.insetBg
        isHovered -> colors.menuLit
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                selected = isSelected
                role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (isTouch) 7.dp else 5.dp, vertical = if (isTouch) 6.dp else 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = if (isTouch) 13.sp else 11.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) colors.text else colors.textMuted,
            ),
            maxLines = 1,
        )
    }
}

// D·2a mobile drawer top band: editorial "Noteelus" row with single sort toggle pill + circular
// Favorites filter pill (folds while soft keyboard is open), above a full-width pill search bar.
@Composable
fun MobileExplorerHeaderAndSearch(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    sortMode: SortMode,
    onSortModeChange: (SortMode) -> Unit,
    favouritesOnly: Boolean,
    onToggleFavouritesOnly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val fontFamily = NoteeFontFamily()
    val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val searchTextStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        color = colors.text,
    )
    val isDateSort = sortMode == SortMode.Date
    val sortLabel = stringResource(if (isDateSort) Res.string.explorer_sort_by_date else Res.string.explorer_sort_by_name)
    val favLabel = stringResource(Res.string.explorer_favourites_only)

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(visible = !isSoftKeyboardOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Noteelus",
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        color = colors.text,
                    ),
                    maxLines = 1,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val sortBg = if (isDateSort) colors.accent.copy(alpha = 0.14f) else colors.insetBg
                    val sortBorder = if (isDateSort) colors.accent.copy(alpha = 0.35f) else colors.cardBorder
                    val sortContent = if (isDateSort) colors.accent else colors.textMuted
                    Row(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(sortBg, CircleShape)
                            .border(1.dp, sortBorder, CircleShape)
                            .semantics {
                                role = Role.Button
                                selected = isDateSort
                            }
                            .clickable(role = Role.Button) {
                                onSortModeChange(if (isDateSort) SortMode.Name else SortMode.Date)
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.ArrowsSort,
                            contentDescription = null,
                            tint = sortContent,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = sortLabel,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = sortContent,
                            ),
                            maxLines = 1,
                        )
                    }

                    val favBg = if (favouritesOnly) colors.accent.copy(alpha = 0.14f) else colors.insetBg
                    val favBorder = if (favouritesOnly) colors.accent.copy(alpha = 0.35f) else colors.cardBorder
                    val favTint = if (favouritesOnly) colors.accent else colors.textMuted
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(favBg, CircleShape)
                            .border(1.dp, favBorder, CircleShape)
                            .semantics {
                                contentDescription = favLabel
                                selected = favouritesOnly
                                role = Role.Button
                            }
                            .clickable(role = Role.Button, onClick = onToggleFavouritesOnly),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (favouritesOnly) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                            contentDescription = null,
                            tint = favTint,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = if (isSoftKeyboardOpen) 8.dp else 0.dp, bottom = 8.dp)
                .height(38.dp)
                .clip(CircleShape)
                .background(colors.insetBg, CircleShape)
                .border(
                    width = 1.dp,
                    color = if (isFocused) colors.accent.copy(alpha = 0.65f) else colors.cardBorder,
                    shape = CircleShape,
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = NoteeIconPack.Search,
                contentDescription = stringResource(Res.string.searchbar_search_hint),
                tint = colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = searchTextStyle,
                    cursorBrush = SolidColor(colors.accent),
                    interactionSource = interactionSource,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.searchbar_search_hint),
                                    color = colors.textHint,
                                    style = searchTextStyle,
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { onSearchQueryChange("") },
                    modifier = Modifier.size(22.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(Res.string.a11y_search_clear),
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}
