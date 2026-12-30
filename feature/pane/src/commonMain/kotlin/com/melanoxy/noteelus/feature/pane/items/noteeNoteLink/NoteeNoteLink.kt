package com.melanoxy.noteelus.feature.pane.items.noteeNoteLink

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.NoteLink
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_link_absent
import com.melanoxy.noteelus.core.resources.composition_link_open
import com.melanoxy.noteelus.core.resources.composition_link_trashed
import com.melanoxy.noteelus.core.resources.note_link_locked_state
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Where the note a ::note line links to is
enum class NoteeNoteLinkState { Found, Trashed, Absent, Locked }

// A ::note line in the pane: the title of the other note now, or the label of the line when that
// note is not on this device, and what a tap does: null when there is nothing to open
data class NoteeNoteLinkUiState(
    val title: String,
    val state: NoteeNoteLinkState,
    val warnings: List<NoteeNoteLinkWarning> = emptyList(),
    val onOpen: (() -> Unit)? = null,
)

data class NoteeNoteLinkWarning(val text: StringResource, val args: List<String> = emptyList())

// A note-shortcut chip, set in the pane like a file chip, with the note-link icon (or lock when
// locked). A tap opens the other note; in the Corbeille or away from this device, the chip is
// greyed and says so
@Composable
fun NoteeNoteLink(
    modifier: Modifier = Modifier,
    uiState: NoteeNoteLinkUiState,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val canOpen = uiState.onOpen != null
    val background by animateColorAsState(
        when {
            // A veil of the text's colour over the chip, which reads in both themes
            canOpen && isPressed -> Notee.colors.text.copy(alpha = 0.12f).compositeOver(Notee.colors.insetBg)
            canOpen && isHovered -> Notee.colors.text.copy(alpha = 0.06f).compositeOver(Notee.colors.insetBg)
            else -> Notee.colors.insetBg
        }
    )
    val isAway = uiState.state != NoteeNoteLinkState.Found
    val open = stringResource(Res.string.composition_link_open, uiState.title)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(background)
                .border(1.dp, if (canOpen && isFocused) Notee.colors.focus else Color.Transparent, RoundedCornerShape(CornerShapeInSize))
                .then(
                    uiState.onOpen?.let { onOpen ->
                        Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = open }
                            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onOpen)
                    } ?: Modifier
                )
                .padding(horizontal = MediumPadding + 2.dp, vertical = MediumPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (uiState.state == NoteeNoteLinkState.Locked) ActionbarIconPack.Lock else ToolbarIconPack.NoteLink,
                contentDescription = null,
                tint = if (isAway) Notee.colors.textFaded else Notee.colors.accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                modifier = Modifier.padding(start = MediumPadding).weight(1f, fill = false),
                text = uiState.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    color = if (isAway) Notee.colors.textFaded else Notee.colors.text,
                    fontWeight = FontWeight.Medium
                )
            )
            stateTextOf(uiState.state)?.let { state ->
                Text(
                    modifier = Modifier.padding(start = MediumPadding),
                    text = "· " + stringResource(state),
                    maxLines = 1,
                    style = NoteeStyle().copy(
                        color = Notee.colors.textFaded,
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }

        // As under a field: what the line does that the pane leaves out
        uiState.warnings.forEach { warning ->
            Text(
                modifier = Modifier.padding(start = MediumPadding, top = 2.dp),
                text = "● " + stringResource(warning.text, *warning.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = Notee.colors.textFaded,
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }
    }
}

private fun stateTextOf(state: NoteeNoteLinkState): StringResource? = when (state) {
    NoteeNoteLinkState.Found -> null
    NoteeNoteLinkState.Trashed -> Res.string.composition_link_trashed
    NoteeNoteLinkState.Absent -> Res.string.composition_link_absent
    NoteeNoteLinkState.Locked -> Res.string.note_link_locked_state
}
