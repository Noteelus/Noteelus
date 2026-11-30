package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.items.VerticalGrid
import com.melanoxy.noteelus.ui.components.items.drive.shareButtonMenuEntries
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import org.jetbrains.compose.resources.stringResource

private val ActionCellHeight = 56.dp
private val ActionIconSize = 24.dp
private val ActionLabelTextSize = 11.sp
private val ActionLabelLineHeight = 14.sp
private val ActionLabelPadding = 2.dp
private val ActionLabelMinTextSize = 9.dp
private val ActionLabelTextSizeStep = 0.25.sp

// The action items of the phone drawer in a grid, one place for Android and iOS
@Composable
fun ActionPanel(
    modifier: Modifier = Modifier,
    actionStateItems: List<ActionStateItem>,
    actionBarUiState: ActionBarUiState? = null,
) {
    val isDriveConnected = actionBarUiState?.isDriveConnectedStateFlow?.collectAsState()?.value ?: false
    val openNoteId = actionBarUiState?.openNoteIdStateFlow?.collectAsState()?.value
    val isOpenNoteEncrypted = actionBarUiState?.openNoteEncryptedStateFlow?.collectAsState()?.value ?: false
    val openNoteSharedOut = actionBarUiState?.openNoteSharedOutStateFlow?.collectAsState()?.value

    Card(
        modifier = modifier
            .padding(horizontal = DefaultPadding)
            .fillMaxWidth(),
        shape = CardDefaults.shape,
        colors = CardDefaults.cardColors(
            containerColor = Notee.colors.cardBg
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceTint),
    ){

        VerticalGrid(
            // Two rows of cells, the grid's padding around them and its line between them
            modifier = Modifier
                .height(ActionCellHeight * 2 + DefaultPadding * 2 + 1.dp),
            columns = 4,
            gridLineColor = Color.Transparent,
            gridPadding = DefaultPadding,
        ) {
            actionStateItems.forEach { actionItem ->

                // « Fichiers », a place of the app, is no ninth cell: it is an icon of the
                // drawer's header (FilesEntry.kt)
                if (actionItem.imageVector != ActionbarIconPack.Dots && !actionItem.isAPlace) {
                    if (actionItem.imageVector == ActionbarIconPack.Share && isDriveConnected && actionBarUiState != null) {
                        var shareMenuOpen by remember { mutableStateOf(false) }
                        Box {
                            ActionCell(
                                actionItem = actionItem.copy(
                                    iconTint = if (openNoteSharedOut != null) Notee.colors.accent else actionItem.iconTint,
                                    onClick = { shareMenuOpen = true },
                                )
                            )
                            NoteeMenu(
                                expanded = shareMenuOpen,
                                onDismissRequest = { shareMenuOpen = false },
                                entries = shareButtonMenuEntries(
                                    openNoteId = openNoteId,
                                    isOpenNoteEncrypted = isOpenNoteEncrypted,
                                    openNoteSharedOut = openNoteSharedOut,
                                    onAction = actionBarUiState.onActionClick,
                                ),
                            )
                        }
                    } else {
                        ActionCell(actionItem)
                    }
                }

            }

        }

    }

}

// The whole cell is the button: the icon, the short label under it, and the full label for
// TalkBack and VoiceOver
@Composable
private fun ActionCell(actionItem: ActionStateItem) {

    val label = actionItem.labelResourceId?.let { stringResource(it) } ?: ""
    val shortLabel = actionItem.shortLabelResourceId?.let { stringResource(it) } ?: label

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .semantics { contentDescription = label }
            .clickable(
                showRipple = true,
                role = Role.Button
            ) { actionItem.onClick?.invoke() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Icon(
            imageVector = actionItem.imageVector,
            contentDescription = null,
            modifier = Modifier.size(ActionIconSize),
            tint = actionItem.iconTint ?: MaterialTheme.colorScheme.onPrimaryContainer
        )

        Spacer(modifier = Modifier.height(DefaultPadding))

        Text(
            text = shortLabel,
            // A gap between two labels, so they do not read as one word. The height of a full size
            // label, the smaller label in its middle: every icon of a row stays level
            modifier = Modifier
                .padding(horizontal = ActionLabelPadding)
                .height(with(LocalDensity.current) { ActionLabelLineHeight.toDp() })
                .wrapContentHeight(),
            autoSize = ActionLabelAutoSize,
            color = Notee.colors.textSecondary,
            style = NoteeStyle().copy(
                fontSize = ActionLabelTextSize,
                lineHeight = ActionLabelLineHeight,
                fontWeight = FontWeight.Medium
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

    }

}

// The label's size: 11 sp, or less when the label is too wide for its cell, down to 9 dp whatever
// the system font size. A label too wide at 9 dp ends in an ellipsis. TextAutoSize.StepBased does
// not do here: with an ellipsis it waits for isLineEllipsized, which Skia (iOS) never sets, it
// breaks the word in lines instead
private data object ActionLabelAutoSize : TextAutoSize {

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val maxFontSize = ActionLabelTextSize.toPx()
        val minFontSize = ActionLabelMinTextSize.toPx().coerceAtMost(maxFontSize)
        var fontSize = maxFontSize
        while (fontSize > minFontSize) {
            val layout = performLayout(constraints, text, fontSize.toSp())
            if (!layout.hasVisualOverflow && !layout.isLineEllipsized(layout.lineCount - 1)) break
            fontSize -= ActionLabelTextSizeStep.toPx()
        }
        return fontSize.coerceAtLeast(minFontSize).toSp()
    }

}
