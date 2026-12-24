package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.search.foldForDeepSearch
import com.melanoxy.noteelus.core.notee.cleanNoteeBoardBodyLineForSearch
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_dialog_close
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.whiteboard_embed_picker_title
import com.melanoxy.noteelus.core.resources.whiteboard_note_card_picker_title
import com.melanoxy.noteelus.core.resources.whiteboard_picker_empty
import com.melanoxy.noteelus.core.resources.whiteboard_picker_empty_boards
import com.melanoxy.noteelus.core.resources.whiteboard_picker_search
import org.jetbrains.compose.resources.stringResource

data class WhiteboardPickableNote(
    val noteId: Long,
    val noteUuid: String,
    val title: String,
    val excerpt: String,
    val whereLabel: String,
    val iconRaw: String?,
    val containerColor: ContainerColor?,
    val isLocked: Boolean,
    val isStandaloneBoard: Boolean,
)

fun extractWhiteboardCardExcerpt(content: String, maxChars: Int = 140): String {
    if (content.isBlank()) return ""
    val cleanedLines = content.lineSequence()
        .map { it.trim() }
        .filter { line ->
            line.isNotEmpty() &&
                !line.startsWith("```") &&
                !line.startsWith(":::") &&
                !line.startsWith("::var") &&
                line != "---"
        }
        .mapNotNull { line ->
            val clean = cleanNoteeBoardBodyLineForSearch(line)?.first ?: line
            val stripped = clean
                .replace(Regex("""^#{1,6}\s+"""), "")
                .replace(Regex("""^-\s+\[[ xX]\]\s+"""), "")
                .replace(Regex("""^[->*]\s+"""), "")
                .replace("**", "")
                .replace("__", "")
                .replace("~~", "")
                .replace("`", "")
                .trim()
            stripped.takeIf { it.isNotEmpty() }
        }
        .toList()
    val joined = cleanedLines.joinToString(" · ").trim()
    return if (joined.length <= maxChars) joined else joined.take(maxChars - 1).trimEnd() + "…"
}

fun whiteboardPickableNotesOf(
    tree: NotesTree,
    excludeNoteId: Long? = null,
    excludeNoteUuid: String? = null,
    spacePrefix: String? = null,
): List<WhiteboardPickableNote> {
    val result = mutableListOf<WhiteboardPickableNote>()
    fun addNotes(
        notes: List<NoteEntity>,
        where: String,
        containerColor: ContainerColor?,
        isLocked: Boolean,
    ) {
        val fullWhere = if (spacePrefix.isNullOrBlank()) where else "$spacePrefix · $where"
        for (note in notes) {
            if (excludeNoteId != null && note.id == excludeNoteId) continue
            if (excludeNoteUuid != null && note.uuid.equals(excludeNoteUuid, ignoreCase = true)) continue
            val isBoard = note.icon == NoteIcon.Whiteboard.wireValue || isStandaloneWhiteboardNote(note.content)
            result += WhiteboardPickableNote(
                noteId = note.id,
                noteUuid = note.uuid.lowercase(),
                title = note.title,
                excerpt = if (isLocked) "" else extractWhiteboardCardExcerpt(note.content),
                whereLabel = fullWhere,
                iconRaw = note.icon,
                containerColor = containerColor,
                isLocked = isLocked,
                isStandaloneBoard = isBoard,
            )
        }
    }
    for (c in tree.containers) {
        if (c.container.isKeychain) continue
        val color = c.container.color
        for (f in c.folders) {
            addNotes(f.notes, "${c.container.name} / ${f.folder.name}", color, c.isLocked)
        }
        addNotes(c.notes, c.container.name, color, c.isLocked)
    }
    for (f in tree.folders) {
        addNotes(f.notes, f.folder.name, null, false)
    }
    return result
}

fun whiteboardPickableNotesOf(
    spacesTree: SpacesTree,
    excludeNoteId: Long? = null,
    excludeNoteUuid: String? = null,
): List<WhiteboardPickableNote> {
    if (spacesTree.spaces.size < 2) {
        val active = spacesTree.activeBranch() ?: return emptyList()
        return whiteboardPickableNotesOf(active.tree, excludeNoteId, excludeNoteUuid)
    }
    val active = spacesTree.activeBranch()
    val ordered = listOfNotNull(active) + spacesTree.spaces.filter { it.space.id != active?.space?.id }
    return ordered.flatMap { branch ->
        whiteboardPickableNotesOf(
            tree = branch.tree,
            excludeNoteId = excludeNoteId,
            excludeNoteUuid = excludeNoteUuid,
            spacePrefix = if (branch.space.id == active?.space?.id) null else branch.space.name,
        )
    }
}

@Composable
fun WhiteboardNotePickerDialog(
    boardsOnly: Boolean,
    candidates: List<WhiteboardPickableNote>,
    onPick: (WhiteboardPickableNote) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val untitled = stringResource(Res.string.file_name_untitled)

    val filtered = remember(candidates, query, boardsOnly) {
        val base = if (boardsOnly) candidates.filter { it.isStandaloneBoard } else candidates
        val folded = foldForDeepSearch(query.trim())
        if (folded.isEmpty()) base
        else base.filter { item ->
            folded in foldForDeepSearch(item.title) ||
                folded in foldForDeepSearch(item.whereLabel) ||
                folded in foldForDeepSearch(item.excerpt)
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(min = 280.dp, max = 460.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = colors.dialogBg),
            border = BorderStroke(1.dp, colors.border),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(
                            if (boardsOnly) Res.string.whiteboard_embed_picker_title
                            else Res.string.whiteboard_note_card_picker_title
                        ),
                        fontFamily = NoteeFontFamily(),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.text,
                    )
                    NoteeIconButton(
                        icon = NoteeIconPack.X,
                        onClick = onDismiss,
                        tooltip = Res.string.a11y_dialog_close,
                        size = 28.dp,
                        iconSize = 15.dp,
                        tint = colors.textMuted,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = NoteeIconPack.Search,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.whiteboard_picker_search),
                                fontSize = 13.sp,
                                color = colors.textHint,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = NoteeFontFamily(),
                                fontSize = 13.sp,
                                color = colors.text,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = colors.divider)
                Spacer(Modifier.height(8.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                if (boardsOnly && query.isBlank()) Res.string.whiteboard_picker_empty_boards
                                else Res.string.whiteboard_picker_empty
                            ),
                            fontSize = 13.sp,
                            color = colors.textMuted,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filtered, key = { it.noteUuid }) { item ->
                            val interaction = remember { MutableInteractionSource() }
                            val hovered by interaction.collectIsHoveredAsState()
                            val stripe = item.containerColor?.let { containerSwatchOf(it) } ?: colors.accent
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (hovered) colors.menuLit else colors.cardBg)
                                    .hoverable(interaction)
                                    .clickable { onPick(item) }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(stripe)
                                )
                                Icon(
                                    imageVector = if (item.isLocked) ActionbarIconPack.Lock else noteIconVector(item.iconRaw),
                                    contentDescription = null,
                                    tint = if (item.isLocked) colors.textMuted else stripe,
                                    modifier = Modifier.size(16.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { untitled },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.whereLabel.isNotBlank()) {
                                        Text(
                                            text = item.whereLabel,
                                            fontSize = 11.sp,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
