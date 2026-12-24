package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Eye
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.whiteboard_edit
import com.melanoxy.noteelus.core.resources.whiteboard_note_card_locked
import com.melanoxy.noteelus.core.resources.whiteboard_side_peek
import com.melanoxy.noteelus.core.resources.whiteboard_side_peek_close
import com.melanoxy.noteelus.core.resources.whiteboard_side_peek_open_full
import org.jetbrains.compose.resources.stringResource

data class WhiteboardPeekNote(
    val noteId: Long,
    val noteUuid: String,
    val title: String,
    val content: String,
    val iconRaw: String?,
    val containerColor: ContainerColor?,
    val isLocked: Boolean,
    val isReadOnly: Boolean,
)

@Composable
fun WhiteboardSidePeekPanel(
    note: WhiteboardPeekNote,
    onSaveContent: ((Long, String) -> Unit)?,
    onOpenFullNote: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    var editing by remember(note.noteUuid) { mutableStateOf(false) }
    var draft by remember(note.noteUuid, note.content) { mutableStateOf(note.content) }
    val stripe = note.containerColor?.let { containerSwatchOf(it) } ?: colors.accent
    val untitled = stringResource(Res.string.file_name_untitled)

    Surface(
        modifier = modifier
            .width(340.dp)
            .fillMaxHeight(),
        color = colors.cardBg,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with container color accent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.headerBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(stripe)
                )
                Icon(
                    imageVector = if (note.isLocked) ActionbarIconPack.Lock else noteIconVector(note.iconRaw),
                    contentDescription = null,
                    tint = if (note.isLocked) colors.textMuted else stripe,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = note.title.ifBlank { untitled },
                    fontFamily = NoteeFontFamily(),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!note.isLocked && !note.isReadOnly && onSaveContent != null) {
                    NoteeIconButton(
                        icon = if (editing) ActionbarIconPack.Eye else ActionbarIconPack.Pencil,
                        onClick = {
                            if (editing && draft != note.content) {
                                onSaveContent(note.noteId, draft)
                            }
                            editing = !editing
                        },
                        tooltip = if (editing) Res.string.whiteboard_side_peek else Res.string.whiteboard_edit,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = if (editing) colors.accent else colors.icon,
                    )
                }
                NoteeIconButton(
                    icon = ActionbarIconPack.FileSymlink,
                    onClick = onOpenFullNote,
                    tooltip = Res.string.whiteboard_side_peek_open_full,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = colors.accent,
                )
                NoteeIconButton(
                    icon = NoteeIconPack.X,
                    onClick = onClose,
                    tooltip = Res.string.whiteboard_side_peek_close,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = colors.textMuted,
                )
            }

            HorizontalDivider(color = colors.divider)

            if (note.isLocked) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Lock,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = stringResource(Res.string.whiteboard_note_card_locked),
                            fontSize = 13.sp,
                            color = colors.textMuted,
                        )
                    }
                }
            } else if (editing && onSaveContent != null) {
                BasicTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        onSaveContent(note.noteId, it)
                    },
                    textStyle = TextStyle(
                        fontFamily = NoteeFontFamily(),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = colors.text,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = note.content.ifBlank { "" },
                        fontFamily = NoteeFontFamily(),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = colors.text,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.insetBg)
                            .clickable(role = Role.Button, onClick = onOpenFullNote)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.FileSymlink,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(Res.string.whiteboard_side_peek_open_full),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent,
                        )
                    }
                }
            }
        }
    }
}
